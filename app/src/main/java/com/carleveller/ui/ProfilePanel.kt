package com.carleveller.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carleveller.data.AppSettings
import com.carleveller.data.CalibrationProfile
import java.text.DateFormat
import java.util.Date

@Composable
fun ProfilePanel(settings: AppSettings, live: LiveState, state: ProfileState, actions: Actions) = Section("Saved calibrations") {
    Note(
        "Saves the mounting type, direction, calibration and offset, along with the zero points inside the sensor. " +
            "Restore one if the sensor has been used, recalibrated or reset by another app.",
    )
    if (live.sensorChanged) SensorChangedPanel(state, actions)
    state.message?.let { Note(it, if (state.warning || state.busy) Palette.near else Palette.ok) }

    var name by remember { mutableStateOf("") }
    Field("Name", name, number = false) { name = it }
    BigButton(
        "Save current calibration", Modifier.fillMaxWidth(),
        enabled = !state.busy && settings.sensorId.isNotEmpty() && settings.knownSensorValues.isNotEmpty(),
    ) {
        actions.saveProfile(name.ifBlank { settings.mode.text })
        name = ""
    }
    if (settings.knownSensorValues.isEmpty()) Note("Connect the sensor once before saving.", Palette.near)
    for (profile in settings.profiles.sortedByDescending { it.savedAt }) SavedProfile(profile, state.busy, actions)
}

@Composable
private fun SavedProfile(profile: CalibrationProfile, busy: Boolean, actions: Actions) = Surface(
    color = Palette.background, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
) {
    var confirming by remember(profile) { mutableStateOf(false) }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(profile.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        val date = remember(profile) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(profile.savedAt)) }
        Note("${profile.mode.text}, ${profile.sensorName}, $date")
        if (confirming) Note("Delete this saved calibration?", Palette.near)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (confirming) {
                BigButton("Delete", Modifier.weight(1f), oneLine = true) { actions.deleteProfile(profile) }
                BigButton("Keep", Modifier.weight(1f), oneLine = true) { confirming = false }
            } else {
                BigButton("Restore", Modifier.weight(1f), primary = true, enabled = !busy, oneLine = true) { actions.restoreProfile(profile) }
                BigButton("Delete", Modifier.weight(1f), enabled = !busy, oneLine = true) { confirming = true }
            }
        }
    }
}

/** Offered when something else has recalibrated the sensor since this app last used it. */
@Composable
fun SensorChangedPanel(state: ProfileState, actions: Actions, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxWidth(), color = Palette.near, contentColor = Palette.background, shape = RoundedCornerShape(16.dp),
) {
    val text: @Composable (Modifier) -> Unit = { m ->
        Text(
            if (state.busy) "Restoring…" else "Another app may have recalibrated the sensor. Readings could be off.",
            m, fontSize = 18.sp, fontWeight = FontWeight.Bold,
        )
    }
    val buttons: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Restore mine", Modifier.weight(1f), enabled = !state.busy, oneLine = true, onClick = actions::restoreSensorCalibration)
            BigButton("Keep as it is", Modifier.weight(1f), enabled = !state.busy, oneLine = true, onClick = actions::keepSensorCalibration)
        }
    }
    BoxWithConstraints(Modifier.padding(8.dp)) {
        if (maxWidth > 600.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                text(Modifier.weight(1f))
                buttons(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                text(Modifier)
                buttons(Modifier)
            }
        }
    }
}
