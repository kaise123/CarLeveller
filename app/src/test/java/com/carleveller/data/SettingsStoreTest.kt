package com.carleveller.data

import android.content.Context
import com.carleveller.level.SensorSide
import com.carleveller.level.Vec3
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test fun startsWithDefaults() = assertEquals(AppSettings(), SettingsStore(context).settings.value)

    @Test fun everythingSurvivesARestart() {
        val expected = AppSettings(
            okPitch = 0.7, okRoll = 1.3, nearLimit = 4.5, smoothingSeconds = 1.2,
            mode = MountMode.FIXED_ANY,
            mounts = mapOf(
                MountMode.BY_HAND to MountConfig(SensorSide.X_MINUS, null, 0.1, -0.2),
                MountMode.FIXED_ANY to MountConfig(SensorSide.Z_PLUS, Vec3(0.012345678901, 0.99, -0.1), 1.5, 2.5),
            ),
            vehicle = VehicleProfile("Hilux", 308.5, 154.0, true),
            sensorAddress = "AA:BB:CC:DD:EE:FF", sensorName = "WT901BLE67", demo = true, setupDone = true,
            profiles = listOf(
                CalibrationProfile("Über “tent”", 123, MountMode.FIXED_UNDER, MountConfig(SensorSide.X_PLUS, Vec3(0.01, 0.02, -0.999), 0.5, -0.5), "AA", "WT", mapOf(5 to -12, 0x7A to 300)),
                CalibrationProfile("Plain", 456, MountMode.BY_HAND, MountConfig(), "demo", "Demo", emptyMap()),
            ),
            knownSensorValues = mapOf("AA" to mapOf(5 to -12), "demo" to emptyMap()),
        )
        SettingsStore(context).update { expected }
        assertEquals(expected, SettingsStore(context).settings.value)
    }
}
