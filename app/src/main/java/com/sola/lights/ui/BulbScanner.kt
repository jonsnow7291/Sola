package com.sola.lights.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

data class FoundBulb(val mac: String, val name: String)

private val NAME_PREFIXES = listOf("IOTW", "LEDnet", "Zengge")

/** Emite los bombillos que se anuncian mientras se esté recolectando el flujo. */
@SuppressLint("MissingPermission")
fun scanBulbs(context: Context) = callbackFlow {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
    if (scanner == null) {
        close(IllegalStateException("Bluetooth apagado"))
        return@callbackFlow
    }
    val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: return
            if (NAME_PREFIXES.any { name.startsWith(it, ignoreCase = true) }) {
                trySend(FoundBulb(result.device.address, name))
            }
        }

        override fun onScanFailed(errorCode: Int) {
            close(IllegalStateException("Falló el escaneo ($errorCode)"))
        }
    }
    val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
    scanner.startScan(null, settings, callback)
    awaitClose { if (adapter.isEnabled) scanner.stopScan(callback) }
}
