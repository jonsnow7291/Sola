package com.sola.lights.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.net.Uri

/** Guardar y recuperar la configuración; el usuario elige dónde queda el archivo. */
@Composable
fun BackupMenu(onExport: (Uri) -> Unit, onImport: (Uri) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let(onExport) }
    val import = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(onImport) }

    TextButton(onClick = { open = true }) { Text("Copia de seguridad") }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Copia de seguridad") },
            text = {
                Column {
                    Text(
                        "Guarda bombillos, escenas, favoritos y Despertar. " +
                            "No incluye la clave del Wi-Fi.",
                    )
                    TextButton(onClick = { open = false; export.launch("sola-respaldo.json") }) {
                        Text("Exportar a un archivo")
                    }
                    TextButton(onClick = { open = false; import.launch(arrayOf("*/*")) }) {
                        Text("Importar (reemplaza lo actual)")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } },
        )
    }
}
