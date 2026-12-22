package com.cosmicapex.astro

import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The Andromeda Galaxy (M31). Position: NED. Distance: McConnachie et al. 2005. Size and tilt: the RC3 catalogue (de Vaucouleurs et al.
 * 1991), row NGC 224 of NASA HEASARC's table rc3. See docs/SOURCES.md.
 */
object Andromeda {
    /** J2000, NED: RA 10.68479°, Dec +41.26906°. Proper motion is negligible on the timescales we show. */
    const val RA_DEG = 10.68479
    const val DEC_DEG = 41.26906

    /**
     * RC3 for NGC 224: log D25 = 3.28 ± 0.01, with D25 the major diameter in units of 0.1′ at the isophote of 25 B-mag per square arcsecond,
     * and log R25 = 0.49 ± 0.02, with R25 the ratio of the major to the minor diameter at that isophote.
     */
    const val LOG_D25 = 3.28
    const val LOG_R25 = 0.49

    /** Apparent size in degrees, the D25 ellipse: 10^3.28 × 0.1′ = 190.5′ by 190.5′ / 10^0.49 = 61.7′, about six full Moons long. */
    val MAJOR_DEG = 10.0.pow(LOG_D25) / 10.0 / 60.0
    val MINOR_DEG = MAJOR_DEG / 10.0.pow(LOG_R25)

    /**
     * Tilt (position angle) of the major axis, degrees from north towards east: RC3's 35°, given for the equinox 1950.0. Precession to J2000
     * turns north at M31 by about 0.07°, well inside the catalogue's whole degrees, so the value is used as it is.
     */
    const val POSITION_ANGLE_DEG = 35.0

    /** Distance in millions of light-years: 785 ± 25 kpc = 2.56 ± 0.08 (tip of the red giant branch, McConnachie et al. 2005, MNRAS 356, 979). */
    const val DISTANCE_MLY = 2.56

    /**
     * Radial velocity relative to the Sun (heliocentric) in km/s, negative = approaching: −301 ± 1 (van der Marel & Guhathakurta 2008, as quoted by
     * van der Marel et al. 2012); NED lists z = −0.000991 (−297 km/s). Only the line-of-sight component is known precisely. Most of it is the Sun's own motion around the Milky Way.
     */
    const val RADIAL_VELOCITY_HELIO_KMS = -301.0

    /**
     * Radial velocity relative to the Milky Way in km/s: −109.3 ± 4.4, with a tangential component of 17 km/s.
     * van der Marel et al. 2012, "The M31 Velocity Vector II" (ApJ 753, arXiv:1205.6864). The orbit is almost head-on.
     */
    const val RADIAL_VELOCITY_MW_KMS = -109.3

    /**
     * A full Moon for comparison, in degrees: an adopted round value, not the Moon of the moment. It sets the dashed Moon drawn next to
     * Andromeda and the "Moons across" counts. With the Moon's radius of 1,737.4 km, the mean distance of 384,400 km gives 0.518° and the
     * range of about 357,000–407,000 km gives 0.489–0.558° (NASA NSSDC, Moon Fact Sheet). The Moon itself is sized from its computed distance.
     */
    const val MOON_DEG = 0.52

    val dir: Vec3 = Astro.fromRaDec(RA_DEG, DEC_DEG)

    /** Unit vector in the tangent plane in the direction of position angle [paDeg] (0° = north, 90° = east). */
    fun axisDir(paDeg: Double, raDeg: Double = RA_DEG, decDeg: Double = DEC_DEG): Vec3 {
        val (east, north) = Astro.tangentBasis(raDeg, decDeg)
        val pa = paDeg * DEG
        return north * cos(pa) + east * sin(pa)
    }
}
