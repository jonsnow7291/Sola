package com.sola.lights.data

import com.sola.lights.protocol.Tone
import com.sola.lights.scenes.LightScene
import java.time.LocalTime
import kotlinx.serialization.Serializable

/**
 * Un modo del usuario. Los de fábrica tienen como id el nombre de su [LightScene]
 * y, mientras [tone] sea null, usan la luz recomendada.
 */
@Serializable
data class Mode(
    val id: String,
    val name: String,
    val icon: String,
    val tone: Tone? = null,
) {
    val builtin: LightScene? get() = LightScene.entries.find { it.name == id }

    fun light(time: LocalTime = LocalTime.now()): Tone =
        tone ?: builtin?.defaultAt(time) ?: Tone.White(warmth = 60, brightness = 70)

    companion object {
        const val MAX = 30
        const val MAX_NAME = 30
    }
}

private fun iconOf(scene: LightScene) = when (scene) {
    LightScene.WORK -> "sun"
    LightScene.READING -> "book"
    LightScene.SUNSET -> "sunset"
    LightScene.NIGHT -> "moon"
    LightScene.NIGHT_VISIT -> "steps"
    LightScene.CINEMA -> "clapper"
    LightScene.CANDLE -> "candle"
}

val DEFAULT_MODES: List<Mode> = LightScene.entries.map { Mode(it.name, it.label, iconOf(it)) }
