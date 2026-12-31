package com.sola.lights.protocol

/** Lo que el usuario quiere ver en la luz: un color o un blanco. */
sealed interface Tone {
    data class Rgb(val r: Int, val g: Int, val b: Int) : Tone

    /** @param warmth 0 = frío, 100 = cálido. @param brightness 1..100 */
    data class White(val warmth: Int, val brightness: Int) : Tone

    fun payload(): ByteArray = when (this) {
        is Rgb -> ZenggePacketBuilder.color(r, g, b)
        is White -> ZenggePacketBuilder.white(warmth, brightness)
    }

    /** El estado que tendrá el bombillo al aplicarlo. */
    fun toState(): BulbState = when (this) {
        is Rgb -> BulbState(true, r, g, b, 0, 0)
        is White -> payload().let {
            BulbState(true, 0, 0, 0, it[4].toInt() and 0xFF, it[5].toInt() and 0xFF)
        }
    }
}
