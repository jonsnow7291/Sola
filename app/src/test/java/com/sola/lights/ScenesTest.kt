package com.sola.lights

import com.sola.lights.protocol.Tone
import com.sola.lights.scenes.LightScene
import com.sola.lights.scenes.WakePlan
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ScenesTest {
    // 1 de enero de 2027 es viernes.
    private fun at(day: Int, hour: Int, minute: Int) =
        ZonedDateTime.of(2027, 1, day, hour, minute, 0, 0, ZoneOffset.UTC)

    private val plan = WakePlan(LocalTime.of(6, 30), weekdaysOnly = true)

    @Test fun startsThirtyMinutesBefore() =
        assertEquals(at(1, 6, 0) to 0, plan.nextStep(at(1, 5, 0)))

    @Test fun continuesDuringTheRamp() =
        assertEquals(at(1, 6, 12) to 6, plan.nextStep(at(1, 6, 10)))

    @Test fun skipsTheWeekend() =
        assertEquals(at(4, 6, 0) to 0, plan.nextStep(at(1, 6, 30)))

    @Test fun rampsFromDimWarmToBright() {
        assertEquals(Tone.White(100, 1), WakePlan.tone(0))
        assertEquals(Tone.White(40, 100), WakePlan.tone(WakePlan.STEPS))
    }

    @Test fun readingIsWarmerAtNight() {
        assertEquals(Tone.White(66, 80), LightScene.READING.defaultAt(LocalTime.of(10, 0)))
        assertEquals(Tone.White(100, 35), LightScene.READING.defaultAt(LocalTime.of(22, 0)))
    }
}
