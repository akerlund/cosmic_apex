package com.cosmicapex.astro

import java.time.Instant
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A planet: its Keplerian elements and how it is drawn. A plain class, because two planets are the same only if they are the same object.
 *
 * [typicalMag] is a drawing choice, not a measurement: one round apparent magnitude per planet that only sets the size of its marker. The
 * real magnitude changes with distance and phase; each value lies inside the range JPL Horizons gives for 2026–2049 (see docs/SOURCES.md).
 * [color] is a drawing choice too.
 */
class Planet(val id: String, val name: String, val color: Int, val typicalMag: Double, internal val elements: DoubleArray)

/**
 * Positions of the planets from Keplerian elements. Source: E. M. Standish, "Keplerian Elements for Approximate Positions of the Major Planets",
 * JPL (ssd.jpl.nasa.gov/planets/approx_pos.html), Table 1, valid 1800–2050, ecliptic and equinox J2000.
 * Approximate heliocentric longitude errors (arcseconds): Mercury 15, Venus 20, Mars 40, Jupiter 400, Saturn 600, Uranus 50, Neptune 10.
 * No light-time correction, aberration or nutation. Geocentric pointing has a different error budget.
 *
 * The elements are given as [value, change per century] for a (AU), e, I (°), L (°), longitude of perihelion (°) and ascending node (°).
 */
object Planets {
    /** Conservative UTC endpoints for the JPL Table 1 elements. */
    val interval = Instant.parse("1800-01-01T00:00:00Z").toEpochMilli()..Instant.parse("2050-01-01T00:00:00Z").toEpochMilli()

    private val EARTH_MOON_BARYCENTRE = doubleArrayOf(
        1.00000261, 0.00000562, 0.01671123, -0.00004392, -0.00001531, -0.01294668,
        100.46457166, 35999.37244981, 102.93768193, 0.32327364, 0.0, 0.0,
    )

    val all: List<Planet> = listOf(
        Planet("mercury", "Mercury", 0xFFB8B8B8.toInt(), 0.0, doubleArrayOf(
            0.38709927, 0.00000037, 0.20563593, 0.00001906, 7.00497902, -0.00594749,
            252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081)),
        Planet("venus", "Venus", 0xFFFFF2C8.toInt(), -4.0, doubleArrayOf(
            0.72333566, 0.00000390, 0.00677672, -0.00004107, 3.39467605, -0.00078890,
            181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418)),
        Planet("mars", "Mars", 0xFFFF7A5A.toInt(), 0.5, doubleArrayOf(
            1.52371034, 0.00001847, 0.09339410, 0.00007882, 1.84969142, -0.00813131,
            -4.55343205, 19140.30268499, -23.94362959, 0.44441088, 49.55953891, -0.29257343)),
        Planet("jupiter", "Jupiter", 0xFFFFD9A8.toInt(), -2.2, doubleArrayOf(
            5.20288700, -0.00011607, 0.04838624, -0.00013253, 1.30439695, -0.00183714,
            34.39644051, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106)),
        Planet("saturn", "Saturn", 0xFFEAD08A.toInt(), 0.7, doubleArrayOf(
            9.53667594, -0.00125060, 0.05386179, -0.00050991, 2.48599187, 0.00193609,
            49.95424423, 1222.49362201, 92.59887831, -0.41897216, 113.66242448, -0.28867794)),
        Planet("uranus", "Uranus", 0xFF9FE8E8.toInt(), 5.7, doubleArrayOf(
            19.18916464, -0.00196176, 0.04725744, -0.00004397, 0.77263783, -0.00242939,
            313.23810451, 428.48202785, 170.95427630, 0.40805281, 74.01692503, 0.04240589)),
        Planet("neptune", "Neptune", 0xFF6F8CFF.toInt(), 7.8, doubleArrayOf(
            30.06992276, 0.00026291, 0.00859048, 0.00005105, 1.77004347, 0.00035372,
            -55.12002969, 218.45945325, 44.96476227, -0.32241464, 131.78422574, -0.00508664)),
    )

    /** Heliocentric position in the J2000 ecliptic (AU) for elements [el] at Julian century [t] from J2000. */
    private fun heliocentric(el: DoubleArray, t: Double, meanLongitude: Double? = null): Vec3 {
        val a = el[0] + el[1] * t
        val e = el[2] + el[3] * t
        val inc = (el[4] + el[5] * t) * DEG
        val l = meanLongitude ?: (el[6] + el[7] * t)
        val peri = el[8] + el[9] * t
        val node = el[10] + el[11] * t
        val omega = (peri - node) * DEG
        val bigOmega = node * DEG

        // Mean anomaly in [−180°, 180°], then Kepler's equation M = E − e*·sin E (degrees), as on the JPL page.
        var m = (l - peri) % 360.0
        if (m > 180.0) m -= 360.0
        if (m < -180.0) m += 360.0
        val eStar = e / DEG
        var ea = m + eStar * sin(m * DEG)
        for (i in 0 until 30) {
            val dM = m - (ea - eStar * sin(ea * DEG))
            val dE = dM / (1 - e * cos(ea * DEG))
            ea += dE
            if (abs(dE) <= 1e-9) break
        }
        val eaRad = ea * DEG
        val xp = a * (cos(eaRad) - e)
        val yp = a * sqrt(1 - e * e) * sin(eaRad)

        val cw = cos(omega); val sw = sin(omega)
        val co = cos(bigOmega); val so = sin(bigOmega)
        val ci = cos(inc); val si = sin(inc)
        return Vec3(
            (cw * co - sw * so * ci) * xp + (-sw * co - cw * so * ci) * yp,
            (cw * so + sw * co * ci) * xp + (-sw * so + cw * co * ci) * yp,
            (sw * si) * xp + (cw * si) * yp,
        )
    }

    private fun centuries(epochMillis: Long) = (Astro.julianDay(epochMillis) - 2451545.0) / 36525.0

    /** The planet's geocentric position in the J2000 ecliptic, AU. */
    fun geocentricEcliptic(p: Planet, epochMillis: Long): Vec3 {
        val t = centuries(epochMillis)
        return heliocentric(p.elements, t) - heliocentric(EARTH_MOON_BARYCENTRE, t)
    }

    /** The Sun's geocentric position in the J2000 ecliptic (AU), that is minus Earth's heliocentric position. */
    fun sunGeocentricEcliptic(epochMillis: Long): Vec3 = -heliocentric(EARTH_MOON_BARYCENTRE, centuries(epochMillis))

    /** Geocentric direction as an equatorial J2000 unit vector, the same frame as the stars and the vectors. */
    fun directionEquatorial(p: Planet, epochMillis: Long): Vec3 {
        return eclipticToEquatorial(geocentricEcliptic(p, epochMillis)).normalized()
    }

    /** Geocentric distance in AU. */
    fun distanceAu(p: Planet, epochMillis: Long): Double = geocentricEcliptic(p, epochMillis).length

    private fun eclipticToEquatorial(v: Vec3): Vec3 {
        val eps = Astro.OBLIQUITY
        return Vec3(v.x, v.y * cos(eps) - v.z * sin(eps), v.y * sin(eps) + v.z * cos(eps))
    }

    /** Earth (the Earth–Moon barycentre) as a body with orbital elements, for its orbit and position. Not part of [all], which is the sky's planets. */
    val earth = Planet("earth", "Earth", 0xFF5DFF9E.toInt(), 0.0, EARTH_MOON_BARYCENTRE)

    /** The planet's heliocentric position in the equatorial J2000 frame (AU): the frame of the Space view and of the vectors. */
    fun heliocentricEquatorial(p: Planet, epochMillis: Long): Vec3 = eclipticToEquatorial(heliocentric(p.elements, centuries(epochMillis)))

    /**
     * The planet's velocity relative to the Sun in the equatorial J2000 frame, km/s: the change of its modelled position over two hours,
     * centred on [epochMillis]. The planets' speeds vary round the orbit (Mercury 39 km/s at 0.47 AU, 59 km/s at perihelion); this is the speed now.
     */
    fun heliocentricVelocityKmS(p: Planet, epochMillis: Long): Vec3 {
        val h = 3_600_000L
        // At the edges use a second-order one-sided derivative so every sample stays in Table 1.
        if (epochMillis < interval.first + h || epochMillis > interval.last - h) {
            val step = if (epochMillis < interval.first + h) h else -h
            val a = heliocentricEquatorial(p, epochMillis)
            val b = heliocentricEquatorial(p, epochMillis + step)
            val c = heliocentricEquatorial(p, epochMillis + 2 * step)
            return ((b - a) * 4.0 - (c - a)) * (SpaceUnits.KM_PER_AU / (2.0 * step / 1000.0))
        }
        val a = heliocentricEquatorial(p, epochMillis - h)
        val b = heliocentricEquatorial(p, epochMillis + h)
        return (b - a) * (SpaceUnits.KM_PER_AU / (2.0 * h / 1000.0))
    }

    /** How fast the planet moves round the Sun now, km/s. */
    fun orbitalSpeedKmS(p: Planet, epochMillis: Long): Double = heliocentricVelocityKmS(p, epochMillis).length

    /** The planet's orbit as [orbitHeliocentric] gives it, rotated to the equatorial J2000 frame (AU). */
    fun orbitHeliocentricEquatorial(p: Planet, epochMillis: Long, steps: Int = 144): List<Vec3> =
        orbitHeliocentric(p, epochMillis, steps).map(::eclipticToEquatorial)

    /**
     * The planet's orbit around the Sun: [steps] + 1 points (J2000 ecliptic, AU) at evenly spaced mean longitudes, from the
     * planet's position at [epochMillis] once around and back to it (so the first and last point are the same).
     * The ellipse is the osculating-by-elements one at that date: the elements drift slowly, so over one lap it is
     * not exactly closed in reality, but the drift is far below a pixel.
     */
    fun orbitHeliocentric(p: Planet, epochMillis: Long, steps: Int = 144): List<Vec3> {
        val t = centuries(epochMillis)
        val l0 = p.elements[6] + p.elements[7] * t
        return (0..steps).map { k -> heliocentric(p.elements, t, l0 + 360.0 * k / steps) }
    }

    /**
     * The same orbit as it looks from Earth's position at [epochMillis]: directions (equatorial J2000 unit vectors) from Earth to
     * each point of the orbit. Earth stays where it is while the planet goes round, so this is the orbit in perspective, not the
     * apparent path the planet follows among the stars (that one also includes Earth's own motion).
     */
    fun orbitSeenFromEarth(p: Planet, epochMillis: Long, steps: Int = 144): List<Vec3> {
        val earth = heliocentric(EARTH_MOON_BARYCENTRE, centuries(epochMillis))
        return orbitHeliocentric(p, epochMillis, steps).map { eclipticToEquatorial(it - earth).normalized() }
    }
}
