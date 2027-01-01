package com.sola.lights.data

import kotlin.math.abs

/** Puntos de la barra de brillo en los que vibra al pasar. */
val BRIGHTNESS_MARKS = listOf(0.25f, 0.5f, 0.75f)

/** true si al ir de [before] a [after] se pasó por una marca. Salir de ella no cuenta. */
fun crossedMark(before: Float, after: Float): Boolean = BRIGHTNESS_MARKS.any { mark ->
    (before < mark && after >= mark) || (before > mark && after <= mark)
}

/** El imán: muy cerca de una marca, el brillo se queda en ella. */
fun snapToMark(level: Float): Float =
    BRIGHTNESS_MARKS.firstOrNull { abs(it - level) <= PULL } ?: level

private const val PULL = 0.02f

fun brightnessName(level: Float): String = when {
    level <= 0.10f -> "Muy tenue"
    level <= 0.40f -> "Suave"
    level <= 0.75f -> "Media"
    else -> "Intensa"
}
