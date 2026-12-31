package com.sola.lights.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.sola.lights.transport.WifiNetwork
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sola.lights.data.BulbConfig
import com.sola.lights.transport.ConnectionState
import com.sola.lights.transport.TransportMode

@Composable
fun MainScreen(viewModel: MainViewModel, onScan: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<BulbConfig?>(null) }

    Scaffold { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(insets),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Sola", style = MaterialTheme.typography.headlineMedium) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.setAllPower(true) }) { Text("Encender todo") }
                    OutlinedButton(onClick = { viewModel.setAllPower(false) }) { Text("Apagar todo") }
                }
            }
            items(state.bulbs, key = { it.config.mac }) { bulb ->
                BulbCard(bulb, viewModel, onEdit = { editing = bulb.config })
            }
            item {
                OutlinedButton(onClick = onScan, enabled = !state.scanning) {
                    Text(if (state.scanning) "Buscando…" else "Buscar bombillos")
                }
            }
            items(state.found, key = { "found-${it.mac}" }) { found ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${found.name}\n${found.mac}", Modifier.weight(1f))
                    TextButton(onClick = { viewModel.add(found) }) { Text("Agregar") }
                }
            }
            item { LightControls(state.bulbs, viewModel) }
            item { LogConsole(state.log, onClear = viewModel::clearLog) }
        }
    }

    state.setup?.let { WifiSetupDialog(it, viewModel::joinWifi, viewModel::closeSetup) }

    editing?.let { config ->
        EditDialog(
            config = config,
            onDismiss = { editing = null },
            onSave = { viewModel.save(it); editing = null },
            onSetupWifi = { viewModel.openSetup(config.mac); editing = null },
            onReset = { viewModel.resetWifi(config.mac); editing = null },
        )
    }
}

@Composable
private fun BulbCard(bulb: BulbUi, viewModel: MainViewModel, onEdit: () -> Unit) {
    val mac = bulb.config.mac
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Borrar ${bulb.config.name}?") },
            text = { Text("Solo se quita de Sola. El bombillo no se restablece ni sale del Wi-Fi.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.remove(mac) }) {
                    Text("Borrar")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") }
            },
        )
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(bulb.config.name, style = MaterialTheme.typography.titleMedium)
                    Text(mac, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Modo ${bulb.config.mode.label}" +
                            bulb.config.ip.let { if (it.isBlank()) " · sin IP" else " · $it" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = bulb.isOn, onCheckedChange = { viewModel.setPower(mac, it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (bulb.connection) {
                        ConnectionState.CONNECTED ->
                            "Conectado" + (bulb.link?.let { " por ${it.label}" } ?: "")
                        ConnectionState.CONNECTING -> "Conectando…"
                        ConnectionState.DISCONNECTED -> "Desconectado"
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Borrar", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onEdit) { Text("Editar") }
                if (bulb.connection == ConnectionState.DISCONNECTED) {
                    TextButton(onClick = { viewModel.connect(mac) }) { Text("Conectar") }
                } else {
                    TextButton(onClick = { viewModel.disconnect(mac) }) { Text("Desconectar") }
                }
            }
        }
    }
}

@Composable
private fun LightControls(bulbs: List<BulbUi>, viewModel: MainViewModel) {
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    var hue by rememberSaveable { mutableFloatStateOf(0f) }
    var saturation by rememberSaveable { mutableFloatStateOf(1f) }
    var colorLevel by rememberSaveable { mutableFloatStateOf(1f) }
    var warmth by rememberSaveable { mutableFloatStateOf(0.5f) }
    var whiteLevel by rememberSaveable { mutableFloatStateOf(1f) }
    val selected = target?.takeIf { mac -> bulbs.any { it.config.mac == mac } }

    // Al elegir un bombillo, los controles muestran lo que tiene puesto.
    val light = bulbs.find { it.config.mac == selected }?.light
    val connected = bulbs.find { it.config.mac == selected }?.connection
    LaunchedEffect(selected, connected) { selected?.let(viewModel::refresh) }
    LaunchedEffect(selected, light) {
        val state = light ?: return@LaunchedEffect
        val white = state.warmWhite + state.coldWhite
        if (state.r + state.g + state.b > 0) {
            val hsv = FloatArray(3)
            android.graphics.Color.RGBToHSV(state.r, state.g, state.b, hsv)
            hue = hsv[0]
            saturation = hsv[1]
            colorLevel = hsv[2].coerceAtLeast(0.01f)
        } else if (white > 0) {
            warmth = state.warmWhite / white.toFloat()
            whiteLevel = (white / 255f).coerceIn(0.01f, 1f)
        }
    }
    val isWhite = light != null && light.r + light.g + light.b == 0 &&
        light.warmWhite + light.coldWhite > 0
    // En modo blanco la barra muestra el tono del blanco, de frío a cálido.
    val color = if (isWhite) {
        lerp(Color(0xFFD6E4FF), Color(0xFFFFC277), warmth)
    } else {
        Color.hsv(hue, saturation, colorLevel)
    }
    val sendColor = {
        val argb = Color.hsv(hue, saturation, colorLevel).toArgb()
        viewModel.setColor(selected, argb shr 16 and 0xFF, argb shr 8 and 0xFF, argb and 0xFF)
    }
    val sendWhite = {
        viewModel.setWhite(selected, (warmth * 100).toInt(), (whiteLevel * 100).toInt())
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Aplicar a", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected == null, { target = null }, { Text("Todos") })
            bulbs.forEach {
                FilterChip(
                    selected == it.config.mac,
                    { target = it.config.mac },
                    { Text(it.config.name) },
                )
            }
        }

        Text("Color", style = MaterialTheme.typography.titleMedium)
        Box(
            Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(8.dp)).background(color),
        )
        LabeledSlider("Tono", hue, { hue = it }, sendColor, 0f..360f)
        LabeledSlider("Saturación", saturation, { saturation = it }, sendColor)
        LabeledSlider("Brillo", colorLevel, { colorLevel = it }, sendColor, 0.01f..1f)

        Text("Blanco", style = MaterialTheme.typography.titleMedium)
        LabeledSlider("Frío ↔ Cálido", warmth, { warmth = it }, sendWhite)
        LabeledSlider("Brillo", whiteLevel, { whiteLevel = it }, sendWhite, 0.01f..1f)
    }
}

/** Envía al soltar el control, para no saturar el enlace BLE. */
@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Slider(value, onChange, onValueChangeFinished = onDone, valueRange = range)
}

@Composable
private fun LogConsole(lines: List<String>, onClear: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Ocultar consola" else "Consola (${lines.size})")
                }
                if (expanded) TextButton(onClick = onClear) { Text("Limpiar") }
            }
            if (expanded) {
                SelectionContainer {
                    Column {
                        lines.takeLast(30).asReversed().forEach {
                            Text(
                                it,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditDialog(
    config: BulbConfig,
    onDismiss: () -> Unit,
    onSave: (BulbConfig) -> Unit,
    onSetupWifi: () -> Unit,
    onReset: () -> Unit,
) {
    var confirmReset by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(config.name) }
    var ip by remember { mutableStateOf(config.ip) }
    var mode by remember { mutableStateOf(config.mode) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(config.mac) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(ip, { ip = it }, label = { Text("IP local (se detecta sola)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransportMode.entries.forEach {
                        FilterChip(mode == it, { mode = it }, { Text(it.label) })
                    }
                }
                if (config.ip.isBlank()) {
                    TextButton(onClick = onSetupWifi) { Text("Vincular al Wi-Fi") }
                } else {
                    Text("Ya está vinculado al Wi-Fi.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { if (confirmReset) onReset() else confirmReset = true }) {
                        Text(
                            if (confirmReset) "Toca otra vez para sacarlo del Wi-Fi"
                            else "Restablecer",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(config.copy(name = name.ifBlank { config.name }.trim(), ip = ip.trim(), mode = mode))
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun WifiSetupDialog(
    setup: SetupUi,
    onJoin: (WifiNetwork, String) -> Unit,
    onClose: () -> Unit,
) {
    var selected by remember { mutableStateOf<WifiNetwork?>(null) }
    // La clave solo vive en memoria mientras el diálogo está abierto.
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Wi-Fi del bombillo") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(setup.message)
                if (setup.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!setup.done) {
                    setup.networks.forEach {
                        FilterChip(selected == it, { selected = it }, { Text(it.ssid) })
                    }
                    if (selected != null) {
                        OutlinedTextField(
                            password,
                            { password = it },
                            label = { Text("Clave del Wi-Fi") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!setup.done) {
                TextButton(
                    onClick = { selected?.let { onJoin(it, password) } },
                    enabled = !setup.busy && selected != null,
                ) { Text("Vincular") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cerrar") } },
    )
}
