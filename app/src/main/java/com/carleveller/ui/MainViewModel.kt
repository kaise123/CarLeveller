package com.carleveller.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.carleveller.data.AppSettings
import com.carleveller.data.CalibrationProfile
import com.carleveller.data.MountMode
import com.carleveller.data.SettingsStore
import com.carleveller.level.Calibration
import com.carleveller.level.Capture
import com.carleveller.level.CaptureResult
import com.carleveller.level.LevelEngine
import com.carleveller.level.LevelResult
import com.carleveller.level.Vec3
import com.carleveller.level.WheelHeights
import com.carleveller.level.upFromAngles
import com.carleveller.sensor.BleSensorClient
import com.carleveller.sensor.BluetoothPermissions
import com.carleveller.sensor.ChargingEstimator
import com.carleveller.sensor.Connection
import com.carleveller.sensor.DemoSensorClient
import com.carleveller.sensor.FoundSensor
import com.carleveller.sensor.MotionSample
import com.carleveller.sensor.SensorCalibration
import com.carleveller.sensor.SensorClient
import com.carleveller.sensor.SensorConfigurator
import com.carleveller.sensor.SensorHealth
import com.carleveller.sensor.SensorScanner
import com.carleveller.sensor.WitProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    val settings: StateFlow<AppSettings> = store.settings

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live
    private val _scan = MutableStateFlow(ScanState())
    val scan: StateFlow<ScanState> = _scan
    private val _calibration = MutableStateFlow<CalibrationState>(CalibrationState.Idle)
    val calibration: StateFlow<CalibrationState> = _calibration
    private val _profile = MutableStateFlow(ProfileState())
    val profile: StateFlow<ProfileState> = _profile
    val screen = MutableStateFlow(if (settings.value.setupDone) Screen.LEVEL else Screen.SETUP)

    private val engine = LevelEngine()
    private val charging = ChargingEstimator()
    private var client: SensorClient? = null
    private var session: Job? = null
    private var sessionScope: CoroutineScope? = null
    private var scanJob: Job? = null
    private var calibrationJob: Job? = null
    private var visible = false

    /** Configuration and health checks both use register reads, so they take turns. */
    private val registerAccess = Mutex()

    private var lastSampleMs: Long? = null
    private var batteryMs = 0L
    private var temperatureMs = 0L
    private val arrivals = ArrayDeque<Long>()

    private fun now() = SystemClock.elapsedRealtime()

    fun start() {
        visible = true
        connect()
    }

    /** Drops the connection in the background to save the sensor's battery. */
    fun stop() {
        visible = false
        endScan()
        cancelCalibration()
        disconnect()
    }

    fun updateSettings(change: (AppSettings) -> AppSettings) {
        val before = settings.value
        store.update(change)
        val after = settings.value
        if (before.demo != after.demo || before.sensorAddress != after.sensorAddress) connect()
    }

    fun useSensor(sensor: FoundSensor) {
        endScan()
        store.update { it.copy(sensorAddress = sensor.address, sensorName = sensor.name, demo = false) }
        connect()
    }

    fun permissionsChanged() = connect()

    private fun disconnect() {
        session?.cancel()
        session = null
        sessionScope = null
        client?.close()
        client = null
        engine.reset()
        charging.reset()
        arrivals.clear()
        lastSampleMs = null
        _live.value = LiveState()
    }

    private fun connect() {
        disconnect()
        if (!visible) return
        val s = settings.value
        val address = s.sensorAddress
        val c = when {
            s.demo -> DemoSensorClient(viewModelScope)
            address == null -> null
            !BluetoothPermissions.granted(getApplication()) -> {
                _live.value = LiveState(connection = Connection.PERMISSION_NEEDED)
                null
            }
            else -> BleSensorClient(getApplication(), viewModelScope, address)
        } ?: return
        client = c
        session = viewModelScope.launch {
            sessionScope = this
            launch { c.samples.collect { onSample(it) } }
            launch { watchForStaleData() }
            c.connection.collectLatest { state ->
                _live.update { it.copy(connection = state) }
                if (state == Connection.CONNECTED) {
                    configure(c, force = false)
                    checkSensorCalibration(c)
                    while (true) {
                        checkHealth(c)
                        delay(HEALTH_INTERVAL_MS)
                    }
                }
            }
        }
    }

    private fun onSample(sample: MotionSample) {
        val now = now()
        lastSampleMs = now
        arrivals.addLast(now)
        while (now - arrivals.first() > 3000) arrivals.removeFirst()
        val span = now - arrivals.first()
        val s = settings.value
        val result = engine.onSample(sample, now, s)
        val reading = (result as? LevelResult.Ok)?.reading
        _live.update {
            it.copy(
                sample = sample,
                reading = reading,
                problem = (result as? LevelResult.Blocked)?.problem,
                wheels = reading?.let { r -> wheelHeights(r.pitch, r.roll, hide = r.moving || r.isLevel) },
                packetsPerSecond = if (span > 500) (arrivals.size - 1) * 1000.0 / span else null,
            )
        }
    }

    private fun wheelHeights(pitch: Double, roll: Double, hide: Boolean): WheelHeights? {
        val v = settings.value.vehicle
        val wheelbase = v.wheelbaseCm ?: return null
        val track = v.trackCm ?: return null
        return if (hide || !v.showWheelHeights || !v.isValid) null else WheelHeights.of(pitch, roll, wheelbase, track)
    }

    /** A frozen number could wrongly look level, so readings are blanked as soon as data stops. */
    private suspend fun watchForStaleData() {
        while (true) {
            delay(200)
            val now = now()
            val last = lastSampleMs
            if (last != null && now - last > SIGNAL_TIMEOUT_MS) {
                lastSampleMs = null
                arrivals.clear()
                engine.reset()
                _live.update { it.copy(sample = null, reading = null, problem = null, wheels = null, packetsPerSecond = null) }
            }
            val health = _live.value.health
            if (health.volts != null && now - batteryMs > HEALTH_TIMEOUT_MS) {
                charging.reset()
                _live.update { it.copy(health = HealthState(temperatureC = it.health.temperatureC)) }
            }
            if (health.temperatureC != null && now - temperatureMs > HEALTH_TIMEOUT_MS) {
                _live.update { it.copy(health = it.health.copy(temperatureC = null)) }
            }
        }
    }

    fun configureAgain() {
        val c = client ?: return
        if (!_live.value.configuring) sessionScope?.launch { configure(c, force = true) }
    }

    private suspend fun configure(c: SensorClient, force: Boolean) = registerAccess.withLock {
        _live.update { it.copy(configuring = true) }
        try {
            val result = SensorConfigurator.configure(c, writeUnreadable = force)
            _live.update { it.copy(config = result) }
        } finally {
            _live.update { it.copy(configuring = false) }
        }
    }

    private fun knownSensorValues() = settings.value.run { knownSensorValues[sensorId].orEmpty() }

    private fun rememberSensorValues(values: Map<Int, Int>) =
        store.update { it.copy(knownSensorValues = it.knownSensorValues + (it.sensorId to values)) }

    /** Notices if something else has recalibrated the sensor since this app last used it. */
    private suspend fun checkSensorCalibration(c: SensorClient) = registerAccess.withLock {
        val current = SensorCalibration.read(c)
        val known = knownSensorValues()
        if (current.keys.any { it !in known }) rememberSensorValues(current + known)
        _live.update { it.copy(sensorValues = current, sensorChanged = SensorCalibration.differs(known, current)) }
    }

    /** Accepts the sensor's present zero points as the right ones. */
    fun keepSensorCalibration() {
        val current = _live.value.sensorValues
        if (current.isNotEmpty()) rememberSensorValues(knownSensorValues() + current)
        _live.update { it.copy(sensorChanged = false) }
    }

    fun restoreSensorCalibration() = restore(knownSensorValues(), "Sensor calibration restored.")

    fun saveProfile(name: String) {
        val s = settings.value
        val saved = CalibrationProfile(
            name = name.trim(),
            savedAt = System.currentTimeMillis(),
            mode = s.mode,
            mount = s.mountConfig,
            sensorId = s.sensorId,
            sensorName = if (s.demo) "Demo" else s.sensorName.orEmpty(),
            // The values this calibration was made with, not ones another app may have left behind.
            sensorValues = knownSensorValues(),
        )
        store.update { it.copy(profiles = it.profiles + saved) }
        _profile.value = if (saved.sensorValues.isEmpty()) {
            ProfileState(message = "Saved, without the sensor's internal values because they could not be read.", warning = true)
        } else {
            ProfileState(message = "Saved “${saved.name}”.")
        }
    }

    fun deleteProfile(profile: CalibrationProfile) {
        store.update { it.copy(profiles = it.profiles - profile) }
        _profile.value = ProfileState()
    }

    fun restoreProfile(profile: CalibrationProfile) {
        if (profile.sensorId != settings.value.sensorId) {
            _profile.value = ProfileState(message = "This was saved with a different sensor, so it does not fit this one.", warning = true)
            return
        }
        cancelCalibration()
        store.update {
            it.copy(mode = profile.mode, mounts = it.mounts + (profile.mode to profile.mount))
        }
        engine.reset()
        if (profile.sensorValues.isEmpty()) {
            _profile.value = ProfileState(message = "Restored “${profile.name}”. It holds no internal sensor values.", warning = true)
            return
        }
        rememberSensorValues(knownSensorValues() + profile.sensorValues)
        restore(profile.sensorValues, "Restored “${profile.name}”.")
    }

    private fun restore(values: Map<Int, Int>, success: String) {
        val c = client
        val scope = sessionScope
        if (c == null || scope == null || _live.value.connection != Connection.CONNECTED) {
            _live.update { it.copy(sensorChanged = SensorCalibration.differs(values, it.sensorValues)) }
            _profile.value = ProfileState(message = "Connect the sensor, then restore again to finish.", warning = true)
            return
        }
        if (_profile.value.busy) return
        _profile.value = ProfileState(busy = true, message = "Restoring…")
        scope.launch {
            var outcome = ProfileState(message = "The connection was lost. Restore again.", warning = true)
            try {
                val now = registerAccess.withLock { SensorCalibration.restore(c, values) }
                val complete = values.all { (register, value) -> now[register] == value }
                _live.update {
                    it.copy(sensorValues = it.sensorValues + now, sensorChanged = SensorCalibration.differs(values, now))
                }
                engine.reset()
                outcome = if (complete) {
                    ProfileState(message = success)
                } else {
                    ProfileState(message = "The sensor did not accept all of its values. Check it against a level, and recalibrate if needed.", warning = true)
                }
            } finally {
                _profile.value = outcome
            }
        }
    }

    fun clearProfileMessage() {
        if (!_profile.value.busy) _profile.value = ProfileState()
    }

    private suspend fun checkHealth(c: SensorClient) = registerAccess.withLock {
        val raw = c.read(WitProtocol.REG_BATTERY)?.get(WitProtocol.REG_BATTERY)
        val percent = raw?.let(SensorHealth::batteryPercent)
        if (raw != null && percent != null) {
            batteryMs = now()
            charging.add(batteryMs, raw)
            _live.update {
                it.copy(
                    health = it.health.copy(
                        batteryPercent = percent,
                        volts = raw / 100.0,
                        trendVolts = charging.trendVolts,
                        charging = charging.state,
                    ),
                )
            }
        }
        c.read(WitProtocol.REG_TEMPERATURE)?.get(WitProtocol.REG_TEMPERATURE)?.let { t ->
            temperatureMs = now()
            _live.update { it.copy(health = it.health.copy(temperatureC = SensorHealth.temperatureC(t))) }
        }
        val rssi = c.readRssi()
        _live.update { it.copy(rssi = rssi) }
    }

    fun startScan() {
        endScan()
        // Connection attempts compete with scanning on some phones, so pause them.
        if (_live.value.connection != Connection.CONNECTED) disconnect()
        scanJob = viewModelScope.launch {
            _scan.value = ScanState(scanning = true)
            var error: String? = null
            withTimeoutOrNull(SCAN_MS) {
                SensorScanner.scan(getApplication())
                    .catch { error = it.message }
                    .collect { sensor ->
                        _scan.update { s -> s.copy(found = s.found.filter { it.address != sensor.address }.plus(sensor).sortedBy { it.address }) }
                    }
            }
            _scan.update {
                val nothing = "No sensor found. Check that it is switched on and not connected to another app."
                it.copy(scanning = false, message = error ?: nothing.takeIf { _ -> it.found.isEmpty() })
            }
        }
    }

    /** Leaves the search without choosing, and goes back to the sensor already in use. */
    fun stopScan() {
        if (scanJob == null) return
        endScan()
        if (client == null) connect()
    }

    private fun endScan() {
        scanJob?.cancel()
        scanJob = null
        _scan.value = ScanState()
    }

    /** Uses the present position as level. */
    fun calibrateKnownLevel() = capture(null) { saveLevel(it.up, turn = null) }

    /** Called once for each half of the two-way method; [first] is the earlier capture, if any. */
    fun calibrateTwoWay(first: Capture?) = capture(first) { capture ->
        if (first == null) {
            _calibration.value = CalibrationState.TurnAround(capture)
        } else {
            val up = Calibration.twoWay(first, capture)
            // Heading is only meaningful while the sensor lies roughly flat.
            val turn = Calibration.turnBetween(first, capture).takeIf { abs(capture.up.z) > 0.7 }
            if (up == null) {
                _calibration.value = CalibrationState.Failed("The two positions don't match. Start again.")
            } else {
                saveLevel(up, turn)
            }
        }
    }

    private fun saveLevel(up: Vec3, turn: Double?) {
        val mode = settings.value.mode
        val flat = mode != MountMode.FIXED_ANY
        val correction = up.angleToDeg(mode.nominalUp)
        if (flat && correction > MAX_FLAT_CORRECTION_DEG) {
            _calibration.value = CalibrationState.Failed(
                "The sensor is %.0f° from flat with its label %s. Correct it, or choose another mounting type."
                    .format(correction, if (mode == MountMode.FIXED_UNDER) "down" else "up"),
            )
            return
        }
        // The new reference belongs with the sensor's present zero points.
        keepSensorCalibration()
        // This replaces the old reference, so a trim made for that one no longer applies.
        updateSettings { s -> s.withMount { it.copy(calibratedUp = up, pitchOffset = 0.0, rollOffset = 0.0) } }
        engine.reset()
        _calibration.value = when {
            turn != null && turn < 150 -> CalibrationState.Done(
                "Saved, but the sensor measured a turn of only %.0f° instead of 180°. Repeat this if it was not a half turn.".format(turn),
                warning = true,
            )
            flat -> CalibrationState.Done("Calibrated. Correction: %.1f°".format(correction))
            else -> CalibrationState.Done("Calibrated.")
        }
    }

    private fun capture(first: Capture?, onDone: (Capture) -> Unit) {
        val c = client
        calibrationJob?.cancel()
        calibrationJob = viewModelScope.launch {
            _calibration.value = CalibrationState.Capturing
            when (val result = if (c == null) CaptureResult.Failed("No sensor connected.") else collectSamples(c)) {
                is CaptureResult.Failed -> _calibration.value = CalibrationState.Failed(result.reason, first)
                is CaptureResult.Ok -> onDone(result.capture)
            }
        }
    }

    private suspend fun collectSamples(c: SensorClient): CaptureResult {
        delay(500) // let the tap on the screen settle
        val samples = mutableListOf<MotionSample>()
        withTimeoutOrNull(Calibration.CAPTURE_MS) { c.samples.collect { samples += it } }
        return Calibration.capture(samples)
    }

    fun cancelCalibration() {
        calibrationJob?.cancel()
        _calibration.value = CalibrationState.Idle
    }

    fun clearCalibration() {
        updateSettings { s -> s.withMount { it.copy(calibratedUp = null) } }
        engine.reset()
        cancelCalibration()
    }

    /** Sets the front from whichever side is lifted now. Returns false if that is unclear. */
    fun detectFront(): Boolean {
        val sample = _live.value.sample ?: return false
        val s = settings.value
        val level = s.mountConfig.calibratedUp ?: s.mode.nominalUp
        val side = Calibration.detectFront(level, upFromAngles(sample.roll, sample.pitch), s.mode.sides) ?: return false
        updateSettings { it.withMount { m -> m.copy(front = side) } }
        return true
    }

    private companion object {
        const val SIGNAL_TIMEOUT_MS = 1_000L
        const val HEALTH_INTERVAL_MS = 10_000L
        const val HEALTH_TIMEOUT_MS = 30_000L
        const val SCAN_MS = 30_000L
        const val MAX_FLAT_CORRECTION_DEG = 15.0
    }
}
