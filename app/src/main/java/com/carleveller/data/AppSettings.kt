package com.carleveller.data

import com.carleveller.level.Mount
import com.carleveller.level.SensorSide
import com.carleveller.level.Vec3

enum class MountMode(
    val text: String,
    val detail: String,
    /** Sensor-frame "up" before any calibration. */
    val nominalUp: Vec3 = Vec3.Z,
) {
    BY_HAND("Placed by hand", "Put the sensor on the tent base, label up, each time you park."),
    FIXED_FLAT("Fixed, flat", "Attached label up to the tent or rack."),
    FIXED_UNDER("Fixed, upside down", "Attached flat to the underside of the tent or rack, label facing down.", -Vec3.Z),
    FIXED_ANY("Fixed, any angle", "Attached on its side or at an angle. Needs level calibration."),
    ;

    val sides get() = if (this == FIXED_ANY) SensorSide.entries else SensorSide.flat
}

/** Everything that belongs to one way of mounting the sensor. */
data class MountConfig(
    val front: SensorSide = SensorSide.Y_PLUS,
    /** Sensor-frame "up" when the tent is level; null until calibrated. */
    val calibratedUp: Vec3? = null,
    val pitchOffset: Double = 0.0,
    val rollOffset: Double = 0.0,
)

/** A saved calibration: how the app reads the sensor, and the zero points inside the sensor itself. */
data class CalibrationProfile(
    val name: String,
    val savedAt: Long,
    val mode: MountMode,
    val mount: MountConfig,
    val sensorId: String,
    val sensorName: String,
    val sensorValues: Map<Int, Int>,
)

data class VehicleProfile(
    val name: String = "",
    val wheelbaseCm: Double? = null,
    val trackCm: Double? = null,
    val showWheelHeights: Boolean = false,
) {
    val isValid get() = wheelbaseCm in WHEELBASE && trackCm in TRACK

    companion object {
        val WHEELBASE = 150.0..500.0
        val TRACK = 100.0..250.0
        private operator fun ClosedRange<Double>.contains(v: Double?) = v != null && v >= start && v <= endInclusive
    }
}

data class AppSettings(
    val okPitch: Double = 1.0,
    val okRoll: Double = 1.0,
    val nearLimit: Double = 3.0,
    val smoothingSeconds: Double = 0.5,
    val mode: MountMode = MountMode.BY_HAND,
    val mounts: Map<MountMode, MountConfig> = emptyMap(),
    val vehicle: VehicleProfile = VehicleProfile(),
    val sensorAddress: String? = null,
    val sensorName: String? = null,
    val demo: Boolean = false,
    val profiles: List<CalibrationProfile> = emptyList(),
    /** For each sensor, the internal zero points that its calibration was made with. */
    val knownSensorValues: Map<String, Map<Int, Int>> = emptyMap(),
    val setupDone: Boolean = false,
) {
    /** Identifies the sensor in use. */
    val sensorId get() = if (demo) "demo" else sensorAddress.orEmpty()
    val mountConfig get() = mounts[mode] ?: MountConfig()
    val needsCalibration get() = mode == MountMode.FIXED_ANY && mountConfig.calibratedUp == null

    /** Null when calibration is missing or the chosen front side points up or down. */
    fun mount(): Mount? = if (needsCalibration) null else Mount.create(mountConfig.calibratedUp ?: mode.nominalUp, mountConfig.front)

    fun withMount(change: (MountConfig) -> MountConfig) = copy(mounts = mounts + (mode to change(mountConfig)))
}
