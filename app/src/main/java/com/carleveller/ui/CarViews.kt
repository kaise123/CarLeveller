package com.carleveller.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

private val body = Color(0xFFC9D4DE)
private val glass = Color(0xFF2C3A49)
private val tyre = Color(0xFF4A5866)
private val ground = Color(0xFF6F8192)

/** Car from its right side, so the front is on the right. Nose-up turns it anticlockwise. */
@Composable
fun SideView(pitch: Double?, tent: Color, modifier: Modifier = Modifier) = TiltingCar(pitch, modifier) {
    polygon(body, 24, 97, 24, 70, 30, 64, 38, 43, 108, 43, 130, 64, 170, 69, 180, 78, 180, 97)
    polygon(glass, 43, 48, 72, 48, 72, 64, 37, 64)
    polygon(glass, 77, 48, 105, 48, 121, 64, 77, 64)
    for (x in listOf(54f, 148f)) {
        drawCircle(Palette.background, 17f, Offset(x, 97f))
        drawCircle(tyre, 14f, Offset(x, 97f))
        drawCircle(body, 5f, Offset(x, 97f))
    }
    polygon(tent, 35, 31, 46, 5, 100, 5, 111, 31)
    polygon(Palette.background, 62, 31, 66, 14, 80, 14, 84, 31)
    box(tent, 30, 33, 86, 7)
}

/** Car facing you, so its left side is on your right. Left side high turns it anticlockwise. */
@Composable
fun FrontView(roll: Double?, tent: Color, modifier: Modifier = Modifier) = TiltingCar(roll, modifier) {
    box(tyre, 60, 88, 17, 23)
    box(tyre, 123, 88, 17, 23)
    polygon(body, 56, 99, 56, 72, 66, 66, 76, 43, 124, 43, 134, 66, 144, 72, 144, 99)
    polygon(glass, 80, 48, 120, 48, 127, 65, 73, 65)
    box(glass, 82, 77, 36, 10)
    for (x in listOf(69f, 131f)) drawCircle(Color(0xFFFFF3C4), 6f, Offset(x, 81f))
    polygon(tent, 58, 31, 80, 5, 120, 5, 142, 31)
    polygon(Palette.background, 88, 31, 92, 14, 108, 14, 112, 31)
    box(tent, 54, 33, 92, 7)
}

/** Car from above with the front at the top, for the wheel heights. */
@Composable
fun TopView(modifier: Modifier = Modifier) = Canvas(modifier) {
    fitted(100f, 170f) {
        for (x in listOf(8, 80)) for (y in listOf(28, 112)) box(tyre, x, y, 12, 30)
        drawRoundRect(body, Offset(16f, 6f), Size(68f, 158f), CornerRadius(18f))
        polygon(glass, 24, 58, 30, 44, 70, 44, 76, 58)
        box(Palette.dim, 24, 64, 52, 78)
    }
}

/** Draws a 200 x 120 unit car turned about its ground line, over a horizon that stays still. */
@Composable
private fun TiltingCar(degrees: Double?, modifier: Modifier, car: DrawScope.() -> Unit) = Canvas(modifier) {
    fitted(200f, 124f) {
        drawLine(
            ground, Offset(0f, 112f), Offset(200f, 112f), 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f)),
        )
        // Beyond this the drawing leaves its frame; the number still shows the true angle.
        val angle = (degrees ?: 0.0).coerceIn(-30.0, 30.0).toFloat()
        rotate(-angle, Offset(100f, 111f)) { car() }
        // Without a reading the car is faded, so it cannot be mistaken for a level one.
        if (degrees == null) drawRect(Palette.surface.copy(alpha = 0.75f), Offset.Zero, Size(200f, 124f))
    }
}

internal fun DrawScope.fitted(width: Float, height: Float, draw: DrawScope.() -> Unit) {
    val k = minOf(size.width / width, size.height / height)
    translate((size.width - width * k) / 2, (size.height - height * k) / 2) {
        scale(k, Offset.Zero) { draw() }
    }
}

private fun DrawScope.box(color: Color, x: Int, y: Int, width: Int, height: Int) =
    drawRoundRect(color, Offset(x.toFloat(), y.toFloat()), Size(width.toFloat(), height.toFloat()), CornerRadius(3f))

private fun DrawScope.polygon(color: Color, vararg xy: Int) {
    val path = Path()
    for (i in xy.indices step 2) {
        if (i == 0) path.moveTo(xy[0].toFloat(), xy[1].toFloat()) else path.lineTo(xy[i].toFloat(), xy[i + 1].toFloat())
    }
    path.close()
    drawPath(path, color)
}
