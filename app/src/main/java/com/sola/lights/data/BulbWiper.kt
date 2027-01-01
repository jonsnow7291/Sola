package com.sola.lights.data

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Pisa con datos falsos la red que guarda el bombillo, por su consola UDP 48899. Esa
 * consola no pide contraseña: sin esto, la clave del router sigue dentro del aparato.
 * Nunca se registran las respuestas, porque traen la clave.
 */
object BulbWiper {
    private const val HELLO = "HF-A11ASSISTHREAD"
    private const val TIMEOUT_MS = 2_000
    private const val PAUSE_MS = 300L
    private const val TRIES = 2

    /** true solo si los tres campos se leen ya con los datos falsos. */
    suspend fun wipe(ip: String, mac: String, port: Int = 48899): Boolean =
        withContext(Dispatchers.IO) {
            if (ip.isBlank()) return@withContext false
            try {
                DatagramSocket().use { socket ->
                    socket.soTimeout = TIMEOUT_MS
                    val address = InetAddress.getByName(ip)

                    fun send(text: String) {
                        val bytes = text.toByteArray()
                        socket.send(DatagramPacket(bytes, bytes.size, address, port))
                    }

                    fun ask(text: String): String {
                        send(text)
                        val packet = DatagramPacket(ByteArray(512), 512)
                        socket.receive(packet)
                        return String(packet.data, 0, packet.length).trim()
                    }

                    // Que sea este bombillo y no otro equipo que heredó la IP.
                    if (!ask(HELLO).uppercase().contains(mac.replace(":", "").uppercase())) {
                        return@use false
                    }
                    send("+ok")
                    delay(PAUSE_MS)
                    val fake = ByteArray(8).also(SecureRandom()::nextBytes)
                        .joinToString("") { "%02x".format(it) }
                    val key = "WPA2PSK,AES,$fake"
                    val fields = listOf("AT+WSSSID" to "sola-borrado", "AT+WSKEY" to key, "AT+WAKEY" to key)
                    try {
                        fields.all { (field, value) ->
                            (1..TRIES).any {
                                try {
                                    ask("$field=$value\r").startsWith("+ok") &&
                                        ask("$field\r") == "+ok=$value"
                                } catch (_: IOException) {
                                    false // se perdió un paquete: otro intento
                                }
                            }
                        }
                    } finally {
                        send("AT+Q\r")
                    }
                }
            } catch (_: IOException) {
                false
            }
        }
}
