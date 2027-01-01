package com.cosmicapex.astro

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The Moon's position and phase. Simplified series (Paul Schlyter, "How to compute planetary positions", the Moon with perturbations:
 * evection, variation, annual equation, parallactic equation and others). Compared with JPL Horizons (2025–2030, 9 epochs):
 * geocentric J2000 position within about 0.04° (2–3 arcminutes), distance within 0.1 %, topocentric RA within 0.03°. At the 101 times
 * 2000–2050 of tools/make_moons.py's check file (MoonsTest): within 0.072°, and the distance 0.06 % off in the median, 0.31 % at worst.
 * Good enough for drawing the Moon and its phase, not for occultations or eclipses.
 *
 * The time scale is UT (ΔT ≈ 69 s is ignored, the Moon moves 0.55°/h, so that gives 0.01°).
 */
object Moon {
    /** Earth's equatorial radius, km (IAU/WGS-84). */
    const val EARTH_RADIUS_KM = 6378.137

    /**
     * The Moon's volumetric mean radius, 1,737.4 km (NASA NSSDC, Moon Fact Sheet). Used for the angular size of the real Moon on the sky. The
     * IAU WGCCRE 2015 report is said to give the same value, but its table was not opened.
     */
    const val RADIUS_KM = 1737.4

    /** Ecliptic position of date: longitude and latitude (degrees) and distance in Earth radii. */
    class Pos(val lonDeg: Double, val latDeg: Double, val distEarthRadii: Double)

    private fun rev(x: Double): Double = ((x % 360.0) + 360.0) % 360.0

    private var lastPos: Pair<Long, Pos>? = null

    /** Geocentric ecliptic position of date. The last answer is kept: a frame asks for the same moment several times (marker, card, phase). */
    fun eclipticOfDate(epochMillis: Long): Pos {
        lastPos?.let { if (it.first == epochMillis) return it.second }
        return computeEclipticOfDate(epochMillis).also { lastPos = epochMillis to it }
    }

    private fun computeEclipticOfDate(epochMillis: Long): Pos {
        val d = Astro.julianDay(epochMillis) - 2451543.5   // days since 1999-12-31 0:00 TD
        val n = rev(125.1228 - 0.0529538083 * d)
        val inc = 5.1454 * DEG
        val w = rev(318.0634 + 0.1643573223 * d)
        val a = 60.2666
        val e = 0.054900
        val mm = rev(115.3654 + 13.0649929509 * d)           // the Moon's mean anomaly
        val ws = 282.9404 + 4.70935e-5 * d
        val ms = rev(356.0470 + 0.9856002585 * d)            // the Sun's mean anomaly
        val ls = rev(ws + ms)
        val lm = rev(n + w + mm)
        val dm = rev(lm - ls)                                // mean elongation
        val f = rev(lm - n)                                  // argument of latitude

        // Kepler's equation (Newton)
        var ea = mm + (e / DEG) * sin(mm * DEG) * (1 + e * cos(mm * DEG))
        repeat(5) { ea -= (ea - (e / DEG) * sin(ea * DEG) - mm) / (1 - e * cos(ea * DEG)) }
        val xv = a * (cos(ea * DEG) - e)
        val yv = a * sqrt(1 - e * e) * sin(ea * DEG)
        val v = atan2(yv, xv) / DEG
        var r = hypot(xv, yv)
        val vw = (v + w) * DEG
        val nr = n * DEG
        val xh = r * (cos(nr) * cos(vw) - sin(nr) * sin(vw) * cos(inc))
        val yh = r * (sin(nr) * cos(vw) + cos(nr) * sin(vw) * cos(inc))
        val zh = r * sin(vw) * sin(inc)
        var lon = atan2(yh, xh) / DEG
        var lat = atan2(zh, hypot(xh, yh)) / DEG

        fun s(x: Double) = sin(x * DEG)
        fun c(x: Double) = cos(x * DEG)
        lon += -1.274 * s(mm - 2 * dm) + 0.658 * s(2 * dm) - 0.186 * s(ms) - 0.059 * s(2 * mm - 2 * dm) -
            0.057 * s(mm - 2 * dm + ms) + 0.053 * s(mm + 2 * dm) + 0.046 * s(2 * dm - ms) + 0.041 * s(mm - ms) -
            0.035 * s(dm) - 0.031 * s(mm + ms) - 0.015 * s(2 * f - 2 * dm) + 0.011 * s(mm - 4 * dm)
        lat += -0.173 * s(f - 2 * dm) - 0.055 * s(mm - f - 2 * dm) - 0.046 * s(mm + f - 2 * dm) +
            0.033 * s(f + 2 * dm) + 0.017 * s(2 * mm + f)
        r += -0.58 * c(mm - 2 * dm) - 0.46 * c(2 * dm)
        return Pos(rev(lon), lat, r)
    }

    /** General precession in longitude since J2000, degrees (IAU, T in Julian centuries). */
    fun precessionDeg(epochMillis: Long): Double {
        val t = (Astro.julianDay(epochMillis) - 2451545.0) / 36525.0
        return 1.396971 * t + 0.0003086 * t * t
    }

    /** Geocentric direction as an equatorial unit vector in J2000 (the same frame as stars and planets). */
    fun directionJ2000(epochMillis: Long): Vec3 {
        val p = eclipticOfDate(epochMillis)
        return Astro.fromEcliptic(p.lonDeg - precessionDeg(epochMillis), p.latDeg)
    }

    /**
     * Topocentric direction as an ENU unit vector: the observer stands one Earth radius from the Earth's centre, so the Moon
     * (60 Earth radii away) ends up as much as about 1° lower in the sky than geocentrically. Spherical Earth.
     */
    fun topocentricEnu(ctx: Ctx): Vec3 = topocentricVector(ctx).normalized()

    /**
     * From the observer (at the origin, one Earth radius from the Earth's centre, straight up) to the Moon, in Earth radii, in the ENU
     * frame: [topocentricEnu] is its direction and [topocentricDistanceKm] its length. Where both are wanted for many moments (the Moon's
     * pass across the sky), one call gives both.
     */
    fun topocentricVector(ctx: Ctx): Vec3 {
        val geo = ctx.frame.toEnu(directionJ2000(ctx.epochMillis)) * eclipticOfDate(ctx.epochMillis).distEarthRadii
        return geo - Vec3(0.0, 0.0, 1.0)
    }

    /** Distance from the observer to the Moon in km (topocentric). */
    fun topocentricDistanceKm(ctx: Ctx): Double = topocentricVector(ctx).length * EARTH_RADIUS_KM

    /** Apparent diameter in degrees at the distance [distKm]. */
    fun angularDiameterDeg(distKm: Double): Double = 2 * asin(RADIUS_KM / distKm) / DEG

    /** Elongation Moon–Sun in degrees (0 = new Moon, 180 = full Moon), computed in the ecliptic of date. */
    fun elongationDeg(epochMillis: Long): Double {
        val p = eclipticOfDate(epochMillis)
        val dl = (p.lonDeg - Astro.sunLongitudeDeg(epochMillis)) * DEG
        return acos((cos(p.latDeg * DEG) * cos(dl)).coerceIn(-1.0, 1.0)) / DEG
    }

    /** True if the Moon is waxing (east of the Sun). */
    fun isWaxing(epochMillis: Long): Boolean {
        val dl = rev(eclipticOfDate(epochMillis).lonDeg - Astro.sunLongitudeDeg(epochMillis))
        return dl in 0.0..180.0
    }

    /** Fraction of the disc that is lit, 0–1. */
    fun illuminatedFraction(epochMillis: Long): Double = (1 - cos(elongationDeg(epochMillis) * DEG)) / 2

    /** Name of the phase from elongation and direction. */
    fun phaseName(epochMillis: Long): String {
        val e = elongationDeg(epochMillis)
        val waxing = isWaxing(epochMillis)
        return when {
            e < 12 -> "New moon"
            e > 168 -> "Full moon"
            abs(e - 90) <= 12 -> if (waxing) "First quarter" else "Last quarter"
            e < 90 -> if (waxing) "Waxing crescent" else "Waning crescent"
            else -> if (waxing) "Waxing gibbous" else "Waning gibbous"
        }
    }
}
