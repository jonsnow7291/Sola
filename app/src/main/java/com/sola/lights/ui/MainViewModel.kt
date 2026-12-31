package com.sola.lights.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sola.lights.data.BulbConfig
import com.sola.lights.data.BulbRepository
import com.sola.lights.transport.BleBulbTransport
import com.sola.lights.transport.BulbTransport
import com.sola.lights.transport.ConnectionState
import java.io.IOException
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class BulbUi(
    val config: BulbConfig,
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val isOn: Boolean = false,
)

data class UiState(
    val bulbs: List<BulbUi> = emptyList(),
    val scanning: Boolean = false,
    val found: List<FoundBulb> = emptyList(),
    val log: List<String> = emptyList(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = BulbRepository(app)
    private val transports = mutableMapOf<String, BulbTransport>()
    private val watchers = mutableMapOf<String, List<Job>>()
    private var scanJob: Job? = null

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.bulbs.collect { configs ->
                configs.forEach { watch(it.mac) }
                _state.update { s ->
                    s.copy(bulbs = configs.map { config ->
                        s.bulbs.find { it.config.mac == config.mac }?.copy(config = config)
                            ?: BulbUi(config, transports.getValue(config.mac).connectionState.value)
                    })
                }
            }
        }
    }

    private fun watch(mac: String) {
        if (mac in transports) return
        val transport = BleBulbTransport(getApplication(), mac, ::log)
        transports[mac] = transport
        watchers[mac] = listOf(
            viewModelScope.launch {
                transport.connectionState.collect { c -> updateBulb(mac) { it.copy(connection = c) } }
            },
            viewModelScope.launch {
                transport.power.collect { on -> updateBulb(mac) { it.copy(isOn = on) } }
            },
        )
    }

    fun connect(mac: String) = run(mac) { connectAndRefresh(mac, it) }

    fun connectAll() = _state.value.bulbs.forEach { connect(it.config.mac) }

    fun disconnect(mac: String) {
        transports[mac]?.disconnect()
    }

    fun setPower(mac: String, on: Boolean) = run(mac) { transport ->
        if (!connectAndRefresh(mac, transport)) return@run
        if (on) transport.turnOn() else transport.turnOff()
        updateBulb(mac) { it.copy(isOn = on) }
    }

    fun setAllPower(on: Boolean) = _state.value.bulbs.forEach { setPower(it.config.mac, on) }

    /** target = MAC de un bombillo, o null para todos los conectados. */
    fun setColor(target: String?, r: Int, g: Int, b: Int) =
        forTargets(target) { it.setColor(r, g, b) }

    fun setWhite(target: String?, warmth: Int, brightness: Int) =
        forTargets(target) { it.setWhite(warmth, brightness) }

    private fun forTargets(target: String?, action: suspend (BulbTransport) -> Unit) {
        val macs = _state.value.bulbs
            .filter { it.connection == ConnectionState.CONNECTED }
            .map { it.config.mac }
            .filter { target == null || it == target }
        if (macs.isEmpty()) log("No hay bombillos conectados")
        macs.forEach { mac -> run(mac, action) }
    }

    private suspend fun connectAndRefresh(mac: String, transport: BulbTransport): Boolean {
        if (transport.connectionState.value == ConnectionState.CONNECTED) return true
        if (!transport.connect()) return false
        transport.queryState()?.let { state -> updateBulb(mac) { it.copy(isOn = state.isOn) } }
        return true
    }

    /** Cada bombillo corre en su propia corrutina: el grupo actúa en paralelo. */
    private fun run(mac: String, action: suspend (BulbTransport) -> Unit) {
        val transport = transports[mac] ?: return
        viewModelScope.launch {
            try {
                action(transport)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                log(e.message ?: "Error de comunicación")
            } catch (e: SecurityException) {
                log("Falta el permiso de Bluetooth")
            }
        }
    }

    fun startScan() {
        if (scanJob?.isActive == true) return
        _state.update { it.copy(scanning = true, found = emptyList()) }
        scanJob = viewModelScope.launch {
            try {
                withTimeoutOrNull(15_000) {
                    scanBulbs(getApplication()).collect { bulb ->
                        _state.update { s ->
                            val known = s.bulbs.any { it.config.mac == bulb.mac } ||
                                s.found.any { it.mac == bulb.mac }
                            if (known) s else s.copy(found = s.found + bulb)
                        }
                    }
                }
            } catch (e: IllegalStateException) {
                log(e.message ?: "No se pudo escanear")
            } catch (e: SecurityException) {
                log("Falta el permiso de Bluetooth")
            } finally {
                _state.update { it.copy(scanning = false) }
            }
        }
    }

    fun add(bulb: FoundBulb) {
        _state.update { s -> s.copy(found = s.found - bulb) }
        viewModelScope.launch { repository.add(bulb.mac) }
    }

    fun save(config: BulbConfig) {
        viewModelScope.launch { repository.save(config) }
    }

    fun remove(mac: String) {
        watchers.remove(mac)?.forEach { it.cancel() }
        transports.remove(mac)?.disconnect()
        viewModelScope.launch { repository.remove(mac) }
    }

    fun clearLog() = _state.update { it.copy(log = emptyList()) }

    private fun log(message: String) {
        val line = "${LocalTime.now().format(TIME)}  $message"
        _state.update { it.copy(log = (it.log + line).takeLast(100)) }
    }

    private fun updateBulb(mac: String, change: (BulbUi) -> BulbUi) = _state.update { s ->
        s.copy(bulbs = s.bulbs.map { if (it.config.mac == mac) change(it) else it })
    }

    override fun onCleared() {
        transports.values.forEach { it.disconnect() }
    }

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
