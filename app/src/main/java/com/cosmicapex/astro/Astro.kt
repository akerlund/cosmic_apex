package com.cosmicapex.astro

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

const val DEG = PI / 180.0

/** Simple 3D vector. Used both for equatorial (J2000) and local ENU coordinates. */
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec3(x * k, y * k, z * k)
    operator fun unaryMinus() = Vec3(-x, -y, -z)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val length get() = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 = length.let { if (it == 0.0) this else Vec3(x / it, y / it, z / it) }
}

/**
 * Basic astronomy functions. Accuracy: better than ~0.02° for the Sun's longitude
 * and ~1 s for sidereal time over 1950–2050, far below the sensors' error (~2–5°).
 */
object Astro {
    /**
     * Fixed J2000 obliquity, shared by the coordinate conversions and the planets: ε = 23.43928°, the value of JPL's "Approximate Positions of
     * the Planets" page. It is the IAU 2006 mean obliquity at J2000, 84,381.406″ = 23.4392794° (Hilton et al. 2006; ERFA `eraObl06`), rounded
     * to five decimals: 0.0000006°, or 2 milliarcseconds.
     */
    const val OBLIQUITY_J2000_DEG = 23.43928
    const val OBLIQUITY = OBLIQUITY_J2000_DEG * DEG

    /** Galactic → equatorial (J2000). The rows are the galactic x/y/z axes expressed in equatorial coordinates. */
    private val GAL = arrayOf(
        doubleArrayOf(-0.0548755604, -0.8734370902, -0.4838350155),
        doubleArrayOf(0.4941094279, -0.4448296300, 0.7469822445),
        doubleArrayOf(-0.8676661490, -0.1980763734, 0.4559837762),
    )

    fun julianDay(epochMillis: Long): Double = epochMillis / 86_400_000.0 + 2440587.5

    /** Local sidereal time in radians (GMST + longitude). */
    fun localSiderealTime(epochMillis: Long, lonDeg: Double): Double {
        val d = julianDay(epochMillis) - 2451545.0
        val gmst = 280.46061837 + 360.98564736629 * d
        return ((gmst + lonDeg) % 360.0) * DEG
    }

    /** Apparent ecliptic longitude of the Sun in degrees (low-precision formula, Astronomical Almanac). */
    fun sunLongitudeDeg(epochMillis: Long): Double {
        val n = julianDay(epochMillis) - 2451545.0
        val l = 280.460 + 0.9856474 * n
        val g = (357.528 + 0.9856003 * n) * DEG
        return l + 1.915 * sin(g) + 0.020 * sin(2 * g)
    }

    /** The unit vectors towards east and north at the point (RA, Dec) in degrees, in the tangent plane of the celestial sphere. */
    fun tangentBasis(raDeg: Double, decDeg: Double): Pair<Vec3, Vec3> {
        val ra = raDeg * DEG
        val dec = decDeg * DEG
        return Vec3(-sin(ra), cos(ra), 0.0) to Vec3(-sin(dec) * cos(ra), -sin(dec) * sin(ra), cos(dec))
    }

    fun fromRaDec(raDeg: Double, decDeg: Double): Vec3 {
        val ra = raDeg * DEG
        val dec = decDeg * DEG
        return Vec3(cos(dec) * cos(ra), cos(dec) * sin(ra), sin(dec))
    }

    /** Returns (RA in degrees 0–360, Dec in degrees). */
    fun toRaDec(v: Vec3): Pair<Double, Double> {
        val u = v.normalized()
        var ra = atan2(u.y, u.x) / DEG
        if (ra < 0) ra += 360.0
        return ra to asin(u.z.coerceIn(-1.0, 1.0)) / DEG
    }

    fun fromEcliptic(lonDeg: Double, latDeg: Double = 0.0): Vec3 {
        val l = lonDeg * DEG
        val b = latDeg * DEG
        val x = cos(b) * cos(l)
        val y = cos(b) * sin(l)
        val z = sin(b)
        return Vec3(
            x,
            y * cos(OBLIQUITY) - z * sin(OBLIQUITY),
            y * sin(OBLIQUITY) + z * cos(OBLIQUITY),
        )
    }

    /** Galactic Cartesian vector (x towards the centre, y towards l=90°, z towards the galactic north pole) → equatorial. */
    fun galacticToEquatorial(g: Vec3): Vec3 = Vec3(
        GAL[0][0] * g.x + GAL[1][0] * g.y + GAL[2][0] * g.z,
        GAL[0][1] * g.x + GAL[1][1] * g.y + GAL[2][1] * g.z,
        GAL[0][2] * g.x + GAL[1][2] * g.y + GAL[2][2] * g.z,
    )

    fun fromGalactic(lDeg: Double, bDeg: Double): Vec3 {
        val l = lDeg * DEG
        val b = bDeg * DEG
        return galacticToEquatorial(Vec3(cos(b) * cos(l), cos(b) * sin(l), sin(b)))
    }

    /** Direction in horizontal coordinates (azimuth from north towards east, altitude) → ENU unit vector. */
    fun fromAltAz(azDeg: Double, altDeg: Double): Vec3 {
        val a = azDeg * DEG
        val h = altDeg * DEG
        return Vec3(sin(a) * cos(h), cos(a) * cos(h), sin(h))
    }

    /** Returns (azimuth 0–360, altitude) for an ENU vector. */
    fun toAltAz(enu: Vec3): Pair<Double, Double> {
        val u = enu.normalized()
        var az = atan2(u.x, u.y) / DEG
        if (az < 0) az += 360.0
        return az to asin(u.z.coerceIn(-1.0, 1.0)) / DEG
    }
}

/**
 * Converts equatorial vectors to local ENU coordinates (x east, y north, z up)
 * for a given time and place.
 */
class LocalFrame(epochMillis: Long, val latDeg: Double, val lonDeg: Double) {
    val lst = Astro.localSiderealTime(epochMillis, lonDeg)
    private val cT = cos(lst)
    private val sT = sin(lst)
    private val cP = cos(latDeg * DEG)
    private val sP = sin(latDeg * DEG)

    fun toEnu(v: Vec3): Vec3 {
        val xm = cT * v.x + sT * v.y      // towards the meridian
        val ye = -sT * v.x + cT * v.y     // towards the east
        return Vec3(ye, -sP * xm + cP * v.z, cP * xm + sP * v.z)
    }

    /** The east direction expressed in equatorial coordinates. */
    val eastEquatorial = Vec3(-sT, cT, 0.0)
}
