package com.sola.lights.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sola.lights.data.BRIGHTNESS_MARKS
import com.sola.lights.data.brightnessName
import com.sola.lights.data.crossedMark
import com.sola.lights.data.snapToMark
import com.sola.lights.ui.theme.Amber

private const val MIN = 0.01f
private val DIM = Color(0xFF6B5A9E)
private val BRIGHT = Color(0xFFFFF1D6)

/**
 * Brillo con una etiqueta que sigue al dedo y cambia de color según el nivel, y
 * marcas en 25, 50 y 75 % que vibran al pasar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrightnessSlider(level: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val dragged by interaction.collectIsDraggedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val grow by animateFloatAsState(if (dragged || pressed) 1.15f else 1f, spring(), label = "tooltip")
    val color = ambientColor(
        if (level < 0.5f) lerp(DIM, Amber, level * 2) else lerp(Amber, BRIGHT, level * 2 - 1),
    )
    val fraction = (level - MIN) / (1f - MIN)

    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.WbSunny, contentDescription = "Brillo", Modifier.padding(bottom = 12.dp))
        BoxWithConstraints(Modifier.weight(1f)) {
            val width = constraints.maxWidth
            var tip by remember { mutableIntStateOf(0) }
            val thumb = with(LocalDensity.current) { 4.dp.toPx() }
            val center = thumb / 2 + fraction * (width - thumb)
            Column {
                Text(
                    "${brightnessName(level)} · ${(level * 100).toInt()}%",
                    Modifier
                        .offset { IntOffset((center - tip / 2f).toInt().coerceIn(0, maxOf(0, width - tip)), 0) }
                        .onSizeChanged { tip = it.width }
                        .graphicsLayer {
                            scaleX = grow
                            scaleY = grow
                        }
                        .clip(CircleShape)
                        .background(color)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (color.luminance() > 0.4f) Color(0xFF1C1924) else Color.White,
                    softWrap = false,
                )
                Slider(
                    level,
                    { raw ->
                        val next = snapToMark(raw)
                        // Al extremo, un pulso; en las marcas, otro. Nunca los dos.
                        if (reachedEnd(level, next, MIN, 1f)) haptics.limit()
                        else if (crossedMark(level, next)) haptics.mark()
                        onChange(next)
                    },
                    Modifier.fillMaxWidth(),
                    onValueChangeFinished = onDone,
                    valueRange = MIN..1f,
                    interactionSource = interaction,
                    track = { state ->
                        Box {
                            SliderDefaults.Track(state)
                            val dot = MaterialTheme.colorScheme.onSurface
                            Canvas(Modifier.matchParentSize()) {
                                BRIGHTNESS_MARKS.forEach { mark ->
                                    val x = (mark - MIN) / (1f - MIN) * size.width
                                    drawCircle(dot.copy(alpha = 0.55f), 2.5.dp.toPx(), Offset(x, size.height / 2))
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}
