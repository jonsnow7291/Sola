package com.sola.lights.ui.screens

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
    bulb.connection == ConnectionState.DISCONNECTED -> Icons.Rounded.CloudOff to "Sin conexión"
    bulb.link == Link.BLE -> Icons.Rounded.Bluetooth to "Bluetooth"
    else -> Icons.Rounded.Wifi to "Wi-Fi"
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

/** El bombillo en un círculo, con una insignia discreta de cómo está conectado. */
@Composable
fun BulbIcon(bulb: BulbUi, color: Color) {
    val (badge, text) = linkInfo(bulb)
    Box(Modifier.size(54.dp)) {
        Box(
            Modifier.size(50.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Lightbulb, contentDescription = null, Modifier.size(28.dp), tint = color)
        }
        Box(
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
