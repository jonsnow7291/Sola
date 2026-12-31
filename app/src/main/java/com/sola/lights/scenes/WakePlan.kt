package com.sola.lights.scenes

import com.sola.lights.protocol.Tone
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

/** Amanecer: la luz sube durante los 30 minutos previos a [time]. */
data class WakePlan(val time: LocalTime, val weekdaysOnly: Boolean) {

    /** El primer paso posterior a [now] y su número (0..[STEPS]). */
    fun nextStep(now: ZonedDateTime): Pair<ZonedDateTime, Int> {
        var day = now.toLocalDate()
        while (true) {
            val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
            if (!weekdaysOnly || !weekend) {
                val target = ZonedDateTime.of(day, time, now.zone)
                for (step in 0..STEPS) {
                    val at = target.minusMinutes((STEPS - step) * MINUTES_PER_STEP)
                    if (at.isAfter(now)) return at to step
                }
            }
            day = day.plusDays(1)
        }
    }

    companion object {
        const val STEPS = 15
        private const val MINUTES_PER_STEP = 2L

        /** De muy tenue y cálido a intenso y más neutro. */
        fun tone(step: Int): Tone {
            val s = step.coerceIn(0, STEPS)
            return Tone.White(warmth = 100 - 60 * s / STEPS, brightness = 1 + 99 * s / STEPS)
        }
    }
}
