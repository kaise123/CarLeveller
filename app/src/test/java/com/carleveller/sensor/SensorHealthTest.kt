package com.carleveller.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class SensorHealthTest {
    @Test fun batteryTableEdges() {
        val expected = mapOf(
            840 to 100, 397 to 100, 396 to 90, 393 to 90, 392 to 75, 387 to 75, 386 to 60, 382 to 60, 381 to 50,
            379 to 50, 378 to 40, 377 to 40, 376 to 30, 373 to 30, 372 to 20, 370 to 20, 369 to 15, 368 to 15,
            367 to 10, 350 to 10, 349 to 5, 340 to 5, 339 to 0,
        )
        expected.forEach { (raw, percent) -> assertEquals("raw $raw", percent, SensorHealth.batteryPercent(raw)) }
        assertNull(SensorHealth.batteryPercent(0))
    }

    @Test fun temperatureBelowZero() {
        val frame = byteArrayOf(0x55, 0x71, 0x40, 0, 0x0C, 0xFE.toByte()) + ByteArray(14)
        val block = (WitProtocol.parse(frame).single() as WitPacket.Registers).block
        assertEquals(-5.0, SensorHealth.temperatureC(block[0x40]!!), 1e-9)
    }

    private fun ChargingEstimator.feed(minutes: Int, startMin: Int = 0, raw: (Double) -> Int) {
        for (i in 0 until minutes * 6) add((startMin * 6L + i) * 10_000, raw(i / 6.0))
    }

    @Test fun plugAndUnplugStepsAreDetectedQuickly() {
        val e = ChargingEstimator()
        e.feed(1) { 380 }
        assertEquals(Charging.UNKNOWN, e.state)
        e.feed(1, 1) { 390 }
        assertEquals(Charging.CHARGING, e.state)
        e.feed(1, 2) { 381 }
        assertEquals(Charging.ON_BATTERY, e.state)
    }

    @Test fun slowTrends() {
        assertEquals(Charging.CHARGING, ChargingEstimator().apply { feed(15) { 375 + (it * 0.5).toInt() } }.state)
        assertEquals(Charging.ON_BATTERY, ChargingEstimator().apply { feed(15) { 385 - (it * 0.2).toInt() } }.state)
    }

    @Test fun flatOrNoisyVoltageStaysUnknown() {
        assertEquals(Charging.UNKNOWN, ChargingEstimator().apply { feed(30) { 385 } }.state)
        val random = Random(1)
        repeat(50) {
            assertEquals(Charging.UNKNOWN, ChargingEstimator().apply { feed(30) { 385 + random.nextInt(-1, 2) } }.state)
        }
    }

    @Test fun singleSpikeIsIgnoredAndGapForgets() {
        val e = ChargingEstimator()
        e.feed(2) { if (it in 0.9..1.1) 400 else 385 }
        assertEquals(Charging.UNKNOWN, e.state)
        e.feed(1, 2) { 395 }
        assertEquals(Charging.CHARGING, e.state)
        e.feed(1, 10) { 395 }
        assertEquals(Charging.UNKNOWN, e.state)
    }
}
