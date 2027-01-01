package com.sola.lights.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Lo que el usuario quiere ver en la luz: un color o un blanco. */
@Serializable
sealed interface Tone {
    @Serializable
    @SerialName("color")
    data class Rgb(val r: Int, val g: Int, val b: Int) : Tone

    /** @param warmth 0 = frío, 100 = cálido. @param brightness 1..100 */
    @Serializable
    @SerialName("white")
    data class White(val warmth: Int, val brightness: Int) : Tone

    /** Vela: el bombillo oscila solo entre dos ámbares, sin que el teléfono haga nada. */
    @Serializable
    @SerialName("candle")
    data object Candle : Tone
}
