package com.sola.lights.ui

import com.sola.lights.data.BulbWiper
import com.sola.lights.data.WifiPasswords
import com.sola.lights.data.toneOf
import com.sola.lights.data.nextLevel
import com.sola.lights.data.level
import com.sola.lights.data.atLevel
import com.sola.lights.data.VolumeScope
import com.sola.lights.transport.SetupProblem
import android.app.Application
import androidx.glance.appwidget.updateAll
import com.sola.lights.quick.LightsWidget
import android.os.Build
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sola.lights.data.BulbConfig
import com.sola.lights.data.BulbRepository
import com.sola.lights.data.Mode
import com.sola.lights.data.LanDiscovery
import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.Tone
import com.sola.lights.protocol.ZenggePacketCodec
import com.sola.lights.transport.ToneQueue
import com.sola.lights.scenes.SleepTimer
import com.sola.lights.scenes.WakePlan
import com.sola.lights.scenes.WakeAlarm
import com.sola.lights.scenes.LightScene
import com.sola.lights.scenes.AndroidModes
import com.sola.lights.transport.GroupState
import com.sola.lights.quick.publishShortcuts
import com.sola.lights.quick.LightActions
import com.sola.lights.transport.BleBulbTransport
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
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
    /** Redes cuya clave ya está guardada. */
    val saved: Set<String> = emptySet(),
    /** No se pudo borrar la clave: se ofrece sacarlo igual. */
    val canForce: Boolean = false,
)

data class UiState(
    val loaded: Boolean = false,
    val bulbs: List<BulbUi> = emptyList(),
    val favorites: List<Tone> = emptyList(),
    val modes: List<Mode> = emptyList(),
    /** El último modo tocado en la app. */
    val lastMode: String? = null,
    val sleepAt: Long = 0,
    val softOff: Boolean = true,
    val wake: WakePlan? = null,
    /** Android permite modos propios y todavía no se han creado. */
    val offerModes: Boolean = false,
    val setup: SetupUi? = null,
    val scanning: Boolean = false,
    /** El bombillo que está parpadeando para identificarlo. */
    val identifying: String? = null,
    val found: List<FoundBulb> = emptyList(),
    val log: List<String> = emptyList(),
    /** Aviso breve para el usuario. */
    val notice: String? = null,
)

/** Qué hizo una pulsación de volumen; con NONE el botón sigue siendo de volumen. */
enum class VolumeStep { NONE, CHANGED, LIMIT }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = BulbRepository(app)
    private val transports = mutableMapOf<String, SwitchingBulbTransport>()
    private val scopes = mutableMapOf<String, CoroutineScope>()
    private val applied = mutableMapOf<String, Pair<String, TransportMode>>()
    private val tones = mutableMapOf<String, ToneQueue>()
    /** Lo último que el bombillo confirmó: a esto se vuelve si una orden falla. */
    private val confirmed = mutableMapOf<String, Pair<Boolean, BulbState?>>()
    private var scanJob: Job? = null
    private var identifyJob: Job? = null
    private val passwords by lazy { WifiPasswords(getApplication()) }
    private var discoveryJob: Job? = null
    private var lastDiscovery = 0L
    private var keepAliveJob: Job? = null
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private var networkWatch: ConnectivityManager.NetworkCallback? = null
    private var setupJob: Job? = null
    private var setup: WifiSetup? = null
    private var setupBle: BleBulbTransport? = null

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.bulbs.collect { configs ->
                // Al importar un respaldo pueden desaparecer bombillos.
                (applied.keys - configs.map { it.mac }.toSet()).forEach(::release)
                configs.forEach(::watch)
                _state.update { s ->
                    s.copy(loaded = true, bulbs = configs.map { config ->
                        s.bulbs.find { it.config.mac == config.mac }?.copy(config = config)
                            ?: BulbUi(config)
                    })
                }
            }
        }
        publishShortcuts(app)
        viewModelScope.launch {
            repository.modes.collect { modes ->
                _state.update { it.copy(modes = modes) }
                refreshModes()
            }
        }
        viewModelScope.launch {
            repository.wake.collect { plan ->
                _state.update { it.copy(wake = plan) }
                WakeAlarm.schedule(getApplication(), plan)
            }
        }
        viewModelScope.launch {
            repository.sleepAt.collect { at -> _state.update { it.copy(sleepAt = at) } }
        }
        viewModelScope.launch {
            repository.softOff.collect { soft -> _state.update { it.copy(softOff = soft) } }
        }
        viewModelScope.launch {
            // Mientras la app está conectada, el widget y el botón rápido la siguen.
            state.map { s ->
                val reachable = s.bulbs.count { it.connection == ConnectionState.CONNECTED }
                val lit = s.bulbs.filter { it.isOn }.map { it.config.mac }
                GroupState(s.bulbs.size, reachable, lit.size, lit)
            }
                .filter { it.reachable > 0 }
                .distinctUntilChanged()
                .collectLatest {
                    delay(500)
                    LightActions.publish(getApplication(), it)
                }
        }
        viewModelScope.launch {
            repository.favorites.collect { list -> _state.update { it.copy(favorites = list) } }
        }
    }

    // --- ciclo de vida: la app conecta sola y suelta el BLE al salir

    fun onForeground() {
        refreshModes()
        if (keepAliveJob?.isActive == true) return
        watchWifi()
        keepAliveJob = viewModelScope.launch {
            state.first { it.loaded }
            // Conecta con las IP guardadas sin esperar a la búsqueda.
            launch { discover(force = true) }
            while (true) {
                _state.value.bulbs.forEach { keepAlive(it) }
                delay(KEEP_ALIVE_MS)
            }
        }
    }

    fun onBackground() {
        keepAliveJob?.cancel()
        keepAliveJob = null
        networkWatch?.let(connectivity::unregisterNetworkCallback)
        networkWatch = null
        transports.values.forEach { it.disconnect() }
    }

    /** Al volver el Wi-Fi no se espera al siguiente ciclo para regresar a la red local. */
    private fun watchWifi() {
        if (networkWatch != null) return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                viewModelScope.launch {
                    state.first { it.loaded }
                    discover(force = true)
                    _state.value.bulbs.forEach { keepAlive(it) }
                }
            }
        }
        val wifi = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            // Sirve también un Wi-Fi sin salida a internet.
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivity.registerNetworkCallback(wifi, callback)
        networkWatch = callback
    }

    private fun keepAlive(bulb: BulbUi) {
        val mac = bulb.config.mac
        if (_state.value.setup?.mac == mac || bulb.connection == ConnectionState.CONNECTING) return
        run(mac, quiet = true) { transport ->
            if (transport.link.value == Link.BLE && bulb.config.mode == TransportMode.AUTO) {
                discover()
                transport.preferWifi()
            }
            if (connect(mac, transport)) readState(mac, transport)
        }
    }

    // --- transportes

    /** Crea el transporte del bombillo, o lo rehace si cambió su IP o su modo. */
    private fun watch(config: BulbConfig) {
        val mac = config.mac
        val settings = config.ip to config.mode
        if (applied[mac] == settings) return
        release(mac)
        updateBulb(mac) { it.copy(connection = ConnectionState.DISCONNECTED, link = null) }
        val parent = viewModelScope.coroutineContext
        val scope = CoroutineScope(parent + Job(parent.job))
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
        scope.launch {
            transport.power.collect { on ->
                confirmed[mac] = on to confirmed[mac]?.second
                updateBulb(mac) { it.copy(isOn = on) }
            }
        }
        tones[mac] = ToneQueue(scope) { tone, final ->
            run(mac, quiet = !final, onFailure = { if (final) revert(mac) }) { t ->
                when {
                    !final -> t.preview(tone)
                    tone is Tone.Rgb -> t.setColor(tone.r, tone.g, tone.b)
                    tone is Tone.White -> t.setWhite(tone.warmth, tone.brightness)
                    tone is Tone.Candle -> {
                        t.turnOn()
                        t.preview(tone)
                    }
                }
                if (final) confirmed[mac] = true to ZenggePacketCodec.stateOf(tone)
            }.join()
        }
    }

    private fun release(mac: String) {
        scopes.remove(mac)?.cancel()
        transports.remove(mac)?.disconnect()
        tones.remove(mac)?.close()
        applied.remove(mac)
    }

    private suspend fun connect(mac: String, transport: SwitchingBulbTransport): Boolean {
        if (transport.connectionState.value == ConnectionState.CONNECTED) return true
        val connected = transport.connect()
        // Si no se llegó por Wi-Fi, quizá cambió la IP: se busca sin hacer esperar.
        if (transport.link.value != Link.WIFI) viewModelScope.launch { discover() }
        return connected
    }

    private suspend fun readState(mac: String, transport: SwitchingBulbTransport) {
        val state = transport.queryState() ?: return
        confirmed[mac] = state.isOn to state
        updateBulb(mac) { it.copy(isOn = state.isOn, light = state) }
    }

    /** Cada bombillo corre en su propia corrutina: el grupo actúa en paralelo. */
    private fun run(
        mac: String,
        quiet: Boolean = false,
        onFailure: () -> Unit = {},
        action: suspend (SwitchingBulbTransport) -> Unit,
    ): Job = viewModelScope.launch {
        val transport = transports[mac] ?: return@launch
        try {
            action(transport)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            log(e.message ?: "Error de comunicación")
            onFailure()
            if (!quiet) notify("No se pudo conectar con ${nameOf(mac)} ahora mismo")
        } catch (e: SecurityException) {
            log("Falta el permiso de Bluetooth")
            onFailure()
            if (!quiet) notify("Falta el permiso de dispositivos cercanos")
        }
    }

    /** Actualiza las IP guardadas. Las llamadas simultáneas comparten la búsqueda. */
    private suspend fun discover(force: Boolean = false) {
        val running = discoveryJob?.takeIf { it.isActive }
        if (running == null) {
            val now = System.currentTimeMillis()
            if (!force && now - lastDiscovery < DISCOVERY_EVERY_MS) return
            lastDiscovery = now
        }
        val job = running ?: viewModelScope.launch {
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

    // --- órdenes de luz (mac = null significa todas)

    private fun targets(mac: String?) =
        _state.value.bulbs.map { it.config.mac }.filter { mac == null || it == mac }

    /** La pantalla cambia al instante; si fallan Wi-Fi y BLE, vuelve atrás. */
    fun saveSoftOff(on: Boolean) {
        viewModelScope.launch { repository.saveSoftOff(on) }
    }

    /** Con [mac] null son todas, y ahí el apagado puede ser gradual. */
    fun setPower(mac: String?, on: Boolean) = power(targets(mac), on, together = mac == null)

    /** Los de una habitación. */
    fun setGroupPower(macs: List<String>, on: Boolean) = power(macs, on, together = true)

    private fun power(macs: List<String>, on: Boolean, together: Boolean) = macs.forEach { target ->
        val fade = together && !on && _state.value.softOff &&
            _state.value.bulbs.any { it.config.mac == target && it.isOn }
        remember(target)
        tones[target]?.clear() // un valor del deslizador sin enviar no debe deshacer esto
        updateBulb(target) { it.copy(isOn = on) }
        run(target, onFailure = { revert(target) }) {
            when {
                on -> it.turnOn()
                fade -> it.fadeOff()
                else -> it.turnOff()
            }
            confirmed[target] = on to confirmed[target]?.second
        }
    }

    // --- botones de volumen

    /** null en las pantallas donde el volumen no toca las luces. */
    var volumeScope: VolumeScope? = null

    /** Por bombillo: la luz de partida (para no perder color al redondear) y la enviada. */
    private val volumeTones = mutableMapOf<String, Pair<Tone, Tone>>()
    private val volumePressed = mutableSetOf<String>()

    /** Sube o baja un paso el brillo de las encendidas. Nunca enciende ni apaga. */
    fun stepBrightness(step: Int): VolumeStep {
        val scope = volumeScope ?: return VolumeStep.NONE
        var result = VolumeStep.NONE
        _state.value.bulbs
            .filter { it.isOn && it.connection == ConnectionState.CONNECTED && scope.includes(it.config) }
            .forEach { bulb ->
                val light = bulb.light?.takeIf { !it.pattern } ?: return@forEach
                val mac = bulb.config.mac
                val (origin, sent) = volumeTones[mac]
                    ?.takeIf { ZenggePacketCodec.stateOf(it.second) == light.copy(isOn = true) }
                    ?: toneOf(light).let { it to it }
                val level = nextLevel(sent.level(), step)
                if (level == sent.level()) {
                    if (result == VolumeStep.NONE) result = VolumeStep.LIMIT
                    return@forEach
                }
                val next = origin.atLevel(level)
                volumeTones[mac] = origin to next
                volumePressed += mac
                setTone(mac, next, final = false)
                result = VolumeStep.CHANGED
            }
        return result
    }

    /** Al soltar el botón se confirma el último valor. */
    fun commitBrightness() {
        volumePressed.forEach { mac -> volumeTones[mac]?.let { setTone(mac, it.second, final = true) } }
        volumePressed.clear()
    }

    /** @param final false mientras se arrastra, true al soltar. */
    fun setTone(mac: String?, tone: Tone, final: Boolean) = targets(mac).forEach { target ->
        remember(target)
        updateBulb(target) { it.copy(isOn = true, light = ZenggePacketCodec.stateOf(tone)) }
        tones[target]?.offer(tone, final)
    }

    /** Si aún no hay nada confirmado, se toma lo que se ve antes de cambiarlo. */
    private fun remember(mac: String) {
        val bulb = _state.value.bulbs.find { it.config.mac == mac } ?: return
        confirmed.getOrPut(mac) { bulb.isOn to bulb.light }
    }

    private fun revert(mac: String) {
        val (on, light) = confirmed[mac] ?: return
        updateBulb(mac) { it.copy(isOn = on, light = light) }
    }

    // --- escenas, temporizador y modos de Android

    fun applyMode(mode: Mode) {
        _state.update { it.copy(lastMode = mode.id) }
        setTone(null, mode.light(), final = true)
    }

    fun dimForNight() {
        val night = _state.value.modes.find { it.id == LightScene.NIGHT.name }
        setTone(null, night?.light() ?: LightScene.NIGHT.default, final = true)
    }

    fun saveMode(mode: Mode) {
        viewModelScope.launch { repository.saveMode(mode) }
    }

    fun removeMode(id: String) {
        viewModelScope.launch { repository.removeMode(id) }
    }

    fun restoreModes() {
        viewModelScope.launch { repository.restoreModes() }
    }

    fun sleepIn(minutes: Int) {
        viewModelScope.launch { SleepTimer.start(getApplication(), minutes) }
    }

    fun cancelSleep() {
        viewModelScope.launch { SleepTimer.cancel(getApplication()) }
    }

    fun setWake(plan: WakePlan?) {
        viewModelScope.launch { repository.saveWake(plan) }
    }

    /** Mantiene los Modos de Android al día, si el usuario ya los creó. */
    fun refreshModes() {
        val app = getApplication<Application>()
        val created = AndroidModes.created(app)
        val modes = _state.value.modes
        if (created && modes.isNotEmpty() && Build.VERSION.SDK_INT >= 35) {
            AndroidModes.sync(app, modes)
        }
        _state.update { it.copy(offerModes = AndroidModes.supported && !created) }
    }

    fun addFavorite(tone: Tone) {
        val list = _state.value.favorites
        if (tone !in list) viewModelScope.launch { repository.saveFavorites(list + tone) }
    }

    /** La primera de la lista es la del acceso directo "Escena favorita". */
    fun pinFavorite(tone: Tone) {
        val list = _state.value.favorites
        viewModelScope.launch { repository.saveFavorites(listOf(tone) + (list - tone)) }
    }

    fun removeFavorite(tone: Tone) {
        viewModelScope.launch { repository.saveFavorites(_state.value.favorites - tone) }
    }

    // --- bombillos

    fun startScan() {
        if (scanJob?.isActive == true) return
        _state.update { it.copy(scanning = true, found = emptyList()) }
        scanJob = viewModelScope.launch {
            try {
                withTimeoutOrNull(SCAN_MS) {
                    scanBulbs(getApplication()).collect { bulb ->
                        _state.update { s ->
                            val known = s.bulbs.any { it.config.mac == bulb.mac } ||
                                s.found.any { it.mac == bulb.mac }
                            if (known) s else s.copy(found = s.found + bulb)
                        }
                    }
                }
            } catch (e: IllegalStateException) {
                log(e.message ?: "Falló la búsqueda")
                notify("No pude buscar. Revisa que el Bluetooth esté encendido")
            } catch (e: SecurityException) {
                notify("Falta el permiso de dispositivos cercanos")
            } finally {
                _state.update { it.copy(scanning = false) }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
    }

    /** Hace parpadear un bombillo aún sin guardar y lo deja como estaba. */
    fun identify(mac: String) {
        if (identifyJob?.isActive == true) return
        identifyJob = viewModelScope.launch {
            _state.update { it.copy(identifying = mac) }
            val ble = BleBulbTransport(getApplication(), mac, ::log)
            try {
                if (!ble.connect()) return@launch notify("No se pudo conectar ahora mismo. Acércate un poco")
                val wasOn = ble.queryState()?.isOn ?: true
                try {
                    repeat(BLINKS) {
                        if (wasOn) ble.turnOff() else ble.turnOn()
                        delay(BLINK_MS)
                        if (wasOn) ble.turnOn() else ble.turnOff()
                        delay(BLINK_MS)
                    }
                } finally {
                    // Aunque se cancele a la mitad, queda como estaba.
                    withContext(NonCancellable) {
                        runCatching { if (wasOn) ble.turnOn() else ble.turnOff() }
                    }
                }
            } catch (e: IOException) {
                notify("No pude hacerlo parpadear")
            } catch (e: SecurityException) {
                notify("Falta el permiso de dispositivos cercanos")
            } finally {
                ble.disconnect()
                _state.update { it.copy(identifying = null) }
            }
        }
    }

    /** El bombillo admite una sola conexión: se suelta antes de seguir. */
    fun stopIdentify(then: () -> Unit = {}) {
        viewModelScope.launch {
            identifyJob?.cancelAndJoin()
            then()
        }
    }

    /** Guarda un bombillo nuevo y busca si ya está en el Wi-Fi. */
    fun add(mac: String, name: String, onReady: () -> Unit) {
        viewModelScope.launch {
            repository.add(mac)
            val config = repository.bulbs.first().first { it.mac == mac }
            if (name.isNotBlank()) repository.save(config.copy(name = name.trim()))
            discover(force = true)
            onReady()
        }
    }

    fun save(config: BulbConfig) {
        viewModelScope.launch { repository.save(config) }
    }

    fun remove(mac: String) {
        release(mac)
        viewModelScope.launch { repository.remove(mac) }
    }

    // --- copia de seguridad

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = repository.exportBackup()
                withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("No se pudo abrir el archivo")
                    stream.use { it.write(text.encodeToByteArray()) }
                }
                notify("Copia guardada")
            } catch (e: IOException) {
                notify("No se pudo guardar la copia")
            } catch (e: SecurityException) {
                notify("No se pudo guardar la copia")
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: throw IOException("No se pudo abrir el archivo")
                    stream.use { String(it.readNBytes(MAX_BACKUP + 1)) }
                }
                require(text.length <= MAX_BACKUP) { "El archivo es demasiado grande" }
                repository.importBackup(text)
                notify("Configuración restaurada")
                discover(force = true)
            } catch (e: IllegalArgumentException) {
                notify(e.message ?: "No es un respaldo de Sola")
            } catch (e: IOException) {
                notify("No se pudo leer el archivo")
            } catch (e: SecurityException) {
                notify("No se pudo leer el archivo")
            }
        }
    }

    // --- orden

    fun moveBulb(mac: String, delta: Int) {
        viewModelScope.launch {
            repository.moveBulb(mac, delta)
            LightsWidget().updateAll(getApplication())
        }
    }

    fun reorderBulbs(macs: List<String>) {
        viewModelScope.launch {
            repository.reorderBulbs(macs)
            LightsWidget().updateAll(getApplication())
        }
    }

    fun reorderModes(ids: List<String>) {
        viewModelScope.launch { repository.reorderModes(ids) }
    }

    fun moveMode(id: String, delta: Int) {
        viewModelScope.launch { repository.moveMode(id, delta) }
    }

    // --- Wi-Fi del bombillo

    fun openSetup(mac: String) {
        val session = startSession(mac)
        setupStep {
            session.connect()
            updateSetup { it.copy(message = "Buscando redes…") }
            val networks = session.networks()
            val saved = networks.map { it.ssid }.filter(passwords::has).toSet()
            updateSetup { it.copy(message = "Elige tu red de 2,4 GHz", networks = networks, saved = saved) }
        }
    }

    /**
     * Borra la clave que guarda el bombillo, lo saca del Wi-Fi y olvida su IP.
     * Si no logra borrarla no lo saca, salvo con [force].
     */
    fun resetWifi(mac: String, force: Boolean = false) {
        val session = startSession(mac)
        setupStep {
            session.connect()
            if (!force) {
                updateSetup { it.copy(message = "Borrando la clave del bombillo…") }
                val ip = repository.bulbs.first().find { it.mac == mac }?.ip.orEmpty()
                if (!BulbWiper.wipe(ip, mac)) {
                    setupBle?.disconnect()
                    updateSetup {
                        it.copy(
                            message = "No pude borrar la clave, así que no lo saqué. " +
                                "Conecta el teléfono a la misma red del bombillo y vuelve a intentar",
                            canForce = true,
                        )
                    }
                    return@setupStep
                }
            }
            updateSetup { it.copy(message = "Restableciendo…") }
            session.reset()
            setupBle?.disconnect()
            repository.bulbs.first().find { it.mac == mac }?.let { repository.save(it.copy(ip = "")) }
            updateSetup { it.copy(
                    message = if (force) "Salió del Wi-Fi sin borrar la clave"
                    else "Listo: clave borrada y fuera del Wi-Fi",
                    done = true,
                ) }
        }
    }

    /** @param typed null para usar la clave guardada de esa red. */
    fun joinWifi(network: WifiNetwork, typed: String?) {
        val session = setup ?: return
        val password = typed ?: passwords.get(network.ssid) ?: return forgetWifi(network.ssid)
        setupStep {
            updateSetup { it.copy(message = "Conectando a ${network.ssid}…") }
            val ip = session.join(network, password)
            // Solo se guarda una clave que ya funcionó.
            passwords.save(network.ssid, password)
            val mac = _state.value.setup?.mac ?: return@setupStep
            repository.bulbs.first().find { it.mac == mac }?.let { repository.save(it.copy(ip = ip)) }
            setupBle?.disconnect()
            updateSetup { it.copy(message = "Conectado a ${network.ssid}", done = true) }
        }
    }

    fun forgetWifi(ssid: String) {
        passwords.forget(ssid)
        updateSetup { it.copy(saved = it.saved - ssid) }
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

    fun closeSetup() {
        identifyJob?.cancel()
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
                // El detalle queda en Diagnóstico; en pantalla, qué hacer.
                log(e.message ?: "Error de comunicación")
                val text = (e as? SetupProblem)?.message
                    ?: "Se perdió la conexión. Acércate y vuelve a intentar"
                updateSetup { it.copy(message = text) }
            } catch (e: SecurityException) {
                updateSetup { it.copy(message = "Falta el permiso de dispositivos cercanos") }
            }
            updateSetup { it.copy(busy = false) }
        }
    }

    private fun updateSetup(change: (SetupUi) -> SetupUi) =
        _state.update { it.copy(setup = it.setup?.let(change)) }

    // --- varios

    fun clearLog() = _state.update { it.copy(log = emptyList()) }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    private fun notify(message: String) = _state.update { it.copy(notice = message) }

    private fun nameOf(mac: String) =
        _state.value.bulbs.find { it.config.mac == mac }?.config?.name ?: mac

    private fun log(message: String) {
        val line = "${LocalTime.now().format(TIME)}  $message"
        _state.update { it.copy(log = (it.log + line).takeLast(100)) }
    }

    private fun updateBulb(mac: String, change: (BulbUi) -> BulbUi) = _state.update { s ->
        s.copy(bulbs = s.bulbs.map { if (it.config.mac == mac) change(it) else it })
    }

    override fun onCleared() {
        networkWatch?.let(connectivity::unregisterNetworkCallback)
        networkWatch = null
        setupBle?.disconnect()
        transports.values.forEach { it.disconnect() }
    }

    private companion object {
        const val KEEP_ALIVE_MS = 15_000L
        const val DISCOVERY_EVERY_MS = 60_000L
        const val SCAN_MS = 15_000L
        const val BLINKS = 3
        const val BLINK_MS = 450L
        const val MAX_BACKUP = 200_000
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
