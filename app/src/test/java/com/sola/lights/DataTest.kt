package com.sola.lights

import com.sola.lights.data.Backup
import com.sola.lights.data.BulbConfig
import com.sola.lights.data.DEFAULT_MODES
import com.sola.lights.data.Mode
import com.sola.lights.data.toSchema2
import com.sola.lights.data.DEFAULT_FAVORITES
import com.sola.lights.data.SolaData
import com.sola.lights.data.SolaJson
import com.sola.lights.data.WakeData
import com.sola.lights.data.fromLegacy
import com.sola.lights.protocol.Tone
import com.sola.lights.transport.TransportMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DataTest {
    private val data = SolaData(
        schema = 2,
        bulbs = listOf(BulbConfig("AA:BB:CC:DD:EE:01", "Sala", "192.168.1.5", TransportMode.BLE)),
        favorites = listOf(Tone.Rgb(1, 2, 3)),
        modes = listOf(Mode("NIGHT", "Noche", "moon", Tone.White(100, 3)), Mode("x", "Siesta", "leaf")),
        wake = WakeData(6, 30, true),
    )

    @Test fun migratesTheOldFormat() {
        val old = mapOf(
            "bulbs" to """[{"mac":"AA:BB:CC:DD:EE:01","name":"Sala","ip":"192.168.1.5","mode":"BLE"}]""",
            "favorites" to "c,1,2,3",
            "scene_NIGHT" to "w,100,3",
            "wake" to "6,30,1",
        )
        val migrated = fromLegacy(old).toSchema2()
        assertEquals(data.bulbs, migrated.bulbs)
        assertEquals(data.favorites, migrated.favorites)
        assertEquals(data.wake, migrated.wake)
        assertEquals(DEFAULT_MODES.size, migrated.modes.size)
        assertEquals(Tone.White(100, 3), migrated.modes.single { it.id == "NIGHT" }.tone)
    }

    @Test fun migrationKeepsDefaultsAndEmptyLists() {
        assertEquals(DEFAULT_FAVORITES, fromLegacy(emptyMap()).favorites)
        assertEquals(emptyList<Tone>(), fromLegacy(mapOf("favorites" to "")).favorites)
        assertEquals(emptyList<BulbConfig>(), fromLegacy(mapOf("bulbs" to "[]")).bulbs)
    }

    @Test fun readsVersionOneBackups() {
        val old = """{"app":"sola","version":1,"bulbs":[],"scenes":{"CINEMA":{"type":"color","r":1,"g":2,"b":3}}}"""
        val modes = Backup.decode(old).applyTo(data).modes
        assertEquals(Tone.Rgb(1, 2, 3), modes.single { it.id == "CINEMA" }.tone)
        assertEquals(DEFAULT_MODES.size, modes.size)
    }

    @Test fun backupRoundTrip() =
        assertEquals(data, Backup.decode(Backup.of(data).encode()).applyTo(SolaData(schema = 2)))

    @Test fun toleratesFieldsAndValuesFromOtherVersions() {
        val json = """{"schema":1,"nuevo":true,"bulbs":[{"mac":"a","name":"b","mode":"ZIGBEE"}]}"""
        val read = SolaJson.decodeFromString(SolaData.serializer(), json)
        assertEquals(TransportMode.AUTO, read.bulbs.single().mode)
    }

    @Test fun rejectsBadBackups() {
        val good = Backup.of(data).encode()
        listOf(
            "hola",
            "{}",
            good.replace("AA:BB:CC:DD:EE:01", "nada"),
            good.replace("192.168.1.5", "ejemplo.com"),
            good.replace("\"hour\": 6", "\"hour\": 30"),
            good.replace("\"Siesta\"", "\"\""),
            good.replace("\"brightness\": 3", "\"brightness\": 900"),
        ).forEach { text ->
            assertThrows(IllegalArgumentException::class.java) { Backup.decode(text) }
        }
    }
}
