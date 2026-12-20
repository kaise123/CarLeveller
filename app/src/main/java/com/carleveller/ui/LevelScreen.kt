package com.carleveller.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carleveller.data.AppSettings
import com.carleveller.level.Guidance
import com.carleveller.level.LevelReading
import com.carleveller.level.WheelHeights
import com.carleveller.level.Zone
import com.carleveller.sensor.Connection
import kotlin.math.abs
import kotlin.math.roundToInt

/** Panels shorter than this leave out their labels. */
private val COMPACT_BELOW = 130.dp

@Composable
fun LevelScreen(
    live: LiveState,
    settings: AppSettings,
    onAdvanced: () -> Unit,
    onSettings: () -> Unit,
    onFixConnection: () -> Unit,
    sensorChanged: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) = BoxWithConstraints(modifier.fillMaxSize().padding(8.dp)) {
    val wide = maxWidth > maxHeight
    // The extra banner leaves too little height to put the numbers under the drawings.
    val numbersBelow = wide && !live.sensorChanged
    val showWheels = settings.vehicle.showWheelHeights && settings.vehicle.isValid
    val reading = live.reading
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusBar(live, settings.demo)
        StatusLine(live, Modifier.height(if (wide) 56.dp else 72.dp))
        if (live.sensorChanged) sensorChanged()
        if (live.connection.isWaiting) {
            Surface(Modifier.weight(1f).fillMaxWidth(), color = Palette.surface, shape = RoundedCornerShape(16.dp)) {
                Box(Modifier.padding(16.dp), contentAlignment = Alignment.Center) { PowerOnPrompt() }
            }
        } else if (wide) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TiltPanel(true, reading?.pitch, reading?.pitchZone, numbersBelow, Modifier.weight(1f))
                TiltPanel(false, reading?.roll, reading?.rollZone, numbersBelow, Modifier.weight(1f))
                if (showWheels) WheelPanel(live.wheels, reading, Modifier.weight(1f))
            }
        } else {
            TiltPanel(true, reading?.pitch, reading?.pitchZone, numbersBelow, Modifier.weight(1f))
            TiltPanel(false, reading?.roll, reading?.rollZone, numbersBelow, Modifier.weight(1f))
            if (showWheels) WheelPanel(live.wheels, reading, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (live.connection) {
                Connection.PERMISSION_NEEDED -> BigButton("Allow Bluetooth", Modifier.weight(1.4f), primary = true, oneLine = true, onClick = onFixConnection)
                Connection.BLUETOOTH_OFF -> BigButton("Turn on", Modifier.weight(1f), primary = true, oneLine = true, onClick = onFixConnection)
                Connection.NO_SENSOR -> BigButton("Find sensor", Modifier.weight(1.2f), primary = true, oneLine = true, onClick = onFixConnection)
                else -> Unit
            }
            BigButton("Advanced", Modifier.weight(1f), oneLine = true, onClick = onAdvanced)
            BigButton("Settings", Modifier.weight(1f), oneLine = true, onClick = onSettings)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusBar(live: LiveState, demo: Boolean) {
    val health = live.health
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (demo) {
            Text(
                "DEMO, NOT REAL", Modifier.background(Palette.near, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp),
                color = Palette.background, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val color = if (live.connection == Connection.CONNECTED) Palette.ok else Palette.near
            Box(Modifier.size(12.dp).background(color, CircleShape))
            BarText(live.connection.text)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val percent = health.batteryPercent
            val color = when {
                percent == null -> Palette.dim
                percent <= 10 -> Palette.out
                percent <= 20 -> Palette.near
                else -> Palette.text
            }
            BatteryIcon(percent, color)
            BarText(if (percent == null) "--" else if (percent <= 20) "$percent% Low" else "$percent%", color)
        }
        BarText(health.charging.text)
        BarText(health.temperatureC?.let { "${it.roundToInt()} °C" } ?: "-- °C")
    }
}

@Composable
private fun BarText(text: String, color: Color = Palette.text) = Text(text, fontSize = 16.sp, color = color, maxLines = 1)

@Composable
private fun BatteryIcon(percent: Int?, color: Color) = Canvas(Modifier.size(28.dp, 14.dp)) {
    val w = size.width * 0.9f
    drawRoundRect(color, size = Size(w, size.height), cornerRadius = CornerRadius(4f), style = Stroke(2.dp.toPx()))
    drawRect(color, Offset(w, size.height * 0.3f), Size(size.width - w, size.height * 0.4f))
    if (percent != null) {
        val inset = 3.5.dp.toPx()
        drawRect(color, Offset(inset, inset), Size((w - 2 * inset) * percent / 100f, size.height - 2 * inset))
    }
}

@Composable
private fun StatusLine(live: LiveState, modifier: Modifier) {
    val reading = live.reading
    val text: String
    val color: Color
    when {
        reading == null -> {
            text = live.problem?.text ?: if (live.connection == Connection.CONNECTED) "No signal" else live.connection.text
            color = Palette.near
        }
        reading.moving -> {
            text = "Moving"
            color = Palette.dim
        }
        reading.isLevel -> {
            text = "✓ LEVEL"
            color = Palette.ok
        }
        else -> {
            text = listOfNotNull(
                Guidance.pitch(reading.pitch, reading.pitchZone),
                Guidance.roll(reading.roll, reading.rollZone),
            ).joinToString("  •  ")
            color = Palette.zone(maxOf(reading.pitchZone, reading.rollZone))
        }
    }
    Surface(
        color = color, contentColor = Palette.background, shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            FitText(text, 40.sp, Modifier.fillMaxWidth(), color = Palette.background)
        }
    }
}

@Composable
private fun TiltPanel(side: Boolean, angle: Double?, zone: Zone?, numbersBelow: Boolean, modifier: Modifier) = Surface(
    modifier.fillMaxSize(), color = Palette.surface, shape = RoundedCornerShape(16.dp),
) {
    val color = Palette.zone(zone)
    val drawing: @Composable (Modifier) -> Unit = { m ->
        Column(m, Arrangement.Center, Alignment.CenterHorizontally) {
            val canvas = Modifier.weight(1f, fill = false).aspectRatio(200f / 124f)
            if (side) SideView(angle, color, canvas) else FrontView(angle, color, canvas)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                // Seen from the front, the car's right side is on the viewer's left.
                Text(if (side) "Rear" else "Right", fontSize = 16.sp, color = Palette.dim)
                Text(if (side) "Front" else "Left", fontSize = 16.sp, color = Palette.dim)
            }
        }
    }
    val degrees = angle?.let { "${abs(it).oneDecimal()}°" } ?: "--"
    val word = when (zone) {
        Zone.OK -> "✓ OK"
        Zone.NEAR -> "Close"
        Zone.OUT -> "Adjust"
        null -> "No reading"
    }
    if (numbersBelow) {
        Column(Modifier.padding(8.dp)) {
            drawing(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().height(60.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FitText(degrees, 52.sp, Modifier.weight(1.5f), color)
                FitText(word, 22.sp, Modifier.weight(1f), color)
            }
        }
    } else {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            drawing(Modifier.weight(1.15f).fillMaxHeight())
            BoxWithConstraints(Modifier.weight(1f).padding(start = 8.dp)) {
                val roomy = maxHeight >= COMPACT_BELOW
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (roomy) FitText(if (side) "Pitch" else "Roll", 20.sp, Modifier.fillMaxWidth(), Palette.dim)
                    FitText(degrees, if (roomy) 76.sp else 36.sp, Modifier.fillMaxWidth(), color)
                    FitText(word, if (roomy) 26.sp else 18.sp, Modifier.fillMaxWidth(), color)
                }
            }
        }
    }
}

@Composable
private fun WheelPanel(wheels: WheelHeights?, reading: LevelReading?, modifier: Modifier) = Surface(
    modifier.fillMaxSize(), color = Palette.surface, shape = RoundedCornerShape(16.dp),
) {
    fun value(cm: Int?) = when {
        reading?.isLevel == true -> "✓"
        cm == null -> "--"
        cm == 0 -> "0"
        else -> "+$cm cm"
    }
    BoxWithConstraints(Modifier.padding(8.dp)) {
        // With little height the numbers matter most; their place beside the car says which wheel.
        val roomy = maxHeight >= COMPACT_BELOW
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (roomy) FitText("Raise wheels", 16.sp, color = Palette.dim)
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                    Wheel("Front left", value(wheels?.frontLeft), wheels?.frontLeft, roomy)
                    Wheel("Rear left", value(wheels?.rearLeft), wheels?.rearLeft, roomy)
                }
                TopView(Modifier.weight(0.6f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                    Wheel("Front right", value(wheels?.frontRight), wheels?.frontRight, roomy)
                    Wheel("Rear right", value(wheels?.rearRight), wheels?.rearRight, roomy)
                }
            }
        }
    }
}

@Composable
private fun Wheel(name: String, value: String, cm: Int?, roomy: Boolean) = Column(
    Modifier.clearAndSetSemantics { contentDescription = "$name, $value" },
) {
    if (roomy) FitText(name, 16.sp, Modifier.fillMaxWidth(), Palette.dim)
    FitText(value, if (roomy) 34.sp else 22.sp, Modifier.fillMaxWidth(), if (cm != null && cm > 0) Palette.near else Palette.text)
}
