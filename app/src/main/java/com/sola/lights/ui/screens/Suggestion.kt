package com.sola.lights.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sola.lights.data.Mode
import com.sola.lights.data.feel
import com.sola.lights.scenes.ModeIcons
import com.sola.lights.ui.theme.uiColor

/** Un halo que se desvanece alrededor del contenido. */
fun Modifier.halo(color: Color, alpha: Float): Modifier = drawBehind {
    val radius = size.maxDimension * 0.9f
    drawCircle(
        Brush.radialGradient(
            listOf(color.copy(alpha = alpha.coerceIn(0f, 1f)), Color.Transparent),
            center = Offset(size.width / 2, size.height / 2),
            radius = radius,
        ),
        radius,
    )
}

/** El modo que encaja con la hora, a un toque desde que se abre la app. */
@Composable
fun SuggestionCard(mode: Mode, onApply: () -> Unit) {
    val haptics = rememberHaptics()
    val color = ambientColor(mode.light().uiColor())
    val surface = MaterialTheme.colorScheme.surfaceContainer
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(surface)
            .background(swatch(mode.light()))
            .clickable { haptics.click(); onApply() }
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painterResource(ModeIcons.drawable(mode.icon)),
            contentDescription = null,
            Modifier.halo(color, 0.45f).size(36.dp),
            tint = color,
        )
        Column(Modifier.weight(1f)) {
            Text(
                "Para ahora",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(mode.name, style = MaterialTheme.typography.titleMedium)
            Text(
                feel(mode.light()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("Aplicar", style = MaterialTheme.typography.labelLarge, color = color)
    }
}
