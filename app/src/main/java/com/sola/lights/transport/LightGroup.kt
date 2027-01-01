package com.sola.lights.transport

import android.content.Context
import com.sola.lights.data.BulbConfig
import com.sola.lights.protocol.Tone
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

/** [reachable] de [total] respondieron; [on] de ellos quedaron encendidos. */
@Serializable
data class GroupState(
    val total: Int,
    val reachable: Int,
    val on: Int,
    /** MAC de los encendidos, para el widget. */
    val lit: List<String> = emptyList(),
)

/** Maneja todos los bombillos sin la interfaz: conecta, actúa y suelta. */
class LightGroup(
    private val context: Context,
    private val bulbs: List<BulbConfig>,
    private val softOff: Boolean = false,
) {

    /** Solo Wi-Fi: rápido y sin ocupar el Bluetooth solo por mirar. */
    suspend fun read(): GroupState = session(TransportMode.WIFI) { transports ->
        summary(transports.map { async { attempt { it.queryState()?.isOn } } }.awaitAll())
    }

    suspend fun setAll(on: Boolean): GroupState = command(on) {
        when {
            on -> it.turnOn()
            softOff && it.queryState()?.isOn == true -> it.fadeOff()
            else -> it.turnOff()
        }
    }

    suspend fun apply(tone: Tone): GroupState = command(true) {
        when (tone) {
            is Tone.Rgb -> it.setColor(tone.r, tone.g, tone.b)
            is Tone.White -> it.setWhite(tone.warmth, tone.brightness)
            Tone.Candle -> {
                it.turnOn()
                it.preview(tone)
            }
        }
    }

    private suspend fun command(endsOn: Boolean, send: suspend (BulbTransport) -> Unit) =
        session(null) { transports ->
            val results = transports.map { async { attempt { send(it); endsOn } } }.awaitAll()
            summary(results)
        }

    /**
     * Apaga todo si hay alguno encendido; si no, enciende. [fallbackOn] se usa
     * cuando ninguno dice cómo está.
     */
    suspend fun toggle(fallbackOn: Boolean): GroupState = session(null) { transports ->
        val before = transports.map { async { attempt { it.queryState()?.isOn } } }.awaitAll()
        val turnOn = if (before.all { it == null }) fallbackOn else before.none { it == true }
        val after = transports.mapIndexed { i, transport ->
            async {
                attempt {
                    when {
                        turnOn -> transport.turnOn()
                        softOff && before[i] == true -> transport.fadeOff()
                        else -> transport.turnOff()
                    }
                    turnOn
                }
            }
        }.awaitAll()
        summary(after)
    }

    private fun summary(states: List<Boolean?>) =
        GroupState(
            bulbs.size,
            states.count { it != null },
            states.count { it == true },
            bulbs.filterIndexed { i, _ -> states[i] == true }.map { it.mac },
        )

    private suspend fun <T> attempt(action: suspend () -> T): T? = try {
        action()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private suspend fun <T> session(
        forced: TransportMode?,
        block: suspend kotlinx.coroutines.CoroutineScope.(List<SwitchingBulbTransport>) -> T,
    ): T = coroutineScope {
        val scope = kotlinx.coroutines.CoroutineScope(coroutineContext + kotlinx.coroutines.Job())
        val transports = bulbs.map { config ->
            SwitchingBulbTransport(
                ble = BleBulbTransport(context, config.mac, log = {}),
                wifi = config.ip.takeIf { it.isNotBlank() }?.let { WifiBulbTransport(it, {}) },
                mode = forced ?: config.mode,
                scope = scope,
                log = {},
            )
        }
        try {
            block(transports)
        } finally {
            transports.forEach { it.disconnect() }
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
    }
}
