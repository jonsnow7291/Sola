package com.sola.lights.transport

import kotlinx.coroutines.delay

/**
 * Repite [attempt] hasta que devuelva true, doblando la espera cada vez.
 * [shouldRetry] permite rendirse antes (por ejemplo, si ya se pidió desconectar).
 */
suspend fun withBackoff(
    attempts: Int = 3,
    firstDelayMs: Long = 300,
    shouldRetry: () -> Boolean = { true },
    attempt: suspend () -> Boolean,
): Boolean {
    var wait = firstDelayMs
    repeat(attempts) { index ->
        if (attempt()) return true
        if (index == attempts - 1 || !shouldRetry()) return false
        delay(wait)
        wait *= 2
        if (!shouldRetry()) return false
    }
    return false
}
