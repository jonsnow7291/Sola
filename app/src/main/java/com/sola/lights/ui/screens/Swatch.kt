package com.sola.lights.ui.screens

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.sola.lights.protocol.Tone
import com.sola.lights.protocol.ZenggePacketCodec
import com.sola.lights.ui.theme.intensity
import com.sola.lights.ui.theme.uiColor

private val DEEP_WARM = Color(0xFFE0561B)
private val DEEP_COOL = Color(0xFF4A78E0)
private val DEEP_COLOR = Color(0xFF12101C)

/**
 * La luz en dos tonos, para reconocerla antes de leer: primero el color que emite y
 * luego su fondo (naranja si es cálida, azul si es fría). Cuanto más brilla, más viva.
 */
fun swatch(tone: Tone): Brush {
    val color = tone.uiColor()
    val deep = when (tone) {
        is Tone.White -> lerp(color, if (tone.warmth >= 50) DEEP_WARM else DEEP_COOL, 0.65f)
        is Tone.Rgb -> lerp(color, DEEP_COLOR, 0.45f)
        Tone.Candle -> DEEP_WARM
    }
    val strength = 0.20f + 0.32f * ZenggePacketCodec.stateOf(tone).intensity()
    return Brush.linearGradient(listOf(color.copy(alpha = strength), deep.copy(alpha = strength * 0.65f)))
}
