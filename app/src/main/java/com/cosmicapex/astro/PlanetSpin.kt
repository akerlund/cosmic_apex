package com.cosmicapex.astro

import kotlin.math.PI
import kotlin.math.abs

/**
 * How fast each planet turns: its equatorial radius and its sidereal rotation period, from the NASA NSSDCA planetary fact sheets
 * (nssdc.gsfc.nasa.gov/planetary/factsheet/, the page of each planet; see docs/SOURCES.md). The period is relative to the stars, and negative
 * for a planet that turns backwards (Venus, Uranus). The fact sheets give Jupiter's and Saturn's periods in System III coordinates and Uranus's
 * and Neptune's in magnetic coordinates from Voyager 2, and the four giants' radii at the 1 bar level.
 */
object PlanetSpin {
    private class Spin(val radiusKm: Double, val periodHours: Double)

    private val table = mapOf(
        "mercury" to Spin(2440.5, 1407.6),
        "venus" to Spin(6051.8, -5832.6),
        "earth" to Spin(6378.137, 23.9345),
        "mars" to Spin(3396.2, 24.6229),
        "jupiter" to Spin(71492.0, 9.9250),
        "saturn" to Spin(60268.0, 10.656),
        "uranus" to Spin(25559.0, -17.24),
        "neptune" to Spin(24764.0, 16.11),
    )

    /** The speed of a point on [p]'s equator as the planet turns, km/s, or null if it is not in the table. */
    fun equatorKmS(p: Planet): Double? = table[p.id]?.let { 2 * PI * it.radiusKm / (abs(it.periodHours) * 3600) }

    /** [p]'s equatorial radius, km (for the Giants at the 1 bar level), or null if it is not in the table. */
    fun radiusKm(p: Planet): Double? = table[p.id]?.radiusKm

    /** [p]'s sidereal rotation period in hours, negative if it turns backwards, or null if it is not in the table. */
    fun periodHours(p: Planet): Double? = table[p.id]?.periodHours
}
