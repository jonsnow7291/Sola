package com.sola.lights.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sola.lights.transport.TransportMode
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

class BulbRepository(private val context: Context) {
    private val key = stringPreferencesKey("bulbs")

    val bulbs = context.dataStore.data.map { it.read() }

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
