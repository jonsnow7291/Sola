package com.sola.lights.ui.screens

import android.os.Build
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
    /** Interruptor: un golpe al encender y otro, distinto, al apagar. */
    fun toggle(on: Boolean) {
        perform(
            when {
                Build.VERSION.SDK_INT < 34 -> HapticFeedbackConstants.CONTEXT_CLICK
                on -> HapticFeedbackConstants.TOGGLE_ON
                else -> HapticFeedbackConstants.TOGGLE_OFF
            },
        )
    }

    /** Corta y seca: aplicar un modo o una opción. */
    fun click() = perform(HapticFeedbackConstants.CONTEXT_CLICK)

    /** Fijar algo: guardar un favorito o un modo. */
    fun pin() = perform(HapticFeedbackConstants.CONFIRM)

    /** Al levantar una tarjeta para moverla. */
    fun grab() = perform(HapticFeedbackConstants.LONG_PRESS)

    /** Muesca al pasar por una marca de la barra. */
    fun mark() = perform(
        if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK
        else HapticFeedbackConstants.CLOCK_TICK,
    )

    /** Pulso mínimo: al llegar al tope de un control. */
    fun limit() = perform(HapticFeedbackConstants.CLOCK_TICK)

    private fun perform(effect: Int) {
        view.performHapticFeedback(effect)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
