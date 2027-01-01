package com.sola.lights.ui

import com.sola.lights.data.VolumeScope
import androidx.compose.runtime.SideEffect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sola.lights.ui.screens.AddBulbScreen
import com.sola.lights.ui.screens.ControlScreen
import com.sola.lights.ui.screens.ConfigScreen
import com.sola.lights.ui.screens.HomeBar
import com.sola.lights.ui.screens.HomeScreen
import com.sola.lights.ui.screens.HomeTab
import com.sola.lights.ui.screens.ModeEditor
import com.sola.lights.ui.screens.NightRow
import com.sola.lights.ui.screens.OrderScreen
import com.sola.lights.ui.screens.SettingsScreen

private const val HOME = "home"
private const val ALL = "*"

/** Navegación: una pila de rutas "pantalla/mac". */
@Composable
fun SolaApp(viewModel: MainViewModel, onAddRequested: () -> Unit, onModes: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var stack by rememberSaveable { mutableStateOf(HOME) }
    val snackbar = remember { SnackbarHostState() }
    val route = stack.substringAfterLast('|')
    val screen = route.substringBefore('/')
    val arg = route.substringAfter('/', "").ifEmpty { null }

    fun go(to: String) {
        stack = "$stack|$to"
    }
    fun back() {
        if (screen == "add" || screen == "wifi" || screen == "settings") viewModel.closeSetup()
        stack = stack.substringBeforeLast('|', HOME)
    }
    var tab by rememberSaveable { mutableStateOf(HomeTab.LIGHTS) }
    // Los botones de volumen actúan sobre lo que se está viendo.
    var homeZone by remember { mutableStateOf<String?>(null) }
    SideEffect {
        viewModel.volumeScope = when (screen) {
            "control" -> VolumeScope(mac = arg?.takeIf { it != ALL })
            HOME -> VolumeScope(zone = homeZone.takeIf { tab == HomeTab.LIGHTS })
            else -> null
        }
    }
    BackHandler(enabled = screen != HOME, onBack = ::back)
    BackHandler(enabled = screen == HOME && tab != HomeTab.LIGHTS) { tab = HomeTab.LIGHTS }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            viewModel.noticeShown()
            snackbar.showSnackbar(it)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (screen == HOME && state.bulbs.isNotEmpty()) HomeBar(tab) { tab = it }
        },
    ) { insets ->
        Box(Modifier.padding(insets)) {
            when (screen) {
                "control" -> ControlScreen(
                    state,
                    mac = arg?.takeIf { it != ALL },
                    onBack = ::back,
                    onSettings = { go("settings/$it") },
                    onPower = viewModel::setPower,
                    onTone = viewModel::setTone,
                    onSaveFavorite = viewModel::addFavorite,
                    onRemoveFavorite = viewModel::removeFavorite,
                    onPinFavorite = viewModel::pinFavorite,
                )
                "settings" -> SettingsScreen(
                    state,
                    viewModel,
                    mac = arg.orEmpty(),
                    onBack = ::back,
                    onWifi = { go("wifi/$arg") },
                    onDeleted = { stack = HOME },
                )
                "config" -> ConfigScreen(
                    state.offerModes,
                    softOff = state.softOff,
                    onSoftOff = viewModel::saveSoftOff,
                    onRestoreModes = viewModel::restoreModes,
                    onOrder = { go("order") },
                    onBack = ::back,
                    onModes = onModes,
                    onExport = viewModel::exportBackup,
                    onImport = viewModel::importBackup,
                )
                "order" -> OrderScreen(state, ::back, viewModel::moveBulb, viewModel::moveMode)
                "mode" -> {
                    val mode = state.modes.find { it.id == arg }
                    // Sin id es un modo nuevo. Uno que aún no se ha leído no se muestra.
                    if (mode != null || arg == null) {
                        ModeEditor(
                            mode,
                            onBack = ::back,
                            onTry = { viewModel.setTone(null, it, true) },
                            onSave = { viewModel.saveMode(it); back() },
                            onDelete = { viewModel.removeMode(it); back() },
                        )
                    }
                }
                "add", "wifi" -> AddBulbScreen(state, viewModel, wifiFor = arg, onClose = ::back)
                else -> HomeScreen(
                    state,
                    tab,
                    onOpen = { go("control/${it ?: ALL}") },
                    onPower = viewModel::setPower,
                    onGroupPower = viewModel::setGroupPower,
                    onAdd = {
                        onAddRequested()
                        go("add")
                    },
                    onConfig = { go("config") },
                    onApplyMode = viewModel::applyMode,
                    onEditMode = { go(if (it == null) "mode" else "mode/$it") },
                    onReorderBulbs = viewModel::reorderBulbs,
                    onReorderModes = viewModel::reorderModes,
                    onZone = { homeZone = it },
                ) {
                    NightRow(
                        state,
                        onDimNow = viewModel::dimForNight,
                        onSleep = viewModel::sleepIn,
                        onCancelSleep = viewModel::cancelSleep,
                        onWake = viewModel::setWake,
                    )
                }
            }
        }
    }
}
