package com.sola.lights.ui.screens

import com.sola.lights.data.feel
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.border
import com.sola.lights.data.BulbConfig
import com.sola.lights.data.byRoom
import com.sola.lights.data.zones
import com.sola.lights.data.showZones
import com.sola.lights.data.isIn
import androidx.compose.runtime.saveable.rememberSaveable
import com.sola.lights.data.dayPeriod
import androidx.compose.ui.graphics.lerp
import com.sola.lights.ui.theme.intensity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sola.lights.data.inOrder
import com.sola.lights.data.moved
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
    onGroupPower: (List<String>, Boolean) -> Unit,
    onAdd: () -> Unit,
    onConfig: () -> Unit,
    onApplyMode: (Mode) -> Unit,
    onEditMode: (String?) -> Unit,
    onReorderBulbs: (List<String>) -> Unit,
    onReorderModes: (List<String>) -> Unit,
    onZone: (String?) -> Unit,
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
    val grids = HomeTab.entries.map { rememberLazyGridState() }
    val grid = grids[tab.ordinal]
    var chosenZone by rememberSaveable { mutableStateOf<String?>(null) }
    val configs = state.bulbs.map { it.config }
    // Si la habitación elegida desaparece, se vuelve a "Todo".
    val zone = chosenZone?.takeIf { showZones(configs) && it in zones(configs) }
    val reorder = rememberReorder(grid)
    LaunchedEffect(zone) { onZone(zone) }

    // Mientras se arrastra, y hasta que quede guardado, manda el orden de la pantalla.
    var order by remember { mutableStateOf<List<String>?>(null) }
    val keys = state.bulbs.map { bulbKey(it.config) } + state.modes.map { "mode:${it.id}" }
    val bulbs = order?.let { o -> state.bulbs.inOrder(o) { bulbKey(it.config) } } ?: state.bulbs
    val modes = order?.let { o -> state.modes.inOrder(o) { "mode:${it.id}" } } ?: state.modes
    LaunchedEffect(keys, reorder.dragging) {
        if (reorder.dragging == null) order = null
    }

    LazyVerticalGrid(
        GridCells.Fixed(2),
        Modifier.fillMaxSize().reorderable(
            reorder,
            grid,
            onMove = { key, over ->
                val now = order ?: keys
                order = now.moved(now.indexOf(key), now.indexOf(over) - now.indexOf(key))
            },
            onDrop = {
                order?.let { saved ->
                    if (tab == HomeTab.LIGHTS) {
                        onReorderBulbs(saved.filter { it.startsWith("bulb") }.map { it.substringAfter(':') })
                    } else {
                        onReorderModes(saved.filter { it.startsWith("mode:") }.map { it.removePrefix("mode:") })
                    }
                }
            },
        ),
        state = grid,
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        fun whole(key: String, content: @Composable () -> Unit) =
            item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

        whole("header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(56)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("Sola", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    // Un saludo con el tono de la luz que toca, aclarado para que se lea.
                    val tone = state.modes.find { it.id == suggested }?.light(hour)
                    val soft = MaterialTheme.colorScheme.onSurfaceVariant
                    Text(
                        dayPeriod(hour).greeting,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ambientColor(
                            tone?.let { lerp(it.uiColor(), MaterialTheme.colorScheme.onSurface, 0.35f) } ?: soft,
                        ),
                    )
                }
                IconButton(onClick = onConfig) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Configuración")
                }
                // El + crea lo que se esté viendo. Sin bombillos, el único camino está abajo.
                val modes = tab == HomeTab.MODES
                if (state.bulbs.isNotEmpty()) {
                    FilledTonalIconButton(onClick = { if (modes) onEditMode(null) else onAdd() }) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = if (modes) "Nuevo modo" else "Agregar bombillo",
                        )
                    }
                }
            }
        }
        if (state.loaded && state.bulbs.isEmpty()) {
            whole("empty") { EmptyHome(onAdd) }
        } else if (tab == HomeTab.MODES) {
            whole("night") { night() }
            modeCards(modes, active, suggested, reorder, onApplyMode, onEditMode)
        } else {
            whole("day") { DayBar(hour, state.modes) }
            // Si ya está puesto no se sugiere: sería ruido.
            state.modes.find { it.id == suggested && it.id != active }?.let { mode ->
                whole("suggestion") { SuggestionCard(mode) { onApplyMode(mode) } }
            }
            if (showZones(configs)) {
                whole("zones") { ZoneChips(zones(configs), zone) { chosenZone = it } }
            }
            val rooms = byRoom(bulbs) { it.config }.filter { zone == null || it.name == zone }
            val grouped = rooms.any { it.name != null }
            // Con una sola sección, su propio botón ya apaga todo.
            if (rooms.size > 1 || (!grouped && bulbs.size > 1)) {
                whole("all") {
                    GroupCard("Todas las luces", state.bulbs, { onOpen(null) }) { onPower(null, it) }
                }
            }
            rooms.forEach { room ->
                if (grouped) {
                    // Sin ':' en la clave: los encabezados no se arrastran.
                    whole("room-${room.name.orEmpty().replace(":", "")}") {
                        RoomHeader(room.name ?: "Sin habitación", room.items) { on ->
                            onGroupPower(room.items.map { it.config.mac }, on)
                        }
                    }
                }
                items(room.items, key = { bulbKey(it.config) }, span = { GridItemSpan(maxLineSpan) }) { bulb ->
                    val key = bulbKey(bulb.config)
                    val placement = if (reorder.dragging == key) Modifier else Modifier.animateItem()
                    Box(placement.then(reorder.item(key))) {
                        BulbCard(bulb, onOpen = { onOpen(bulb.config.mac) }) { onPower(bulb.config.mac, it) }
                    }
                }
            }
        }
    }
}

/** Lleva la habitación: así solo se intercambian bombillos de la misma. */
private fun bulbKey(config: BulbConfig) =
    "bulb/${config.zone.trim().lowercase().replace(":", "")}:${config.mac}"

@Composable
private fun RoomHeader(name: String, bulbs: List<BulbUi>, onPower: (Boolean) -> Unit) {
    val on = bulbs.count { it.isOn }
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Con un solo bombillo basta su interruptor.
        if (bulbs.size > 1) {
            IconButton(onClick = { haptics.toggle(on == 0); onPower(on == 0) }) {
                Icon(
                    Icons.Rounded.PowerSettingsNew,
                    contentDescription = if (on == 0) "Encender $name" else "Apagar $name",
                    tint = if (on == 0) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun GroupCard(
    title: String,
    bulbs: List<BulbUi>,
    onOpen: (() -> Unit)?,
    onPower: (Boolean) -> Unit,
) {
    val on = bulbs.count { it.isOn }
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                "$on de ${bulbs.size} encendidas",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalIconButton(onClick = { haptics.toggle(on == 0); onPower(on == 0) }) {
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
    // Apagada, recuerda con qué luz va a volver: el bombillo la sigue informando.
    val memory = bulb.light?.takeIf { !bulb.isOn }?.let { it to it.uiColor() }
    Row(
        Modifier.fillMaxWidth()
            .alpha(if (bulb.connection == ConnectionState.DISCONNECTED) 0.6f else 1f)
            .clip(RoundedCornerShape(24.dp))
            .background(surface)
            .background(Brush.horizontalGradient(listOf(glow, surface.copy(alpha = 0f))))
            .then(
                if (bulb.isOn) Modifier
                else Modifier.border(
                    1.dp,
                    memory?.second?.copy(alpha = 0.3f) ?: MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(24.dp),
                ),
            )
            .clickable(onClick = onOpen)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.halo(color, strength * 1.3f)) { BulbIcon(bulb, color) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                bulb.config.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                memory?.let { (light, dot) ->
                    Box(
                        Modifier.size(6.dp)
                            .background(dot, CircleShape)
                            .semantics { contentDescription = "Encenderá ${feel(light).lowercase()}" },
                    )
                }
                Text(
                    bulbSummary(bulb),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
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
