package com.cosmicapex.ui.space

import com.cosmicapex.astro.SpaceUnits
import kotlin.math.log10

/**
 * Which layers of the Space view are visible at which viewing distance. Each layer fades in and out smoothly with log10 of the distance
 * (in light-years), so nothing pops, and a layer that would be a grey smear at the wrong scale is gone.
 */
object SpaceLod {
    private fun au(x: Double) = log10(SpaceUnits.au(x))

    /** Smoothstep from 0 at [a] to 1 at [b] (log10 of light-years), clamped. */
    fun ramp(x: Double, a: Double, b: Double): Double {
        val t = ((x - a) / (b - a)).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    fun solarSystem(logD: Double) = 1 - ramp(logD, au(300.0), au(3000.0))

    /**
     * The Sun itself, which outlasts the rest of the solar system: a star among the stars at the Stars stop and the place where the arrows and
     * the Sun's path start at the Galaxy stop. It goes from 300,000 to 3 million light-years, as the Milky Way becomes one galaxy among others
     * and a dot for the Sun would only sit on the disc's own marker.
     */
    fun sun(logD: Double) = 1 - ramp(logD, log10(3e5), log10(3e6))
    fun stars(logD: Double) = ramp(logD, au(3000.0), au(30000.0)) * (1 - ramp(logD, log10(3e4), log10(3e5)))

    /**
     * How far the single stars' names are shown: fully up to 3,000 light-years and gone at 30,000, as the Milky Way comes in. The named stars
     * are all within a few thousand light-years, so further out they sit on the Sun and their names would only crowd the edge columns,
     * while the stars themselves fade out more slowly as the background of the Galaxy stop.
     */
    fun starNames(logD: Double) = 1 - ramp(logD, log10(3e3), log10(3e4))
    fun milkyWay(logD: Double) = ramp(logD, log10(3e3), log10(3e4)) * (1 - ramp(logD, log10(3e6), log10(3e7)))
    fun localGroup(logD: Double) = ramp(logD, log10(3e4), log10(3e5)) * (1 - ramp(logD, log10(3e7), log10(3e8)))
    fun nearbyGalaxies(logD: Double) = ramp(logD, log10(3e5), log10(3e6))
    fun galaxyField(logD: Double) = ramp(logD, log10(3e6), log10(3e7))
    fun structures(logD: Double) = ramp(logD, log10(3e6), log10(3e7))

    /**
     * How far the arrows have gone over from lengths to scale (0) to lengths that only show the direction (1): from 3,000 to 30,000 light-years,
     * as the Milky Way comes in, so that it is complete at the Galaxy stop and nothing at the Stars stop.
     */
    fun directionOnly(logD: Double) = ramp(logD, log10(3e3), log10(3e4))
}
