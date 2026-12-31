package com.sola.lights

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

    override fun onStop() {
        super.onStop()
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
