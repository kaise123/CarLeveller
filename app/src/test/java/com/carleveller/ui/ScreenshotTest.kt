package com.carleveller.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.carleveller.data.AppSettings
import com.carleveller.data.CalibrationProfile
import com.carleveller.data.MountConfig
import com.carleveller.data.MountMode
import com.carleveller.data.VehicleProfile
import com.carleveller.level.Capture
import com.carleveller.level.LevelReading
import com.carleveller.level.Problem
import com.carleveller.level.WheelHeights
import com.carleveller.level.Zone
import com.carleveller.sensor.Charging
import com.carleveller.sensor.Connection
import com.carleveller.sensor.FoundSensor
import com.carleveller.sensor.MotionSample
import com.carleveller.sensor.SensorSetting
import com.carleveller.sensor.SettingResult
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PORTRAIT = "w411dp-h891dp-port-xhdpi"
private const val LANDSCAPE = "w891dp-h411dp-land-xhdpi"
private const val SMALL = "w320dp-h568dp-port-xhdpi"
private const val TALL = "w411dp-h2600dp-port-mdpi"

/** Renders every screen to build/screenshots for inspection. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PORTRAIT)
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val health = HealthState(75, 3.88, 0.03, Charging.ON_BATTERY, 23.5)
    private val profile = AppSettings(vehicle = VehicleProfile("Hilux", 308.0, 154.0, true))

    private fun state(pitch: Double, roll: Double, pz: Zone, rz: Zone, moving: Boolean = false, h: HealthState = health) = LiveState(
        connection = Connection.CONNECTED,
        sample = MotionSample(0.02, 0.05, 0.998, 0.1, -0.1, 0.0, pitch, roll, 12.0),
        reading = LevelReading(pitch, roll, pz, rz, moving, null),
        wheels = if (moving || (pz == Zone.OK && rz == Zone.OK)) null else WheelHeights.of(pitch, roll, 308.0, 154.0),
        health = h,
        config = SensorSetting.entries.map { SettingResult(it, it.target) },
        packetsPerSecond = 10.0, rssi = -58,
    )

    private val red = state(6.2, -4.1, Zone.OUT, Zone.OUT)
    private val amber = state(-2.1, 0.4, Zone.NEAR, Zone.OK)
    private val green = state(0.3, -0.04, Zone.OK, Zone.OK)

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { AppTheme { content() } }
        rule.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private fun level(name: String, live: LiveState, settings: AppSettings = AppSettings()) =
        shot(name) { LevelScreen(live, settings, {}, {}, {}, { SensorChangedPanel(ProfileState(), NoActions) }) }

    private object NoActions : Actions {
        override fun update(change: (AppSettings) -> AppSettings) = Unit
        override fun search() = Unit
        override fun stopSearch() = Unit
        override fun choose(sensor: FoundSensor) = Unit
        override fun calibrateKnownLevel() = Unit
        override fun calibrateTwoWay(first: Capture?) = Unit
        override fun cancelCalibration() = Unit
        override fun clearCalibration() = Unit
        override fun detectFront() = true
        override fun saveProfile(name: String) = Unit
        override fun restoreProfile(profile: CalibrationProfile) = Unit
        override fun deleteProfile(profile: CalibrationProfile) = Unit
        override fun restoreSensorCalibration() = Unit
        override fun keepSensorCalibration() = Unit
    }

    @Test fun redPortrait() = level("level-red-portrait", red)
    @Test fun redProfilePortrait() = level("level-red-profile-portrait", red, profile)
    @Test fun amberPortrait() = level("level-amber-portrait", amber)
    @Test fun greenPortrait() = level("level-green-portrait", green)
    @Test fun greenProfilePortrait() = level("level-green-profile-portrait", green, profile)
    @Test @Config(qualifiers = LANDSCAPE) fun redLandscape() = level("level-red-landscape", red)
    @Test @Config(qualifiers = LANDSCAPE) fun redProfileLandscape() = level("level-red-profile-landscape", red, profile)
    @Test @Config(qualifiers = LANDSCAPE) fun amberLandscape() = level("level-amber-landscape", amber)
    @Test @Config(qualifiers = LANDSCAPE) fun greenLandscape() = level("level-green-landscape", green)
    @Test @Config(qualifiers = SMALL, fontScale = 1.5f) fun smallPhoneLargeFont() = level("level-small-large-font", red, profile)
    @Test fun noSignal() = level("level-no-signal", LiveState(connection = Connection.CONNECTED), profile)
    @Test fun notUpright() = level("level-not-upright", LiveState(connection = Connection.CONNECTED, problem = Problem.NOT_UPRIGHT))
    @Test fun permission() = level("level-permission", LiveState(connection = Connection.PERMISSION_NEEDED))
    @Test fun movingDemoLowBattery() = level(
        "level-moving-demo-low", state(1.5, 2.0, Zone.NEAR, Zone.NEAR, true, HealthState(10, 3.6, null, Charging.CHARGING, -4.6)),
        AppSettings(demo = true),
    )

    @Test @Config(qualifiers = TALL) fun advanced() = shot("advanced") { AdvancedScreen(red, AppSettings(sensorName = "WT901BLE67"), {}, {}) }
    @Test @Config(qualifiers = LANDSCAPE) fun advancedLandscape() = shot("advanced-landscape") { AdvancedScreen(red, AppSettings(), {}, {}) }
    @Test @Config(qualifiers = "w411dp-h5600dp-port-mdpi") fun settings() = shot("settings") {
        SettingsScreen(
            profile.copy(
                sensorAddress = "AA:BB", sensorName = "WT901BLE67", knownSensorValues = mapOf("AA:BB" to mapOf(5 to 3)),
                profiles = listOf(CalibrationProfile("Under the tent", 1_797_700_000_000, MountMode.FIXED_UNDER, MountConfig(), "AA:BB", "WT901BLE67", mapOf(5 to 3))),
            ),
            amber, ScanState(), CalibrationState.Idle, ProfileState(message = "Restored “Under the tent”."), NoActions, {},
        )
    }
    @Test fun settingsPortrait() = shot("settings-portrait") {
        SettingsScreen(profile.copy(sensorAddress = "AA:BB"), amber, ScanState(), CalibrationState.Idle, ProfileState(), NoActions, {}, Modifier.fillMaxSize())
    }
    private val waiting = LiveState(connection = Connection.RECONNECTING)
    @Test fun reconnecting() = level("level-reconnecting", waiting)
    @Test @Config(qualifiers = LANDSCAPE) fun reconnectingLandscape() = level("level-reconnecting-landscape", waiting)
    @Test @Config(qualifiers = SMALL, fontScale = 1.5f) fun reconnectingSmall() = level("level-reconnecting-small", waiting)
    @Test fun changed() = level("level-changed", amber.copy(sensorChanged = true), profile)
    @Test @Config(qualifiers = LANDSCAPE) fun changedLandscape() = level("level-changed-landscape", amber.copy(sensorChanged = true))
    @Test @Config(qualifiers = "w411dp-h2400dp-port-mdpi") fun mountUnder() = setup(
        "setup-3-under", 2, AppSettings(demo = true, mode = MountMode.FIXED_UNDER).withMount { it.copy(front = com.carleveller.level.SensorSide.X_PLUS) },
    )
    @Test fun setupSearching() = setup("setup-1-searching", 0, AppSettings(), ScanState(true))
    @Test fun setupFind() = setup("setup-1", 0, AppSettings(), ScanState(true, listOf(FoundSensor("AA:BB:CC:DD:EE:FF", "WT901BLE67", -55))))
    @Test fun setupConfigure() = setup("setup-2", 1, AppSettings(demo = true))
    @Test @Config(qualifiers = "w411dp-h2600dp-port-mdpi") fun setupMount() = setup("setup-3", 2, AppSettings(demo = true, mode = MountMode.FIXED_ANY))
    @Test fun setupCalibrate() = setup("setup-4", 3, AppSettings(demo = true), calibration = CalibrationState.TurnAround(Capture(com.carleveller.level.Vec3.Z, 0.0)))

    private fun setup(name: String, step: Int, s: AppSettings, scan: ScanState = ScanState(), calibration: CalibrationState = CalibrationState.Idle) =
        shot(name) { SetupScreen(step, s, amber, scan, calibration, NoActions, {}, {}) }
}
