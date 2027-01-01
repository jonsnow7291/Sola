package com.sola.lights

import com.sola.lights.data.atLevel
import com.sola.lights.data.level
import com.sola.lights.data.nextLevel
import com.sola.lights.data.toneOf
import com.sola.lights.protocol.Tone
import com.sola.lights.protocol.ZenggePacketCodec
import org.junit.Assert.assertEquals
import org.junit.Test

class DimTest {
    @Test fun stepsOfTenThatNeverReachZero() {
        assertEquals(60, nextLevel(50, 1))
        assertEquals(1, nextLevel(10, -1))
        assertEquals(1, nextLevel(1, -1))
        assertEquals(10, nextLevel(1, 1))
        assertEquals(100, nextLevel(100, 1))
    }

    @Test fun keepsTheColorWhenDimming() =
        assertEquals(Tone.Rgb(128, 64, 0), Tone.Rgb(255, 128, 0).atLevel(50))

    @Test fun readsBackTheLevelItSent() {
        listOf(1, 10, 50, 100).forEach { level ->
            listOf(Tone.White(60, level), Tone.Rgb(255, 0, 0).atLevel(level)).forEach {
                assertEquals(level, toneOf(ZenggePacketCodec.stateOf(it)).level())
            }
        }
    }
}
