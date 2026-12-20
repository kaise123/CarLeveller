package com.carleveller.data

import android.content.Context
import android.content.SharedPreferences
import com.carleveller.level.SensorSide
import com.carleveller.level.Vec3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Keeps [AppSettings] in shared preferences. Numbers are stored as text to keep full precision. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = state

    fun update(change: (AppSettings) -> AppSettings) {
        state.value = change(state.value)
        save(state.value)
    }

    private fun save(s: AppSettings) {
        val e = prefs.edit().clear()
        fun put(key: String, value: Double?) {
            if (value != null) e.putString(key, value.toString())
        }
        put("okPitch", s.okPitch)
        put("okRoll", s.okRoll)
        put("nearLimit", s.nearLimit)
        put("smoothing", s.smoothingSeconds)
        e.putString("mode", s.mode.name)
        for ((mode, m) in s.mounts) {
            e.putString("${mode.name}.front", m.front.name)
            put("${mode.name}.upX", m.calibratedUp?.x)
            put("${mode.name}.upY", m.calibratedUp?.y)
            put("${mode.name}.upZ", m.calibratedUp?.z)
            put("${mode.name}.pitchOffset", m.pitchOffset)
            put("${mode.name}.rollOffset", m.rollOffset)
        }
        e.putString("vehicle.name", s.vehicle.name)
        put("vehicle.wheelbase", s.vehicle.wheelbaseCm)
        put("vehicle.track", s.vehicle.trackCm)
        e.putBoolean("vehicle.show", s.vehicle.showWheelHeights)
        e.putString("sensor.address", s.sensorAddress)
        e.putString("sensor.name", s.sensorName)
        e.putBoolean("demo", s.demo)
        e.putBoolean("setupDone", s.setupDone)
        e.putString("profiles", JSONArray(s.profiles.map(::toJson)).toString())
        e.putString("knownSensorValues", JSONObject(s.knownSensorValues.mapValues { valuesToJson(it.value) }).toString())
        e.apply()
    }

    private fun toJson(p: CalibrationProfile) = JSONObject().apply {
        put("name", p.name)
        put("savedAt", p.savedAt)
        put("mode", p.mode.name)
        put("front", p.mount.front.name)
        p.mount.calibratedUp?.let { put("up", JSONArray(listOf(it.x, it.y, it.z))) }
        put("pitchOffset", p.mount.pitchOffset)
        put("rollOffset", p.mount.rollOffset)
        put("sensorId", p.sensorId)
        put("sensorName", p.sensorName)
        put("sensorValues", valuesToJson(p.sensorValues))
    }

    private fun profileFrom(o: JSONObject) = CalibrationProfile(
        name = o.getString("name"),
        savedAt = o.getLong("savedAt"),
        mode = MountMode.valueOf(o.getString("mode")),
        mount = MountConfig(
            front = SensorSide.valueOf(o.getString("front")),
            calibratedUp = o.optJSONArray("up")?.let { Vec3(it.getDouble(0), it.getDouble(1), it.getDouble(2)) },
            pitchOffset = o.getDouble("pitchOffset"),
            rollOffset = o.getDouble("rollOffset"),
        ),
        sensorId = o.getString("sensorId"),
        sensorName = o.getString("sensorName"),
        sensorValues = valuesFrom(o.getJSONObject("sensorValues")),
    )

    private fun valuesToJson(values: Map<Int, Int>) = JSONObject(values.mapKeys { it.key.toString() })

    private fun valuesFrom(o: JSONObject) = o.keys().asSequence().associate { it.toInt() to o.getInt(it) }

    /** One unreadable entry must not take the others, or the app, down with it. */
    private fun loadProfiles(): List<CalibrationProfile> {
        val array = runCatching { JSONArray(prefs.getString("profiles", "[]")) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { runCatching { profileFrom(array.getJSONObject(it)) }.getOrNull() }
    }

    private fun loadKnownValues(): Map<String, Map<Int, Int>> = runCatching {
        val o = JSONObject(prefs.getString("knownSensorValues", "{}")!!)
        o.keys().asSequence().associateWith { valuesFrom(o.getJSONObject(it)) }
    }.getOrDefault(emptyMap())

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            okPitch = prefs.double("okPitch") ?: d.okPitch,
            okRoll = prefs.double("okRoll") ?: d.okRoll,
            nearLimit = prefs.double("nearLimit") ?: d.nearLimit,
            smoothingSeconds = prefs.double("smoothing") ?: d.smoothingSeconds,
            mode = prefs.enum<MountMode>("mode") ?: d.mode,
            mounts = MountMode.entries.mapNotNull { mode ->
                val front = prefs.enum<SensorSide>("${mode.name}.front") ?: return@mapNotNull null
                val x = prefs.double("${mode.name}.upX")
                val y = prefs.double("${mode.name}.upY")
                val z = prefs.double("${mode.name}.upZ")
                mode to MountConfig(
                    front = front,
                    calibratedUp = if (x != null && y != null && z != null) Vec3(x, y, z) else null,
                    pitchOffset = prefs.double("${mode.name}.pitchOffset") ?: 0.0,
                    rollOffset = prefs.double("${mode.name}.rollOffset") ?: 0.0,
                )
            }.toMap(),
            vehicle = VehicleProfile(
                name = prefs.getString("vehicle.name", null).orEmpty(),
                wheelbaseCm = prefs.double("vehicle.wheelbase"),
                trackCm = prefs.double("vehicle.track"),
                showWheelHeights = prefs.getBoolean("vehicle.show", false),
            ),
            sensorAddress = prefs.getString("sensor.address", null),
            sensorName = prefs.getString("sensor.name", null),
            demo = prefs.getBoolean("demo", false),
            profiles = loadProfiles(),
            knownSensorValues = loadKnownValues(),
            setupDone = prefs.getBoolean("setupDone", false),
        )
    }

    private fun SharedPreferences.double(key: String) = getString(key, null)?.toDoubleOrNull()

    private inline fun <reified T : Enum<T>> SharedPreferences.enum(key: String): T? =
        getString(key, null)?.let { name -> enumValues<T>().firstOrNull { it.name == name } }
}
