package com.carleveller.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.carleveller.data.AppSettings
import com.carleveller.sensor.Connection
import com.carleveller.sensor.SettingResult
import com.carleveller.sensor.SettingState

@Composable
fun AdvancedScreen(
    live: LiveState,
    settings: AppSettings,
    onBack: () -> Unit,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier,
) = Page("Advanced", modifier, onBack) {
    val s = live.sample
    val r = live.reading
    fun degrees(v: Double?) = v?.let { "${it.oneDecimal()}°" } ?: "--"

    Section("Vehicle tilt") {
        Value("Pitch (nose up +)", degrees(r?.pitch))
        Value("Roll (left side up +)", degrees(r?.roll))
        Value("Moving", r?.let { if (it.moving) "Yes" else "No" } ?: "--")
        live.problem?.let { Note(it.text, Palette.near) }
        r?.disagreementDeg?.let {
            Note(
                "The sensor's tilt and its accelerometer differ by ${it.oneDecimal()}° while still. Readings may be wrong: " +
                    "switch the sensor off and on, keeping it still as it starts.",
                Palette.out,
            )
        }
    }
    Section("Raw sensor") {
        Value("Sensor roll (X)", degrees(s?.roll))
        Value("Sensor pitch (Y)", degrees(s?.pitch))
        Value("Yaw (Z)", degrees(s?.yaw))
        Value("Acceleration X / Y / Z", s?.let { "%.2f / %.2f / %.2f g".format(it.ax, it.ay, it.az) } ?: "--")
        Value("Rotation X / Y / Z", s?.let { "%.1f / %.1f / %.1f °/s".format(it.gx, it.gy, it.gz) } ?: "--")
    }
    Section("Battery and temperature") {
        val h = live.health
        Value("Battery", h.batteryPercent?.let { "$it%" } ?: "--")
        Value("Voltage", h.volts?.let { "%.2f V".format(it) } ?: "--")
        Value("Voltage trend", h.trendVolts?.let { "%+.2f V".format(it) } ?: "Measuring")
        Value("Charging", h.charging.text)
        Value("Sensor temperature", h.temperatureC?.let { "${it.oneDecimal()} °C" } ?: "--")
        Note("Charging is estimated from voltage changes. The sensor's red light is the reliable sign.")
    }
    Section("Connection") {
        Value("Sensor", if (settings.demo) "Demo" else settings.sensorName ?: "None")
        Value("Status", live.connection.text)
        Value("Signal strength", live.rssi?.let { "$it dBm" } ?: "--")
        Value("Reports per second", live.packetsPerSecond?.oneDecimal() ?: "--")
    }
    Section("Sensor configuration") {
        ConfigResults(live)
        BigButton(
            if (live.configuring) "Configuring…" else "Configure sensor again",
            Modifier.fillMaxWidth(),
            enabled = live.connection == Connection.CONNECTED && !live.configuring,
            onClick = onConfigure,
        )
    }
}

@Composable
fun ConfigResults(live: LiveState) {
    if (live.config.isEmpty()) Note(if (live.configuring) "Checking the sensor's settings…" else "Not checked yet.")
    for (result in live.config) Value(result.setting.label, describe(result), color(result.state))
    if (live.config.any { it.state != SettingState.VERIFIED }) {
        Note("Some settings could not be confirmed. The app still works, but readings may be less steady.", Palette.near)
    }
}

private fun describe(r: SettingResult) = when (r.state) {
    SettingState.VERIFIED -> "✓ ${r.setting.targetText}"
    SettingState.NOT_APPLIED -> "Not accepted (${r.value})"
    SettingState.UNREADABLE -> "Could not read"
}

private fun color(state: SettingState) = if (state == SettingState.VERIFIED) Palette.ok else Palette.near

@Composable
private fun Value(label: String, value: String, color: Color = Palette.text) = Row(Modifier.fillMaxWidth()) {
    Text(label, Modifier.weight(1f), fontSize = 18.sp, color = Palette.dim)
    Text(value, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color, textAlign = TextAlign.End)
}
