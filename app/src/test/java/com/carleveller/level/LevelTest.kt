package com.carleveller.level

import com.carleveller.data.AppSettings
import com.carleveller.data.MountMode
import com.carleveller.data.VehicleProfile
import com.carleveller.sensor.MotionSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class LevelTest {
    private fun rad(d: Double) = Math.toRadians(d)

    /** What a sensor reads when world "up" points along [up] in its axes. */
    private fun sampleFor(up: Vec3, yaw: Double = 0.0, gyro: Double = 0.0): MotionSample {
        val u = up.normalized()!!
        return MotionSample(
            u.x, u.y, u.z, gyro, 0.0, 0.0,
            Math.toDegrees(atan2(u.y, u.z)), Math.toDegrees(asin(-u.x)), yaw,
        )
    }

    /** World "up" for a car tilted by these angles, in (right, forward, up) car axes. */
    private fun carUp(pitch: Double, roll: Double): Vec3 {
        val f = sin(rad(pitch)); val l = sin(rad(roll))
        return Vec3(-l, f, sqrt(1 - f * f - l * l))
    }

    /** Rodrigues rotation, used to place a virtual sensor. */
    private fun Vec3.rotated(axis: Vec3, deg: Double): Vec3 {
        val k = axis.normalized()!!; val a = rad(deg)
        return this * cos(a) + (k cross this) * sin(a) + k * ((k dot this) * (1 - cos(a)))
    }

    private fun assertTilt(pitch: Double, roll: Double, t: Tilt, tolerance: Double = 1e-6) {
        assertEquals(pitch, t.pitch, tolerance)
        assertEquals(roll, t.roll, tolerance)
    }

    @Test fun anglesAgreeWithAccelerometerDirection() {
        val up = carUp(7.0, -12.0)
        val s = sampleFor(up)
        assertEquals(0.0, upFromAngles(s.roll, s.pitch).angleToDeg(up), 1e-5)
    }

    @Test fun signConvention() {
        val mount = Mount.create(Vec3.Z, SensorSide.Y_PLUS)!!
        // Sensor roll is rotation about X (right), which lifts the Y (front) side.
        assertTilt(10.0, 0.0, mount.tilt(upFromAngles(10.0, 0.0)))
        // Sensor pitch is rotation about Y (forward), which lifts the left side.
        assertTilt(0.0, 10.0, mount.tilt(upFromAngles(0.0, 10.0)))
    }

    @Test fun everyFlatDirectionGivesTheSameVehicleTilt() {
        // Turning the sensor clockwise (seen from above) by this much makes the named side face forward.
        val turns = mapOf(
            SensorSide.Y_PLUS to 0.0, SensorSide.X_MINUS to 90.0, SensorSide.Y_MINUS to 180.0, SensorSide.X_PLUS to 270.0,
        )
        assertEquals(SensorSide.flat.toSet(), turns.keys)
        turns.forEach { (side, clockwise) ->
            val up = carUp(4.0, -6.0).rotated(Vec3.Z, clockwise)
            assertTilt(4.0, -6.0, Mount.create(Vec3.Z, side)!!.tilt(up))
        }
    }

    @Test fun onSideMountingWithEveryUsableFront() {
        // Sensor standing with Y up: label or back may face the front, as may either X side.
        for (front in listOf(SensorSide.Z_PLUS, SensorSide.Z_MINUS, SensorSide.X_PLUS, SensorSide.X_MINUS)) {
            val mount = Mount.create(Vec3.Y, front)!!
            val left = Vec3.Y cross front.axis
            val up = Vec3.Y * cos(rad(5.0)) + front.axis * sin(rad(5.0))
            assertTilt(5.0, 0.0, mount.tilt(up))
            val sideUp = Vec3.Y * cos(rad(5.0)) + left * sin(rad(5.0))
            assertTilt(0.0, 5.0, mount.tilt(sideUp))
        }
        assertNull(Mount.create(Vec3.Y, SensorSide.Y_PLUS))
    }

    @Test fun upsideDownIsNotLevel() {
        assertFalse(Mount.create(Vec3.Z, SensorSide.Y_PLUS)!!.tilt(-Vec3.Z).upright)
        val result = LevelEngine().onSample(sampleFor(Vec3(0.0, 0.0, -1.0)), 0, AppSettings())
        assertEquals(LevelResult.Blocked(Problem.NOT_UPRIGHT), result)
    }

    @Test fun upsideDownModeReadsTheSameAsTheRightWayUp() {
        val s = AppSettings(mode = MountMode.FIXED_UNDER)
        // Rolling the sensor over its Y axis, then its X axis, puts it label-down facing forward and backward.
        for ((axis, front) in listOf(Vec3.Y to SensorSide.Y_PLUS, Vec3.X to SensorSide.Y_MINUS)) {
            val set = s.withMount { it.copy(front = front) }
            val r = LevelEngine().settle(carUp(4.0, -6.0).rotated(axis, 180.0), set)
            assertEquals(4.0, r.pitch, 1e-3)
            assertEquals(-6.0, r.roll, 1e-3)
        }
        // Right way up is the wrong way round in this mode.
        assertEquals(LevelResult.Blocked(Problem.NOT_UPRIGHT), LevelEngine().onSample(sampleFor(Vec3.Z), 0, s))
        for (side in SensorSide.flat) {
            val tipped = -Vec3.Z * cos(rad(10.0)) + side.axis * sin(rad(10.0))
            assertEquals(side, Calibration.detectFront(-Vec3.Z, tipped, s.mode.sides))
        }
    }

    @Test fun knownLevelCalibrationRemovesMountingError() {
        val axis = Vec3(1.0, 2.0, 0.0)
        val level = Vec3.Z.rotated(axis, 8.0)
        val mount = Mount.create(level, SensorSide.Y_PLUS)!!
        assertTilt(0.0, 0.0, mount.tilt(level))
        assertTilt(3.0, -2.0, mount.tilt(carUp(3.0, -2.0).rotated(axis, 8.0)), 0.05)
    }

    @Test fun twoWayCalibrationCancelsTheSlope() {
        val sensorError = Vec3.Z.rotated(Vec3(0.3, 1.0, 0.0), 1.7)
        for (slopeHeading in listOf(0.0, 35.0, 90.0, 200.0)) {
            val slopeAxis = Vec3.X.rotated(Vec3.Z, slopeHeading)
            val slope = Vec3.Z.rotated(slopeAxis, 6.0)
            // In the surface's axes the sensor is turned half way round between captures.
            fun reading(turn: Double) = slope.rotated(Vec3.Z, -turn).rotated(Vec3(0.3, 1.0, 0.0), 1.7)
            val first = Capture(reading(0.0), 170.0)
            val second = Capture(reading(180.0), -12.0)
            assertEquals(0.0, Calibration.twoWay(first, second)!!.angleToDeg(sensorError), 1e-4)
            assertEquals(178.0, Calibration.turnBetween(first, second), 1e-9)
        }
    }

    @Test fun captureRejectsMovementAndMissingData() {
        val still = List(30) { sampleFor(carUp(2.0, 1.0), yaw = if (it % 2 == 0) 179.9 else -179.9) }
        val ok = Calibration.capture(still) as CaptureResult.Ok
        assertEquals(0.0, ok.capture.up.angleToDeg(carUp(2.0, 1.0)), 1e-5)
        assertEquals(180.0, kotlin.math.abs(ok.capture.yaw), 1e-6)
        assertTrue(Calibration.capture(still.take(5)) is CaptureResult.Failed)
        assertTrue(Calibration.capture(still + sampleFor(carUp(2.0, 1.0), gyro = 20.0)) is CaptureResult.Failed)
        assertTrue(Calibration.capture(still + sampleFor(carUp(4.0, 1.0))) is CaptureResult.Failed)
    }

    @Test fun detectsWhichSideWasLifted() {
        for (side in SensorSide.flat) {
            val tipped = Vec3.Z * cos(rad(10.0)) + side.axis * sin(rad(10.0))
            assertEquals(side, Calibration.detectFront(Vec3.Z, tipped, SensorSide.flat))
        }
        assertNull(Calibration.detectFront(Vec3.Z, Vec3.Z.rotated(Vec3.X, 2.0), SensorSide.flat))
        assertNull(Calibration.detectFront(Vec3.Z, Vec3.Z.rotated(Vec3(1.0, 1.0, 0.0), 10.0), SensorSide.flat))
    }

    @Test fun zonesWithHysteresis() {
        val z = ZoneTracker()
        assertEquals(Zone.NEAR, z.update(1.1, 1.0, 3.0))
        assertEquals(Zone.OK, z.update(-1.0, 1.0, 3.0))
        assertEquals(Zone.OK, z.update(1.15, 1.0, 3.0))
        assertEquals(Zone.NEAR, z.update(1.25, 1.0, 3.0))
        assertEquals(Zone.NEAR, z.update(1.1, 1.0, 3.0))
        assertEquals(Zone.NEAR, z.update(-3.15, 1.0, 3.0))
        assertEquals(Zone.OUT, z.update(-3.3, 1.0, 3.0))
        assertEquals(Zone.OUT, z.update(3.1, 1.0, 3.0))
    }

    @Test fun guidanceText() {
        assertEquals("Nose high", Guidance.pitch(2.0, Zone.NEAR))
        assertEquals("Nose low", Guidance.pitch(-5.0, Zone.OUT))
        assertEquals("Right side low", Guidance.roll(2.0, Zone.NEAR))
        assertEquals("Left side low", Guidance.roll(-2.0, Zone.NEAR))
        assertNull(Guidance.roll(0.4, Zone.OK))
    }

    @Test fun wheelHeights() {
        // 280 cm x sin 2 deg = 9.77 cm; 160 cm x sin 3 deg = 8.37 cm
        assertEquals(WheelHeights(0, 0, 10, 10), WheelHeights.of(2.0, 0.0, 280.0, 160.0))
        assertEquals(WheelHeights(10, 10, 0, 0), WheelHeights.of(-2.0, 0.0, 280.0, 160.0))
        assertEquals(WheelHeights(0, 8, 0, 8), WheelHeights.of(0.0, 3.0, 280.0, 160.0))
        assertEquals(WheelHeights(0, 8, 10, 18), WheelHeights.of(2.0, 3.0, 280.0, 160.0))
        assertEquals(WheelHeights(18, 10, 8, 0), WheelHeights.of(-2.0, -3.0, 280.0, 160.0))
    }

    private fun LevelEngine.settle(up: Vec3, s: AppSettings, from: Long = 0): LevelReading {
        var last: LevelResult? = null
        for (i in 0..50) last = onSample(sampleFor(up), from + i * 100, s)
        return (last as LevelResult.Ok).reading
    }

    @Test fun engineAppliesOffsetAndZones() {
        val s = AppSettings().withMount { it.copy(pitchOffset = -2.0, rollOffset = 0.5) }
        val r = LevelEngine().settle(carUp(2.0, 1.0), s)
        assertEquals(0.0, r.pitch, 1e-3)
        assertEquals(1.5, r.roll, 1e-3)
        assertEquals(Zone.OK, r.pitchZone)
        assertEquals(Zone.NEAR, r.rollZone)
        assertFalse(r.isLevel)
    }

    @Test fun engineSmoothsOverTime() {
        val engine = LevelEngine(); val s = AppSettings()
        engine.settle(carUp(0.0, 0.0), s)
        fun at(ms: Long) = (engine.onSample(sampleFor(carUp(10.0, 0.0)), ms, s) as LevelResult.Ok).reading.pitch
        for (t in 5100L..5500L step 100) at(t)
        val afterHalfSecond = at(5500)
        assertTrue("$afterHalfSecond", afterHalfSecond in 5.5..7.0)
    }

    @Test fun movementBlocksLevelThenClears() {
        val engine = LevelEngine(); val s = AppSettings(); val level = carUp(0.0, 0.0)
        assertTrue(engine.settle(level, s).isLevel)
        val bumped = engine.onSample(sampleFor(level, gyro = 30.0), 5100, s) as LevelResult.Ok
        assertTrue(bumped.reading.moving)
        assertFalse(bumped.reading.isLevel)
        assertTrue(engine.settle(level, s, 5200).isLevel)
    }

    @Test fun warnsWhenFusedTiltDisagreesWithAccelerometer() {
        val engine = LevelEngine()
        var last: LevelResult? = null
        for (i in 0..70) last = engine.onSample(sampleFor(carUp(0.0, 0.0)).copy(ay = 0.1, az = 0.995), i * 100L, AppSettings())
        assertNotNull((last as LevelResult.Ok).reading.disagreementDeg)
    }

    @Test fun anyAngleNeedsCalibrationAndModesKeepTheirOwn() {
        val s = AppSettings(mode = MountMode.FIXED_ANY)
        assertEquals(LevelResult.Blocked(Problem.NEEDS_CALIBRATION), LevelEngine().onSample(sampleFor(Vec3.Z), 0, s))
        val calibrated = s.withMount { it.copy(calibratedUp = Vec3.Y) }
        assertEquals(LevelResult.Blocked(Problem.BAD_FRONT), LevelEngine().onSample(sampleFor(Vec3.Z), 0, calibrated))
        assertNull(calibrated.copy(mode = MountMode.BY_HAND).mountConfig.calibratedUp)
        assertEquals(Vec3.Y, calibrated.mountConfig.calibratedUp)
    }

    @Test fun vehicleProfileLimits() {
        assertFalse(VehicleProfile().isValid)
        assertFalse(VehicleProfile(wheelbaseCm = 280.0).isValid)
        assertFalse(VehicleProfile(wheelbaseCm = 2.8, trackCm = 1.6).isValid)
        assertTrue(VehicleProfile(wheelbaseCm = 280.0, trackCm = 160.0).isValid)
    }
}
