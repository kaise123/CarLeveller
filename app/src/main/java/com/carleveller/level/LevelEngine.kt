package com.carleveller.level

import com.carleveller.data.AppSettings
import com.carleveller.sensor.MotionSample
import kotlin.math.exp

enum class Problem(val text: String) {
    NEEDS_CALIBRATION("Calibrate first"),
    BAD_FRONT("Choose another front side"),
    NOT_UPRIGHT("Check sensor position"),
}

data class LevelReading(
    val pitch: Double,
    val roll: Double,
    val pitchZone: Zone,
    val rollZone: Zone,
    val moving: Boolean,
    /** Set while still if the sensor's tilt disagrees with its own accelerometer. */
    val disagreementDeg: Double?,
) {
    val isLevel get() = !moving && pitchZone == Zone.OK && rollZone == Zone.OK
}

sealed interface LevelResult {
    data class Ok(val reading: LevelReading) : LevelResult
    data class Blocked(val problem: Problem) : LevelResult
}

/** Turns sensor samples into smoothed, corrected vehicle tilt. */
class LevelEngine {
    private var smoothed: Vec3? = null
    private var lastMs = 0L
    private var disturbedMs: Long? = null
    private var stillSinceMs = 0L
    private var pitchZones = ZoneTracker()
    private var rollZones = ZoneTracker()

    fun reset() {
        smoothed = null
        disturbedMs = null
        pitchZones = ZoneTracker()
        rollZones = ZoneTracker()
    }

    fun onSample(sample: MotionSample, nowMs: Long, settings: AppSettings): LevelResult {
        val up = upFromAngles(sample.roll, sample.pitch)
        val previous = smoothed
        val current = if (previous == null) {
            stillSinceMs = nowMs
            up
        } else {
            val dt = ((nowMs - lastMs) / 1000.0).coerceIn(0.0, 1.0)
            val k = if (settings.smoothingSeconds <= 0) 1.0 else 1 - exp(-dt / settings.smoothingSeconds)
            (previous + (up - previous) * k).normalized() ?: up
        }
        smoothed = current
        lastMs = nowMs

        if (sample.isDisturbed()) disturbedMs = nowMs
        val moving = disturbedMs?.let { nowMs - it < MOVING_HOLD_MS } ?: false
        if (moving) stillSinceMs = nowMs

        if (settings.needsCalibration) return LevelResult.Blocked(Problem.NEEDS_CALIBRATION)
        val mount = settings.mount() ?: return LevelResult.Blocked(Problem.BAD_FRONT)
        val tilt = mount.tilt(current)
        if (!tilt.upright) return LevelResult.Blocked(Problem.NOT_UPRIGHT)

        val pitch = tilt.pitch + settings.mountConfig.pitchOffset
        val roll = tilt.roll + settings.mountConfig.rollOffset
        val disagreement = current.angleToDeg(Vec3(sample.ax, sample.ay, sample.az))
        return LevelResult.Ok(
            LevelReading(
                pitch, roll,
                pitchZones.update(pitch, settings.okPitch, settings.nearLimit),
                rollZones.update(roll, settings.okRoll, settings.nearLimit),
                moving,
                disagreement.takeIf { nowMs - stillSinceMs > 5000 && it > 3.0 },
            ),
        )
    }

    private companion object {
        const val MOVING_HOLD_MS = 800L
    }
}
