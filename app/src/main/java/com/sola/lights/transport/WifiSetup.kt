package com.sola.lights.transport

import com.sola.lights.protocol.WifiSetupProtocol as Protocol
import java.io.IOException
import kotlinx.coroutines.delay
import org.json.JSONException
import org.json.JSONObject

data class WifiNetwork(val ssid: String, val bssid: String, val rssi: Int)

/**
 * Une un bombillo a una red Wi-Fi por BLE. No envía el servidor en la nube del
 * fabricante: el bombillo queda solo para control local.
 */
class WifiSetup(private val ble: BleBulbTransport) {

    suspend fun connect() {
        if (!ble.connect()) throw IOException("No se pudo conectar por Bluetooth")
    }

    /** El bombillo no responde a esta orden. */
    suspend fun reset() {
        ble.tell(Protocol.RESET, Protocol.NO_ARGS)
        delay(3_000)
    }

    /** Las redes que ve el propio bombillo, de la más fuerte a la más débil. */
    suspend fun networks(): List<WifiNetwork> {
        val reply = ble.request(Protocol.SCAN, Protocol.NO_ARGS)
            ?: throw IOException("El bombillo no devolvió las redes")
        return parseNetworks(String(reply))
    }

    /** Devuelve la IP que obtuvo el bombillo. */
    suspend fun join(network: WifiNetwork, password: String): String {
        ble.tell(Protocol.PREPARE, Protocol.NO_ARGS)
        delay(1_000)
        val data = Protocol.join(network.ssid, password, network.bssid)
        ble.request(Protocol.JOIN, data, secret = true)
            ?: throw IOException("El bombillo no aceptó los datos")
        repeat(20) {
            delay(2_000)
            val reply = ble.request(Protocol.STATUS, Protocol.NO_ARGS)
            connectedIp(reply?.let { String(it) })?.let { return it }
        }
        throw IOException("No logró conectarse. Revisa la clave y vuelve a intentar")
    }

    companion object {
        private fun payload(reply: String) = try {
            JSONObject(reply).takeIf { it.optInt("code", -1) == 0 }
        } catch (_: JSONException) {
            null
        }

        fun parseNetworks(reply: String): List<WifiNetwork> {
            val list = payload(reply)?.optJSONArray("payload")
                ?: throw IOException("Lista de redes ilegible")
            return (0 until list.length())
                .mapNotNull { list.optJSONObject(it) }
                .map { WifiNetwork(it.optString("s"), it.optString("b").replace(":", ""), it.optInt("r")) }
                .filter { it.ssid.isNotBlank() }
                .sortedByDescending { it.rssi }
                .distinctBy { it.ssid }
        }

        fun connectedIp(reply: String?): String? {
            val status = reply?.let { payload(it) }?.optJSONObject("payload") ?: return null
            if (status.optInt("state") != Protocol.STATE_CONNECTED) return null
            return status.optString("ip").takeIf { it.isNotBlank() && it != "0.0.0.0" }
        }
    }
}
