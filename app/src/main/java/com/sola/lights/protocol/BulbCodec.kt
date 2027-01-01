package com.sola.lights.protocol

/** Lo que dice una notificación; null en lo que no informa. */
data class Reading(val power: Boolean?, val state: BulbState?)

/** Arma la respuesta de estado a partir de un flujo de bytes. */
fun interface StreamReader {
    /** Devuelve el estado cuando hay una respuesta completa. */
    fun feed(data: ByteArray, length: Int): BulbState?
}

/**
 * El idioma de una marca de luces: cómo se arman las órdenes y se leen las
 * respuestas. Kotlin puro, sin Android ni conexiones.
 */
interface BulbCodec {
    fun power(on: Boolean): ByteArray
    fun fadeOff(): ByteArray
    fun command(tone: Tone): ByteArray
    fun stateQuery(): ByteArray

    /** El estado que tendrá el bombillo al aplicar [tone]. */
    fun stateOf(tone: Tone): BulbState

    /** Envuelve un payload para escribirlo por BLE. */
    fun bleFrame(seq: Int, payload: ByteArray): ByteArray
    fun readNotification(data: ByteArray): Reading

    /** Un lector por cada respuesta de red. */
    fun streamReader(onPower: (Boolean) -> Unit): StreamReader
}
