package com.sola.lights.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * Mantener presionada una tarjeta y arrastrarla. Las claves son "grupo:id" y solo se
 * intercambian tarjetas del mismo grupo.
 */
class Reorder(private val grid: LazyGridState) {
    var dragging by mutableStateOf<String?>(null)
        private set
    private var finger by mutableStateOf(Offset.Zero)
    private var grab = Offset.Zero

    /** Posición desde la que se pidió el último cambio: hasta que se refleje no se pide otro. */
    private var movedFrom: Int? = null

    private fun itemAt(point: Offset) = grid.layoutInfo.visibleItemsInfo.firstOrNull {
        point.x >= it.offset.x && point.x < it.offset.x + it.size.width &&
            point.y >= it.offset.y && point.y < it.offset.y + it.size.height
    }

    private fun current(): LazyGridItemInfo? =
        grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == dragging }

    private fun toGrid(point: Offset) = point + Offset(0f, grid.layoutInfo.viewportStartOffset.toFloat())

    fun start(point: Offset): Boolean {
        val at = toGrid(point)
        val item = itemAt(at) ?: return false
        val key = item.key as? String ?: return false
        if (':' !in key) return false
        dragging = key
        finger = at
        grab = at - Offset(item.offset.x.toFloat(), item.offset.y.toFloat())
        movedFrom = null
        return true
    }

    fun move(point: Offset, onMove: (key: String, over: String) -> Unit) {
        finger = toGrid(point)
        check(onMove)
    }

    fun check(onMove: (key: String, over: String) -> Unit) {
        val key = dragging ?: return
        val mine = current() ?: return
        if (mine.index == movedFrom) return
        movedFrom = null
        val over = itemAt(finger)?.key as? String ?: return
        if (over != key && over.substringBefore(':') == key.substringBefore(':')) {
            movedFrom = mine.index
            onMove(key, over)
        }
    }

    fun end() {
        dragging = null
    }

    /** La tarjeta arrastrada sigue al dedo, un poco levantada. */
    fun item(key: String): Modifier =
        if (key != dragging) Modifier
        else Modifier.zIndex(1f).graphicsLayer {
            val mine = current() ?: return@graphicsLayer
            translationX = finger.x - grab.x - mine.offset.x
            translationY = finger.y - grab.y - mine.offset.y
            scaleX = 1.04f
            scaleY = 1.04f
            shadowElevation = 12.dp.toPx()
        }

    /** Cuánto desplazar la lista si el dedo está cerca de un borde. */
    fun edgeScroll(edge: Float, step: Float): Float {
        if (dragging == null) return 0f
        val info = grid.layoutInfo
        return when {
            finger.y < info.viewportStartOffset + edge -> -step
            finger.y > info.viewportEndOffset - edge -> step
            else -> 0f
        }
    }
}

/** Se pone en la cuadrícula: así las coordenadas no se mueven con la tarjeta. */
@Composable
fun rememberReorder(grid: LazyGridState): Reorder = remember(grid) { Reorder(grid) }

@Composable
fun Modifier.reorderable(
    reorder: Reorder,
    grid: LazyGridState,
    onMove: (key: String, over: String) -> Unit,
    onDrop: () -> Unit,
): Modifier {
    val haptics = rememberHaptics()
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)

    val density = LocalDensity.current
    LaunchedEffect(reorder.dragging) {
        if (reorder.dragging == null) return@LaunchedEffect
        val edge = with(density) { 72.dp.toPx() }
        val step = with(density) { 8.dp.toPx() }
        while (true) {
            withFrameNanos {}
            val delta = reorder.edgeScroll(edge, step)
            if (delta != 0f) {
                grid.scrollBy(delta)
                reorder.check(move)
            }
        }
    }

    return pointerInput(reorder) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Si se levanta o se desplaza antes de tiempo, es un toque o un scroll.
            val interrupted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.isConsumed ||
                        (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                    ) break
                }
                true
            }
            if (interrupted != null || !reorder.start(down.position)) return@awaitEachGesture
            haptics.grab()
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    // Consumir aquí evita que la tarjeta lo tome como un toque.
                    event.changes.forEach { it.consume() }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    reorder.move(change.position, move)
                }
            } finally {
                reorder.end()
                drop()
            }
        }
    }
}
