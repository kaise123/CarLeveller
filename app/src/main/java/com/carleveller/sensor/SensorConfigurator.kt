package com.carleveller.sensor

import kotlinx.coroutines.delay

/** Raw command access to a connected sensor. */
interface RegisterPort {
    suspend fun send(command: ByteArray): Boolean
    suspend fun read(register: Int, timeoutMs: Long = 1000): RegisterBlock?
}

enum class SensorSetting(val label: String, val register: Int, val target: Int, val targetText: String) {
    ALGORITHM("Algorithm", WitProtocol.REG_ALGORITHM, 1, "6-axis"),
    FILTER("Vibration filter", WitProtocol.REG_BANDWIDTH, 6, "5 Hz"),
    RATE("Output rate", WitProtocol.REG_RATE, 6, "10 Hz"),
    ORIENTATION("Orientation", WitProtocol.REG_ORIENTATION, 0, "Horizontal"),
}

enum class SettingState { VERIFIED, NOT_APPLIED, UNREADABLE }

data class SettingResult(val setting: SensorSetting, val value: Int?) {
    val state = when (value) {
        null -> SettingState.UNREADABLE
        setting.target -> SettingState.VERIFIED
        else -> SettingState.NOT_APPLIED
    }
}

/**
 * Puts the sensor in the mode this app wants. Settings are read first and only written when they
 * differ, which spares the sensor's flash memory, and success always means a matching read-back.
 */
object SensorConfigurator {
    private const val COMMAND_GAP_MS = 150L

    /** [writeUnreadable] also writes settings whose current value could not be read. */
    suspend fun configure(port: RegisterPort, writeUnreadable: Boolean = false): List<SettingResult> {
        val before = SensorSetting.entries.map { check(port, it) }
        val toWrite = before.filter {
            it.state == SettingState.NOT_APPLIED || (writeUnreadable && it.state == SettingState.UNREADABLE)
        }
        if (toWrite.isEmpty()) return before

        for (item in toWrite) {
            sendSpaced(port, WitProtocol.unlock())
            sendSpaced(port, WitProtocol.write(item.setting.register, item.setting.target))
        }
        sendSpaced(port, WitProtocol.unlock())
        sendSpaced(port, WitProtocol.save())
        delay(COMMAND_GAP_MS * 2)
        return before.map { if (it in toWrite) check(port, it.setting) else it }
    }

    private suspend fun check(port: RegisterPort, setting: SensorSetting): SettingResult {
        repeat(3) {
            val value = port.read(setting.register)?.get(setting.register)
            if (value != null) return SettingResult(setting, value)
        }
        return SettingResult(setting, null)
    }

    private suspend fun sendSpaced(port: RegisterPort, command: ByteArray) {
        port.send(command)
        delay(COMMAND_GAP_MS)
    }
}
