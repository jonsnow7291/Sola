package com.sola.lights

import com.sola.lights.data.LanDiscovery
import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.LanStreamParser
import com.sola.lights.protocol.Tone
import com.sola.lights.transport.BulbTransport
import com.sola.lights.transport.ConnectionState
import com.sola.lights.transport.Link
import com.sola.lights.transport.SwitchingBulbTransport
import com.sola.lights.transport.TransportMode
import java.io.IOException
import kotlinx.coroutines.yield
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineStart
import kotlin.concurrent.thread
import java.net.ServerSocket
import java.io.DataInputStream
import com.sola.lights.transport.WifiBulbTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

private class Fake(var reachable: Boolean = true, var failSend: Boolean = false) : BulbTransport {
    override val connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val power = emptyFlow<Boolean>()
    var sent = 0

    override suspend fun connect(): Boolean {
        connectionState.value =
            if (reachable) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED
        return reachable
    }

    private fun send() {
        if (failSend) {
            reachable = false
            throw IOException("caído")
        }
        sent++
    }

    override suspend fun turnOn() = send()
    override suspend fun turnOff() = send()
    override suspend fun setColor(r: Int, g: Int, b: Int) = send()
    override suspend fun setWhite(warmth: Int, brightness: Int) = send()
    override suspend fun queryState(): BulbState? = null
    override suspend fun preview(tone: Tone) = send()
    override fun disconnect() {
        connectionState.value = ConnectionState.DISCONNECTED
    }
}

class LanTransportTest {
    /** Captura real: un aviso B0 B1 seguido de la respuesta de estado. */
    private val reply = hex(
        "b0 b1 b2 b3 00 02 02 7b 00 14 ea 81 02 00 35 0a 23 61 00 50 f0 70 e4 64 " +
            "00 00 00 00 00 00 81 81 35 23 61 30 50 00 40 ff 00 0a 00 f0 f3",
    )
    private val expected = BulbState(true, 0, 0x40, 0xFF, 0, 0)

    /** El bombillo real sigue diciendo "encendido" justo después de apagarlo. */
    @Test fun powerOffIgnoresStaleState() = runBlocking {
        fun state(power: Int) = byteArrayOf(0x81.toByte(), 0x35, power.toByte(), 0x61, 0x30, 0x50,
            0, 0x40, 0xFF.toByte(), 0, 0x0A, 0, 0xF0.toByte()).let { it + (it.sum() and 0xFF).toByte() }
        ServerSocket(0).use { server ->
            val bulb = thread {
                server.accept().use { s ->
                    val input = DataInputStream(s.getInputStream())
                    input.readFully(ByteArray(4)) // apagar
                    listOf(0x23, 0x24).forEach {
                        input.readFully(ByteArray(4)) // consulta
                        s.getOutputStream().write(state(it))
                    }
                }
            }
            val transport = WifiBulbTransport("127.0.0.1", {}, server.localPort)
            val reported = mutableListOf<Boolean>()
            val watch = launch(start = CoroutineStart.UNDISPATCHED) { transport.power.collect { reported += it } }
            transport.turnOff()
            yield()
            watch.cancel()
            bulb.join()
            assertEquals(listOf(false), reported)
        }
    }

    @Test fun parsesDiscoveryReply() {
        assertEquals(
            "08:65:F0:25:56:13" to "192.168.1.88",
            LanDiscovery.parseReply("192.168.1.88,0865F0255613,AK001-ZJ21413,abc"),
        )
        assertEquals(null, LanDiscovery.parseReply("HF-A11ASSISTHREAD"))
    }

    @Test fun skipsNoticeBeforeState() {
        val power = mutableListOf<Boolean>()
        assertEquals(expected, LanStreamParser { power += it }.feed(reply))
        assertEquals(listOf(true, true), power)
    }

    @Test fun acceptsFragmentedReply() {
        val parser = LanStreamParser {}
        val states = reply.map { parser.feed(byteArrayOf(it)) }
        assertEquals(listOf(expected), states.filterNotNull())
    }

    private fun switching(ble: Fake, wifi: Fake?, mode: TransportMode, test: suspend (SwitchingBulbTransport) -> Unit) =
        runBlocking {
            val scope = CoroutineScope(coroutineContext + Job())
            test(SwitchingBulbTransport(ble, wifi, mode, scope) {})
            scope.cancel()
        }

    @Test fun autoPrefersWifi() {
        val ble = Fake()
        val wifi = Fake()
        switching(ble, wifi, TransportMode.AUTO) {
            it.turnOn()
            assertEquals(Link.WIFI, it.link.value)
        }
        assertEquals(1 to 0, wifi.sent to ble.sent)
    }

    @Test fun autoFallsBackWhenWifiDrops() {
        val ble = Fake()
        val wifi = Fake(failSend = true)
        switching(ble, wifi, TransportMode.AUTO) {
            it.turnOff()
            assertEquals(Link.BLE, it.link.value)
        }
        assertEquals(1, ble.sent)
    }

    @Test fun autoReturnsToWifi() {
        val ble = Fake()
        val wifi = Fake(reachable = false)
        switching(ble, wifi, TransportMode.AUTO) {
            it.turnOn()
            assertEquals(Link.BLE, it.link.value)
            wifi.reachable = true
            it.preferWifi()
            assertEquals(Link.WIFI, it.link.value)
        }
    }

    @Test(expected = IOException::class) fun wifiModeNeverUsesBle() =
        switching(Fake(), Fake(reachable = false), TransportMode.WIFI) { it.turnOn() }
}
