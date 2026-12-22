package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import kotlin.math.floor

/**
 * The light pulse that runs along each planet's orbit in the Sky view, from the planet in the direction it travels round the Sun
 * (pure, no Android). The planets take turns, so that two at most are lit at any moment and the sky does not flash.
 */
object OrbitPulse {
    /** Seconds between two pulses of the same planet. */
    const val PERIOD_S = 12.0

    /** Seconds one pulse takes from the planet to the end of its run. */
    const val ACTIVE_S = 3.0

    /** How far along its orbit the head gets, as a fraction of one lap (a quarter of a lap, 90° of mean longitude). */
    const val REACH = 0.25

    /** The length of the lit streak behind the head, as a fraction of one lap. */
    const val TAIL = 0.06

    /** How far planet [index] of [count] has come in its pulse at [tSec], 0 to 1, or −1 while it rests. The planets start evenly spread over the period. */
    fun progress(tSec: Double, index: Int, count: Int): Double {
        val offset = PERIOD_S * index / count
        val ph = ((tSec - offset) % PERIOD_S + PERIOD_S) % PERIOD_S
        return if (ph < ACTIVE_S) ph / ACTIVE_S else -1.0
    }

    /**
     * The point at the fractional index [k] of a closed orbit sampled as unit vectors, by interpolation along the chord and renormalised,
     * so the ball moves smoothly between the samples. [k] is clamped to the ends.
     */
    fun pointAt(orbit: List<Vec3>, k: Double): Vec3 {
        val kk = k.coerceIn(0.0, (orbit.size - 1).toDouble())
        val i = floor(kk).toInt().coerceAtMost(orbit.size - 2)
        val f = kk - i
        return (orbit[i] * (1.0 - f) + orbit[i + 1] * f).normalized()
    }
}
