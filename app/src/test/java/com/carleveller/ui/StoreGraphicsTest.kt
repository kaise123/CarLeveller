package com.carleveller.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carleveller.R
import com.carleveller.data.AppSettings
import com.carleveller.data.CalibrationProfile
import com.carleveller.data.MountConfig
import com.carleveller.data.MountMode
import com.carleveller.data.VehicleProfile
import com.carleveller.level.LevelReading
import com.carleveller.level.WheelHeights
import com.carleveller.level.Zone
import com.carleveller.sensor.Charging
import com.carleveller.sensor.Connection
import com.carleveller.sensor.MotionSample
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

/** Renders the Play Store graphics to build/store. 360 x 640 dp at xxhdpi is 1080 x 1920 pixels. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-port-xxhdpi")
class StoreGraphicsTest {
    @get:Rule val rule = createComposeRule()

    private val noActions = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Actions::class.java)) { _, m, _ ->
        if (m.returnType == Boolean::class.javaPrimitiveType) true else Unit
    } as Actions

    private val settings = AppSettings(
        vehicle = VehicleProfile("My car", 285.0, 160.0, true),
        sensorAddress = "AA:BB", sensorName = "WT901BLE67", knownSensorValues = mapOf("AA:BB" to mapOf(5 to 3)),
        profiles = listOf(CalibrationProfile("Under the tent", 1_797_700_000_000, MountMode.FIXED_UNDER, MountConfig(), "AA:BB", "WT901BLE67", mapOf(5 to 3))),
    )

    private fun live(pitch: Double, roll: Double, pz: Zone, rz: Zone) = LiveState(
        connection = Connection.CONNECTED,
        sample = MotionSample(0.02, 0.05, 0.998, 0.1, -0.1, 0.0, pitch, roll, 12.0),
        reading = LevelReading(pitch, roll, pz, rz, false, null),
        wheels = if (pz == Zone.OK && rz == Zone.OK) null else WheelHeights.of(pitch, roll, 285.0, 160.0),
        health = HealthState(90, 4.0, -0.01, Charging.ON_BATTERY, 21.0),
        packetsPerSecond = 10.0, rssi = -58,
    )

    private val uneven = live(3.4, -1.8, Zone.OUT, Zone.NEAR)
    private val even = live(0.3, -0.2, Zone.OK, Zone.OK)

    private fun shot(name: String, scrollTo: String? = null, content: @Composable () -> Unit) {
        rule.setContent { AppTheme { content() } }
        if (scrollTo != null) rule.onNodeWithText(scrollTo).performScrollTo()
        rule.onRoot().captureRoboImage("build/store/$name.png")
    }

    private fun level(name: String, live: LiveState, s: AppSettings = settings) = shot(name) { LevelScreen(live, s, {}, {}, {}, {}) }

    @Test fun adjust() = level("screenshot-1-adjust", uneven)
    @Test fun level() = level("screenshot-2-level", even)
    @Test fun direction() = shot("screenshot-3-direction", "Right side, by the light faces front") {
        SetupScreen(2, settings, even, ScanState(), CalibrationState.Idle, noActions, {}, {})
    }
    @Test fun calibrations() = shot("screenshot-4-calibrations", "Restore") {
        SettingsScreen(settings, even, ScanState(), CalibrationState.Idle, ProfileState(), noActions, {})
    }
    @Test @Config(qualifiers = "w640dp-h360dp-land-xxhdpi") fun landscape() =
        level("screenshot-5-landscape", uneven, settings.copy(vehicle = VehicleProfile()))

    @Test @Config(qualifiers = "w512dp-h512dp-mdpi") fun icon() = shot("icon") {
        Box(Modifier.fillMaxSize().background(Palette.background), Alignment.Center) {
            // A launcher shows the middle 72 of the drawing's 108 units.
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(768.dp))
        }
    }

    @Test @Config(qualifiers = "w1024dp-h500dp-land-mdpi") fun banner() = shot("feature-graphic") {
        Row(Modifier.fillMaxSize().background(Palette.background).padding(horizontal = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("CarLeveller", fontSize = 68.sp, fontWeight = FontWeight.Black, color = Palette.text)
                Text("Park level. Sleep flat.", fontSize = 34.sp, color = Palette.ok)
            }
            SideView(5.0, Palette.near, Modifier.size(440.dp, 290.dp))
        }
    }
}
