package com.carleveller.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import com.carleveller.BuildConfig
import com.carleveller.data.AppSettings
import com.carleveller.data.VehicleProfile
import kotlin.math.max

private const val MIN_AMBER_GAP = 0.5
private const val PRIVACY_URL = "github.com/kaise123/CarLeveller/blob/main/PRIVACY.md"

@Composable
fun SettingsScreen(
    settings: AppSettings,
    live: LiveState,
    scan: ScanState,
    calibration: CalibrationState,
    profile: ProfileState,
    actions: Actions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Page("Settings", modifier, onBack) {
    // Nothing else here matters until there is a sensor, so it comes first when missing.
    val noSensor = settings.sensorAddress == null && !settings.demo
    if (noSensor) SensorPanel(settings, scan, actions)
    Section("OK zone") {
        Note("Within these limits the display turns green.")
        // Amber has to begin after green ends, so it is pushed out when needed.
        Stepper("Pitch, up to ±", settings.okPitch, "°", 0.1, 0.2..5.0) { v ->
            actions.update { it.copy(okPitch = v, nearLimit = max(it.nearLimit, v + MIN_AMBER_GAP)) }
        }
        Stepper("Roll, up to ±", settings.okRoll, "°", 0.1, 0.2..5.0) { v ->
            actions.update { it.copy(okRoll = v, nearLimit = max(it.nearLimit, v + MIN_AMBER_GAP)) }
        }
        Stepper("Amber up to ±, then red", settings.nearLimit, "°", 0.5, (max(settings.okPitch, settings.okRoll) + MIN_AMBER_GAP)..15.0) { v ->
            actions.update { it.copy(nearLimit = v) }
        }
    }
    Section("Offset") {
        Note("A fixed correction for “${settings.mode.text}”, added after calibration. Adjust it until the app agrees with a spirit level.")
        val reading = live.reading
        Note(
            "Now: pitch ${reading?.pitch?.oneDecimal() ?: "--"}°, roll ${reading?.roll?.oneDecimal() ?: "--"}°",
            Palette.text,
        )
        Stepper("Pitch offset (nose up +)", settings.mountConfig.pitchOffset, "°", 0.1, -20.0..20.0) { v ->
            actions.update { it.withMount { m -> m.copy(pitchOffset = v) } }
        }
        Stepper("Roll offset (left side up +)", settings.mountConfig.rollOffset, "°", 0.1, -20.0..20.0) { v ->
            actions.update { it.withMount { m -> m.copy(rollOffset = v) } }
        }
    }
    VehiclePanel(settings.vehicle) { change -> actions.update { it.copy(vehicle = change(it.vehicle)) } }
    MountPanel(settings, live, actions)
    CalibrationPanel(settings, live, calibration, actions)
    ProfilePanel(settings, live, profile, actions)
    Section("Smoothing") {
        Note("Higher is steadier but slower to react.")
        Stepper("Seconds", settings.smoothingSeconds, " s", 0.1, 0.0..3.0) { v -> actions.update { it.copy(smoothingSeconds = v) } }
    }
    if (!noSensor) SensorPanel(settings, scan, actions)
    Section("About and privacy") {
        Note("CarLeveller ${BuildConfig.VERSION_NAME}", Palette.text)
        Note("Unofficial app. Not made or endorsed by WitMotion.")
        Note(
            "Privacy: the app has no internet access and sends nothing to the developer or anyone else. Settings, calibrations " +
                "and the chosen sensor's name and address stay on this phone until you change them, clear the app's data or uninstall it. " +
                "Bluetooth is used only to find and talk to the sensor. Android 11 and older require location permission for that; " +
                "your location is never read.",
        )
        Note("Full policy and contact: $PRIVACY_URL")
    }
}

@Composable
private fun VehiclePanel(vehicle: VehicleProfile, onChange: ((VehicleProfile) -> VehicleProfile) -> Unit) = Section("Vehicle profile") {
    Note("Optional. With these measurements the app can show how far to raise each wheel.")
    var name by remember { mutableStateOf(vehicle.name) }
    Field("Name", name, number = false) { text ->
        name = text
        onChange { it.copy(name = text) }
    }
    Measurement("Wheelbase, cm", "Centre of front wheel to centre of rear wheel", vehicle.wheelbaseCm, VehicleProfile.WHEELBASE) { v ->
        onChange { it.copy(wheelbaseCm = v) }
    }
    Measurement("Track width, cm", "Centre of left tyre to centre of right tyre", vehicle.trackCm, VehicleProfile.TRACK) { v ->
        onChange { it.copy(trackCm = v) }
    }
    Toggle("Show wheel heights", vehicle.showWheelHeights && vehicle.isValid, enabled = vehicle.isValid) { on ->
        onChange { it.copy(showWheelHeights = on) }
    }
}

@Composable
private fun Measurement(label: String, help: String, value: Double?, range: ClosedRange<Double>, onChange: (Double?) -> Unit) {
    var text by remember { mutableStateOf(value?.oneDecimal()?.removeSuffix(".0")?.removeSuffix(",0").orEmpty()) }
    fun parse(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    Field(label, text, number = true) {
        text = it
        onChange(parse(it))
    }
    val wrong = text.isNotBlank() && (parse(text)?.let { it in range } != true)
    if (wrong) {
        Note("Enter ${range.start.toInt()} to ${range.endInclusive.toInt()} cm.", Palette.near)
    } else {
        Note(help)
    }
}

@Composable
fun Field(label: String, value: String, number: Boolean, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, Modifier.fillMaxWidth(),
    label = { Text(label) },
    singleLine = true,
    textStyle = TextStyle(fontSize = 22.sp, color = Palette.text),
    keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text),
)
