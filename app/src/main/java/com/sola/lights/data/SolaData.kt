package com.sola.lights.data

import com.sola.lights.scenes.LightScene
import com.sola.lights.protocol.Tone
import com.sola.lights.scenes.WakePlan
import com.sola.lights.transport.GroupState
import com.sola.lights.transport.TransportMode
import java.time.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONArray

@Serializable
data class BulbConfig(
    val mac: String,
    val name: String,
    val ip: String = "",
    val mode: TransportMode = TransportMode.AUTO,
    /** Habitación, opcional. Solo sirve para filtrar en el inicio. */
    val zone: String = "",
)

@Serializable
data class WakeData(val hour: Int, val minute: Int, val weekdaysOnly: Boolean) {
    fun toPlan() = WakePlan(LocalTime.of(hour, minute), weekdaysOnly)
}

fun WakePlan.toData() = WakeData(time.hour, time.minute, weekdaysOnly)

/** Todo lo que guarda la app. Los campos nuevos deben llevar valor por defecto. */
@Serializable
data class SolaData(
    /** 0 = sin inicializar: toca traer los datos del formato anterior. */
    val schema: Int = 0,
    val bulbs: List<BulbConfig> = emptyList(),
    val favorites: List<Tone> = DEFAULT_FAVORITES,
    /** Formato 1: escenas reemplazadas por nombre. Ahora van dentro de [modes]. */
    val scenes: Map<String, Tone> = emptyMap(),
    val modes: List<Mode> = DEFAULT_MODES,
    val wake: WakeData? = null,
    val sleepAt: Long = 0,
    val group: GroupState? = null,
    /** Apagar todo bajando la luz en vez de cortarla. */
    val softOff: Boolean = true,
) {
    companion object {
        const val SCHEMA = 4
    }
}

/** Lleva datos de cualquier formato anterior al actual. */
fun SolaData.upgrade(): SolaData {
    var data = this
    if (data.schema < 2) data = data.toSchema2()
    if (data.schema < 3) data = data.toSchema3()
    if (data.schema < 4) data = data.toSchema4()
    return data
}

/**
 * Una copia importada puede venir en formato viejo. No agrega modos nuevos: lo que
 * el archivo no traiga es porque no se quería (o se recupera en Configuración).
 */
fun SolaData.fromBackup(): SolaData = toSchema2().toSchema3().copy(schema = SolaData.SCHEMA)

/** Llega el modo Vela, sin pasar del máximo. */
private fun SolaData.toSchema4(): SolaData {
    val candle = DEFAULT_MODES.single { it.id == LightScene.CANDLE.name }
    val missing = modes.none { it.id == candle.id } && modes.size < Mode.MAX
    return copy(schema = 4, modes = if (missing) modes + candle else modes)
}

private val OLD_NAMES = mapOf("WORK" to "Día", "SUNSET" to "Atardecer", "NIGHT" to "Noche")

/** Nombres más humanos, solo donde el usuario no puso el suyo. */
private fun SolaData.toSchema3(): SolaData = copy(
    schema = 3,
    modes = modes.map { mode ->
        if (mode.name != OLD_NAMES[mode.id]) mode else mode.copy(name = mode.builtin!!.label)
    },
)

/** Pasa las escenas del formato 1 a los modos. */
fun SolaData.toSchema2(): SolaData = copy(
    schema = 2,
    scenes = emptyMap(),
    modes = modes.map { mode -> scenes[mode.id]?.let { mode.copy(tone = it) } ?: mode },
)

val DEFAULT_FAVORITES: List<Tone> = listOf(
    Tone.White(100, 100),
    Tone.White(0, 100),
    Tone.Rgb(255, 120, 40),
    Tone.Rgb(255, 40, 90),
    Tone.Rgb(120, 60, 255),
    Tone.Rgb(0, 190, 255),
)

/** Tolera campos de versiones más nuevas y valores que ya no existen. */
val SolaJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
    prettyPrint = true
}

/** Convierte las claves del antiguo DataStore Preferences. */
fun fromLegacy(values: Map<String, String>): SolaData {
    val defaults = SolaData(schema = 1)
    fun numbers(key: String) = values[key]?.split(",")?.mapNotNull { it.toIntOrNull() }
    val bulbs = values["bulbs"]?.let { json ->
        val array = JSONArray(json)
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            val mode = TransportMode.entries.find { it.name == o.optString("mode") }
            BulbConfig(o.getString("mac"), o.getString("name"), o.optString("ip"), mode ?: TransportMode.AUTO)
        }
    }
    val wake = numbers("wake")?.takeIf { it.size == 3 }
    val group = numbers("group")?.takeIf { it.size == 3 }
    return defaults.copy(
        bulbs = bulbs ?: defaults.bulbs,
        favorites = values["favorites"]?.split(";")?.mapNotNull(::legacyTone) ?: defaults.favorites,
        scenes = values.filterKeys { it.startsWith("scene_") }
            .mapNotNull { (key, text) -> legacyTone(text)?.let { key.removePrefix("scene_") to it } }
            .toMap(),
        wake = wake?.let { WakeData(it[0], it[1], it[2] == 1) },
        sleepAt = values["sleep_at"]?.toLongOrNull() ?: 0,
        group = group?.let { GroupState(it[0], it[1], it[2]) },
    )
}

private fun legacyTone(text: String): Tone? {
    val parts = text.split(",")
    val n = parts.drop(1).map { it.toIntOrNull() ?: return null }
    return when {
        parts[0] == "c" && n.size == 3 -> Tone.Rgb(n[0], n[1], n[2])
        parts[0] == "w" && n.size == 2 -> Tone.White(n[0], n[1])
        else -> null
    }
}
