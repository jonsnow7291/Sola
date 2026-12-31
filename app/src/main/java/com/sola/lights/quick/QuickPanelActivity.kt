package com.sola.lights.quick

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sola.lights.MainActivity
import com.sola.lights.ui.MainViewModel
import com.sola.lights.ui.UiState
import com.sola.lights.ui.screens.BulbIcon
import com.sola.lights.ui.screens.rememberHaptics
import com.sola.lights.ui.theme.SolaTheme
import com.sola.lights.ui.theme.uiColor

/** Se abre al mantener presionado el botón rápido: la lista de luces sobre lo que se esté viendo. */
class QuickPanelActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent {
            SolaTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                Panel(
                    state,
                    onPower = viewModel::setPower,
                    onOpenApp = {
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                        finish()
                    },
                    onClose = ::finish,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.onBackground()
    }
}

@Composable
private fun Panel(
    state: UiState,
    onPower: (String?, Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    val haptics = rememberHaptics()
    Box(
        // Tocar fuera de la hoja la cierra.
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) {},
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Tus luces", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (state.loaded && state.bulbs.isEmpty()) Text("Aún no hay bombillos.")
                state.bulbs.forEach { bulb ->
                    val color =
                        if (bulb.isOn) bulb.light.uiColor() else MaterialTheme.colorScheme.onSurfaceVariant
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        BulbIcon(bulb, color)
                        Text(
                            bulb.config.name,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Switch(
                            checked = bulb.isOn,
                            onCheckedChange = { haptics.click(); onPower(bulb.config.mac, it) },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = color,
                                checkedThumbColor = Color(0xFF1C1924),
                                checkedBorderColor = color,
                            ),
                        )
                    }
                }
                state.notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onOpenApp) { Text("Abrir Sola") }
                    Button(onClick = onClose) { Text("Listo") }
                }
            }
        }
    }
}
