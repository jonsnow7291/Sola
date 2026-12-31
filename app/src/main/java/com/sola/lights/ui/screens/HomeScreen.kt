package com.sola.lights.ui.screens

import com.sola.lights.ui.theme.intensity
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.sola.lights.data.activeModeId
import com.sola.lights.data.suggestedModeId
import java.time.LocalTime
import kotlinx.coroutines.delay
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

/** Las dos pestañas del inicio. */
enum class HomeTab(val label: String, val icon: ImageVector) {
    LIGHTS("Luces", Icons.Rounded.Lightbulb),
    MODES("Modos", Icons.Rounded.AutoAwesome),
}

/** Cápsula flotante y centrada: ocupa solo lo que necesitan las pestañas. */
@Composable
fun HomeBar(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 4.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
        ) {
            Row(Modifier.padding(6.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) {
                HomeTab.entries.forEach { tab ->
                    val active = tab == selected
                    val tint =
                        if (active) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    Row(
                        Modifier.clip(CircleShape)
                            .background(
                                ambientColor(
                                    if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                                ),
                            )
                            .selectable(active, role = Role.Tab) {
                                if (!active) haptics.click()
                                onSelect(tab)
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(tab.icon, contentDescription = null, tint = tint)
                        Text(tab.label, style = MaterialTheme.typography.labelLarge, color = tint)
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    state: UiState,
    tab: HomeTab,
    onOpen: (String?) -> Unit,
    onPower: (String?, Boolean) -> Unit,
    onAdd: () -> Unit,
    onConfig: () -> Unit,
    onApplyMode: (Mode) -> Unit,
    onEditMode: (String?) -> Unit,
    night: @Composable () -> Unit,
) {
    // La sugerencia cambia con la hora aunque no se toque nada.
    val hour by produceState(LocalTime.now()) {
        while (true) {
            delay(60_000)
            value = LocalTime.now()
        }
    }
    val suggested = suggestedModeId(hour, state.modes)
    val active = activeModeId(state.modes, state.bulbs.filter { it.isOn }.map { it.light }, state.lastMode)
    // Cada pestaña recuerda hasta dónde se había bajado.
    val lists = HomeTab.entries.map { rememberLazyListState() }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = lists[tab.ordinal],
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
                // El + crea lo que se esté viendo.
                val modes = tab == HomeTab.MODES
                FilledTonalIconButton(onClick = { if (modes) onEditMode(null) else onAdd() }) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = if (modes) "Nuevo modo" else "Agregar bombillo",
                    )
                }
            }
        }
        if (state.loaded && state.bulbs.isEmpty()) {
            item { EmptyHome(onAdd) }
        } else if (tab == HomeTab.MODES) {
            item { night() }
            modeCards(state.modes, active, suggested, onApplyMode, onEditMode)
        } else {
            if (state.bulbs.size > 1) {
                item { AllLights(state.bulbs, onOpen, onPower) }
            }
            items(state.bulbs, key = { it.config.mac }) { bulb ->
                BulbCard(bulb, onOpen = { onOpen(bulb.config.mac) }) { onPower(bulb.config.mac, it) }
            }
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
        FilledTonalIconButton(onClick = { haptics.toggle(on == 0); onPower(null, on == 0) }) {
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
    val color = ambientColor(
        if (bulb.isOn) bulb.light.uiColor() else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val strength = ambientAlpha(if (bulb.isOn) 0.10f + 0.30f * bulb.light.intensity() else 0f)
    val glow = color.copy(alpha = strength)
    Row(
        Modifier.fillMaxWidth()
            .alpha(if (bulb.connection == ConnectionState.DISCONNECTED) 0.6f else 1f)
            .clip(RoundedCornerShape(24.dp))
            .background(surface)
            .background(Brush.horizontalGradient(listOf(glow, surface.copy(alpha = 0f))))
            .border(1.5.dp, color.copy(alpha = (strength * 2f).coerceAtMost(0.7f)), RoundedCornerShape(24.dp))
            .clickable(onClick = onOpen)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BulbIcon(bulb, color)
        Text(bulb.config.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(
            checked = bulb.isOn,
            onCheckedChange = { haptics.toggle(it); onPower(it) },
            colors = SwitchDefaults.colors(
                checkedTrackColor = color,
                checkedThumbColor = Color(0xFF1C1924),
                checkedBorderColor = color,
            ),
        )
    }
}
