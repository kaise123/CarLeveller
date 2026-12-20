package com.carleveller.sensor

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorCalibrationTest {
    private class Fake(
        val registers: MutableMap<Int, Int>,
        val ignored: Set<Int> = emptySet(),
        val unreadable: Set<Int> = emptySet(),
        val drifting: Set<Int> = emptySet(),
    ) : RegisterPort {
        val sent = mutableListOf<List<Int>>()
        private var reads = 0

        override suspend fun send(command: ByteArray): Boolean {
            val c = command.map { it.toInt() and 0xFF }
            sent += c
            val register = c[2]
            if (register != 0 && register != 0x69 && register !in ignored) registers[register] = (c[3] or (c[4] shl 8)).toShort().toInt()
            return true
        }

        override suspend fun read(register: Int, timeoutMs: Long): RegisterBlock? {
            reads++
            if (register in unreadable) return null
            return RegisterBlock(register, List(8) { (registers[register + it] ?: 0) + if (register + it in drifting) reads else 0 })
        }
    }

    private val mine = mapOf(5 to 12, 6 to -34, 7 to 0, 0x79 to 0, 0x7A to 0)

    @Test fun writesOnlyDifferencesIncludingNegatives() = runTest {
        val sensor = Fake((mine + mapOf(6 to 500, 0x79 to 364)).toMutableMap())
        assertTrue(SensorCalibration.differs(mine, SensorCalibration.read(sensor)))
        assertEquals(mine, SensorCalibration.restore(sensor, mine))
        val writes = sensor.sent.filter { it[2] != 0x69 }
        assertEquals(listOf(listOf(0xFF, 0xAA, 6, 0xDE, 0xFF), listOf(0xFF, 0xAA, 0x79, 0, 0), listOf(0xFF, 0xAA, 0, 0, 0)), writes)
    }

    @Test fun sendsNothingWhenUnchanged() = runTest {
        val sensor = Fake(mine.toMutableMap())
        assertEquals(mine, SensorCalibration.restore(sensor, mine))
        assertTrue(sensor.sent.isEmpty())
    }

    @Test fun refusedValueStaysVisible() = runTest {
        val sensor = Fake((mine + (0x79 to 364)).toMutableMap(), ignored = setOf(0x79))
        assertTrue(SensorCalibration.differs(mine, SensorCalibration.restore(sensor, mine)))
    }

    @Test fun unreadableOrUnsteadyRegistersNeverRaiseAnAlarm() = runTest {
        val now = SensorCalibration.read(Fake(mine.toMutableMap(), unreadable = setOf(0x79), drifting = setOf(7)))
        assertEquals(setOf(5, 6), now.keys)
        assertFalse(SensorCalibration.differs(mine, now))
    }
}
