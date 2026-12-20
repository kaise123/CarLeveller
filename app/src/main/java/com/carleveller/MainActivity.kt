package com.carleveller

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carleveller.data.AppSettings
import com.carleveller.data.CalibrationProfile
import com.carleveller.level.Capture
import com.carleveller.sensor.BluetoothPermissions
import com.carleveller.sensor.Connection
import com.carleveller.sensor.FoundSensor
import com.carleveller.ui.Actions
import com.carleveller.ui.AdvancedScreen
import com.carleveller.ui.AppTheme
import com.carleveller.ui.LevelScreen
import com.carleveller.ui.MainViewModel
import com.carleveller.ui.Screen
import com.carleveller.ui.SensorChangedPanel
import com.carleveller.ui.SettingsScreen
import com.carleveller.ui.SetupScreen

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    /** What to do once the user has allowed or switched on Bluetooth. */
    private var afterBluetooth: () -> Unit = {}

    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (BluetoothPermissions.granted(this)) {
            withBluetooth(afterBluetooth)
        } else if (BluetoothPermissions.required.none(::shouldShowRequestPermissionRationale)) {
            // Android no longer shows its dialog after repeated refusals; only app settings can change it.
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    private val askEnable = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) afterBluetooth()
    }

    @SuppressLint("MissingPermission")
    private fun withBluetooth(action: () -> Unit) {
        afterBluetooth = action
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        when {
            !BluetoothPermissions.granted(this) -> askPermission.launch(BluetoothPermissions.required)
            adapter != null && !adapter.isEnabled -> askEnable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> action()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { AppTheme { App() } }
    }

    override fun onStart() {
        super.onStart()
        model.start()
    }

    override fun onStop() {
        model.stop()
        super.onStop()
    }

    private val actions = object : Actions {
        override fun update(change: (AppSettings) -> AppSettings) = model.updateSettings(change)
        override fun search() = withBluetooth { model.startScan() }
        override fun stopSearch() = model.stopScan()
        override fun choose(sensor: FoundSensor) = model.useSensor(sensor)
        override fun calibrateKnownLevel() = model.calibrateKnownLevel()
        override fun calibrateTwoWay(first: Capture?) = model.calibrateTwoWay(first)
        override fun cancelCalibration() = model.cancelCalibration()
        override fun clearCalibration() = model.clearCalibration()
        override fun detectFront() = model.detectFront()
        override fun saveProfile(name: String) = model.saveProfile(name)
        override fun restoreProfile(profile: CalibrationProfile) = model.restoreProfile(profile)
        override fun deleteProfile(profile: CalibrationProfile) = model.deleteProfile(profile)
        override fun restoreSensorCalibration() = model.restoreSensorCalibration()
        override fun keepSensorCalibration() = model.keepSensorCalibration()
    }

    @Composable
    private fun App() {
        val live by model.live.collectAsStateWithLifecycle()
        val settings by model.settings.collectAsStateWithLifecycle()
        val scan by model.scan.collectAsStateWithLifecycle()
        val calibration by model.calibration.collectAsStateWithLifecycle()
        val profile by model.profile.collectAsStateWithLifecycle()
        val screen by model.screen.collectAsStateWithLifecycle()
        var step by rememberSaveable { mutableIntStateOf(0) }
        val page = remember { Modifier.fillMaxSize().safeDrawingPadding() }

        fun show(next: Screen) {
            model.stopScan()
            model.cancelCalibration()
            model.clearProfileMessage()
            model.screen.value = next
        }
        fun goToStep(next: Int) {
            model.stopScan()
            model.cancelCalibration()
            step = next
        }

        when (screen) {
            Screen.SETUP -> {
                BackHandler(step > 0) { goToStep(step - 1) }
                SetupScreen(step, settings, live, scan, calibration, actions, ::goToStep, onFinish = {
                    model.updateSettings { it.copy(setupDone = true) }
                    show(Screen.LEVEL)
                }, page)
            }
            Screen.LEVEL -> LevelScreen(
                live, settings,
                onAdvanced = { show(Screen.ADVANCED) },
                onSettings = { show(Screen.SETTINGS) },
                onFixConnection = {
                    if (live.connection == Connection.NO_SENSOR) show(Screen.SETTINGS)
                    withBluetooth { if (settings.sensorAddress == null) model.startScan() else model.permissionsChanged() }
                },
                sensorChanged = { SensorChangedPanel(profile, actions) },
                page,
            )
            Screen.ADVANCED -> {
                BackHandler { show(Screen.LEVEL) }
                AdvancedScreen(live, settings, { show(Screen.LEVEL) }, model::configureAgain, page)
            }
            Screen.SETTINGS -> {
                BackHandler { show(Screen.LEVEL) }
                SettingsScreen(settings, live, scan, calibration, profile, actions, { show(Screen.LEVEL) }, page)
            }
        }
    }
}
