package com.sola.lights.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sola.lights.protocol.Tone
import com.sola.lights.scenes.LightScene
import com.sola.lights.scenes.WakePlan
import com.sola.lights.transport.GroupState
import com.sola.lights.transport.TransportMode
import java.time.LocalTime
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

data class BulbConfig(
    val mac: String,
    val name: String,
    val ip: String = "",
    val mode: TransportMode = TransportMode.AUTO,
)

private val Context.dataStore by preferencesDataStore("bulbs")

private val DEFAULT_FAVORITES = listOf(
    Tone.White(100, 100),
    Tone.White(0, 100),
    Tone.Rgb(255, 120, 40),
    Tone.Rgb(255, 40, 90),
    Tone.Rgb(120, 60, 255),
    Tone.Rgb(0, 190, 255),
)

class BulbRepository(private val context: Context) {
    private val key = stringPreferencesKey("bulbs")

    val bulbs = context.dataStore.data.map { it.read() }

    private val favoritesKey = stringPreferencesKey("favorites")

    val favorites = context.dataStore.data.map { prefs ->
        prefs[favoritesKey]?.split(";")?.mapNotNull(::decodeTone) ?: DEFAULT_FAVORITES
    }

    suspend fun saveFavorites(tones: List<Tone>) {
        context.dataStore.edit { it[favoritesKey] = tones.joinToString(";", transform = ::encodeTone) }
    }

    private fun encodeTone(tone: Tone) = when (tone) {
        is Tone.Rgb -> "c,${tone.r},${tone.g},${tone.b}"
        is Tone.White -> "w,${tone.warmth},${tone.brightness}"
    }

    private fun decodeTone(text: String): Tone? {
        val parts = text.split(",")
        val n = parts.drop(1).map { it.toIntOrNull() ?: return null }
        return when {
            parts[0] == "c" && n.size == 3 -> Tone.Rgb(n[0], n[1], n[2])
            parts[0] == "w" && n.size == 2 -> Tone.White(n[0], n[1])
            else -> null
        }
    }

    private val groupKey = stringPreferencesKey("group")

    /** Último estado conocido del grupo, para el widget. */
    val group = context.dataStore.data.map { prefs ->
        val n = prefs[groupKey]?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (n?.size == 3) GroupState(n[0], n[1], n[2]) else null
    }

    suspend fun saveGroup(state: GroupState) {
        context.dataStore.edit { it[groupKey] = "${state.total},${state.reachable},${state.on}" }
    }

    /** El tono de cada escena: el guardado o el de fábrica. */
    val scenes = context.dataStore.data.map { prefs ->
        LightScene.entries.associateWith { scene ->
            prefs[sceneKey(scene)]?.let(::decodeTone) ?: scene.default
        }
    }

    suspend fun saveScene(scene: LightScene, tone: Tone) {
        context.dataStore.edit { it[sceneKey(scene)] = encodeTone(tone) }
    }

    private fun sceneKey(scene: LightScene) = stringPreferencesKey("scene_${scene.name}")

    private val sleepKey = stringPreferencesKey("sleep_at")

    /** Cuándo se apagará todo (milisegundos), o 0 si no hay temporizador. */
    val sleepAt = context.dataStore.data.map { it[sleepKey]?.toLongOrNull() ?: 0L }

    suspend fun saveSleepAt(at: Long) {
        context.dataStore.edit { it[sleepKey] = at.toString() }
    }

    private val wakeKey = stringPreferencesKey("wake")

    /** El amanecer programado, o null si está apagado. */
    val wake = context.dataStore.data.map { prefs ->
        val parts = prefs[wakeKey]?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (parts?.size == 3) WakePlan(LocalTime.of(parts[0], parts[1]), parts[2] == 1) else null
    }

    suspend fun saveWake(plan: WakePlan?) {
        context.dataStore.edit {
            if (plan == null) it.remove(wakeKey)
            else it[wakeKey] = "${plan.time.hour},${plan.time.minute},${if (plan.weekdaysOnly) 1 else 0}"
        }
    }

    suspend fun add(mac: String) = update { list ->
        if (list.any { it.mac == mac }) list
        else list + BulbConfig(mac, "Bombillo ${list.size + 1}")
    }

    suspend fun save(bulb: BulbConfig) = update { list ->
        list.map { if (it.mac == bulb.mac) bulb else it }
    }

    suspend fun remove(mac: String) = update { list -> list.filterNot { it.mac == mac } }

    private suspend fun update(change: (List<BulbConfig>) -> List<BulbConfig>) {
        context.dataStore.edit { prefs ->
            val array = JSONArray()
            change(prefs.read()).forEach {
                array.put(
                    JSONObject().put("mac", it.mac).put("name", it.name).put("ip", it.ip)
                        .put("mode", it.mode.name),
                )
            }
            prefs[key] = array.toString()
        }
    }

    private fun Preferences.read(): List<BulbConfig> {
        val json = this[key] ?: return listOf(BulbConfig("08:65:F0:25:56:13", "Bombillo 1"))
        val array = JSONArray(json)
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            val mode = TransportMode.entries.find { it.name == o.optString("mode") }
            BulbConfig(
                o.getString("mac"),
                o.getString("name"),
                o.optString("ip"),
                mode ?: TransportMode.AUTO,
            )
        }
    }
}
