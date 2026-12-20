package com.carleveller.sensor

import com.carleveller.level.upFromAngles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A made-up sensor that drifts in and out of level, for trying the app without hardware. */
class DemoSensorClient(scope: CoroutineScope) : SensorClient {
    override val connection = MutableStateFlow(Connection.CONNECTED)
    override val samples = MutableSharedFlow<MotionSample>(extraBufferCapacity = 16)

    private val registers = mutableMapOf(
        WitProtocol.REG_RATE to 6, WitProtocol.REG_BANDWIDTH to 6,
        WitProtocol.REG_ORIENTATION to 0, WitProtocol.REG_ALGORITHM to 1,
        WitProtocol.REG_BATTERY to 385, WitProtocol.REG_TEMPERATURE to 2350,
    )

    private val job = scope.launch {
        var t = 0.0
        while (true) {
            samples.emit(sampleAt(t))
            delay(100)
            t += 0.1
        }
    }

    /** With the Y arrow forward, sensor roll shows as vehicle pitch and sensor pitch as vehicle roll. */
    private fun sampleAt(t: Double): MotionSample {
        val roll = 4.0 * sin(2 * PI * t / 40)
        val pitch = 2.5 * cos(2 * PI * t / 56)
        val up = upFromAngles(roll, pitch)
        return MotionSample(up.x, up.y, up.z, 0.0, 0.0, 0.0, roll, pitch, 0.0)
    }

    override suspend fun send(command: ByteArray): Boolean {
        registers[command[2].toInt()] = (command[3].toInt() and 0xFF) or (command[4].toInt() shl 8)
        return true
    }

    override suspend fun read(register: Int, timeoutMs: Long): RegisterBlock {
        delay(30)
        return RegisterBlock(register, List(8) { registers[register + it] ?: 0 })
    }

    override suspend fun readRssi(): Int = -50
    override fun close() = job.cancel()
}
