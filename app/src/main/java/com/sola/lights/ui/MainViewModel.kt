package com.sola.lights.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sola.lights.data.BulbConfig
import com.sola.lights.data.BulbRepository
import com.sola.lights.data.LanDiscovery
import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.ZenggePacketBuilder
import com.sola.lights.transport.BleBulbTransport
import com.sola.lights.transport.BulbTransport
import com.sola.lights.transport.ConnectionState
import com.sola.lights.transport.Link
import com.sola.lights.transport.SwitchingBulbTransport
import com.sola.lights.transport.TransportMode
import com.sola.lights.transport.WifiBulbTransport
import com.sola.lights.transport.WifiNetwork
import com.sola.lights.transport.WifiSetup
import java.io.IOException
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class BulbUi(
    val config: BulbConfig,
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val isOn: Boolean = false,
    val link: Link? = null,
    /** Último color o blanco conocido; null hasta leerlo o enviarlo. */
    val light: BulbState? = null,
)

data class SetupUi(
    val mac: String,
    val busy: Boolean = true,
    val message: String = "Conectando por Bluetooth…",
    val networks: List<WifiNetwork> = emptyList(),
    val done: Boolean = false,
)

data class UiState(
    val setup: SetupUi? = null,
    val bulbs: List<BulbUi> = emptyList(),
    val scanning: Boolean = false,
    val found: List<FoundBulb> = emptyList(),
    val log: List<String> = emptyList(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = BulbRepository(app)
    private val transports = mutableMapOf<String, SwitchingBulbTransport>()
    private val scopes = mutableMapOf<String, CoroutineScope>()
    private val applied = mutableMapOf<String, Pair<String, TransportMode>>()
    private var scanJob: Job? = null
    private var discoveryJob: Job? = null
    private var setupJob: Job? = null
    private var setup: WifiSetup? = null
    private var setupBle: BleBulbTransport? = null

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.bulbs.first() // espera a que haya algo que actualizar
            discover()
        }
        viewModelScope.launch {
            repository.bulbs.collect { configs ->
                configs.forEach(::watch)
                _state.update { s ->
                    s.copy(bulbs = configs.map { config ->
                        s.bulbs.find { it.config.mac == config.mac }?.copy(config = config)
                            ?: BulbUi(config)
                    })
                }
            }
        }
    }

    /** Crea el transporte del bombillo, o lo rehace si cambió su IP o su modo. */
    private fun watch(config: BulbConfig) {
        val mac = config.mac
        val settings = config.ip to config.mode
        if (applied[mac] == settings) return
        release(mac)
        updateBulb(mac) { it.copy(connection = ConnectionState.DISCONNECTED, link = null) }
        val scope = CoroutineScope(viewModelScope.coroutineContext + Job(viewModelScope.coroutineContext.job))
        val transport = SwitchingBulbTransport(
            ble = BleBulbTransport(getApplication(), mac, ::log),
            wifi = config.ip.takeIf { it.isNotBlank() }?.let { WifiBulbTransport(it, ::log) },
            mode = config.mode,
            scope = scope,
            log = ::log,
        )
        transports[mac] = transport
        applied[mac] = settings
        scopes[mac] = scope
        scope.launch {
            transport.connectionState.collect { c -> updateBulb(mac) { it.copy(connection = c) } }
        }
        scope.launch { transport.link.collect { l -> updateBulb(mac) { it.copy(link = l) } } }
        scope.launch { transport.power.collect { on -> updateBulb(mac) { it.copy(isOn = on) } } }
    }

    private fun release(mac: String) {
        scopes.remove(mac)?.cancel()
        transports.remove(mac)?.disconnect()
        applied.remove(mac)
    }

    /** Actualiza las IP guardadas. Las llamadas simultáneas comparten la búsqueda. */
    private suspend fun discover() {
        val job = discoveryJob?.takeIf { it.isActive } ?: viewModelScope.launch {
            val found = LanDiscovery.discover()
            repository.bulbs.first().forEach { config ->
                val ip = found[config.mac] ?: return@forEach
                if (ip == config.ip) return@forEach
                log("[TCP] ${config.name} encontrado en $ip")
                val updated = config.copy(ip = ip)
                repository.save(updated)
                watch(updated)
            }
        }.also { discoveryJob = it }
        job.join()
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
        forTargets(target, BulbState(true, r, g, b, 0, 0)) { it.setColor(r, g, b) }

    fun setWhite(target: String?, warmth: Int, brightness: Int) {
        val payload = ZenggePacketBuilder.white(warmth, brightness)
        val warm = payload[4].toInt() and 0xFF
        val cold = payload[5].toInt() and 0xFF
        forTargets(target, BulbState(true, 0, 0, 0, warm, cold)) { it.setWhite(warmth, brightness) }
    }

    /** Relee un bombillo conectado, por si cambió desde fuera de la app. */
    fun refresh(mac: String) {
        val bulb = _state.value.bulbs.find { it.config.mac == mac } ?: return
        if (bulb.connection == ConnectionState.CONNECTED) run(mac) { readState(mac, it) }
    }

    private suspend fun readState(mac: String, transport: BulbTransport) {
        val state = transport.queryState() ?: return
        updateBulb(mac) { it.copy(isOn = state.isOn, light = state) }
    }

    private fun forTargets(
        target: String?,
        sent: BulbState,
        action: suspend (BulbTransport) -> Unit,
    ) {
        val macs = _state.value.bulbs
            .filter { it.connection == ConnectionState.CONNECTED }
            .map { it.config.mac }
            .filter { target == null || it == target }
        if (macs.isEmpty()) log("No hay bombillos conectados")
        macs.forEach { mac ->
            run(mac) { transport ->
                action(transport)
                updateBulb(mac) { it.copy(light = sent) }
            }
        }
    }

    private suspend fun connectAndRefresh(mac: String, transport: SwitchingBulbTransport): Boolean {
        if (transport.connectionState.value == ConnectionState.CONNECTED) return true
        val connected = transport.connect()
        // Si no se llegó por Wi-Fi, quizá cambió la IP: se busca sin hacer esperar.
        val mode = _state.value.bulbs.find { it.config.mac == mac }?.config?.mode
        if (transport.link.value != Link.WIFI && mode != TransportMode.BLE) {
            viewModelScope.launch { discover() }
        }
        if (!connected) return false
        readState(mac, transport)
        return true
    }

    /** Cada bombillo corre en su propia corrutina: el grupo actúa en paralelo. */
    private fun run(mac: String, action: suspend (SwitchingBulbTransport) -> Unit) {
        viewModelScope.launch {
            // Solo se espera la búsqueda si aún no se conoce la IP.
            val bulb = _state.value.bulbs.find { it.config.mac == mac } ?: return@launch
            if (bulb.config.ip.isBlank() && bulb.config.mode != TransportMode.BLE) {
                discover()
            }
            val transport = transports[mac] ?: return@launch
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
        viewModelScope.launch {
            repository.add(bulb.mac)
            discover()
        }
    }

    fun save(config: BulbConfig) {
        viewModelScope.launch { repository.save(config) }
    }

    fun remove(mac: String) {
        release(mac)
        viewModelScope.launch { repository.remove(mac) }
    }

    /** Saca el bombillo del Wi-Fi y olvida su IP. */
    fun resetWifi(mac: String) {
        val session = startSession(mac)
        setupStep {
            session.connect()
            updateSetup { it.copy(message = "Restableciendo…") }
            session.reset()
            setupBle?.disconnect()
            repository.bulbs.first().find { it.mac == mac }?.let { repository.save(it.copy(ip = "")) }
            updateSetup {
                it.copy(message = "Orden enviada. Cierra y entra a Editar para vincularlo.", done = true)
            }
        }
    }

    fun openSetup(mac: String) {
        val session = startSession(mac)
        setupStep {
            session.connect()
            updateSetup { it.copy(message = "Buscando redes…") }
            val networks = session.networks()
            updateSetup { it.copy(message = "Elige la red (2,4 GHz)", networks = networks) }
        }
    }

    private fun startSession(mac: String): WifiSetup {
        closeSetup()
        transports[mac]?.disconnect() // el bombillo solo admite una conexión BLE
        val ble = BleBulbTransport(getApplication(), mac, ::log)
        val session = WifiSetup(ble)
        setupBle = ble
        setup = session
        _state.update { it.copy(setup = SetupUi(mac)) }
        return session
    }

    fun joinWifi(network: WifiNetwork, password: String) {
        val session = setup ?: return
        setupStep {
            updateSetup { it.copy(message = "Vinculando a ${network.ssid}…") }
            val ip = session.join(network, password)
            val mac = _state.value.setup?.mac ?: return@setupStep
            repository.bulbs.first().find { it.mac == mac }?.let { repository.save(it.copy(ip = ip)) }
            updateSetup { it.copy(message = "Listo: conectado en $ip", done = true) }
        }
    }

    fun closeSetup() {
        setupJob?.cancel()
        setupBle?.disconnect()
        setupBle = null
        setup = null
        _state.update { it.copy(setup = null) }
    }

    private fun setupStep(step: suspend () -> Unit) {
        setupJob = viewModelScope.launch {
            updateSetup { it.copy(busy = true) }
            try {
                step()
            } catch (e: IOException) {
                updateSetup { it.copy(message = e.message ?: "Error de comunicación") }
            } catch (e: SecurityException) {
                updateSetup { it.copy(message = "Falta el permiso de Bluetooth") }
            }
            updateSetup { it.copy(busy = false) }
        }
    }

    private fun updateSetup(change: (SetupUi) -> SetupUi) =
        _state.update { it.copy(setup = it.setup?.let(change)) }

    fun clearLog() = _state.update { it.copy(log = emptyList()) }

    private fun log(message: String) {
        val line = "${LocalTime.now().format(TIME)}  $message"
        _state.update { it.copy(log = (it.log + line).takeLast(100)) }
    }

    private fun updateBulb(mac: String, change: (BulbUi) -> BulbUi) = _state.update { s ->
        s.copy(bulbs = s.bulbs.map { if (it.config.mac == mac) change(it) else it })
    }

    override fun onCleared() {
        setupBle?.disconnect()
        transports.values.forEach { it.disconnect() }
    }

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
