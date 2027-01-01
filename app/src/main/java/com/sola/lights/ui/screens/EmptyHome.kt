package com.sola.lights.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Antes del primer bombillo: una luz apagada y un solo camino. */
@Composable
fun EmptyHome(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        UnlitBulb()
        Text("Tu primera luz te espera", style = MaterialTheme.typography.titleLarge)
        Text(
            "Enchufa un bombillo y acércate con el teléfono.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAdd, Modifier.padding(top = 16.dp)) { Text("Buscar mi primera luz") }
    }
}

@Composable
private fun UnlitBulb() {
    val line = MaterialTheme.colorScheme.outline
    val faint = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.size(width = 120.dp, height = 168.dp)) {
        // Dibujado en una cuadrícula de 100 x 140.
        val u = size.width / 100f
        val stroke = Stroke(3.5f * u, cap = StrokeCap.Round)
        fun at(x: Float, y: Float) = Offset(x * u, y * u)
        // Vidrio: arco abierto por abajo y los dos hombros hacia la rosca.
        drawArc(line, 125f, 290f, false, at(8f, 8f), Size(84f * u, 84f * u), style = stroke)
        drawLine(line, at(26f, 84.4f), at(36f, 104f), stroke.width, StrokeCap.Round)
        drawLine(line, at(74f, 84.4f), at(64f, 104f), stroke.width, StrokeCap.Round)
        // Filamento apagado.
        drawLine(faint, at(42f, 104f), at(38f, 62f), stroke.width, StrokeCap.Round)
        drawLine(faint, at(58f, 104f), at(62f, 62f), stroke.width, StrokeCap.Round)
        drawLine(faint, at(38f, 62f), at(50f, 70f), stroke.width, StrokeCap.Round)
        drawLine(faint, at(50f, 70f), at(62f, 62f), stroke.width, StrokeCap.Round)
        // Rosca.
        listOf(108f, 118f).forEach { drawLine(line, at(36f, it), at(64f, it), stroke.width, StrokeCap.Round) }
        drawLine(line, at(43f, 128f), at(57f, 128f), stroke.width, StrokeCap.Round)
    }
}
