package com.sola.lights.data

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Busca bombillos en la red local por UDP 48899. Cada uno responde
 * "IP,MAC,modelo,id", con la misma MAC que usa por Bluetooth.
 */
object LanDiscovery {
    private const val PORT = 48899
    private const val MESSAGE = "HF-A11ASSISTHREAD"
    private const val ROUNDS = 4
    private const val BATCH = 32
    private const val PAUSE_MS = 20L
    private const val LISTEN_MS = 700
    private val MAC = Regex("[0-9A-F]{12}")

    /** MAC (AA:BB:...) e IP, o null si la respuesta no es de un bombillo. */
    fun parseReply(reply: String): Pair<String, String>? {
        val parts = reply.trim().split(",")
        if (parts.size < 3) return null
        val mac = parts[1].uppercase()
        if (!MAC.matches(mac)) return null
        return mac.chunked(2).joinToString(":") to parts[0]
    }

    /** Devuelve MAC -> IP. Vacío si no hay red local o nadie responde. */
    suspend fun discover(): Map<String, String> = withContext(Dispatchers.IO) {
        val found = mutableMapOf<String, String>()
        try {
            DatagramSocket().use { socket ->
                val message = MESSAGE.toByteArray()
                // Se pierden paquetes: varias rondas, enviando en tandas pequeñas.
                repeat(ROUNDS) {
                    targets().chunked(BATCH).forEach { batch ->
                        batch.forEach { address ->
                            try {
                                socket.send(DatagramPacket(message, message.size, address, PORT))
                            } catch (_: IOException) {
                                // Dirección inalcanzable; se prueban las demás.
                            }
                        }
                        delay(PAUSE_MS)
                    }
                    listen(socket, found)
                }
            }
        } catch (_: IOException) {
            // Sin red local: se devuelve lo que haya.
        }
        found
    }

    private fun listen(socket: DatagramSocket, found: MutableMap<String, String>) {
        val deadline = System.nanoTime() + LISTEN_MS * 1_000_000L
        val buffer = ByteArray(256)
        while (true) {
            val left = ((deadline - System.nanoTime()) / 1_000_000).toInt()
            if (left <= 0) return
            socket.soTimeout = left
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (_: SocketTimeoutException) {
                return
            }
            parseReply(String(packet.data, 0, packet.length))?.let { (mac, ip) -> found[mac] = ip }
        }
    }

    /**
     * Todas las direcciones de la red Wi-Fi o cable. Estos bombillos casi nunca
     * contestan a la difusión, así que se pregunta a cada una. Se ignoran las
     * interfaces de datos móviles.
     */
    private fun targets(): List<InetAddress> =
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && (it.name.startsWith("wlan") || it.name.startsWith("eth")) }
            .flatMap { it.interfaceAddresses }
            .mapNotNull { it.address as? Inet4Address }
            .filter { it.isSiteLocalAddress }
            .flatMap { own ->
                // Como mucho las 254 direcciones del mismo /24.
                val prefix = own.address.copyOf(3)
                (1..254).map { InetAddress.getByAddress(prefix + it.toByte()) }
            }
}
