package com.sola.lights.data

import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.Tone
import com.sola.lights.protocol.ZenggePacketCodec
import com.sola.lights.scenes.LightScene
import java.time.LocalTime
import kotlin.math.abs

/** Cómo se siente una luz, sin Kelvin ni porcentajes: eso queda para quien edita. */
fun feel(tone: Tone): String {
    if (tone is Tone.Candle) return "Cálida y viva"
    val (kind, level) = when (tone) {
        is Tone.White -> when {
            tone.warmth >= 70 -> "Cálida"
            tone.warmth <= 30 -> "Fresca"
            else -> "Natural"
        } to tone.brightness
        is Tone.Rgb -> "De color" to maxOf(tone.r, tone.g, tone.b) * 100 / 255
        Tone.Candle -> error("resuelta arriba")
    }
    val strength = when {
        level <= 10 -> "muy tenue"
        level <= 40 -> "suave"
        level <= 75 -> "media"
        else -> "intensa"
    }
    return "$kind y $strength"
}

/** La misma descripción, a partir de lo que el bombillo dice estar emitiendo. */
fun feel(state: BulbState): String {
    if (state.pattern) return feel(Tone.Candle)
    if (state.r + state.g + state.b > 0) return feel(Tone.Rgb(state.r, state.g, state.b))
    val white = state.warmWhite + state.coldWhite
    if (white == 0) return feel(Tone.White(50, 1))
    return feel(Tone.White(state.warmWhite * 100 / white, (white * 100 / 255).coerceIn(1, 100)))
}

/**
 * El modo de fábrica que suele encajar a esta hora, o null si el usuario borró los
 * candidatos. Solo se destaca: nunca se aplica solo.
 */
fun suggestedModeId(time: LocalTime, modes: List<Mode>): String? {
    val candidates = when (time.hour) {
        in 6..16 -> listOf(LightScene.WORK)
        in 17..19 -> listOf(LightScene.SUNSET, LightScene.READING)
        in 20..21 -> listOf(LightScene.READING, LightScene.SUNSET)
        22, 23, 0 -> listOf(LightScene.NIGHT, LightScene.NIGHT_VISIT)
        else -> listOf(LightScene.NIGHT_VISIT, LightScene.NIGHT)
    }
    return candidates.firstOrNull { scene -> modes.any { it.id == scene.name } }?.name
}

/**
 * El modo que están mostrando las luces, mirando lo que emiten: así se entera también
 * de lo aplicado desde el widget o los Modos de Android. null si no coincide ninguno
 * o no todas las encendidas están igual.
 *
 * @param lights la luz de cada bombillo encendido.
 * @param preferred el último aplicado, para desempatar modos con la misma luz.
 */
fun activeModeId(modes: List<Mode>, lights: List<BulbState?>, preferred: String? = null): String? {
    if (lights.isEmpty()) return null
    val matching = modes.filter { mode ->
        val wanted = ZenggePacketCodec.stateOf(mode.light())
        lights.all { it != null && it.looksLike(wanted) }
    }
    return (matching.find { it.id == preferred } ?: matching.firstOrNull())?.id
}

/** Con un margen mínimo por el redondeo del bombillo. */
private fun BulbState.looksLike(other: BulbState) = if (pattern || other.pattern) {
    pattern == other.pattern
} else listOf(
    r - other.r,
    g - other.g,
    b - other.b,
    warmWhite - other.warmWhite,
    coldWhite - other.coldWhite,
).all { abs(it) <= 2 }
