package com.sola.lights

import com.sola.lights.data.BulbWiper
import java.net.DatagramPacket
import java.net.DatagramSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BulbWiperTest {
    /** Una consola como la del bombillo; [frozen] son campos que dicen ok y no cambian. */
    private class Console(private val frozen: Set<String> = emptySet()) : AutoCloseable {
        private val socket = DatagramSocket(0)
        val port = socket.localPort
        val fields = mutableMapOf("AT+WSSSID" to "Casa", "AT+WSKEY" to "secreta", "AT+WAKEY" to "secreta")
        private val worker = thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val packet = DatagramPacket(ByteArray(512), 512)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length).trim()
                    val name = text.substringBefore('=')
                    val reply = when {
                        text == "HF-A11ASSISTHREAD" -> "192.168.1.9,AABBCCDDEEFF,modelo"
                        name !in fields -> continue
                        '=' in text -> {
                            if (name !in frozen) fields[name] = text.substringAfter('=')
                            "+ok"
                        }
                        else -> "+ok=${fields[name]}"
                    }.toByteArray()
                    socket.send(DatagramPacket(reply, reply.size, packet.socketAddress))
                }
            }
        }

        override fun close() = socket.close()
    }

    private fun wipe(console: Console, mac: String = "AA:BB:CC:DD:EE:FF") =
        runBlocking { BulbWiper.wipe("127.0.0.1", mac, console.port) }

    @Test fun overwritesEveryCopyOfTheKey() = Console().use { console ->
        assertTrue(wipe(console))
        assertFalse(console.fields.values.any { "secreta" in it || it == "Casa" })
    }

    @Test fun failsIfAFieldDoesNotChange() = Console(frozen = setOf("AT+WSKEY")).use {
        assertFalse(wipe(it))
    }

    @Test fun leavesAnotherDeviceAlone() = Console().use {
        assertFalse(wipe(it, mac = "11:22:33:44:55:66"))
        assertEquals("secreta", it.fields["AT+WSKEY"])
    }
}
