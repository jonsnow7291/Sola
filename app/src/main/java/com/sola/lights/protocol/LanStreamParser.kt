package com.sola.lights.protocol

/**
 * Lee lo que llega por TCP 5577. Antes de la respuesta de estado (14 bytes, empieza
 * por 81) pueden llegar avisos propios del bombillo:
 * B0 B1 B2 B3 00 02 02 seq largo(2) payload checksum.
 */
class LanStreamParser(private val onPower: (Boolean) -> Unit) {
    private var buffer = ByteArray(0)

    /** Añade bytes recibidos y devuelve el estado cuando hay una respuesta completa. */
    fun feed(data: ByteArray, length: Int = data.size): BulbState? {
        buffer += data.copyOf(length)
        while (buffer.isNotEmpty()) {
            when (buffer[0]) {
                0xB0.toByte() -> {
                    if (buffer.size < HEADER) return null
                    val size = (at(8) shl 8) or at(9)
                    val total = HEADER + size + 1
                    if (buffer.size < total) return null
                    BulbState.powerOf(buffer.copyOfRange(HEADER, HEADER + size))?.let(onPower)
                    drop(total)
                }
                0x81.toByte() -> {
                    if (buffer.size < STATE) return null
                    val sum = (0 until STATE - 1).sumOf { at(it) } and 0xFF
                    if (sum != at(STATE - 1)) {
                        drop(1)
                        continue
                    }
                    val state = BulbState.parse(buffer.copyOf(STATE))
                    drop(STATE)
                    state?.let { onPower(it.isOn) }
                    return state
                }
                else -> drop(1)
            }
        }
        return null
    }

    private fun at(i: Int) = buffer[i].toInt() and 0xFF

    private fun drop(n: Int) {
        buffer = buffer.copyOfRange(n, buffer.size)
    }

    private companion object {
        const val HEADER = 10
        const val STATE = 14
    }
}
