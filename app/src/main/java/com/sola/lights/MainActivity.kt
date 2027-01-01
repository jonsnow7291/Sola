package com.sola.lights

import com.sola.lights.ui.VolumeStep
import android.view.KeyEvent
import android.view.HapticFeedbackConstants
import android.media.AudioManager
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import com.sola.lights.scenes.AndroidModes
import android.widget.Toast
import android.provider.Settings
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.sola.lights.ui.MainViewModel
import com.sola.lights.ui.SolaApp
import com.sola.lights.ui.theme.SolaTheme

private const val VOLUME_REPEAT_MS = 250L

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val permissions =
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (hasPermissions()) viewModel.onForeground()
        }

    private val enableBluetooth =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent {
            SolaTheme { SolaApp(viewModel, onAddRequested = ::askForBluetooth, onModes = ::setUpModes) }
        }
        if (!hasPermissions()) permissionRequest.launch(permissions)
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
    }

    private var holdingVolume = false
    private var lastVolumeStep = 0L

    /** Con luces encendidas a la vista, el volumen ajusta su brillo. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val step = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> 1
            KeyEvent.KEYCODE_VOLUME_DOWN -> -1
            else -> return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_UP) {
            if (!holdingVolume) return super.dispatchKeyEvent(event)
            holdingVolume = false
            viewModel.commitBrightness()
            return true
        }
        // Manteniendo presionado se repite muy rápido: un paso cada cuarto de segundo.
        if (holdingVolume && event.eventTime - lastVolumeStep < VOLUME_REPEAT_MS) return true
        if (!holdingVolume && (event.repeatCount > 0 || audioInUse())) {
            return super.dispatchKeyEvent(event)
        }
        val result = viewModel.stepBrightness(step)
        if (result == VolumeStep.NONE) return holdingVolume || super.dispatchKeyEvent(event)
        holdingVolume = true
        lastVolumeStep = event.eventTime
        window.decorView.performHapticFeedback(
            if (result == VolumeStep.LIMIT) HapticFeedbackConstants.LONG_PRESS
            else HapticFeedbackConstants.CLOCK_TICK,
        )
        return true
    }

    /** Con música o en llamada, los botones siguen siendo del volumen. */
    private fun audioInUse(): Boolean {
        val audio = getSystemService(AudioManager::class.java) ?: return false
        return audio.isMusicActive || audio.mode != AudioManager.MODE_NORMAL
    }

    override fun onStop() {
        super.onStop()
        if (holdingVolume) {
            holdingVolume = false
            viewModel.commitBrightness()
        }
        if (!isChangingConfigurations) viewModel.onBackground()
    }

    private fun hasPermissions() =
        permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Android exige el permiso de No molestar para que una app cree modos. */
    private fun setUpModes() {
        if (Build.VERSION.SDK_INT < 35) return
        if (AndroidModes.hasAccess(this)) {
            AndroidModes.sync(this, viewModel.state.value.modes)
            viewModel.refreshModes()
        } else {
            Toast.makeText(this, "Permite Sola, vuelve y toca otra vez", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
    }

    /** Para agregar un bombillo hacen falta permisos y el Bluetooth encendido. */
    private fun askForBluetooth() {
        if (!hasPermissions()) {
            permissionRequest.launch(permissions)
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return
        if (!adapter.isEnabled) enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }
}
