package com.sola.lights.protocol

data class BulbState(
    val isOn: Boolean,
    val r: Int,
    val g: Int,
    val b: Int,
    val warmWhite: Int,
    val coldWhite: Int,
    /** Está corriendo un patrón propio (la vela): el color cambia solo. */
    val pattern: Boolean = false,
) {
    companion object {
        private val JSON_PAYLOAD = Regex("\"payload\"\\s*:\\s*\"([0-9A-Fa-f]+)\"")

        /** Respuesta de estado de 14 bytes: 81 modelo power modo run vel R G B WW ver CW ... */
        fun parse(data: ByteArray): BulbState? {
            if (data.size < 14 || data[0] != 0x81.toByte()) return null
            fun at(i: Int) = data[i].toInt() and 0xFF
            return BulbState(at(2) == 0x23, at(6), at(7), at(8), at(9), at(11), at(3) == 0x60)
        }

        /** Notificación BLE: cabecera binaria + JSON con el payload en hexadecimal. */
        fun parseNotification(data: ByteArray): BulbState? = payloadOf(data)?.let(::parse)

        /**
         * Encendido (true) o apagado (false) según cualquier notificación de estado:
         * la respuesta a una consulta (81) o el aviso espontáneo (EA 81). null si no lo dice.
         */
        fun parsePower(data: ByteArray): Boolean? {
            return powerOf(payloadOf(data) ?: return null)
        }

        /** Igual que [parsePower], sobre un payload sin cabecera. */
        fun powerOf(payload: ByteArray): Boolean? {
            parse(payload)?.let { return it.isOn }
            if (payload.size < 7 || payload[0] != 0xEA.toByte() || payload[1] != 0x81.toByte()) {
                return null
            }
            return when (payload[6].toInt()) {
                0x23 -> true
                0x24 -> false
                else -> null
            }
        }

        private fun payloadOf(data: ByteArray): ByteArray? {
            val hex = JSON_PAYLOAD.find(String(data, Charsets.ISO_8859_1))?.groupValues?.get(1)
                ?: return null
            if (hex.length % 2 != 0) return null
            return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        }
    }
}
