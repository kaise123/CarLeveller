package com.carleveller.level

import kotlin.math.abs

enum class Zone { OK, NEAR, OUT }

/** Classifies an angle, with a margin on the way out so the colour does not flicker at an edge. */
class ZoneTracker(private val margin: Double = 0.2) {
    private var zone = Zone.OUT

    fun update(angle: Double, okLimit: Double, nearLimit: Double): Zone {
        val a = abs(angle)
        val okEdge = if (zone == Zone.OK) okLimit + margin else okLimit
        val nearEdge = if (zone != Zone.OUT) nearLimit + margin else nearLimit
        zone = when {
            a <= okEdge -> Zone.OK
            a <= nearEdge -> Zone.NEAR
            else -> Zone.OUT
        }
        return zone
    }
}

object Guidance {
    fun pitch(pitch: Double, zone: Zone) = when {
        zone == Zone.OK -> null
        pitch > 0 -> "Nose high"
        else -> "Nose low"
    }

    fun roll(roll: Double, zone: Zone) = when {
        zone == Zone.OK -> null
        roll > 0 -> "Right side low"
        else -> "Left side low"
    }
}
