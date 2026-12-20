package com.carleveller.sensor

/** One default (0x61) sensor report. Acceleration in g, rates in deg/s, angles in degrees. */
data class MotionSample(
    val ax: Double, val ay: Double, val az: Double,
    val gx: Double, val gy: Double, val gz: Double,
    val roll: Double, val pitch: Double, val yaw: Double,
)

/** Reply to a register read: eight consecutive 16-bit registers beginning at [start]. */
data class RegisterBlock(val start: Int, val values: List<Int>) {
    operator fun get(register: Int): Int? = values.getOrNull(register - start)
}

sealed interface WitPacket {
    data class Motion(val sample: MotionSample) : WitPacket
    data class Registers(val block: RegisterBlock) : WitPacket
}

/** WitMotion BLE 5.0 protocol: fixed 20-byte reports and five-byte commands. */
object WitProtocol {
    const val FRAME_SIZE = 20
    const val REG_SAVE = 0x00
    const val REG_RATE = 0x03
    const val REG_BANDWIDTH = 0x1F
    const val REG_ORIENTATION = 0x23
    const val REG_ALGORITHM = 0x24
    const val REG_TEMPERATURE = 0x40
    const val REG_BATTERY = 0x64
    private const val REG_READ = 0x27
    private const val REG_KEY = 0x69
    private const val UNLOCK_VALUE = 0xB588

    fun write(register: Int, value: Int): ByteArray = byteArrayOf(
        0xFF.toByte(), 0xAA.toByte(), register.toByte(), value.toByte(), (value shr 8).toByte(),
    )

    fun read(register: Int): ByteArray = write(REG_READ, register)
    fun unlock(): ByteArray = write(REG_KEY, UNLOCK_VALUE)
    fun save(): ByteArray = write(REG_SAVE, 0)

    /** Extracts every complete frame, skipping bytes that do not start one. */
    fun parse(data: ByteArray): List<WitPacket> {
        val packets = mutableListOf<WitPacket>()
        var i = 0
        while (i + FRAME_SIZE <= data.size) {
            val packet = if (data[i] == 0x55.toByte()) parseFrame(data, i) else null
            if (packet != null) {
                packets += packet
                i += FRAME_SIZE
            } else {
                i++
            }
        }
        return packets
    }

    private fun parseFrame(d: ByteArray, at: Int): WitPacket? {
        fun int16(offset: Int) = (d[at + offset].toInt() and 0xFF) or (d[at + offset + 1].toInt() shl 8)
        return when (d[at + 1].toInt()) {
            0x61 -> {
                fun scaled(index: Int, range: Double) = int16(2 + index * 2) / 32768.0 * range
                WitPacket.Motion(
                    MotionSample(
                        scaled(0, 16.0), scaled(1, 16.0), scaled(2, 16.0),
                        scaled(3, 2000.0), scaled(4, 2000.0), scaled(5, 2000.0),
                        scaled(6, 180.0), scaled(7, 180.0), scaled(8, 180.0),
                    ),
                )
            }
            0x71 -> WitPacket.Registers(
                RegisterBlock(int16(2) and 0xFFFF, List(8) { int16(4 + it * 2) }),
            )
            else -> null
        }
    }
}
