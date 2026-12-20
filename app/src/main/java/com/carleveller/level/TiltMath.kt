package com.carleveller.level

import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec3(x * k, y * k, z * k)
    operator fun unaryMinus() = this * -1.0
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val length get() = sqrt(this dot this)

    /** Null when the vector is too short to have a direction. */
    fun normalized(): Vec3? = length.let { if (it < 1e-6) null else this * (1 / it) }

    fun angleToDeg(o: Vec3): Double {
        val lengths = length * o.length
        return if (lengths < 1e-9) 0.0 else Math.toDegrees(acos(((this dot o) / lengths).coerceIn(-1.0, 1.0)))
    }

    companion object {
        val X = Vec3(1.0, 0.0, 0.0)
        val Y = Vec3(0.0, 1.0, 0.0)
        val Z = Vec3(0.0, 0.0, 1.0)
    }
}

/** World "up" in the sensor's own axes, from its roll (X) and pitch (Y) angles. */
fun upFromAngles(rollDeg: Double, pitchDeg: Double): Vec3 {
    val r = Math.toRadians(rollDeg)
    val p = Math.toRadians(pitchDeg)
    return Vec3(-sin(p), sin(r) * cos(p), cos(r) * cos(p))
}

/** A side of the sensor. Sensor axes, with the logo upright: Y to the top, X to the right, Z out of the label. */
enum class SensorSide(val axis: Vec3, val text: String) {
    Y_PLUS(Vec3.Y, "Logo end"),
    X_PLUS(Vec3.X, "Right side, by the light"),
    Y_MINUS(-Vec3.Y, "USB end"),
    X_MINUS(-Vec3.X, "Left side"),
    Z_PLUS(Vec3.Z, "Label"),
    Z_MINUS(-Vec3.Z, "Back"),
    ;

    companion object {
        val flat = listOf(Y_PLUS, X_PLUS, Y_MINUS, X_MINUS)
    }
}

/** Vehicle tilt in degrees. Pitch is positive nose-up; roll is positive when the left side is high. */
data class Tilt(val pitch: Double, val roll: Double, val upright: Boolean)

/** How the sensor sits in the car: sensor-frame "up" when the tent is level, and the forward side. */
class Mount private constructor(private val up: Vec3, private val forward: Vec3) {
    private val left = up cross forward

    fun tilt(worldUp: Vec3) = Tilt(
        pitch = Math.toDegrees(asin((worldUp dot forward).coerceIn(-1.0, 1.0))),
        roll = Math.toDegrees(asin((worldUp dot left).coerceIn(-1.0, 1.0))),
        // Upside down also has near-zero pitch and roll, so it must never pass for level.
        upright = (worldUp dot up) > 0.5,
    )

    companion object {
        /** Null when [front] points too close to straight up or down to mean "forward". */
        fun create(up: Vec3, front: SensorSide): Mount? {
            val u = up.normalized() ?: return null
            val horizontal = front.axis - u * (front.axis dot u)
            if (horizontal.length < 0.5) return null
            return Mount(u, horizontal.normalized()!!)
        }
    }
}
