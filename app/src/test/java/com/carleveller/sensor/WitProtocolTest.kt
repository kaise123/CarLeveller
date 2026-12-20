package com.carleveller.sensor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WitProtocolTest {
    private fun bytes(hex: String) = hex.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    // az = 0x0800 = 1 g, wx = -1 count, roll = 0x2000 = 45 deg, pitch = 0xE000 = -45 deg, yaw = 0x8000 = -180 deg
    private val motion = bytes("55 61 00 00 00 00 00 08 FF FF 00 00 00 00 00 20 00 E0 00 80")

    @Test fun decodesMotionIncludingNegatives() {
        val s = (WitProtocol.parse(motion).single() as WitPacket.Motion).sample
        assertEquals(1.0, s.az, 1e-9)
        assertEquals(-2000.0 / 32768, s.gx, 1e-9)
        assertEquals(45.0, s.roll, 1e-9)
        assertEquals(-45.0, s.pitch, 1e-9)
        assertEquals(-180.0, s.yaw, 1e-9)
    }

    @Test fun decodesDocumentedBatteryReply() {
        val reply = bytes("55 71 64 00 48 03 00 00 AA 00 00 00 00 00 00 00 00 00 00 00")
        val block = (WitProtocol.parse(reply).single() as WitPacket.Registers).block
        assertEquals(0x64, block.start)
        assertEquals(840, block[0x64])
        assertEquals(0xAA, block[0x66])
        assertNull(block[0x63])
        assertNull(block[0x6C])
    }

    @Test fun ignoresMalformedDataAndResynchronises() {
        assertTrue(WitProtocol.parse(ByteArray(0)).isEmpty())
        assertTrue(WitProtocol.parse(motion.copyOf(19)).isEmpty())
        assertTrue(WitProtocol.parse(ByteArray(40) { 0x55 }).isEmpty())
        assertEquals(1, WitProtocol.parse(bytes("00 55 12") + motion).size)
        assertEquals(2, WitProtocol.parse(motion + motion).size)
    }

    @Test fun buildsExactCommands() {
        assertArrayEquals(bytes("FF AA 69 88 B5"), WitProtocol.unlock())
        assertArrayEquals(bytes("FF AA 00 00 00"), WitProtocol.save())
        assertArrayEquals(bytes("FF AA 27 64 00"), WitProtocol.read(0x64))
        assertArrayEquals(bytes("FF AA 24 01 00"), WitProtocol.write(WitProtocol.REG_ALGORITHM, 1))
    }
}
