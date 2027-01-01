package com.sola.lights.data

import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.Tone

/** Qué bombillos mueven los botones de volumen: uno, una habitación o (ambos null) todos. */
data class VolumeScope(val mac: String? = null, val zone: String? = null) {
    fun includes(bulb: BulbConfig) =
        (mac == null || bulb.mac == mac) && (zone == null || bulb.isIn(zone))
}

/** La orden que produce lo que el bombillo dice estar emitiendo. */
fun toneOf(state: BulbState): Tone {
    if (state.pattern) return Tone.Candle
    val max = maxOf(state.r, state.g, state.b)
    if (max > 0) return Tone.Rgb(state.r, state.g, state.b)
    val white = state.warmWhite + state.coldWhite
    if (white == 0) return Tone.White(50, 1)
    return Tone.White(
        (state.warmWhite * 100 + white / 2) / white,
        ((white * 100 + 127) / 255).coerceIn(1, 100),
    )
}

/** Brillo de 0 a 100. */
fun Tone.level(): Int = when (this) {
    is Tone.White -> brightness
    is Tone.Rgb -> (maxOf(r, g, b) * 100 + 127) / 255
    Tone.Candle -> 100
}

fun Tone.atLevel(level: Int): Tone = when (this) {
    Tone.Candle -> this
    is Tone.White -> copy(brightness = level)
    is Tone.Rgb -> {
        val max = maxOf(r, g, b).coerceAtLeast(1)
        val target = (level * 255 + 50) / 100
        Tone.Rgb((r * target + max / 2) / max, (g * target + max / 2) / max, (b * target + max / 2) / max)
    }
}

/** El siguiente paso de 10 en la dirección [step] (+1 o -1). Nunca llega a apagar. */
fun nextLevel(level: Int, step: Int): Int = (((level + 5) / 10 + step) * 10).coerceIn(1, 100)
