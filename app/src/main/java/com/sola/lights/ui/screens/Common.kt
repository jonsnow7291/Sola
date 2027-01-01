package com.sola.lights.ui.screens

import com.sola.lights.transport.TransportMode
import com.sola.lights.data.feel
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sola.lights.R
import com.sola.lights.transport.ConnectionState
import com.sola.lights.transport.Link
import com.sola.lights.ui.BulbUi

@Composable
fun Logo(size: Int) =
    Image(painterResource(R.drawable.ic_sola), contentDescription = null, Modifier.size(size.dp))

/** Barra superior con botón de volver. */
@Composable
fun TopRow(title: String, onBack: () -> Unit, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
        }
        Text(
            title,
            Modifier.weight(1f).padding(start = 8.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        action()
    }
}

private fun linkInfo(bulb: BulbUi): Pair<ImageVector, String> = when {
    bulb.connection == ConnectionState.CONNECTING -> Icons.Rounded.Sync to "Conectando…"
    bulb.connection == ConnectionState.DISCONNECTED -> Icons.Rounded.CloudOff to "Sin conexión por ahora"
    // Solo se avisa de la falta de Wi-Fi si el bombillo debería estar usándolo.
    bulb.link == Link.BLE && bulb.config.ip.isNotBlank() && bulb.config.mode == TransportMode.AUTO ->
        Icons.Rounded.Bluetooth to "Sin señal Wi-Fi, usando Bluetooth"
    bulb.link == Link.BLE -> Icons.Rounded.Bluetooth to "Por Bluetooth"
    else -> Icons.Rounded.Wifi to "Wi-Fi"
}

/** Una línea bajo el nombre: primero lo que impide usarlo, si no, cómo está la luz. */
fun bulbSummary(bulb: BulbUi): String {
    val link = linkInfo(bulb).second
    return when {
        bulb.connection != ConnectionState.CONNECTED -> link
        link.startsWith("Sin señal") -> link
        !bulb.isOn -> "Apagada"
        else -> bulb.light?.let { "Encendida · ${feel(it)}" } ?: "Encendida"
    }
}

/** Icono y texto de cómo está conectado un bombillo. */
@Composable
fun LinkStatus(bulb: BulbUi) {
    val (icon, text) = linkInfo(bulb)
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, Modifier.size(14.dp), tint = tint)
        Text(text, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

/** Transición corta: suaviza el arrastre sin que se sienta atrasada. */
@Composable
fun ambientColor(target: Color): Color =
    animateColorAsState(target, tween(AMBIENT_MS), label = "color").value

@Composable
fun ambientAlpha(target: Float): Float =
    animateFloatAsState(target, tween(AMBIENT_MS), label = "alpha").value

private const val AMBIENT_MS = 220

/** Rebote elástico cada vez que [on] cambia; no al aparecer en pantalla. */
@Composable
fun Modifier.bounceOn(on: Boolean): Modifier {
    val scale = remember { Animatable(1f) }
    var last by remember { mutableStateOf(on) }
    LaunchedEffect(on) {
        if (on == last) return@LaunchedEffect
        last = on
        scale.snapTo(if (on) 0.7f else 0.85f)
        scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** El bombillo en un círculo; la insignia aparece solo si no está conectado. */
@Composable
fun BulbIcon(bulb: BulbUi, color: Color) {
    val (badge, text) = linkInfo(bulb)
    Box(Modifier.size(54.dp).bounceOn(bulb.isOn)) {
        Box(
            Modifier.size(50.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Lightbulb, contentDescription = null, Modifier.size(28.dp), tint = color)
        }
        if (bulb.connection != ConnectionState.CONNECTED) Box(
            Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                badge,
                contentDescription = text,
                Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun Confirm(title: String, text: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) {
                Text(action, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
