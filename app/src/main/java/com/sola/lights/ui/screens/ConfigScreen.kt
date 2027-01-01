package com.sola.lights.ui.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material.icons.rounded.BrightnessLow
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sola.lights.scenes.AndroidModes

/** Ajustes de la app (los de cada bombillo están en su propia pantalla). */
@Composable
fun ConfigScreen(
    offerModes: Boolean,
    softOff: Boolean,
    onSoftOff: (Boolean) -> Unit,
    onRestoreModes: () -> Unit,
    onOrder: () -> Unit,
    onBack: () -> Unit,
    onModes: () -> Unit,
    onExport: (Uri) -> Unit,
    onImport: (Uri) -> Unit,
) {
    var confirmImport by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let(onExport) }
    val import = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(onImport) }

    if (confirmImport) {
        Confirm(
            "¿Importar una copia?",
            "Reemplaza tus bombillos, escenas, favoritos y Despertar por los del archivo.",
            "Elegir archivo",
            onConfirm = { import.launch(arrayOf("*/*")) },
            onDismiss = { confirmImport = false },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow("Configuración", onBack)
        Section("A tu manera")
        Option(Icons.Rounded.SwapVert, "Ordenar", "Bombillos y modos; el widget sigue este orden", onOrder)
        ListItem(
            headlineContent = { Text("Apagado suave") },
            supportingContent = { Text("Apagar todo baja la luz poco a poco") },
            leadingContent = { Icon(Icons.Rounded.BrightnessLow, contentDescription = null) },
            trailingContent = { Switch(softOff, onCheckedChange = null) },
            modifier = Modifier.toggleable(softOff, role = Role.Switch, onValueChange = onSoftOff),
        )
        Section("Modos")
        Option(Icons.Rounded.Restore, "Recuperar los de fábrica", "Vuelve a agregar los que hayas borrado", onRestoreModes)
        if (AndroidModes.supported) {
            if (offerModes) {
                Option(Icons.Rounded.Bedtime, "Crear los Modos de Android", "Uno por escena, sin silenciar nada", onModes)
            } else {
                Option(Icons.Rounded.Bedtime, "Modos de Android creados", "Actívalos desde los Modos del teléfono")
            }
        }
        Section("Copia de seguridad")
        Option(Icons.Rounded.Upload, "Exportar", "Guardar en un archivo, sin la clave del Wi-Fi") {
            export.launch("sola-respaldo.json")
        }
        Option(Icons.Rounded.Download, "Importar", "Recuperar desde un archivo") {
            confirmImport = true
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Option(icon: ImageVector, title: String, detail: String, onClick: (() -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}
