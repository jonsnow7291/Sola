package com.sola.lights

import com.sola.lights.data.byRoom
import com.sola.lights.data.BulbConfig
import com.sola.lights.data.showZones
import com.sola.lights.data.zones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZonesTest {
    private fun bulbs(vararg zone: String) = zone.mapIndexed { i, z -> BulbConfig("$i", "b$i", zone = z) }

    @Test fun listsEachRoomOnce() =
        assertEquals(listOf("Sala", "Cuarto"), zones(bulbs("Sala", "", " sala ", "Cuarto")))

    @Test fun filtersOnlyWhenThereIsSomethingToSeparate() {
        assertFalse(showZones(bulbs("", "")))
        assertFalse(showZones(bulbs("Sala", "sala")))
        assertTrue(showZones(bulbs("Sala", "")))
        assertTrue(showZones(bulbs("Sala", "Cuarto")))
    }

    @Test fun groupsByRoomWithTheUnassignedLast() {
        val rooms = byRoom(bulbs("", "Cuarto", "Sala", "sala")) { it }
        assertEquals(listOf("Sala", "Cuarto", null), rooms.map { it.name })
        assertEquals(listOf("b2", "b3"), rooms.first().items.map { it.name })
    }
}
