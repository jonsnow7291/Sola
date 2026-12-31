package com.sola.lights.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.sola.lights.data.Mode
import com.sola.lights.scenes.ModeIcons
import com.sola.lights.ui.theme.uiColor
import java.util.UUID
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.sola.lights.protocol.Tone

/** Crea ([mode] null) o edita un modo: nombre, icono y luz. */
@Composable
fun ModeEditor(
    mode: Mode?,
    onBack: () -> Unit,
    onTry: (Tone) -> Unit,
    onSave: (Mode) -> Unit,
    onDelete: (String) -> Unit,
) {
    val tone = remember { mode?.light() ?: Tone.White(warmth = 60, brightness = 70) }
    var name by rememberSaveable { mutableStateOf(mode?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(mode?.icon ?: "lamp") }
    /** Sin tocar la luz, un modo de fábrica sigue usando la recomendada. */
    var lightChanged by rememberSaveable { mutableStateOf(mode == null) }
    var recommended by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete && mode != null) {
        Confirm(
            "¿Eliminar ${mode.name}?",
            "Se quita de Sola y de los Modos de Android.",
            "Eliminar",
            onConfirm = { onDelete(mode.id) },
            onDismiss = { confirmDelete = false },
        )
    }

    val initial = hsvOf(tone)
    var whiteMode by rememberSaveable { mutableStateOf(tone is Tone.White) }
    var hue by rememberSaveable { mutableFloatStateOf(initial[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(initial[1]) }
    var level by rememberSaveable {
        mutableFloatStateOf(if (tone is Tone.White) tone.brightness / 100f else initial[2])
    }
    var warmth by rememberSaveable {
        mutableFloatStateOf(if (tone is Tone.White) tone.warmth / 100f else 0.6f)
    }

    fun current(): Tone = if (whiteMode) {
        Tone.White((warmth * 100).toInt(), (level * 100).toInt().coerceIn(1, 100))
    } else {
        val argb = Color.hsv(hue, saturation, level).toArgb()
        Tone.Rgb(argb shr 16 and 0xFF, argb shr 8 and 0xFF, argb and 0xFF)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopRow(if (mode == null) "Nuevo modo" else mode.name, onBack)
        Column(
            Modifier.widthIn(max = 420.dp).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OutlinedTextField(
                name,
                { name = it.take(Mode.MAX_NAME) },
                Modifier.fillMaxWidth(),
                label = { Text("Nombre") },
                singleLine = true,
            )
            IconPicker(icon, current().uiColor()) { icon = it }
            Temperature(warmth, active = whiteMode, onChange = { warmth = it; whiteMode = true; lightChanged = true }, onDone = {})
            ColorWheel(
                hue,
                saturation,
                onChange = { h, s -> hue = h; saturation = s; whiteMode = false; lightChanged = true },
                onDone = {},
                Modifier.fillMaxWidth(0.7f).alpha(if (whiteMode) 0.55f else 1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.WbSunny, contentDescription = "Brillo")
                Slider(level, { level = it; lightChanged = true }, Modifier.weight(1f), valueRange = 0.01f..1f)
                Text("${(level * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(onClick = { onTry(current()) }, Modifier.fillMaxWidth()) {
                Text("Probar en las luces")
            }
            Button(
                onClick = {
                    val light = when {
                        recommended && !lightChanged -> null
                        lightChanged -> current()
                        else -> mode?.tone
                    }
                    val id = mode?.id ?: UUID.randomUUID().toString()
                    onSave(Mode(id, name.trim(), icon, light))
                },
                Modifier.fillMaxWidth(),
                enabled = name.isNotBlank(),
            ) { Text("Guardar") }
            mode?.builtin?.let { builtin ->
                TextButton(onClick = {
                    val light = builtin.default
                    val hsv = hsvOf(light)
                    whiteMode = light is Tone.White
                    hue = hsv[0]
                    saturation = hsv[1]
                    level = if (light is Tone.White) light.brightness / 100f else hsv[2]
                    if (light is Tone.White) warmth = light.warmth / 100f
                    lightChanged = false
                    recommended = true
                }) { Text("Usar la luz recomendada") }
            }
            if (mode != null) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Eliminar modo", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun IconPicker(selected: String, color: Color, onPick: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ModeIcons.all.forEach { (key, drawable) ->
            val chosen = key == selected
            Box(
                Modifier.size(52.dp).clip(CircleShape)
                    .background(
                        if (chosen) color.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    .clickable { onPick(key) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(drawable),
                    contentDescription = key,
                    Modifier.size(28.dp),
                    tint = if (chosen) color else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Tono, saturación y valor para colocar los controles. */
private fun hsvOf(tone: Tone): FloatArray {
    val hsv = floatArrayOf(30f, 0.8f, 1f)
    if (tone is Tone.Rgb) android.graphics.Color.RGBToHSV(tone.r, tone.g, tone.b, hsv)
    hsv[2] = hsv[2].coerceAtLeast(0.01f)
    return hsv
}

/** Texto corto de una luz, para las listas. */
fun describe(tone: Tone): String = when (tone) {
    is Tone.White -> {
        val kelvin = (2700 + (100 - tone.warmth) * 38) / 100 * 100
        "Blanco $kelvin K · ${tone.brightness} %"
    }
    is Tone.Rgb -> "Color · ${(maxOf(tone.r, tone.g, tone.b) * 100 / 255).coerceAtLeast(1)} %"
}
