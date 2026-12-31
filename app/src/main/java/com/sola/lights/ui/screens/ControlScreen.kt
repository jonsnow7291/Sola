package com.sola.lights.ui.screens

import com.sola.lights.protocol.ZenggePacketCodec
import com.sola.lights.ui.theme.intensity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sola.lights.protocol.Tone
import com.sola.lights.ui.UiState
import com.sola.lights.ui.theme.ColdWhite
import com.sola.lights.ui.theme.WarmWhite
import com.sola.lights.ui.theme.uiColor

/** Color y blanco de un bombillo, o de todos si [mac] es null. */
@Composable
fun ControlScreen(
    state: UiState,
    mac: String?,
    onBack: () -> Unit,
    onSettings: (String) -> Unit,
    onPower: (String?, Boolean) -> Unit,
    onTone: (String?, Tone, Boolean) -> Unit,
    onSaveFavorite: (Tone) -> Unit,
    onRemoveFavorite: (Tone) -> Unit,
    onPinFavorite: (Tone) -> Unit,
) {
    val bulbs = state.bulbs.filter { mac == null || it.config.mac == mac }
    val lead = bulbs.firstOrNull() ?: return
    val isOn = bulbs.any { it.isOn }
    val light = lead.light

    var whiteMode by rememberSaveable { mutableStateOf(false) }
    var hue by rememberSaveable { mutableFloatStateOf(30f) }
    var saturation by rememberSaveable { mutableFloatStateOf(0.8f) }
    var level by rememberSaveable { mutableFloatStateOf(1f) }
    var warmth by rememberSaveable { mutableFloatStateOf(0.6f) }
    var dragging by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()

    // Los controles siguen al bombillo, salvo mientras el usuario arrastra.
    LaunchedEffect(light) {
        val s = light ?: return@LaunchedEffect
        if (dragging) return@LaunchedEffect
        val white = s.warmWhite + s.coldWhite
        if (s.r + s.g + s.b > 0) {
            val hsv = FloatArray(3)
            android.graphics.Color.RGBToHSV(s.r, s.g, s.b, hsv)
            hue = hsv[0]
            saturation = hsv[1]
            level = hsv[2].coerceAtLeast(0.01f)
            whiteMode = false
        } else if (white > 0) {
            warmth = s.warmWhite / white.toFloat()
            level = (white / 255f).coerceIn(0.01f, 1f)
            whiteMode = true
        }
    }

    fun current(): Tone = if (whiteMode) {
        Tone.White((warmth * 100).toInt(), (level * 100).toInt().coerceAtLeast(1))
    } else {
        val argb = Color.hsv(hue, saturation, level).toArgb()
        Tone.Rgb(argb shr 16 and 0xFF, argb shr 8 and 0xFF, argb and 0xFF)
    }
    fun drag() {
        dragging = true
        onTone(mac, current(), false)
    }
    fun drop() {
        dragging = false
        onTone(mac, current(), true)
    }
    val shown = ambientColor(
        if (isOn) current().uiColor() else MaterialTheme.colorScheme.surfaceContainerHighest,
    )
    val strength = ambientAlpha(
        if (isOn) ZenggePacketCodec.stateOf(current()).intensity() else 0f,
    )

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(shown.copy(alpha = 0.08f + 0.26f * strength), Color.Transparent), endY = 900f))
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopRow(if (mac == null) "Todas las luces" else lead.config.name, onBack) {
            if (mac != null) {
                IconButton(onClick = { onSettings(mac) }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Ajustes")
                }
            }
        }
        if (mac != null) LinkStatus(lead)

        Column(
            Modifier.widthIn(max = 420.dp).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // El halo crece en intensidad junto con la luz del cuarto.
            Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            listOf(shown.copy(alpha = 0.60f * strength), Color.Transparent),
                        ),
                    ),
                )
                FilledIconButton(
                    onClick = { haptics.toggle(!isOn); onPower(mac, !isOn) },
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = shown),
                ) {
                    Icon(
                        Icons.Rounded.PowerSettingsNew,
                        contentDescription = if (isOn) "Apagar" else "Encender",
                        Modifier.size(36.dp),
                        tint = if (isOn) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Temperatura y color están siempre a la vista: manda el último que se toca.
            Temperature(
                warmth,
                active = whiteMode,
                onChange = {
                    if (reachedEnd(warmth, it, 0f, 1f)) haptics.limit()
                    warmth = it
                    whiteMode = true
                    drag()
                },
                onDone = ::drop,
            )

            ColorWheel(
                hue,
                saturation,
                onChange = { h, sat -> hue = h; saturation = sat; whiteMode = false; drag() },
                onDone = ::drop,
                Modifier.fillMaxWidth(0.75f).alpha(if (whiteMode) 0.55f else 1f),
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.WbSunny, contentDescription = "Brillo")
                Slider(
                    level,
                    {
                        if (reachedEnd(level, it, 0.01f, 1f)) haptics.limit()
                        level = it
                        drag()
                    },
                    Modifier.weight(1f),
                    onValueChangeFinished = ::drop,
                    valueRange = 0.01f..1f,
                )
                Text("${(level * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            }

            Favorites(state.favorites, onUse = { haptics.click(); onTone(mac, it, true) }, onRemoveFavorite, { haptics.pin(); onPinFavorite(it) }) {
                haptics.pin()
                onSaveFavorite(current())
            }
        }
    }
}

/** true solo al entrar en un extremo, no mientras se sigue en él. */
internal fun reachedEnd(before: Float, after: Float, min: Float, max: Float) =
    (after <= min && before > min) || (after >= max && before < max)

private const val WARM_KELVIN = 2700
private const val COLD_KELVIN = 6500

/** Cálido a la izquierda, frío a la derecha. Los grados Kelvin son orientativos. */
@Composable
internal fun Temperature(warmth: Float, active: Boolean, onChange: (Float) -> Unit, onDone: () -> Unit) {
    val coolness = 1f - warmth
    val kelvin = (WARM_KELVIN + coolness * (COLD_KELVIN - WARM_KELVIN)).toInt() / 100 * 100
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text("Cálido 2700K", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text(
                if (active) "$kelvin K" else "",
                style = MaterialTheme.typography.labelLarge,
                color = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Frío 6500K",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.End,
            )
        }
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth().height(36.dp).clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(WarmWhite, ColdWhite))),
            )
            Slider(
                coolness,
                { onChange(1f - it) },
                onValueChangeFinished = onDone,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Favorites(
    tones: List<Tone>,
    onUse: (Tone) -> Unit,
    onRemove: (Tone) -> Unit,
    onPin: (Tone) -> Unit,
    onSave: () -> Unit,
) {
    var chosen by remember { mutableStateOf<Tone?>(null) }
    chosen?.let { tone ->
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text("Esta escena") },
            text = { Text("La escena favorita es la que aplica el acceso directo del icono.") },
            confirmButton = {
                TextButton(onClick = { onPin(tone); chosen = null }) { Text("Hacer favorita") }
            },
            dismissButton = {
                TextButton(onClick = { onRemove(tone); chosen = null }) { Text("Quitar") }
            },
        )
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Favoritos", style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val outline = MaterialTheme.colorScheme.onSurfaceVariant
            tones.forEach { tone ->
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(tone.uiColor())
                        .combinedClickable(onClick = { onUse(tone) }, onLongClick = { chosen = tone }),
                )
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).border(1.dp, outline, CircleShape)
                    .combinedClickable(onClick = onSave),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Add, contentDescription = "Guardar el actual") }
        }
        Text(
            "La primera es tu favorita. Mantén presionada otra para cambiarla o quitarla.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
