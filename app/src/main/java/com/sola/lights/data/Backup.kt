package com.sola.lights.data

import com.sola.lights.protocol.Tone
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** El archivo de respaldo: la configuración, sin estados pasajeros ni claves. */
@Serializable
data class Backup(
    val app: String,
    val version: Int,
    val bulbs: List<BulbConfig>,
    val favorites: List<Tone> = emptyList(),
    /** Solo en respaldos de la versión 1. */
    val scenes: Map<String, Tone> = emptyMap(),
    val modes: List<Mode>? = null,
    val wake: WakeData? = null,
) {
    fun applyTo(data: SolaData) = data.copy(
        bulbs = bulbs,
        favorites = favorites,
        scenes = scenes,
        modes = modes ?: DEFAULT_MODES,
        wake = wake,
    ).fromBackup()

    fun encode(): String = SolaJson.encodeToString(serializer(), this)

    companion object {
        private const val APP = "sola"
        private const val VERSION = 2
        private val MAC = Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")
        private val IP = Regex("((25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1?\\d?\\d)")

        fun of(data: SolaData) =
            Backup(APP, VERSION, data.bulbs, data.favorites, modes = data.modes, wake = data.wake)

        /** El archivo viene de fuera: se rechaza entero si algo no cuadra. */
        fun decode(text: String): Backup {
            val backup = try {
                SolaJson.decodeFromString(serializer(), text)
            } catch (e: SerializationException) {
                throw IllegalArgumentException("No es un respaldo de Sola", e)
            }
            require(backup.app == APP) { "No es un respaldo de Sola" }
            require(backup.version <= VERSION) { "El respaldo es de una versión más nueva" }
            require(backup.bulbs.all { MAC.matches(it.mac) && (it.ip.isEmpty() || IP.matches(it.ip)) }) {
                "El respaldo tiene un bombillo dañado"
            }
            require(backup.bulbs.distinctBy { it.mac }.size == backup.bulbs.size) {
                "El respaldo repite un bombillo"
            }
            val modes = backup.modes.orEmpty()
            require(
                modes.size <= Mode.MAX && modes.distinctBy { it.id }.size == modes.size &&
                    modes.all { it.id.isNotBlank() && it.name.isNotBlank() && it.name.length <= Mode.MAX_NAME },
            ) { "El respaldo tiene un modo no válido" }
            require((backup.favorites + backup.scenes.values + modes.mapNotNull { it.tone }).all(::valid)) {
                "El respaldo tiene un color no válido"
            }
            require(backup.wake?.let { it.hour in 0..23 && it.minute in 0..59 } != false) {
                "El respaldo tiene una hora no válida"
            }
            return backup
        }

        private fun valid(tone: Tone) = when (tone) {
            is Tone.Rgb -> tone.r in 0..255 && tone.g in 0..255 && tone.b in 0..255
            is Tone.White -> tone.warmth in 0..100 && tone.brightness in 1..100
            Tone.Candle -> true
        }
    }
}
