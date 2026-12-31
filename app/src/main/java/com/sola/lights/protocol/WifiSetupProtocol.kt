package com.sola.lights.protocol

import org.json.JSONObject

/** Vinculación al Wi-Fi por BLE: misma cabecera, sin checksum, datos en JSON. */
object WifiSetupProtocol {
    const val SCAN = 0x01
    const val PREPARE = 0x02
    const val STATUS = 0x03
    const val JOIN = 0x04

    /** Saca el bombillo del Wi-Fi. Deducido de la captura de Briturn. */
    const val RESET = 0x08

    const val STATE_CONNECTED = 4

    /** Datos de las órdenes que no llevan parámetros. */
    val NO_ARGS = byteArrayOf(0x22, 0x22)

    fun join(ssid: String, password: String, bssid: String): ByteArray =
        JSONObject().put("ssid", ssid).put("password", password).put("bssid", bssid)
            .toString().toByteArray()

    fun frame(seq: Int, command: Int, data: ByteArray): ByteArray {
        require(data.size < 255) { "Datos demasiado largos" }
        return byteArrayOf(
            0x00, seq.toByte(), 0x80.toByte(), 0x00, 0x00,
            data.size.toByte(), (data.size + 1).toByte(), command.toByte(),
        ) + data
    }
}

class Message(val command: Int, val data: ByteArray)

/**
 * Une las notificaciones largas, que llegan partidas:
 * primera `44 seq 00 00 total(2) len cmd datos`, siguientes `44 seq 80 NN len datos`.
 */
class MessageAssembler {
    private var command = 0
    private var buffer: ByteArray? = null

    fun feed(packet: ByteArray): Message? {
        if (packet.size < 6) return null
        val fragmented = packet[0].toInt() and 0x40 != 0
        val index = (packet[2].toInt() and 0x7F shl 8) or (packet[3].toInt() and 0xFF)
        val last = packet[2].toInt() and 0x80 != 0

        if (!fragmented || index == 0) {
            if (packet.size < 8) return null
            val data = packet.copyOfRange(8, packet.size)
            if (!fragmented) return Message(packet[7].toInt() and 0xFF, data)
            command = packet[7].toInt() and 0xFF
            buffer = data
            return null
        }
        val joined = (buffer ?: return null) + packet.copyOfRange(5, packet.size)
        buffer = joined
        if (!last) return null
        buffer = null
        return Message(command, joined)
    }
}
