package com.sola.lights.scenes

import com.sola.lights.R

/** Iconos propios para los modos (ver tools/mode_icons.py). */
object ModeIcons {
    val all: Map<String, Int> = linkedMapOf(
        "sun" to R.drawable.mode_sun,
        "book" to R.drawable.mode_book,
        "sunset" to R.drawable.mode_sunset,
        "moon" to R.drawable.mode_moon,
        "steps" to R.drawable.mode_steps,
        "clapper" to R.drawable.mode_clapper,
        "candle" to R.drawable.mode_candle,
        "coffee" to R.drawable.mode_coffee,
        "lamp" to R.drawable.mode_lamp,
        "heart" to R.drawable.mode_heart,
        "music" to R.drawable.mode_music,
        "leaf" to R.drawable.mode_leaf,
        "game" to R.drawable.mode_game,
        "dumbbell" to R.drawable.mode_dumbbell,
        "food" to R.drawable.mode_food,
    )

    fun drawable(key: String): Int = all[key] ?: R.drawable.mode_lamp
}
