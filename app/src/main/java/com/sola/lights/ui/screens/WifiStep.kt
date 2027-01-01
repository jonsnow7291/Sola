package com.sola.lights.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.sola.lights.transport.WifiNetwork
import com.sola.lights.ui.SetupUi

/** Elegir la red y escribir la clave, solo la primera vez: luego ya está guardada. */
@Composable
fun WifiStep(
    setup: SetupUi,
    onJoin: (WifiNetwork, String?) -> Unit,
    onForget: (String) -> Unit,
    onRetry: () -> Unit,
    onFinish: () -> Unit,
) {
    var selected by remember { mutableStateOf<WifiNetwork?>(null) }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (setup.done) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Text(setup.message, style = MaterialTheme.typography.titleMedium)
        if (setup.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (setup.done) {
            Button(onClick = onFinish, Modifier.fillMaxWidth()) { Text("Terminar") }
            return@Column
        }
        setup.networks.forEach { network ->
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (selected == network) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                    )
                    .clickable(enabled = !setup.busy) { selected = network }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Wifi, contentDescription = null)
                Text(network.ssid)
            }
        }
        val chosen = selected
        if (chosen != null && chosen.ssid in setup.saved) {
            Text(
                "Usaré la clave que ya guardaste.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { onJoin(chosen, null) },
                Modifier.fillMaxWidth(),
                enabled = !setup.busy,
            ) { Text("Conectar") }
            TextButton(onClick = { onForget(chosen.ssid) }, enabled = !setup.busy) {
                Text("Cambiar la clave")
            }
        } else if (chosen != null) {
            OutlinedTextField(
                password,
                { password = it },
                Modifier.fillMaxWidth(),
                label = { Text("Clave del Wi-Fi") },
                singleLine = true,
                visualTransformation =
                    if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Mostrar clave",
                        )
                    }
                },
            )
            Button(
                onClick = { selected?.let { onJoin(it, password) } },
                Modifier.fillMaxWidth(),
                enabled = !setup.busy,
            ) { Text("Conectar") }
        }
        if (!setup.busy && setup.networks.isEmpty()) {
            TextButton(onClick = onRetry) { Text("Reintentar") }
        }
    }
}
