package com.sola.lights

import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.ZenggePacketBuilder as Builder
import com.sola.lights.protocol.toHex
import org.junit.Assert.assertEquals
import org.junit.Test

/** Los valores esperados son tramas que el bombillo real aceptó. */
class ZenggePacketBuilderTest {
    private fun frame(seq: Int, payload: ByteArray) = Builder.bleFrame(seq, payload).toHex()

    @Test fun power() {
        assertEquals("00 01 80 00 00 04 05 0B 71 24 0F A4", frame(1, Builder.power(false)))
        assertEquals("00 03 80 00 00 04 05 0B 71 23 0F A3", frame(3, Builder.power(true)))
    }

    @Test fun color() = assertEquals(
        "00 05 80 00 00 09 0A 0B 31 FF 00 00 00 00 F0 0F 2F",
        frame(5, Builder.color(255, 0, 0)),
    )

    @Test fun white() = assertEquals(
        "00 02 80 00 00 09 0A 0B 31 00 00 00 FF 00 0F 0F 4E",
        frame(2, Builder.white(warmth = 100, brightness = 100)),
    )

    @Test fun query() = assertEquals(
        "00 02 80 00 00 04 05 0A 81 8A 8B 96",
        frame(2, Builder.stateQuery()),
    )

    @Test fun parsesPower() {
        val header = byteArrayOf(0x04, 0x2B, 0x80.toByte(), 0, 0, 0x3F, 0x40, 0x0C)
        fun power(payload: String) = BulbState.parsePower(
            header + """{"code":0,"payload":"$payload"}""".toByteArray(),
        )
        assertEquals(true, power("EA810500350A23610050F0000064000000000000"))
        assertEquals(false, power("EA810500350A24630050F0000064000000000000"))
        assertEquals(false, power("813524633050FFFFFF000A00F0B4"))
        assertEquals(null, power("EA81"))
    }

    @Test fun parsesNotification() {
        val header = byteArrayOf(0x04, 0x07, 0x80.toByte(), 0, 0, 0x33, 0x34, 0x0A)
        val json = """{"code":0,"payload":"813523613050FF0000000A00F0B3"}"""
        assertEquals(
            BulbState(true, 255, 0, 0, 0, 0),
            BulbState.parseNotification(header + json.toByteArray()),
        )
    }

    @Test fun fadeOffCarriesItsDuration() = assertEquals(
        "3B 24 00 00 00 00 00 00 00 B4 00 00 13",
        Builder.fadeOff().toHex(),
    )

    @Test fun candleFillsTheSixteenSlots() {
        val frame = Builder.candle()
        assertEquals(70, frame.size)
        assertEquals("51 FF 6E 14 00 B4 46 08 00 01 02 03 00", frame.copyOf(13).toHex())
        assertEquals("0A 3A FF 0F", frame.copyOfRange(65, 69).toHex())
    }
}
