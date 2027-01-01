package com.sola.lights.data

import java.time.LocalTime

/** El día de la barra empieza a las 6: Mañana, Tarde y Noche, en ese orden. */
enum class DayPeriod(val label: String, val hours: Int) {
    MORNING("Mañana", 6),
    AFTERNOON("Tarde", 7),
    NIGHT("Noche", 11),
}

const val DAY_START_HOUR = 6

/** Qué parte de la barra ya pasó, de 0 a 1. */
fun dayFraction(time: LocalTime): Float {
    val minutes = Math.floorMod(time.hour * 60 + time.minute - DAY_START_HOUR * 60, 24 * 60)
    return minutes / (24f * 60)
}

fun dayPeriod(time: LocalTime): DayPeriod = when (time.hour) {
    in 6..11 -> DayPeriod.MORNING
    in 12..18 -> DayPeriod.AFTERNOON
    else -> DayPeriod.NIGHT
}
