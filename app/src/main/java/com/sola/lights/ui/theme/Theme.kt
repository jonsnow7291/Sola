package com.sola.lights.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.Tone
import com.sola.lights.protocol.ZenggePacketCodec

val Amber = Color(0xFFFFB84D)
val WarmWhite = Color(0xFFFFC277)
val ColdWhite = Color(0xFFD6E4FF)

private val colors = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF2B1800),
    primaryContainer = Color(0xFF4A3212),
    onPrimaryContainer = Color(0xFFFFDDB0),
    secondaryContainer = Color(0xFF3A3146),
    background = Color(0xFF110F17),
    surface = Color(0xFF110F17),
    surfaceContainer = Color(0xFF1C1924),
    surfaceContainerHigh = Color(0xFF25212F),
    surfaceContainerHighest = Color(0xFF302B3B),
    onSurface = Color(0xFFF2EEF7),
    onSurfaceVariant = Color(0xFFB7B0C4),
)

@Composable
fun SolaTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = colors, content = content)

/** El color con que se pinta una luz en pantalla. */
fun BulbState?.uiColor(): Color {
    if (this == null) return Amber
    if (r + g + b > 0) {
        // Se muestra el tono a plena intensidad: el brillo lo dice el control.
        val max = maxOf(r, g, b)
        return Color(r * 255 / max, g * 255 / max, b * 255 / max)
    }
    val white = warmWhite + coldWhite
    if (white == 0) return Amber
    return androidx.compose.ui.graphics.lerp(ColdWhite, WarmWhite, warmWhite / white.toFloat())
}

/** Cuánto alumbra, de 0 a 1: el ambiente de la pantalla sigue al brillo real. */
fun BulbState?.intensity(): Float =
    if (this == null) 0.6f
    else (maxOf(r, g, b, warmWhite + coldWhite) / 255f).coerceIn(0f, 1f)

fun Tone.uiColor(): Color = ZenggePacketCodec.stateOf(this).uiColor()
