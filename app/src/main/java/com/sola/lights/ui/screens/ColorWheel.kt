package com.sola.lights.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Rueda de color: el ángulo es el tono y la distancia al centro, la saturación. */
@Composable
fun ColorWheel(
    hue: Float,
    saturation: Float,
    onChange: (hue: Float, saturation: Float) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    Canvas(
        modifier.aspectRatio(1f).pointerInput(Unit) {
            fun pick(p: Offset) {
                val x = p.x - size.width / 2f
                val y = p.y - size.height / 2f
                val angle = Math.toDegrees(atan2(y, x).toDouble()).toFloat()
                change((angle + 360f) % 360f, (hypot(x, y) / (size.width / 2f)).coerceAtMost(1f))
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                pick(down.position)
                while (true) {
                    val event = awaitPointerEvent().changes.first()
                    if (!event.pressed) break
                    if (event.positionChange() != Offset.Zero) pick(event.position)
                    event.consume()
                }
                done()
            }
        },
    ) {
        val radius = size.minDimension / 2
        val hues = (0..360 step 60).map { Color.hsv(it % 360f, 1f, 1f) }
        drawCircle(Brush.sweepGradient(hues, center), radius)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), center, radius), radius)

        val angle = Math.toRadians(hue.toDouble())
        val knob = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (saturation * radius)
        drawCircle(Color.hsv(hue, saturation, 1f), 15.dp.toPx(), knob)
        drawCircle(Color.White, 15.dp.toPx(), knob, style = Stroke(3.dp.toPx()))
    }
}
