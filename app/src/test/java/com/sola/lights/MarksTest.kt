package com.sola.lights

import com.sola.lights.data.brightnessName
import com.sola.lights.data.crossedMark
import com.sola.lights.data.snapToMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarksTest {
    @Test fun vibratesWhenPassingOrLandingOnAMark() {
        assertTrue(crossedMark(0.2f, 0.3f))
        assertTrue(crossedMark(0.8f, 0.6f))
        assertTrue(crossedMark(0.4f, 0.5f))
    }

    @Test fun staysQuietOtherwise() {
        assertFalse(crossedMark(0.3f, 0.4f))
        assertFalse(crossedMark(0.5f, 0.52f))
    }

    @Test fun pullsOnlyWhenVeryClose() {
        assertEquals(0.5f, snapToMark(0.51f))
        assertEquals(0.55f, snapToMark(0.55f))
    }

    @Test fun namesTheLevel() {
        assertEquals("Muy tenue", brightnessName(0.05f))
        assertEquals("Suave", brightnessName(0.4f))
        assertEquals("Intensa", brightnessName(1f))
    }
}
