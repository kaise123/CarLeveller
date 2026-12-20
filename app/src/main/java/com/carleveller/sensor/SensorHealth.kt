package com.carleveller.sensor

enum class Charging(val text: String) {
    UNKNOWN("Charging unknown"),
    CHARGING("Charging (est.)"),
    ON_BATTERY("On battery (est.)"),
}

object SensorHealth {
    /** Lowest register value (volts x 100) for each level in WitMotion's published table. */
    private val table = listOf(
        397 to 100, 393 to 90, 387 to 75, 382 to 60, 379 to 50, 377 to 40,
        373 to 30, 370 to 20, 368 to 15, 350 to 10, 340 to 5,
    )

    fun batteryPercent(raw: Int): Int? =
        if (raw <= 0) null else table.firstOrNull { raw >= it.first }?.second ?: 0

    fun temperatureC(raw: Int): Double = raw / 100.0
}

/**
 * Guesses whether the sensor is charging from its battery voltage, because no charging flag is
 * documented. A step change is recognised in under a minute; a slow trend needs five minutes.
 * The last conclusion stands until there is evidence against it.
 */
class ChargingEstimator {
    private data class Point(val timeMs: Long, val raw: Int)

    private val points = ArrayDeque<Point>()
    var state = Charging.UNKNOWN
        private set

    /** Change over the recorded window in volts, or null until there is enough data. */
    var trendVolts: Double? = null
        private set

    fun reset() {
        points.clear()
        trendVolts = null
        state = Charging.UNKNOWN
    }

    fun add(timeMs: Long, raw: Int) {
        if (points.isNotEmpty() && timeMs - points.last().timeMs > MAX_GAP_MS) reset()
        points.addLast(Point(timeMs, raw))
        while (timeMs - points.first().timeMs > WINDOW_MS) points.removeFirst()

        if (points.size >= 6) {
            val step = median(points.takeLast(3)) - median(points.dropLast(3).takeLast(3))
            if (step >= STEP || step <= -STEP) {
                state = if (step > 0) Charging.CHARGING else Charging.ON_BATTERY
                while (points.size > 3) points.removeFirst()
                trendVolts = null
                return
            }
        }
        val span = timeMs - points.first().timeMs
        if (span < TREND_MIN_MS) return
        val change = slopePerMs() * span
        trendVolts = change / 100
        if (change >= TREND) state = Charging.CHARGING
        if (change <= -TREND) state = Charging.ON_BATTERY
    }

    private fun median(p: List<Point>) = p.map { it.raw }.sorted()[p.size / 2]

    private fun slopePerMs(): Double {
        val t0 = points.first().timeMs
        val meanT = points.sumOf { (it.timeMs - t0).toDouble() } / points.size
        val meanV = points.sumOf { it.raw.toDouble() } / points.size
        val covariance = points.sumOf { (it.timeMs - t0 - meanT) * (it.raw - meanV) }
        val variance = points.sumOf { (it.timeMs - t0 - meanT).let { d -> d * d } }
        return if (variance == 0.0) 0.0 else covariance / variance
    }

    private companion object {
        const val WINDOW_MS = 15 * 60_000L
        const val TREND_MIN_MS = 5 * 60_000L
        const val MAX_GAP_MS = 60_000L
        const val STEP = 5
        const val TREND = 1.5
    }
}
