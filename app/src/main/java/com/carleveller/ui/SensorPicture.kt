package com.carleveller.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carleveller.data.MountMode
import com.carleveller.level.SensorSide

private val case = Color(0xFF3A3C40)
private val caseEdge = Color(0xFF8A929A)
private val labelTop = Color(0xFF2FA0F5)
private val labelBottom = Color(0xFF1173D4)
private val light = Color(0xFF3BE03B)

/**
 * The sensor with [front] pointing up the screen, the way the car faces. Drawn after the
 * datasheet: logo at the Y end, USB opposite, light on the X side.
 */
@Composable
fun SensorPicture(front: SensorSide, size: Dp, modifier: Modifier = Modifier, arrow: Boolean = true) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(size).semantics { contentDescription = "Sensor with its ${front.text} facing the front" }) {
        fitted(200f, 200f) {
            if (arrow) drawArrow()
            val centre = Offset(100f, if (arrow) 122f else 100f)
            when (front) {
                SensorSide.Y_PLUS -> rotate(0f, centre) { drawFace(measurer, centre) }
                SensorSide.X_PLUS -> rotate(-90f, centre) { drawFace(measurer, centre) }
                SensorSide.Y_MINUS -> rotate(180f, centre) { drawFace(measurer, centre) }
                SensorSide.X_MINUS -> rotate(90f, centre) { drawFace(measurer, centre) }
                SensorSide.Z_PLUS -> drawEdge(centre)
                SensorSide.Z_MINUS -> rotate(180f, centre) { drawEdge(centre) }
            }
        }
    }
}

private fun DrawScope.drawArrow() {
    val head = Path().apply {
        moveTo(100f, 2f)
        lineTo(122f, 28f)
        lineTo(78f, 28f)
        close()
    }
    drawPath(head, Palette.ok)
    drawRect(Palette.ok, Offset(93f, 26f), Size(14f, 18f))
}

/** Label side, 23.5 x 32.5 mm at four units per millimetre. */
private fun DrawScope.drawFace(measurer: TextMeasurer, c: Offset) {
    val left = c.x - 47f
    val top = c.y - 65f
    drawRoundRect(case, Offset(left, top), Size(94f, 130f), CornerRadius(30f))
    drawRoundRect(caseEdge, Offset(left, top), Size(94f, 130f), CornerRadius(30f), style = Stroke(2f))
    drawRoundRect(labelBottom, Offset(left + 10, top + 12), Size(74f, 106f), CornerRadius(18f))
    drawRoundRect(labelTop, Offset(left + 10, top + 12), Size(74f, 40f), CornerRadius(18f))
    drawRect(labelTop, Offset(left + 10, top + 32), Size(74f, 20f))
    // Sized in drawing units, so it must ignore the phone's own density and font size.
    val logo = measurer.measure(
        "WIT", TextStyle(Color.White, 24.sp, FontWeight.Black, FontStyle.Italic), density = Density(1f, 1f),
    )
    drawText(logo, topLeft = Offset(c.x - logo.size.width / 2f, top + 18))
    drawCircle(Color.White, 12f, Offset(c.x, c.y + 9), style = Stroke(2f))
    drawCircle(Color.White, 5f, Offset(c.x, c.y + 9), style = Stroke(1.5f))
    drawCircle(light, 4f, Offset(left + 73, c.y + 32))
    drawRoundRect(Color.Black, Offset(c.x - 16, top + 121), Size(32f, 8f), CornerRadius(4f))
    drawRoundRect(caseEdge, Offset(c.x - 16, top + 121), Size(32f, 8f), CornerRadius(4f), style = Stroke(1.5f))
}

/** Seen edge-on with the label towards the top of the picture. */
private fun DrawScope.drawEdge(c: Offset) {
    drawRoundRect(case, Offset(c.x - 65, c.y - 23), Size(130f, 46f), CornerRadius(16f))
    drawRoundRect(caseEdge, Offset(c.x - 65, c.y - 23), Size(130f, 46f), CornerRadius(16f), style = Stroke(2f))
    drawRoundRect(labelTop, Offset(c.x - 52, c.y - 28), Size(104f, 9f), CornerRadius(4f))
}

/** Large picture for the side chosen as the front, with how to look at it. */
@Composable
fun FrontPicture(front: SensorSide, mode: MountMode) = Column(
    Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text("FRONT OF CAR", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Palette.ok)
    SensorPicture(front, 200.dp)
    Note(
        when {
            front == SensorSide.Z_PLUS || front == SensorSide.Z_MINUS -> "Seen edge-on. The blue strip is the label."
            mode == MountMode.FIXED_UNDER -> "Seen from underneath, looking up at the label."
            mode == MountMode.FIXED_ANY -> "Seen looking at the label."
            else -> "Seen from above, looking down at the label."
        },
    )
}

/** Shown whenever the app is waiting for the sensor. */
@Composable
fun PowerOnPrompt(modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    val density = LocalDensity.current
    // Little room once the text is enlarged: stack, and size the text to the screen instead.
    if (maxWidth < 280.dp * density.fontScale) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ButtonPicture(Modifier.size(90.dp, 120.dp))
            with(density) { PromptText(22.dp.toSp(), 27.dp.toSp(), TextAlign.Center) }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ButtonPicture(Modifier.size(120.dp, 170.dp))
            Column(Modifier.weight(1f, fill = false).widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PromptText(26.sp, 32.sp, TextAlign.Start)
            }
        }
    }
}

@Composable
private fun PromptText(size: TextUnit, line: TextUnit, align: TextAlign) {
    Text("One short press of the button turns it on.", fontSize = size, lineHeight = line, fontWeight = FontWeight.Bold, textAlign = align)
    Text("Connection is automatic.", fontSize = size * 0.85f, lineHeight = line, color = Palette.dim, textAlign = align)
}

@Composable
private fun ButtonPicture(modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.semantics { contentDescription = "Sensor with its button, the circle below the logo, marked" }) {
        fitted(110f, 146f) {
            val centre = Offset(55f, 73f)
            drawFace(measurer, centre)
            drawCircle(Palette.near, 20f, centre + Offset(0f, 9f), style = Stroke(5f))
        }
    }
}
