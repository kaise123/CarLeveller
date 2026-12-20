package com.carleveller.sensor

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

object BluetoothPermissions {
    val required: Array<String> = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun granted(context: Context) = required.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }
}

data class FoundSensor(val address: String, val name: String, val rssi: Int)

object SensorScanner {
    /** Emits WitMotion sensors as they are seen. Scanning stops when collection stops. */
    @SuppressLint("MissingPermission")
    fun scan(context: Context): Flow<FoundSensor> = callbackFlow {
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Turn Bluetooth on, then search again."))
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: return
                if (name.contains("WT", ignoreCase = true)) trySend(FoundSensor(result.device.address, name, result.rssi))
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("Android could not start the search (code $errorCode). Wait a moment and try again."))
            }
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(null, settings, callback)
        } catch (_: SecurityException) {
            close(IllegalStateException("Allow Bluetooth access, then search again."))
        } catch (_: IllegalStateException) {
            close(IllegalStateException("Turn Bluetooth on, then search again."))
        }
        awaitClose {
            // Throws if Bluetooth was switched off or permission withdrawn meanwhile.
            runCatching { scanner.stopScan(callback) }
        }
    }
}
