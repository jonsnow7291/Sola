package com.sola.lights.transport

import com.sola.lights.protocol.BulbState
import com.sola.lights.protocol.Tone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

/** Los comandos lanzan IOException si no se pueden enviar. */
interface BulbTransport {
    val connectionState: StateFlow<ConnectionState>

    /** Encendido/apagado cada vez que el bombillo lo informa. */
    val power: Flow<Boolean>

    suspend fun connect(): Boolean
    suspend fun turnOn()
    suspend fun turnOff()

    /** Apaga bajando la luz. No espera a que termine: durante la bajada sigue encendido. */
    suspend fun fadeOff() = turnOff()
    suspend fun setColor(r: Int, g: Int, b: Int)
    suspend fun setWhite(warmth: Int, brightness: Int)
    suspend fun queryState(): BulbState?

    /** Envío rápido y sin confirmación, para mientras se arrastra un control. */
    suspend fun preview(tone: Tone)
    fun disconnect()
}
