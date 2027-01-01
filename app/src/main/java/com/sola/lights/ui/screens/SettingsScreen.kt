package com.sola.lights.ui.screens

import com.sola.lights.data.isIn
import com.sola.lights.data.ROOMS
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.sola.lights.data.zones
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.sola.lights.transport.TransportMode
import com.sola.lights.ui.MainViewModel
import com.sola.lights.ui.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: UiState,
    viewModel: MainViewModel,
    mac: String,
    onBack: () -> Unit,
    onWifi: () -> Unit,
    onDeleted: () -> Unit,
) {
    val config = state.bulbs.find { it.config.mac == mac }?.config ?: return
    var name by rememberSaveable(mac) { mutableStateOf(config.name) }
    var ip by rememberSaveable(mac, config.ip) { mutableStateOf(config.ip) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmReset) {
        Confirm(
            "¿Sacarlo del Wi-Fi?",
            "Se borra la clave que guarda. Mientras esté fuera emitirá una red abierta: " +
                "vuelve a conectarlo o desenchúfalo.",
            "Sacar",
            onConfirm = { viewModel.resetWifi(mac) },
            onDismiss = { confirmReset = false },
        )
    }
    if (confirmDelete) {
        Confirm(
            "¿Borrar ${config.name}?",
            "Solo se quita de Sola. El bombillo no se restablece ni sale del Wi-Fi.",
            "Borrar",
            onConfirm = { viewModel.remove(mac); onDeleted() },
            onDismiss = { confirmDelete = false },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow("Ajustes", onBack)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                name,
                {
                    name = it
                    if (it.isNotBlank()) viewModel.save(config.copy(name = it.trim()))
                },
                Modifier.fillMaxWidth(),
                label = { Text("Nombre") },
                singleLine = true,
            )
            Text("Habitación", style = MaterialTheme.typography.labelLarge)
            // Se elige tocando; tocar la marcada la quita.
            val custom = zones(state.bulbs.map { it.config }).filterNot { used ->
                ROOMS.any { it.equals(used, ignoreCase = true) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (ROOMS + custom).forEach { room ->
                    val selected = config.isIn(room)
                    FilterChip(
                        selected,
                        onClick = { viewModel.save(config.copy(zone = if (selected) "" else room)) },
                        label = { Text(room) },
                    )
                }
            }

            val setup = state.setup?.takeIf { it.mac == mac }
            if (setup != null) {
                Text(setup.message)
                if (setup.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (setup.canForce && !setup.busy) {
                    TextButton(onClick = { viewModel.resetWifi(mac, force = true) }) {
                        Text("Sacar sin borrar la clave")
                    }
                }
            }
            if (config.ip.isBlank()) {
                ListItem(
                    headlineContent = { Text("Conectar al Wi-Fi") },
                    supportingContent = { Text("Para controlarlo con más alcance") },
                    leadingContent = { Icon(Icons.Rounded.Wifi, contentDescription = null) },
                    modifier = Modifier.clickable(onClick = onWifi),
                )
            } else {
                ListItem(
                    headlineContent = { Text("Sacar del Wi-Fi") },
                    supportingContent = { Text("Ya está vinculado a tu red") },
                    leadingContent = { Icon(Icons.Rounded.WifiOff, contentDescription = null) },
                    modifier = Modifier.clickable { confirmReset = true },
                )
            }
            ListItem(
                headlineContent = { Text("Borrar bombillo", color = MaterialTheme.colorScheme.error) },
                leadingContent = {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                modifier = Modifier.clickable { confirmDelete = true },
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Diagnóstico") },
                supportingContent = { Text("Conexión, IP y consola") },
                trailingContent = {
                    Icon(
                        if (advanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                    )
                },
                modifier = Modifier.clickable { advanced = !advanced },
            )
            if (advanced) {
                Text("Conexión", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransportMode.entries.forEach {
                        FilterChip(config.mode == it, { viewModel.save(config.copy(mode = it)) }, { Text(it.label) })
                    }
                }
                OutlinedTextField(
                    ip,
                    { ip = it },
                    Modifier.fillMaxWidth(),
                    label = { Text("IP local (se detecta sola)") },
                    singleLine = true,
                )
                if (ip.trim() != config.ip) {
                    TextButton(onClick = { viewModel.save(config.copy(ip = ip.trim())) }) { Text("Guardar IP") }
                }
                Text("Dirección Bluetooth: $mac", style = MaterialTheme.typography.bodySmall)
                Row {
                    Text("Consola", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = viewModel::clearLog) { Text("Limpiar") }
                }
                SelectionContainer {
                    Column {
                        state.log.takeLast(30).asReversed().forEach {
                            Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
