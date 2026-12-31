package com.sola.lights.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
                    Text("Enchufa el bombillo y acércalo", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Cierra otras apps que lo estén usando.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.found.forEach { found ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { mac = found.mac }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text("Bombillo encontrado")
                                Text(found.name, style = MaterialTheme.typography.labelMedium)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }
                    if (!state.scanning) {
                        if (state.found.isEmpty()) Text("No encontré bombillos nuevos.")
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
                        WifiStep(setup, viewModel::joinWifi, onRetry = { mac?.let(viewModel::openSetup) }, onClose)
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
