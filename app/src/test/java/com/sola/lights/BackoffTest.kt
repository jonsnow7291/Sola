package com.sola.lights

import com.sola.lights.transport.withBackoff
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackoffTest {
    @Test fun succeedsAfterFailures() = runBlocking {
        var calls = 0
        assertTrue(withBackoff(firstDelayMs = 1) { ++calls == 3 })
        assertEquals(3, calls)
    }

    @Test fun givesUpAfterTheLastAttempt() = runBlocking {
        var calls = 0
        assertFalse(withBackoff(firstDelayMs = 1) { calls++; false })
        assertEquals(3, calls)
    }

    @Test fun stopsWhenNoLongerWanted() = runBlocking {
        var calls = 0
        assertFalse(withBackoff(firstDelayMs = 1, shouldRetry = { false }) { calls++; false })
        assertEquals(1, calls)
    }
}
