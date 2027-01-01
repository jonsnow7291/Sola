package com.sola.lights.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sola.lights.data.DAY_START_HOUR
import com.sola.lights.data.DayPeriod
import com.sola.lights.data.Mode
import com.sola.lights.data.dayFraction
import com.sola.lights.data.dayPeriod
import com.sola.lights.data.suggestedModeId
import com.sola.lights.ui.theme.uiColor
import java.time.LocalTime

/**
 * El día de un vistazo: cada tramo tiene el color de la luz que Sola sugiere a esa
 * hora, y el punto marca dónde estás.
 */
@Composable
fun DayBar(now: LocalTime, modes: List<Mode>) {
    val unknown = MaterialTheme.colorScheme.outlineVariant
    val colors = (0..24).map { step ->
        val time = LocalTime.of((DAY_START_HOUR + step) % 24, 0)
        val id = suggestedModeId(time, modes)
        modes.find { it.id == id }?.light(time)?.uiColor() ?: unknown
    }
    val period = dayPeriod(now)
    val marker = MaterialTheme.colorScheme.onSurface
    val back = MaterialTheme.colorScheme.background

    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = "Momento del día: ${period.label}" },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(14.dp).padding(horizontal = 4.dp)) {
            val bar = 6.dp.toPx()
            drawRoundRect(
                Brush.horizontalGradient(colors),
                topLeft = Offset(0f, (size.height - bar) / 2),
                size = Size(size.width, bar),
                cornerRadius = CornerRadius(bar / 2),
                alpha = 0.75f,
            )
            val at = Offset(dayFraction(now) * size.width, size.height / 2)
            drawCircle(back, 7.dp.toPx(), at)
            drawCircle(marker, 4.5.dp.toPx(), at)
        }
        Row(Modifier.fillMaxWidth()) {
            DayPeriod.entries.forEach {
                Text(
                    it.label,
                    Modifier.weight(it.hours.toFloat()),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (it == period) FontWeight.Bold else FontWeight.Normal,
                    color = if (it == period) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
