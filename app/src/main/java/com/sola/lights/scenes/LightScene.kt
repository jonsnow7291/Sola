package com.sola.lights.scenes

import com.sola.lights.protocol.Tone
import java.time.LocalTime

/**
 * Escenas de un toque: luz intensa de día, tenue y cálida de noche (Brown y otros,
 * 2022). Los porcentajes son una estimación; se pueden reemplazar desde la app.
 *
 * Los nombres del enum identifican los Modos de Android ya creados: no renombrarlos.
 */
enum class LightScene(val label: String) {
    WORK("Enfoque"),
    READING("Lectura"),
    SUNSET("Calma"),
    NIGHT("Descanso"),
    NIGHT_VISIT("Visita nocturna"),
    CINEMA("Cine"),
    CANDLE("Vela");

    val default: Tone get() = defaultAt(LocalTime.now())

    fun defaultAt(time: LocalTime): Tone = when (this) {
        WORK -> Tone.White(warmth = 20, brightness = 100)
        // De noche, lectura más cálida y tenue.
        READING ->
            if (time.hour in 7..17) Tone.White(warmth = 66, brightness = 80)
            else Tone.White(warmth = 100, brightness = 35)
        SUNSET -> Tone.White(warmth = 100, brightness = 25)
        NIGHT -> Tone.White(warmth = 100, brightness = 5)
        NIGHT_VISIT -> Tone.Rgb(8, 1, 0)
        CINEMA -> Tone.Rgb(50, 15, 90)
        CANDLE -> Tone.Candle
    }
}
