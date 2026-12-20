package com.carleveller.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carleveller.data.AppSettings
import com.carleveller.data.CalibrationProfile
import com.carleveller.data.MountMode
import com.carleveller.level.Capture
import com.carleveller.level.Guidance
import com.carleveller.level.Zone
import com.carleveller.sensor.FoundSensor

/** What the settings and first-run screens can ask for. */
interface Actions {
    fun update(change: (AppSettings) -> AppSettings)
    fun search()
    fun stopSearch()
    fun choose(sensor: FoundSensor)
    fun calibrateKnownLevel()
    fun calibrateTwoWay(first: Capture?)
    fun cancelCalibration()
    fun clearCalibration()
    fun detectFront(): Boolean
    fun saveProfile(name: String)
    fun restoreProfile(profile: CalibrationProfile)
    fun deleteProfile(profile: CalibrationProfile)
    fun restoreSensorCalibration()
    fun keepSensorCalibration()
}

@Composable
fun SensorPanel(settings: AppSettings, scan: ScanState, actions: Actions) = Section("Sensor") {
    if (settings.sensorAddress != null) Note("Using ${settings.sensorName ?: settings.sensorAddress}")
    if (scan.scanning) {
        Note("Searching. Keep the sensor near the phone.")
        if (scan.found.isEmpty()) PowerOnPrompt()
        BigButton("Stop searching", Modifier.fillMaxWidth(), onClick = actions::stopSearch)
    } else {
        BigButton("Search for sensor", Modifier.fillMaxWidth(), primary = settings.sensorAddress == null, onClick = actions::search)
    }
    scan.message?.let { Note(it, Palette.near) }
    for (sensor in scan.found) {
        Choice(sensor.name, false, "${sensor.address}, signal ${sensor.rssi} dBm") { actions.choose(sensor) }
    }
    if (settings.sensorAddress != null && !scan.scanning) {
        BigButton("Forget sensor", Modifier.fillMaxWidth()) {
            actions.update { it.copy(sensorAddress = null, sensorName = null) }
        }
    }
    Toggle("Demo mode (made-up readings)", settings.demo) { on -> actions.update { it.copy(demo = on) } }
}

@Composable
fun MountPanel(settings: AppSettings, live: LiveState, actions: Actions) {
    Section("How the sensor is mounted") {
        for (mode in MountMode.entries) {
            Choice(mode.text, settings.mode == mode, mode.detail) {
                actions.cancelCalibration()
                actions.update { it.copy(mode = mode) }
            }
        }
    }
    Section("Which side faces the front of the car?") {
        var detectFailed by remember { mutableStateOf(false) }
        Note(
            if (settings.mode == MountMode.BY_HAND) "Place the sensor the same way round every time."
            else "Match the picture to how the sensor is attached.",
        )
        FrontPicture(settings.mountConfig.front, settings.mode)
        for (side in settings.mode.sides) {
            Choice(
                "${side.text} faces front", settings.mountConfig.front == side,
                picture = { SensorPicture(side, 64.dp) },
            ) {
                detectFailed = false
                actions.update { it.withMount { m -> m.copy(front = side) } }
            }
        }
        if (settings.needsCalibration) {
            Note("After calibrating, come back here to check the direction.")
            return@Section
        }
        Note("Or let the app work it out: lift the edge nearest the front of the car by a few centimetres, hold it, and press Detect.")
        BigButton("Detect front", Modifier.fillMaxWidth(), enabled = live.sample != null) {
            detectFailed = !actions.detectFront()
        }
        if (detectFailed) Note("Not clear. Lift only the front edge, a little higher.", Palette.near)
        val pitch = live.reading?.pitch
        val check = when {
            pitch == null -> "Check: --"
            kotlin.math.abs(pitch) < 2 -> "Check: lift the front edge"
            else -> "Check: ${Guidance.pitch(pitch, Zone.OUT)}, ${kotlin.math.abs(pitch).oneDecimal()}°"
        }
        FitText(check, 24.sp, Modifier.fillMaxWidth())
        Note("With the front edge lifted, this should say “Nose high”.")
    }
}

@Composable
fun CalibrationPanel(settings: AppSettings, live: LiveState, state: CalibrationState, actions: Actions) = Section("Level calibration") {
    val fixed = settings.mode != MountMode.BY_HAND
    Note(
        when {
            settings.mountConfig.calibratedUp != null -> "Calibrated for “${settings.mode.text}”. Repeat only if the sensor is moved or replaced."
            settings.needsCalibration -> "Needed once for this mounting type."
            else -> "Optional, and only needed once. Without it, the app relies on the sensor's factory accuracy."
        },
    )
    val ready = live.sample != null
    when (state) {
        CalibrationState.Capturing -> FitText("Hold still…", 28.sp, Modifier.fillMaxWidth(), Palette.near)
        is CalibrationState.TurnAround -> {
            Note(
                if (fixed) "Now turn the car to face the opposite way, with its wheels in the same places. Then press the button."
                else "Now turn the sensor half a turn on the same spot, keeping it flat. Then press the button.",
                Palette.text,
            )
            BigButton("Measure second position", Modifier.fillMaxWidth(), primary = true, enabled = ready) {
                actions.calibrateTwoWay(state.first)
            }
            BigButton("Cancel", Modifier.fillMaxWidth(), onClick = actions::cancelCalibration)
        }
        is CalibrationState.Failed -> {
            Note(state.message, Palette.near)
            if (state.retryFrom != null) {
                BigButton("Measure second position again", Modifier.fillMaxWidth(), primary = true, enabled = ready) {
                    actions.calibrateTwoWay(state.retryFrom)
                }
            }
            BigButton("Start again", Modifier.fillMaxWidth(), onClick = actions::cancelCalibration)
        }
        is CalibrationState.Done -> {
            Note(state.message, if (state.warning) Palette.near else Palette.ok)
            BigButton("OK", Modifier.fillMaxWidth(), onClick = actions::cancelCalibration)
        }
        CalibrationState.Idle -> {
            BigButton(if (fixed) "The tent is level now" else "The surface is level now", Modifier.fillMaxWidth(), enabled = ready, onClick = actions::calibrateKnownLevel)
            Note(
                if (fixed) "No level ground? Measure, turn the car to face the opposite way on the same spot, and measure again. The slope cancels out."
                else "No level surface? Measure, turn the sensor half a turn on the same spot, and measure again. The slope cancels out.",
            )
            BigButton("Two-way calibration", Modifier.fillMaxWidth(), enabled = ready) { actions.calibrateTwoWay(null) }
            if (!ready) Note("Connect the sensor to calibrate.", Palette.near)
            if (settings.mountConfig.calibratedUp != null) {
                BigButton("Remove calibration", Modifier.fillMaxWidth(), onClick = actions::clearCalibration)
            }
        }
    }
}

/** Step-by-step first run. Every step can be changed later in Settings. */
@Composable
fun SetupScreen(
    step: Int,
    settings: AppSettings,
    live: LiveState,
    scan: ScanState,
    calibration: CalibrationState,
    actions: Actions,
    onStep: (Int) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val titles = listOf("Find your sensor", "Set up the sensor", "Mounting", "Calibration")
    Page("${step + 1} of 4: ${titles[step]}", modifier, onBack = if (step > 0) ({ onStep(step - 1) }) else null) {
        val chosen = settings.sensorAddress != null || settings.demo
        when (step) {
            0 -> {
                Note("Press Search. Android will ask you to allow Bluetooth. On Android 11 and older it asks for location instead; the app never uses your location.")
                SensorPanel(settings, scan, actions)
            }
            1 -> Section("Automatic configuration") {
                if (live.connection.isWaiting) PowerOnPrompt()
                Note(if (live.config.isEmpty() && !live.configuring) live.connection.text else "The app sets the sensor up for levelling and checks the result.")
                ConfigResults(live)
            }
            2 -> MountPanel(settings, live, actions)
            3 -> CalibrationPanel(settings, live, calibration, actions)
        }
        if (step < 3) {
            BigButton("Next", Modifier.fillMaxWidth(), primary = chosen, enabled = chosen) { onStep(step + 1) }
        } else {
            BigButton(
                if (settings.mountConfig.calibratedUp == null) "Finish without calibrating" else "Finish",
                Modifier.fillMaxWidth(), primary = true, enabled = calibration != CalibrationState.Capturing, onClick = onFinish,
            )
        }
    }
}
