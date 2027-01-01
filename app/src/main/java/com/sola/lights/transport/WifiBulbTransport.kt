package com.sola.lights.transport

import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.BulbCodec
import com.sola.lights.protocol.Tone
import com.sola.lights.protocol.ZenggePacketCodec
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
    private val codec: BulbCodec = ZenggePacketCodec,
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
            // Espera corta: si no responde pronto por la red, se usa Bluetooth.
            exchange(null, timeout = PROBE_MS)
            true
        } catch (e: IOException) {
            log("[TCP] $host: ${e.message}")
            false
        }
    }

    /**
     * Envía [command] (si lo hay) y devuelve el estado que reporta el bombillo.
     * Tarda unas décimas en aplicar una orden y mientras tanto responde lo anterior:
     * si se espera [expectOn], se vuelve a preguntar antes de dar el estado por bueno.
     */
    private suspend fun exchange(
        command: ByteArray?,
        expectOn: Boolean? = null,
        timeout: Int = TIMEOUT_MS,
    ): BulbState = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                Socket().use { s ->
                    socket = s
                    s.connect(InetSocketAddress(host, port), timeout)
                    s.soTimeout = timeout
                    val out = s.getOutputStream()
                    if (command != null) {
                        log("[TCP] $host TX ${command.toHex()}")
                        out.write(command)
                        out.flush()
                        delay(SETTLE_MS)
                    }
                    var state = ask(s)
                    var retries = RETRIES
                    while (expectOn != null && state.isOn != expectOn && retries-- > 0) {
                        delay(SETTLE_MS)
                        state = ask(s)
                    }
                    // Solo se informa el estado final, no los intermedios.
                    _power.tryEmit(state.isOn)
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

    override suspend fun preview(tone: Tone) = post(codec.command(tone))

    override suspend fun fadeOff() = post(codec.fadeOff())

    /** Envía sin consultar el estado. */
    private suspend fun post(payload: ByteArray) = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), TIMEOUT_MS)
                    s.getOutputStream().apply { write(payload); flush() }
                    delay(PREVIEW_MS) // deja salir la trama antes de cerrar
                }
            } catch (e: IOException) {
                _connectionState.value = ConnectionState.DISCONNECTED
                throw e
            }
        }
    }

    private fun ask(s: Socket): BulbState {
        val query = codec.stateQuery()
        log("[TCP] $host TX ${query.toHex()}")
        s.getOutputStream().apply { write(query); flush() }

        val reader = codec.streamReader {}
        val input = s.getInputStream()
        val chunk = ByteArray(256)
        val deadline = System.nanoTime() + TIMEOUT_MS * 1_000_000L
        while (true) {
            val read = input.read(chunk)
            if (read < 0 || System.nanoTime() > deadline) throw IOException("$host no respondió")
            log("[TCP] $host RX ${chunk.copyOf(read).toHex()}")
            reader.feed(chunk, read)?.let { return it }
        }
    }

    private suspend fun send(payload: ByteArray, expectOn: Boolean) {
        exchange(payload, expectOn)
    }

    override suspend fun turnOn() = send(codec.power(true), expectOn = true)

    override suspend fun turnOff() = send(codec.power(false), expectOn = false)

    override suspend fun setColor(r: Int, g: Int, b: Int) =
        send(codec.command(Tone.Rgb(r, g, b)), expectOn = true)

    override suspend fun setWhite(warmth: Int, brightness: Int) =
        send(codec.command(Tone.White(warmth, brightness)), expectOn = true)

    override suspend fun queryState(): BulbState = exchange(null)

    override fun disconnect() {
        socket?.close()
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private companion object {
        const val TIMEOUT_MS = 2_000
        const val PROBE_MS = 1_300
        const val SETTLE_MS = 300L
        const val RETRIES = 5
        const val PREVIEW_MS = 40L
    }
}
