package com.sola.lights.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

private const val RINGS = 3

/** Ondas que salen del centro mientras se busca; quietas cuando se termina. */
@Composable
fun Radar(searching: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
        if (searching) {
            val phase by rememberInfiniteTransition(label = "radar").animateFloat(
                0f,
                1f,
                infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
                label = "phase",
            )
            Canvas(Modifier.fillMaxSize()) {
                repeat(RINGS) { ring ->
                    val t = (phase + ring / RINGS.toFloat()) % 1f
                    drawCircle(
                        color.copy(alpha = 0.55f * (1f - t)),
                        radius = 34.dp.toPx() + t * (size.height / 2 - 34.dp.toPx()),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
        }
        Icon(Icons.Rounded.Lightbulb, contentDescription = null, Modifier.size(52.dp), tint = color)
    }
}
