package com.sola.lights.transport

import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.ZenggePacketBuilder
import com.sola.lights.protocol.toHex
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Para más adelante: control por la red local. SIN PROBAR con hardware y
 * todavía no lo usa la UI. Envía los mismos payloads, sin la cabecera BLE.
 */
class WifiBulbTransport(
    private val host: String,
    private val log: (String) -> Unit,
) : BulbTransport {

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connectionState = _connectionState.asStateFlow()

    // Por TCP solo se conoce el estado al consultarlo.
    override val power = emptyFlow<Boolean>()

    private val lock = Mutex()
    @Volatile private var socket: Socket? = null

    override suspend fun connect(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            disconnect()
            _connectionState.value = ConnectionState.CONNECTING
            val s = Socket()
            try {
                s.connect(InetSocketAddress(host, PORT), TIMEOUT_MS)
                s.soTimeout = TIMEOUT_MS
                socket = s
                _connectionState.value = ConnectionState.CONNECTED
                true
            } catch (e: IOException) {
                log("$host: ${e.message}")
                s.close()
                _connectionState.value = ConnectionState.DISCONNECTED
                false
            }
        }
    }

    private suspend fun <T> exchange(payload: ByteArray, read: (Socket) -> T): T =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val s = socket ?: throw IOException("$host no está conectado")
                try {
                    log("$host TX ${payload.toHex()}")
                    s.getOutputStream().apply { write(payload); flush() }
                    read(s)
                } catch (e: IOException) {
                    disconnect()
                    throw e
                }
            }
        }

    private suspend fun send(payload: ByteArray) = exchange(payload) {}

    override suspend fun turnOn() = send(ZenggePacketBuilder.power(true))

    override suspend fun turnOff() = send(ZenggePacketBuilder.power(false))

    override suspend fun setColor(r: Int, g: Int, b: Int) =
        send(ZenggePacketBuilder.color(r, g, b))

    override suspend fun setWhite(warmth: Int, brightness: Int) =
        send(ZenggePacketBuilder.white(warmth, brightness))

    override suspend fun queryState(): BulbState? =
        exchange(ZenggePacketBuilder.stateQuery()) { s ->
            val response = ByteArray(14)
            DataInputStream(s.getInputStream()).readFully(response)
            log("$host RX ${response.toHex()}")
            BulbState.parse(response)
        }

    override fun disconnect() {
        socket?.close()
        socket = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private companion object {
        const val PORT = 5577
        const val TIMEOUT_MS = 3_000
    }
}
