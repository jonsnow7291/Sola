package com.sola.lights

import com.sola.lights.data.DayPeriod
import com.sola.lights.data.dayFraction
import com.sola.lights.data.dayPeriod
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DayCycleTest {
    @Test fun theBarStartsAtSix() {
        assertEquals(0f, dayFraction(LocalTime.of(6, 0)))
        assertEquals(0.5f, dayFraction(LocalTime.of(18, 0)))
        assertEquals(0.75f, dayFraction(LocalTime.of(0, 0)))
    }

    @Test fun namesThePeriod() {
        assertEquals(DayPeriod.MORNING, dayPeriod(LocalTime.of(6, 0)))
        assertEquals(DayPeriod.AFTERNOON, dayPeriod(LocalTime.of(18, 59)))
        assertEquals(DayPeriod.NIGHT, dayPeriod(LocalTime.of(3, 0)))
    }

    @Test fun periodsCoverTheWholeDay() = assertEquals(24, DayPeriod.entries.sumOf { it.hours })
}
