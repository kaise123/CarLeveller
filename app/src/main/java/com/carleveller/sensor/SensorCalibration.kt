package com.carleveller.sensor

import kotlinx.coroutines.delay

/**
 * The zero points kept inside the sensor. Other apps can change them ("calibrate", "set angle
 * reference"), which shifts every reading, so they are remembered and can be put back.
 */
object SensorCalibration {
    private const val ACCELERATION_ZERO = 0x05 // X, Y, Z
    private const val ANGLE_REFERENCE = 0x79 // roll, pitch
    private val blocks = mapOf(ACCELERATION_ZERO to 3, ANGLE_REFERENCE to 2)
    private const val COMMAND_GAP_MS = 150L

    /** Register values by address. Anything missing, or not the same twice running, is left out. */
    suspend fun read(port: RegisterPort): Map<Int, Int> {
        val first = readOnce(port)
        val second = readOnce(port)
        return first.filter { (register, value) -> second[register] == value }
    }

    private suspend fun readOnce(port: RegisterPort): Map<Int, Int> = buildMap {
        for ((start, count) in blocks) {
            val block = port.read(start) ?: port.read(start) ?: continue
            for (register in start until start + count) block[register]?.let { put(register, it) }
        }
    }

    /** Whether any value known on both sides is different. */
    fun differs(saved: Map<Int, Int>, current: Map<Int, Int>): Boolean =
        saved.any { (register, value) -> register in current && current[register] != value }

    /** Writes back whatever differs from [saved] and returns what the sensor then reports. */
    suspend fun restore(port: RegisterPort, saved: Map<Int, Int>): Map<Int, Int> {
        val current = read(port)
        val changes = saved.filter { (register, value) -> current[register] != value }
        if (changes.isEmpty()) return current
        suspend fun send(command: ByteArray) {
            port.send(command)
            delay(COMMAND_GAP_MS)
        }
        for ((register, value) in changes) {
            send(WitProtocol.unlock())
            send(WitProtocol.write(register, value))
        }
        send(WitProtocol.unlock())
        send(WitProtocol.save())
        delay(COMMAND_GAP_MS * 2)
        return read(port)
    }
}
