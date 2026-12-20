package com.carleveller.sensor

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

enum class Connection(val text: String) {
    NO_SENSOR("No sensor chosen"),
    PERMISSION_NEEDED("Bluetooth not allowed"),
    BLUETOOTH_OFF("Bluetooth is off"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting"),
    ;

    /** The app is trying to reach a sensor that may be switched off. */
    val isWaiting get() = this == CONNECTING || this == RECONNECTING
}

/** A connection to one sensor. It keeps reconnecting on its own until [close]. */
interface SensorClient : RegisterPort {
    val connection: StateFlow<Connection>
    val samples: SharedFlow<MotionSample>

    suspend fun readRssi(): Int?
    fun close()
}
