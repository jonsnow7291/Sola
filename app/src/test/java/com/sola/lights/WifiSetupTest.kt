package com.sola.lights

import com.sola.lights.protocol.MessageAssembler
import com.sola.lights.protocol.WifiSetupProtocol
import com.sola.lights.protocol.toHex
import com.sola.lights.transport.WifiNetwork
import com.sola.lights.transport.WifiSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

class WifiSetupTest {
    @Test fun queryFrameMatchesCapture() = assertEquals(
        "00 01 80 00 00 02 03 01 22 22",
        WifiSetupProtocol.frame(1, WifiSetupProtocol.SCAN, WifiSetupProtocol.NO_ARGS).toHex(),
    )

    @Test fun joinsFragments() {
        val assembler = MessageAssembler()
        assertNull(assembler.feed(bytes(0x44, 1, 0, 0, 0, 6, 4, 1) + "abc".toByteArray()))
        assertNull(assembler.feed(bytes(0x44, 1, 0, 1, 2) + "de".toByteArray()))
        val message = assembler.feed(bytes(0x44, 1, 0x80, 2, 1) + "f".toByteArray())!!
        assertEquals(1, message.command)
        assertEquals("abcdef", String(message.data))
    }

    @Test fun readsNetworksStrongestFirst() = assertEquals(
        listOf(WifiNetwork("Casa", "AABBCCDDEEFF", -40), WifiNetwork("Otra", "001122334455", -80)),
        WifiSetup.parseNetworks(
            """{"code":0,"payload":[{"s":"Otra","b":"00:11:22:33:44:55","r":-80},""" +
                """{"s":"Casa","b":"AA:BB:CC:DD:EE:FF","r":-40},{"s":"","b":"0","r":-10}]}""",
        ),
    )

    @Test fun onlyStateFourIsConnected() {
        assertNull(WifiSetup.connectedIp("""{"code":0,"payload":{"state":2,"ip":"0.0.0.0"}}"""))
        assertEquals(
            "192.168.1.89",
            WifiSetup.connectedIp("""{"code":0,"payload":{"state":4,"ip":"192.168.1.89"}}"""),
        )
    }
}
