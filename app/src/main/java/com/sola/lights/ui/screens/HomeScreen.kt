package com.sola.lights.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sola.lights.data.Mode
import com.sola.lights.transport.ConnectionState
import com.sola.lights.ui.BulbUi
import com.sola.lights.ui.UiState
import com.sola.lights.ui.theme.uiColor

@Composable
fun HomeScreen(
    state: UiState,
    onOpen: (String?) -> Unit,
    onPower: (String?, Boolean) -> Unit,
    onAdd: () -> Unit,
    onConfig: () -> Unit,
    onApplyMode: (Mode) -> Unit,
    onEditMode: (String?) -> Unit,
    night: @Composable () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(56)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("Sola", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Tu luz, a tu manera",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onConfig) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Configuración")
                }
                FilledTonalIconButton(onClick = onAdd) {
                    Icon(Icons.Rounded.Add, contentDescription = "Agregar bombillo")
                }
            }
        }
        if (state.loaded && state.bulbs.isEmpty()) {
            item { EmptyHome(onAdd) }
        }
        if (state.bulbs.isNotEmpty()) {
            item { night() }
        }
        if (state.bulbs.size > 1) {
            item { AllLights(state.bulbs, onOpen, onPower) }
        }
        items(state.bulbs, key = { it.config.mac }) { bulb ->
            BulbCard(bulb, onOpen = { onOpen(bulb.config.mac) }) { onPower(bulb.config.mac, it) }
        }
        if (state.bulbs.isNotEmpty()) {
            modeCards(state.modes, onApplyMode, onEditMode)
        }
    }
}

@Composable
private fun EmptyHome(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Logo(140)
        Text("Aún no hay luces", style = MaterialTheme.typography.titleLarge)
        Text(
            "Enchufa un bombillo y agrégalo.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAdd) { Text("Agregar bombillo") }
    }
}

@Composable
private fun AllLights(bulbs: List<BulbUi>, onOpen: (String?) -> Unit, onPower: (String?, Boolean) -> Unit) {
    val on = bulbs.count { it.isOn }
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { onOpen(null) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text("Todas las luces", style = MaterialTheme.typography.titleMedium)
            Text(
                "$on de ${bulbs.size} encendidas",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalIconButton(onClick = { haptics.click(); onPower(null, on == 0) }) {
            Icon(
                Icons.Rounded.PowerSettingsNew,
                contentDescription = if (on == 0) "Encender todas" else "Apagar todas",
            )
        }
    }
}

@Composable
private fun BulbCard(bulb: BulbUi, onOpen: () -> Unit, onPower: (Boolean) -> Unit) {
    val haptics = rememberHaptics()
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val color = if (bulb.isOn) bulb.light.uiColor() else MaterialTheme.colorScheme.onSurfaceVariant
    val glow = if (bulb.isOn) color.copy(alpha = 0.28f) else surface
    Row(
        Modifier.fillMaxWidth()
            .alpha(if (bulb.connection == ConnectionState.DISCONNECTED) 0.6f else 1f)
            .clip(RoundedCornerShape(24.dp))
            .background(surface)
            .background(Brush.horizontalGradient(listOf(glow, surface.copy(alpha = 0f))))
            .border(1.5.dp, if (bulb.isOn) color.copy(alpha = 0.6f) else surface, RoundedCornerShape(24.dp))
            .clickable(onClick = onOpen)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BulbIcon(bulb, color)
        Text(bulb.config.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(
            checked = bulb.isOn,
            onCheckedChange = { haptics.click(); onPower(it) },
            colors = SwitchDefaults.colors(
                checkedTrackColor = color,
                checkedThumbColor = Color(0xFF1C1924),
                checkedBorderColor = color,
            ),
        )
    }
}
