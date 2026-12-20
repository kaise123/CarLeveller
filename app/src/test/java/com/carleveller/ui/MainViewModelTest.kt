package com.carleveller.ui

import com.carleveller.data.MountMode
import com.carleveller.level.SensorSide
import com.carleveller.sensor.Connection
import com.carleveller.sensor.SettingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainViewModelTest {
    private val model = MainViewModel(RuntimeEnvironment.getApplication())
    private fun run(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    @Test fun demoSensorRunsEndToEnd() {
        model.start()
        assertEquals(Connection.NO_SENSOR, model.live.value.connection)
        model.updateSettings { it.copy(demo = true) }
        run(5_000)
        val live = model.live.value
        assertEquals(Connection.CONNECTED, live.connection)
        assertNotNull(live.reading)
        assertEquals(10.0, live.packetsPerSecond!!, 0.5)
        assertEquals(60, live.health.batteryPercent)
        assertEquals(23.5, live.health.temperatureC!!, 1e-9)
        assertTrue(live.config.size == 4 && live.config.all { it.state == SettingState.VERIFIED })
    }

    private val afterOtherApp = mapOf(5 to 40, 6 to -7, 7 to 0, 0x79 to 364, 0x7A to 0)

    @Test fun firstConnectionLearnsTheSensorsZeroPoints() {
        model.updateSettings { it.copy(demo = true) }
        model.start()
        run(5_000)
        assertEquals(setOf(5, 6, 7, 0x79, 0x7A), model.settings.value.knownSensorValues["demo"]!!.keys)
        assertFalse(model.live.value.sensorChanged)
    }

    @Test fun changeByAnotherAppIsNoticedAndUndone() {
        model.updateSettings { it.copy(demo = true, knownSensorValues = mapOf("demo" to afterOtherApp)) }
        model.start()
        run(5_000)
        assertTrue(model.live.value.sensorChanged)
        model.restoreSensorCalibration()
        assertTrue(model.profile.value.busy)
        run(8_000)
        assertFalse(model.live.value.sensorChanged)
        assertEquals(afterOtherApp, model.live.value.sensorValues)
        assertFalse(model.profile.value.busy || model.profile.value.warning)
    }

    @Test fun keepingTheChangeStopsTheWarning() {
        model.updateSettings { it.copy(demo = true, knownSensorValues = mapOf("demo" to afterOtherApp)) }
        model.start()
        run(5_000)
        model.keepSensorCalibration()
        assertFalse(model.live.value.sensorChanged)
        assertEquals(0, model.settings.value.knownSensorValues["demo"]!![5])
    }

    @Test fun profileRoundTrip() {
        model.updateSettings { it.copy(demo = true, knownSensorValues = mapOf("demo" to afterOtherApp)) }
        model.updateSettings { s -> s.copy(mode = MountMode.FIXED_UNDER).withMount { it.copy(front = SensorSide.X_PLUS, pitchOffset = 1.5) } }
        model.saveProfile(" Under tent ")
        val saved = model.settings.value.profiles.single()
        assertEquals("Under tent", saved.name)
        assertEquals(afterOtherApp, saved.sensorValues)

        model.updateSettings { s -> s.withMount { it.copy(front = SensorSide.Y_MINUS, pitchOffset = 0.0) }.copy(mode = MountMode.BY_HAND) }
        model.start()
        run(5_000)
        model.restoreProfile(saved)
        run(8_000)
        assertEquals(MountMode.FIXED_UNDER, model.settings.value.mode)
        assertEquals(saved.mount, model.settings.value.mountConfig)
        assertEquals(afterOtherApp, model.live.value.sensorValues)
        assertFalse(model.profile.value.warning)

        model.restoreProfile(saved.copy(sensorId = "another", mode = MountMode.BY_HAND))
        assertTrue(model.profile.value.warning)
        assertEquals(MountMode.FIXED_UNDER, model.settings.value.mode)
        model.deleteProfile(saved)
        assertTrue(model.settings.value.profiles.isEmpty())
    }

    @Test fun stoppingBlanksEverything() {
        model.updateSettings { it.copy(demo = true) }
        model.start()
        run(2_000)
        assertNotNull(model.live.value.reading)
        model.stop()
        run(2_000)
        assertNull(model.live.value.reading)
        assertNull(model.live.value.health.batteryPercent)
    }

    @Test fun missingPermissionIsReported() {
        model.updateSettings { it.copy(sensorAddress = "AA:BB:CC:DD:EE:FF") }
        model.start()
        assertEquals(Connection.PERMISSION_NEEDED, model.live.value.connection)
    }

    @Test fun wheelHeightsOnlyWithAProfile() {
        model.updateSettings { it.copy(demo = true) }
        model.start()
        run(8_000) // about 3.8 degrees nose-up by now
        assertNull(model.live.value.wheels)
        model.updateSettings { it.copy(vehicle = it.vehicle.copy(wheelbaseCm = 280.0, trackCm = 160.0, showWheelHeights = true)) }
        run(300)
        val wheels = model.live.value.wheels!!
        assertEquals(0, wheels.frontLeft)
        assertTrue(wheels.rearRight > 15)
    }
}
