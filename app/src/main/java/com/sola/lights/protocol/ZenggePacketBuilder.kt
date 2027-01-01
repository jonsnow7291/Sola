package com.sola.lights.protocol

/**
 * Tramas LEDnetWF / Zengge. Verificadas en un IOTWF613 (modelo 0x35).
 *
 * Un "payload" es el comando más su checksum. Por BLE va encapsulado;
 * por TCP (puerto 5577) va tal cual.
 */
object ZenggePacketBuilder {
    private const val CMD_WRITE = 0x0B
    private const val CMD_QUERY = 0x0A

    fun withChecksum(vararg data: Int): ByteArray {
        val bytes = ByteArray(data.size + 1)
        data.forEachIndexed { i, v -> bytes[i] = v.toByte() }
        bytes[data.size] = (data.sum() and 0xFF).toByte()
        return bytes
    }

    fun power(on: Boolean) = withChecksum(0x71, if (on) 0x23 else 0x24, 0x0F)

    /**
     * Apagado que el propio bombillo hace gradual, sin perder el color ni el brillo.
     * La duración va en centésimas de segundo.
     */
    fun fadeOff() = withChecksum(0x3B, 0x24, 0, 0, 0, 0, 0, 0, 0, FADE_CENTIS, 0, 0)

    private const val FADE_CENTIS = 180

    fun color(r: Int, g: Int, b: Int) =
        withChecksum(0x31, r.byte(), g.byte(), b.byte(), 0, 0, 0xF0, 0x0F)

    /** @param warmth 0 = frío, 100 = cálido. @param brightness 0..100 */
    fun white(warmth: Int, brightness: Int): ByteArray {
        val level = brightness.coerceIn(0, 100) * 255 / 100
        val warm = level * warmth.coerceIn(0, 100) / 100
        return withChecksum(0x31, 0, 0, 0, warm, level - warm, 0x0F, 0x0F)
    }

    fun stateQuery() = withChecksum(0x81, 0x8A, 0x8B)

    /** Cabecera BLE: 00 seq 80 00 00 len len+1 cmd, seguida del payload. */
    fun bleFrame(seq: Int, payload: ByteArray): ByteArray {
        val isQuery = payload.first() == 0x81.toByte()
        val header = byteArrayOf(
            0x00, seq.toByte(), 0x80.toByte(), 0x00, 0x00,
            payload.size.toByte(), (payload.size + 1).toByte(),
            (if (isQuery) CMD_QUERY else CMD_WRITE).toByte(),
        )
        return header + payload
    }

    private fun Int.byte() = coerceIn(0, 255)
}

fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
