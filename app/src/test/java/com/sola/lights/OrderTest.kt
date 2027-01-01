package com.sola.lights

import com.sola.lights.data.inOrder
import com.sola.lights.data.moved
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderTest {
    private val list = listOf("a", "b", "c")

    @Test fun movesUpAndDown() {
        assertEquals(listOf("b", "a", "c"), list.moved(1, -1))
        assertEquals(listOf("a", "c", "b"), list.moved(1, 1))
    }

    @Test fun staysInsideTheList() {
        assertEquals(list, list.moved(0, -1))
        assertEquals(list, list.moved(2, 1))
        assertEquals(list, list.moved(-1, 1))
    }

    @Test fun appliesASavedOrder() {
        assertEquals(listOf("c", "a", "b"), list.inOrder(listOf("c", "a", "b")) { it })
        assertEquals(listOf("b", "a", "c"), list.inOrder(listOf("b")) { it })
    }
}
