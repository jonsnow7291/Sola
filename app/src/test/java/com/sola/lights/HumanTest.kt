package com.sola.lights

import com.sola.lights.data.DEFAULT_MODES
import com.sola.lights.data.Mode
import com.sola.lights.data.activeModeId
import com.sola.lights.protocol.ZenggePacketCodec
import com.sola.lights.data.SolaData
import com.sola.lights.data.feel
import com.sola.lights.data.suggestedModeId
import com.sola.lights.data.upgrade
import com.sola.lights.protocol.Tone
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HumanTest {
    private fun at(hour: Int) = suggestedModeId(LocalTime.of(hour, 0), DEFAULT_MODES)

    @Test fun suggestsByTimeOfDay() {
        assertEquals("WORK", at(9))
        assertEquals("SUNSET", at(18))
        assertEquals("READING", at(20))
        assertEquals("NIGHT", at(23))
        assertEquals("NIGHT_VISIT", at(3))
    }

    @Test fun skipsDeletedModes() {
        val noSunset = DEFAULT_MODES.filterNot { it.id == "SUNSET" }
        assertEquals("READING", suggestedModeId(LocalTime.of(18, 0), noSunset))
        assertNull(suggestedModeId(LocalTime.of(9, 0), emptyList()))
    }

    @Test fun describesWithoutNumbers() {
        assertEquals("Cálida y muy tenue", feel(Tone.White(100, 5)))
        assertEquals("Fresca y intensa", feel(Tone.White(20, 100)))
        assertEquals("De color y suave", feel(Tone.Rgb(50, 15, 90)))
    }

    @Test fun findsTheModeTheLightsAreShowing() {
        fun light(id: String) = ZenggePacketCodec.stateOf(DEFAULT_MODES.single { it.id == id }.light())
        val night = light("NIGHT")
        assertEquals("NIGHT", activeModeId(DEFAULT_MODES, listOf(night, night)))
        assertNull(activeModeId(DEFAULT_MODES, listOf(night, light("WORK"))))
        assertNull(activeModeId(DEFAULT_MODES, emptyList()))
        assertNull(activeModeId(DEFAULT_MODES, listOf(null)))
    }

    @Test fun renamesOnlyUntouchedNames() {
        val old = SolaData(
            schema = 2,
            modes = listOf(Mode("WORK", "Día", "sun"), Mode("NIGHT", "Mi noche", "moon")),
        )
        assertEquals(listOf("Enfoque", "Mi noche", "Vela"), old.upgrade().modes.map { it.name })
    }

    @Test fun describesWhatTheBulbReportsLikeItsTone() {
        listOf(Tone.White(100, 20), Tone.White(0, 90), Tone.Rgb(255, 0, 0)).forEach {
            assertEquals(feel(it), feel(ZenggePacketCodec.stateOf(it)))
        }
    }
}
