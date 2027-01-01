package com.sola.lights.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.Message
import com.sola.lights.protocol.MessageAssembler
import com.sola.lights.protocol.WifiSetupProtocol
import com.sola.lights.protocol.BulbCodec
import com.sola.lights.protocol.Tone
import com.sola.lights.protocol.ZenggePacketCodec
import com.sola.lights.protocol.toHex
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Los permisos BLUETOOTH_CONNECT se piden en MainActivity antes de usar esta clase. */
@SuppressLint("MissingPermission")
class BleBulbTransport(
    private val context: Context,
    private val mac: String,
    private val log: (String) -> Unit,
    private val codec: BulbCodec = ZenggePacketCodec,
) : BulbTransport {

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connectionState = _connectionState.asStateFlow()

    private val _power = MutableSharedFlow<Boolean>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val power = _power.asSharedFlow()

    /** Android solo admite una operación GATT a la vez: todas pasan por aquí. */
    private val gattQueue = Mutex()
    private val queryLock = Mutex()
    private val states = Channel<BulbState>(Channel.CONFLATED)

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var tx: BluetoothGattCharacteristic? = null
    @Volatile private var pending: CompletableDeferred<Boolean>? = null
    private var seq = 0
    /** Sube con cada disconnect(): así un reintento en curso sabe que ya no se quiere. */
    @Volatile private var generation = 0
    private val assembler = MessageAssembler()
    private val replies = Channel<Message>(Channel.UNLIMITED)

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                pending?.complete(true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                log("[BLE] $mac desconectado (status $status)")
                close(g)
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            pending?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            pending?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            pending?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            c: BluetoothGattCharacteristic,
            status: Int,
        ) {
            pending?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        // Android 13+
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            c: BluetoothGattCharacteristic,
            value: ByteArray,
        ) = onNotification(value)

        // Android 12
        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) onNotification(c.value)
        }
    }

    private fun onNotification(value: ByteArray) {
        log("[BLE] $mac RX ${value.toHex()}")
        assembler.feed(value)?.let { replies.trySend(it) }
        val reading = codec.readNotification(value)
        reading.power?.let { _power.tryEmit(it) }
        reading.state?.let { states.trySend(it) }
    }

    /** Lanza una operación GATT y espera su callback. Llamar con [gattQueue] tomado. */
    private suspend fun await(start: () -> Boolean): Boolean {
        val result = CompletableDeferred<Boolean>()
        pending = result
        if (!start()) return false
        return withTimeoutOrNull(TIMEOUT_MS) { result.await() } ?: false
    }

    override suspend fun connect(): Boolean = withContext(Dispatchers.IO) {
        gattQueue.withLock {
            if (_connectionState.value == ConnectionState.CONNECTED) return@withLock true
            val wanted = generation
            var elapsed = 0L
            // Solo se reintentan los fallos rápidos (error 133); si agotó el tiempo, no está.
            val ok = withBackoff(
                shouldRetry = {
                    generation == wanted && elapsed < TIMEOUT_MS && adapter()?.isEnabled == true
                },
            ) {
                val start = SystemClock.elapsedRealtime()
                attemptConnect().also { elapsed = SystemClock.elapsedRealtime() - start }
            }
            log("[BLE] $mac ${if (ok) "conectado" else "no se pudo conectar"}")
            ok
        }
    }

    private suspend fun attemptConnect(): Boolean {
        _connectionState.value = ConnectionState.CONNECTING
        var ok = false
        try {
            ok = openGatt() && gatt != null
        } finally {
            if (ok) {
                _connectionState.value = ConnectionState.CONNECTED
            } else {
                // Sin soltar y cerrar, Android acumula conexiones y todo empieza a fallar.
                gatt?.let {
                    it.disconnect()
                    close(it)
                }
                _connectionState.value = ConnectionState.DISCONNECTED
            }
        }
        return ok
    }

    private fun adapter() = context.getSystemService(BluetoothManager::class.java)?.adapter

    private suspend fun openGatt(): Boolean {
        val adapter = adapter()
        if (adapter == null || !adapter.isEnabled) {
            log("Bluetooth apagado")
            return false
        }
        val device = adapter.getRemoteDevice(mac)
        val connected = await {
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            gatt != null
        }
        val g = gatt ?: return false
        if (!connected) return false
        // Sin un MTU mayor, la respuesta de estado llega cortada a 20 bytes.
        await { g.requestMtu(255) }
        if (!await { g.discoverServices() }) return false

        val service = g.getService(SERVICE) ?: return false
        tx = service.getCharacteristic(TX) ?: return false
        val rx = service.getCharacteristic(RX) ?: return false
        if (!g.setCharacteristicNotification(rx, true)) return false
        val cccd = rx.getDescriptor(CCCD) ?: return false
        return await { writeDescriptor(g, cccd) }
    }

    @Suppress("DEPRECATION")
    private fun writeDescriptor(g: BluetoothGatt, d: BluetoothGattDescriptor): Boolean {
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(d, value) == 0
        } else {
            d.value = value
            g.writeDescriptor(d)
        }
    }

    @Suppress("DEPRECATION")
    private fun writeFrame(
        g: BluetoothGatt,
        c: BluetoothGattCharacteristic,
        frame: ByteArray,
    ): Boolean {
        val type = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        return if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, frame, type) == 0
        } else {
            c.writeType = type
            c.value = frame
            g.writeCharacteristic(c)
        }
    }

    private suspend fun send(payload: ByteArray) =
        write(secret = false) { codec.bleFrame(it, payload) }

    /** @param secret true si la trama lleva la clave del Wi-Fi: no se escribe en la consola. */
    private suspend fun write(secret: Boolean, build: (Int) -> ByteArray) = withContext(Dispatchers.IO) {
        gattQueue.withLock {
            val g = gatt
            val c = tx
            if (g == null || c == null) throw IOException("$mac no está conectado")
            seq = (seq + 1) and 0xFF
            val frame = build(seq)
            log("[BLE] $mac TX ${if (secret) "(datos del Wi-Fi ocultos)" else frame.toHex()}")
            var elapsed = 0L
            val sent = withBackoff(
                firstDelayMs = 100,
                shouldRetry = { gatt === g && elapsed < TIMEOUT_MS },
            ) {
                val start = SystemClock.elapsedRealtime()
                await { writeFrame(g, c, frame) }
                    .also { elapsed = SystemClock.elapsedRealtime() - start }
            }
            if (!sent) throw IOException("Falló el envío a $mac")
        }
    }

    /** Envía una orden de vinculación y espera la respuesta a esa misma orden. */
    suspend fun request(command: Int, data: ByteArray, secret: Boolean = false): ByteArray? =
        queryLock.withLock {
            while (replies.tryReceive().isSuccess) Unit // descarta respuestas viejas
            write(secret) { WifiSetupProtocol.frame(it, command, data) }
            withTimeoutOrNull(TIMEOUT_MS) {
                var reply = replies.receive()
                while (reply.command != command) reply = replies.receive()
                reply.data
            }
        }

    /** Para órdenes que el bombillo no responde. */
    suspend fun tell(command: Int, data: ByteArray) {
        write(secret = false) { WifiSetupProtocol.frame(it, command, data) }
    }

    override suspend fun preview(tone: Tone) = send(codec.command(tone))

    override suspend fun turnOn() = send(codec.power(true))

    override suspend fun turnOff() = send(codec.power(false))

    override suspend fun fadeOff() = send(codec.fadeOff())

    override suspend fun setColor(r: Int, g: Int, b: Int) =
        send(codec.command(Tone.Rgb(r, g, b)))

    override suspend fun setWhite(warmth: Int, brightness: Int) =
        send(codec.command(Tone.White(warmth, brightness)))

    override suspend fun queryState(): BulbState? = queryLock.withLock {
        states.tryReceive() // descarta respuestas viejas
        send(codec.stateQuery())
        withTimeoutOrNull(TIMEOUT_MS) { states.receive() }
    }

    override fun disconnect() {
        generation++
        gatt?.let {
            it.disconnect()
            close(it)
        }
    }

    private fun close(g: BluetoothGatt) {
        g.close()
        if (gatt === g) {
            gatt = null
            tx = null
            pending?.complete(false)
            _connectionState.value = ConnectionState.DISCONNECTED
        }
    }

    private companion object {
        const val TIMEOUT_MS = 8_000L
        fun uuid(short: String): UUID = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")
        val SERVICE = uuid("ffff")
        val TX = uuid("ff01")
        val RX = uuid("ff02")
        val CCCD = uuid("2902")
    }
}
