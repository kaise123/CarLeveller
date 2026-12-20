package com.carleveller.level

import com.carleveller.sensor.MotionSample
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** True when a sample shows turning, bumping or accelerating, so its tilt is less trustworthy. */
fun MotionSample.isDisturbed(): Boolean =
    Vec3(gx, gy, gz).length > 3.0 || abs(Vec3(ax, ay, az).length - 1.0) > 0.06

/** A steady reading averaged over a few seconds. */
data class Capture(val up: Vec3, val yaw: Double)

sealed interface CaptureResult {
    data class Ok(val capture: Capture) : CaptureResult
    data class Failed(val reason: String) : CaptureResult
}

object Calibration {
    const val CAPTURE_MS = 3000L
    private const val MIN_SAMPLES = 10
    private const val MAX_SPREAD_DEG = 0.5

    fun capture(samples: List<MotionSample>): CaptureResult {
        if (samples.size < MIN_SAMPLES) return CaptureResult.Failed("Not enough data from the sensor. Try again.")
        val ups = samples.map { upFromAngles(it.roll, it.pitch) }
        val mean = ups.reduce(Vec3::plus).normalized()
        if (mean == null || samples.any { it.isDisturbed() } || ups.any { it.angleToDeg(mean) > MAX_SPREAD_DEG }) {
            return CaptureResult.Failed("The sensor moved. Keep it still and try again.")
        }
        val yaw = Math.toDegrees(
            atan2(samples.sumOf { sin(Math.toRadians(it.yaw)) }, samples.sumOf { cos(Math.toRadians(it.yaw)) }),
        )
        return CaptureResult.Ok(Capture(mean, yaw))
    }

    /**
     * Level reference from two captures on the same surface, half a turn apart. The slope points
     * the opposite way in the second one, so it cancels and only the sensor's own error is left.
     */
    fun twoWay(first: Capture, second: Capture): Vec3? = (first.up + second.up).normalized()

    /** How far the sensor was turned between captures, 0 to 180 degrees. */
    fun turnBetween(first: Capture, second: Capture): Double {
        val d = abs(first.yaw - second.yaw) % 360
        return if (d > 180) 360 - d else d
    }

    /** Which side was lifted, or null if it was tipped too little or towards a corner. */
    fun detectFront(levelUp: Vec3, tippedUp: Vec3, sides: List<SensorSide>): SensorSide? {
        if (levelUp.angleToDeg(tippedUp) < 4.0) return null
        val direction = (tippedUp - levelUp).normalized() ?: return null
        val best = sides.maxBy { it.axis dot direction }
        return best.takeIf { (it.axis dot direction) > 0.82 }
    }
}
