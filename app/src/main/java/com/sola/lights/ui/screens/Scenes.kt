package com.sola.lights.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import com.sola.lights.scenes.WakePlan
import java.time.LocalTime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.sola.lights.scenes.LightScene
import com.sola.lights.ui.UiState
import com.sola.lights.ui.theme.uiColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Escenas y apagado nocturno, para todo el grupo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SceneRow(
    state: UiState,
    onScene: (LightScene) -> Unit,
    onRedefine: (LightScene) -> Unit,
    onDimNow: () -> Unit,
    onSleep: (Int) -> Unit,
    onCancelSleep: () -> Unit,
    onWake: (WakePlan?) -> Unit,
    onModes: () -> Unit,
) {
    val haptics = rememberHaptics()
    var redefining by remember { mutableStateOf<LightScene?>(null) }
    var night by remember { mutableStateOf(false) }
    var waking by remember { mutableStateOf(false) }

    if (waking) WakeDialog(state.wake, onSave = onWake, onDismiss = { waking = false })

    redefining?.let { scene ->
        AlertDialog(
            onDismissRequest = { redefining = null },
            title = { Text("Escena ${scene.label}") },
            text = { Text("¿Reemplazarla por la luz que tienes puesta ahora?") },
            confirmButton = {
                TextButton(onClick = { onRedefine(scene); redefining = null }) { Text("Reemplazar") }
            },
            dismissButton = { TextButton(onClick = { redefining = null }) { Text("Cancelar") } },
        )
    }
    if (night) {
        fun choose(action: () -> Unit) {
            haptics.click()
            action()
            night = false
        }
        AlertDialog(
            onDismissRequest = { night = false },
            title = { Text("Buenas noches") },
            text = {
                Column {
                    TextButton(onClick = { choose(onDimNow) }) { Text("Dejar al mínimo, en cálido") }
                    TextButton(onClick = { choose { onSleep(15) } }) { Text("Apagar en 15 minutos") }
                    TextButton(onClick = { choose { onSleep(30) } }) { Text("Apagar en 30 minutos") }
                    if (state.sleepAt > System.currentTimeMillis()) {
                        TextButton(onClick = { choose(onCancelSleep) }) { Text("Cancelar el temporizador") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { night = false }) { Text("Cerrar") } },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LightScene.entries.forEach { scene ->
                val tone = state.scenes[scene] ?: scene.default
                Chip(
                    scene.label,
                    onClick = { haptics.click(); onScene(scene) },
                    onLongClick = { redefining = scene },
                ) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(tone.uiColor()))
                }
            }
            Chip(
                state.wake?.let { "Despertar ${it.time.format(CLOCK)}" } ?: "Despertar",
                onClick = { waking = true },
            ) {
                Icon(Icons.Rounded.WbTwilight, contentDescription = null, Modifier.size(16.dp))
            }
            Chip("Dormir", onClick = { night = true }) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, Modifier.size(16.dp))
            }
        }
        if (state.sleepAt > System.currentTimeMillis()) {
            val time = Instant.ofEpochMilli(state.sleepAt).atZone(ZoneId.systemDefault())
                .format(CLOCK)
            Text("Se apaga a las $time", style = MaterialTheme.typography.labelMedium)
        }
        if (state.offerModes) {
            TextButton(onClick = onModes) { Text("Usar estas escenas en los Modos de Android") }
        }
    }
}

private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WakeDialog(current: WakePlan?, onSave: (WakePlan?) -> Unit, onDismiss: () -> Unit) {
    val time = rememberTimePickerState(
        initialHour = current?.time?.hour ?: 6,
        initialMinute = current?.time?.minute ?: 30,
        is24Hour = false,
    )
    var weekdays by remember { mutableStateOf(current?.weekdaysOnly ?: true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Despertar con luz") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("La luz sube durante los 30 minutos anteriores a esta hora.")
                TimeInput(time)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(weekdays, { weekdays = it })
                    Text("Solo de lunes a viernes")
                }
                if (current != null) {
                    TextButton(onClick = { onSave(null); onDismiss() }) { Text("Desactivar") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(WakePlan(LocalTime.of(time.hour, time.minute), weekdays))
                onDismiss()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chip(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    icon: @Composable () -> Unit,
) {
    Row(
        Modifier.clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icon()
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}
