package com.sola.lights.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.sola.lights.ui.MainViewModel
import com.sola.lights.ui.UiState

/**
 * Asistente: 1 buscar y elegir, 2 nombre, 3 Wi-Fi.
 * Con [wifiFor] entra directo al paso 3 de un bombillo ya guardado.
 */
@Composable
fun AddBulbScreen(state: UiState, viewModel: MainViewModel, wifiFor: String?, onClose: () -> Unit) {
    var mac by rememberSaveable { mutableStateOf(wifiFor) }
    var name by rememberSaveable { mutableStateOf("") }
    var saved by rememberSaveable { mutableStateOf(wifiFor != null) }
    var saving by rememberSaveable { mutableStateOf(false) }
    val bulb = state.bulbs.find { it.config.mac == mac }
    val onWifi = bulb?.config?.ip?.isNotBlank() == true
    val step = when {
        mac == null -> 1
        !saved -> 2
        else -> 3
    }

    LaunchedEffect(step) {
        if (step == 1) viewModel.startScan() else viewModel.stopScan()
        if (step == 3 && !onWifi && state.setup?.mac != mac) mac?.let(viewModel::openSetup)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow(if (wifiFor == null) "Agregar bombillo" else "Conectar al Wi-Fi", onClose)
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (wifiFor == null) {
                LinearProgressIndicator(progress = { step / 3f }, Modifier.fillMaxWidth())
            }
            when (step) {
                1 -> {
                    Radar(state.scanning)
                    Text(
                        when {
                            state.found.isNotEmpty() -> "Toca la tuya"
                            state.scanning -> "Buscando tu luz…"
                            else -> "No encontré luces nuevas"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "Déjala enchufada y cierra otras apps que la estén usando.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.found.forEachIndexed { index, found ->
                        key(found.mac) {
                            FoundCard(
                                title = if (state.found.size > 1) "Luz ${index + 1}" else "Luz encontrada",
                                blinking = state.identifying == found.mac,
                                busy = state.identifying != null,
                                onIdentify = { viewModel.identify(found.mac) },
                                onUse = { viewModel.stopIdentify { mac = found.mac } },
                            )
                        }
                    }
                    if (!state.scanning) {
                        TextButton(onClick = viewModel::startScan) { Text("Buscar otra vez") }
                    }
                }
                2 -> {
                    Text("¿Dónde está?", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        name,
                        { name = it },
                        Modifier.fillMaxWidth(),
                        label = { Text("Nombre, por ejemplo Sala") },
                        singleLine = true,
                    )
                    Button(
                        onClick = {
                            saving = true
                            mac?.let { viewModel.add(it, name) { saved = true } }
                        },
                        Modifier.fillMaxWidth(),
                        enabled = !saving,
                    ) { Text(if (saving) "Guardando…" else "Continuar") }
                }
                else -> {
                    val setup = state.setup
                    if (setup != null && setup.mac == mac) {
                        WifiStep(setup, viewModel::joinWifi, viewModel::forgetWifi, onRetry = { mac?.let(viewModel::openSetup) }, onClose)
                    } else if (onWifi) {
                        Text("Ya está en tu Wi-Fi", style = MaterialTheme.typography.titleLarge)
                        Button(onClick = onClose, Modifier.fillMaxWidth()) { Text("Terminar") }
                    }
                    if (setup?.done != true && !onWifi && wifiFor == null) {
                        TextButton(onClick = onClose) { Text("Omitir y usar solo Bluetooth") }
                    }
                }
            }
        }
    }
}

@Composable
private fun FoundCard(
    title: String,
    blinking: Boolean,
    busy: Boolean,
    onIdentify: () -> Unit,
    onUse: () -> Unit,
) {
    val haptics = rememberHaptics()
    // Cada luz encontrada aparece creciendo.
    val scale = remember { Animatable(0.8f) }
    LaunchedEffect(Unit) { scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
    Column(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { haptics.click(); onIdentify() }, Modifier.weight(1f), enabled = !busy) {
                Text(if (blinking) "Parpadeando…" else "Identificar")
            }
            Button(onClick = { haptics.pin(); onUse() }, Modifier.weight(1f)) { Text("Usar esta") }
        }
    }
}
