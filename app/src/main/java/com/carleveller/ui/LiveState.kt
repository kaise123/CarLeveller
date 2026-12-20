package com.carleveller.ui

import com.carleveller.level.Capture
import com.carleveller.level.LevelReading
import com.carleveller.level.Problem
import com.carleveller.level.WheelHeights
import com.carleveller.sensor.Charging
import com.carleveller.sensor.Connection
import com.carleveller.sensor.FoundSensor
import com.carleveller.sensor.MotionSample
import com.carleveller.sensor.SettingResult

/** Null fields mean "not known right now" and are shown as dashes. */
data class HealthState(
    val batteryPercent: Int? = null,
    val volts: Double? = null,
    val trendVolts: Double? = null,
    val charging: Charging = Charging.UNKNOWN,
    val temperatureC: Double? = null,
)

/** Everything on screen that comes from the sensor. [sample] and [reading] are null without a signal. */
data class LiveState(
    val connection: Connection = Connection.NO_SENSOR,
    val sample: MotionSample? = null,
    val reading: LevelReading? = null,
    val problem: Problem? = null,
    val wheels: WheelHeights? = null,
    val health: HealthState = HealthState(),
    val config: List<SettingResult> = emptyList(),
    val configuring: Boolean = false,
    /** Zero points read from inside the sensor when it connected. */
    val sensorValues: Map<Int, Int> = emptyMap(),
    /** Those zero points are not the ones the calibration was made with. */
    val sensorChanged: Boolean = false,
    val packetsPerSecond: Double? = null,
    val rssi: Int? = null,
)

data class ScanState(
    val scanning: Boolean = false,
    val found: List<FoundSensor> = emptyList(),
    val message: String? = null,
)

/** Outcome of saving or restoring a calibration. */
data class ProfileState(val busy: Boolean = false, val message: String? = null, val warning: Boolean = false)

/** Progress through either calibration method. */
sealed interface CalibrationState {
    data object Idle : CalibrationState
    data object Capturing : CalibrationState

    /** First of two captures is done; waiting for the half turn. */
    data class TurnAround(val first: Capture) : CalibrationState
    data class Done(val message: String, val warning: Boolean = false) : CalibrationState

    /** [retryFrom] is the first capture when only the second one failed. */
    data class Failed(val message: String, val retryFrom: Capture? = null) : CalibrationState
}

enum class Screen { SETUP, LEVEL, ADVANCED, SETTINGS }
