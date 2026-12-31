package com.sola.lights.ui.screens

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Vibraciones de la app. Usan las del sistema: no piden permiso y respetan el
 * ajuste de vibración al tocar del teléfono.
 */
class Haptics(private val view: View) {
    /** Corta y seca: encender, apagar o aplicar una escena. */
    fun click() {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    /** Suave: al llegar al tope de un control. */
    fun limit() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
