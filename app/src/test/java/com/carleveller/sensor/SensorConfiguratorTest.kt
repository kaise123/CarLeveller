package com.carleveller.sensor

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SensorConfiguratorTest {
    /** Behaves like the documented firmware: writes need an unlock, and can be ignored or dropped. */
    private class FakeSensor(
        val registers: MutableMap<Int, Int>,
        val ignored: Set<Int> = emptySet(),
        val unreadable: Set<Int> = emptySet(),
        var dropReads: Int = 0,
        val now: () -> Long,
    ) : RegisterPort {
        val sent = mutableListOf<List<Int>>()
        val times = mutableListOf<Long>()
        var unlocked = false
        var saved: Map<Int, Int>? = null

        override suspend fun send(command: ByteArray): Boolean {
            val c = command.map { it.toInt() and 0xFF }
            sent += c
            times += now()
            val value = c[3] or (c[4] shl 8)
            when {
                c[2] == 0x69 -> unlocked = value == 0xB588
                !unlocked -> Unit
                c[2] == 0x00 -> saved = registers.toMap()
                c[2] !in ignored -> registers[c[2]] = value
            }
            return true
        }

        override suspend fun read(register: Int, timeoutMs: Long): RegisterBlock? {
            if (register in unreadable || dropReads-- > 0) return null
            return RegisterBlock(register, List(8) { registers[register + it] ?: 0 })
        }
    }

    private fun factory() = mutableMapOf(0x24 to 0, 0x1F to 4, 0x03 to 6, 0x23 to 0)

    @Test fun writesOnlyWhatDiffersThenSavesAndVerifies() = runTest {
        val sensor = FakeSensor(factory()) { currentTime }
        val result = SensorConfigurator.configure(sensor)
        assertTrue(result.all { it.state == SettingState.VERIFIED })
        assertEquals(listOf(0x24, 0x1F), sensor.sent.map { it[2] }.filter { it != 0x69 && it != 0 })
        assertEquals(1, sensor.saved!![0x24])
        assertEquals(6, sensor.saved!![0x1F])
        assertTrue(sensor.times.zipWithNext().all { (a, b) -> b - a >= 100 })
    }

    @Test fun sendsNothingWhenAlreadyConfigured() = runTest {
        val sensor = FakeSensor(mutableMapOf(0x24 to 1, 0x1F to 6, 0x03 to 6, 0x23 to 0)) { currentTime }
        assertTrue(SensorConfigurator.configure(sensor).all { it.state == SettingState.VERIFIED })
        assertTrue(sensor.sent.isEmpty())
    }

    @Test fun reportsIgnoredSettingAsNotApplied() = runTest {
        val sensor = FakeSensor(factory(), ignored = setOf(0x24)) { currentTime }
        val byName = SensorConfigurator.configure(sensor).associate { it.setting to it.state }
        assertEquals(SettingState.NOT_APPLIED, byName[SensorSetting.ALGORITHM])
        assertEquals(SettingState.VERIFIED, byName[SensorSetting.FILTER])
    }

    @Test fun retriesDroppedReads() = runTest {
        val sensor = FakeSensor(factory(), dropReads = 2) { currentTime }
        assertTrue(SensorConfigurator.configure(sensor).all { it.state == SettingState.VERIFIED })
    }

    @Test fun unreadableIsNeverReportedAsSuccess() = runTest {
        val sensor = FakeSensor(factory(), unreadable = setOf(0x24)) { currentTime }
        fun List<SettingResult>.algorithm() = first { it.setting == SensorSetting.ALGORITHM }.state
        assertEquals(SettingState.UNREADABLE, SensorConfigurator.configure(sensor).algorithm())
        assertEquals(0, sensor.registers[0x24])
        assertEquals(SettingState.UNREADABLE, SensorConfigurator.configure(sensor, writeUnreadable = true).algorithm())
        assertEquals(1, sensor.registers[0x24])
    }
}
