package com.sola.lights.transport

import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.LanStreamParser
import com.sola.lights.protocol.ZenggePacketBuilder
import com.sola.lights.protocol.toHex
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Control por la red local (TCP 5577): los mismos payloads que BLE, sin cabecera.
 * Cada orden se confirma consultando el estado; si no hay respuesta, falla.
 */
class WifiBulbTransport(
    private val host: String,
    private val log: (String) -> Unit,
    private val port: Int = 5577,
) : BulbTransport {

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connectionState = _connectionState.asStateFlow()

    private val _power = MutableSharedFlow<Boolean>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val power = _power.asSharedFlow()

    private val lock = Mutex()
    @Volatile private var socket: Socket? = null

    override suspend fun connect(): Boolean {
        _connectionState.value = ConnectionState.CONNECTING
        return try {
            queryState()
            true
        } catch (e: IOException) {
            log("[TCP] $host: ${e.message}")
            false
        }
    }

    /** Envía [command] (si lo hay) y devuelve el estado que reporta el bombillo. */
    private suspend fun exchange(command: ByteArray?): BulbState = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                Socket().use { s ->
                    socket = s
                    s.connect(InetSocketAddress(host, port), TIMEOUT_MS)
                    s.soTimeout = TIMEOUT_MS
                    val out = s.getOutputStream()
                    if (command != null) {
                        log("[TCP] $host TX ${command.toHex()}")
                        out.write(command)
                        out.flush()
                        delay(SETTLE_MS)
                    }
                    val query = ZenggePacketBuilder.stateQuery()
                    log("[TCP] $host TX ${query.toHex()}")
                    out.write(query)
                    out.flush()

                    val parser = LanStreamParser { _power.tryEmit(it) }
                    val input = s.getInputStream()
                    val chunk = ByteArray(256)
                    val deadline = System.nanoTime() + TIMEOUT_MS * 1_000_000L
                    var state: BulbState? = null
                    while (state == null) {
                        val read = input.read(chunk)
                        if (read < 0 || System.nanoTime() > deadline) {
                            throw IOException("$host no respondió")
                        }
                        log("[TCP] $host RX ${chunk.copyOf(read).toHex()}")
                        state = parser.feed(chunk, read)
                    }
                    _connectionState.value = ConnectionState.CONNECTED
                    state
                }
            } catch (e: IOException) {
                _connectionState.value = ConnectionState.DISCONNECTED
                throw e
            } finally {
                socket = null
            }
        }
    }

    private suspend fun send(payload: ByteArray) {
        exchange(payload)
    }

    override suspend fun turnOn() = send(ZenggePacketBuilder.power(true))

    override suspend fun turnOff() = send(ZenggePacketBuilder.power(false))

    override suspend fun setColor(r: Int, g: Int, b: Int) =
        send(ZenggePacketBuilder.color(r, g, b))

    override suspend fun setWhite(warmth: Int, brightness: Int) =
        send(ZenggePacketBuilder.white(warmth, brightness))

    override suspend fun queryState(): BulbState = exchange(null)

    override fun disconnect() {
        socket?.close()
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private companion object {
        const val TIMEOUT_MS = 2_000
        const val SETTLE_MS = 300L
    }
}
