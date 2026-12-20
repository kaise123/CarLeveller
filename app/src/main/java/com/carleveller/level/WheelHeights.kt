package com.carleveller.level

import kotlin.math.roundToInt
import kotlin.math.sin

/** Centimetres to raise each wheel. The highest wheel stays put, so nothing is ever negative. */
data class WheelHeights(val frontLeft: Int, val frontRight: Int, val rearLeft: Int, val rearRight: Int) {
    companion object {
        fun of(pitchDeg: Double, rollDeg: Double, wheelbaseCm: Double, trackCm: Double): WheelHeights {
            val lengthwise = wheelbaseCm / 2 * sin(Math.toRadians(pitchDeg))
            val sideways = trackCm / 2 * sin(Math.toRadians(rollDeg))
            val heights = listOf(
                lengthwise + sideways, lengthwise - sideways, -lengthwise + sideways, -lengthwise - sideways,
            )
            val top = heights.max()
            val raise = heights.map { (top - it).roundToInt() }
            return WheelHeights(raise[0], raise[1], raise[2], raise[3])
        }
    }
}
