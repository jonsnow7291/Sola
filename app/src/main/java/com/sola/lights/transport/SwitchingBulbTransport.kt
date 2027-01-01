package com.sola.lights.transport

import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.Tone
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class TransportMode(val label: String) { AUTO("Auto"), WIFI("Wi-Fi"), BLE("BLE") }

enum class Link(val label: String) { WIFI("Wi-Fi"), BLE("BLE") }

/**
 * Elige por dónde hablar con un bombillo. En AUTO prueba Wi-Fi (si hay IP) y cae a
 * BLE. Mientras usa Wi-Fi suelta el BLE, que solo admite una conexión.
 *
 * @param wifi null si el bombillo no tiene IP guardada.
 */
class SwitchingBulbTransport(
    private val ble: BulbTransport,
    private val wifi: BulbTransport?,
    private val mode: TransportMode,
    scope: CoroutineScope,
    private val log: (String) -> Unit,
) : BulbTransport {

    private val lock = Mutex()
    private val _link = MutableStateFlow<Link?>(null)
    val link = _link.asStateFlow()

    override val connectionState = combine(
        ble.connectionState,
        wifi?.connectionState ?: MutableStateFlow(ConnectionState.DISCONNECTED),
    ) { b, w ->
        when {
            b == ConnectionState.CONNECTED || w == ConnectionState.CONNECTED -> ConnectionState.CONNECTED
            b == ConnectionState.CONNECTING || w == ConnectionState.CONNECTING -> ConnectionState.CONNECTING
            else -> ConnectionState.DISCONNECTED
        }
    }.stateIn(scope, SharingStarted.Eagerly, ConnectionState.DISCONNECTED)

    override val power = if (wifi == null) ble.power else merge(ble.power, wifi.power)

    override suspend fun connect(): Boolean = lock.withLock { open() != null }

    /** En AUTO, vuelve a Wi-Fi si se había caído a BLE y ya responde. */
    suspend fun preferWifi() {
        if (mode != TransportMode.AUTO || _link.value != Link.BLE) return
        // La prueba va fuera del candado: mientras tanto las órdenes siguen por BLE.
        if (wifi?.connect() != true) return
        lock.withLock {
            if (_link.value == Link.BLE) {
                _link.value = Link.WIFI
                ble.disconnect()
            }
        }
    }

    private fun transportOf(link: Link) = if (link == Link.WIFI) wifi else ble

    private fun isUp(link: Link) =
        transportOf(link)?.connectionState?.value == ConnectionState.CONNECTED

    private suspend fun open(): BulbTransport? {
        _link.value?.let { if (isUp(it)) return transportOf(it) }
        _link.value = null
        if (mode != TransportMode.BLE) {
            if (wifi == null) {
                if (mode == TransportMode.WIFI) log("[TCP] Sin IP configurada")
            } else if (wifi.connect()) {
                ble.disconnect()
                _link.value = Link.WIFI
                return wifi
            }
        }
        if (mode != TransportMode.WIFI && ble.connect()) {
            _link.value = Link.BLE
            return ble
        }
        return null
    }

    /** Si el enlace activo falla, reconecta (quizá por el otro) y reintenta una vez. */
    private suspend fun <T> run(action: suspend (BulbTransport) -> T): T = lock.withLock {
        val first = open() ?: throw IOException("Sin conexión con el bombillo")
        try {
            action(first)
        } catch (e: IOException) {
            log("${e.message}; reintentando")
            first.disconnect()
            _link.value = null
            action(open() ?: throw e)
        }
    }

    override suspend fun turnOn() = run { it.turnOn() }

    override suspend fun turnOff() = run { it.turnOff() }

    override suspend fun fadeOff() = run { it.fadeOff() }

    override suspend fun setColor(r: Int, g: Int, b: Int) = run { it.setColor(r, g, b) }

    override suspend fun setWhite(warmth: Int, brightness: Int) =
        run { it.setWhite(warmth, brightness) }

    override suspend fun queryState(): BulbState? = run { it.queryState() }

    override suspend fun preview(tone: Tone) = run { it.preview(tone) }

    override fun disconnect() {
        _link.value = null
        ble.disconnect()
        wifi?.disconnect()
    }
}
