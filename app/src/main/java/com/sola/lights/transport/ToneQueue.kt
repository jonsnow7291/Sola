package com.sola.lights.transport

import com.sola.lights.protocol.Tone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Cola de un bombillo para los deslizadores: un solo envío a la vez, separado por
 * [gapMs], y solo se conserva el último valor pendiente. Así no se satura el enlace
 * y el valor final siempre llega.
 */
class ToneQueue(
    scope: CoroutineScope,
    private val gapMs: Long = 80,
    send: suspend (tone: Tone, final: Boolean) -> Unit,
) {
    private val pending = Channel<Pair<Tone, Boolean>>(Channel.CONFLATED)

    init {
        scope.launch {
            for ((tone, final) in pending) {
                send(tone, final)
                delay(gapMs)
            }
        }
    }

    fun offer(tone: Tone, final: Boolean) {
        pending.trySend(tone to final)
    }

    /** Descarta lo que aún no se envió, para que no deshaga una orden posterior. */
    fun clear() {
        pending.tryReceive()
    }

    fun close() {
        pending.close()
    }
}
