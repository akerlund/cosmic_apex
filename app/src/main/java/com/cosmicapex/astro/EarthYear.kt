package com.cosmicapex.astro

import java.time.Instant
import java.time.ZoneOffset

/**
 * The moments of the Earth's year that its notifications tell of: full Moons, perihelion and aphelion, and the days when it moves
 * fastest and slowest relative to the cosmic microwave background. Pure Kotlin.
 */
object EarthYear {
    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L

    /**
     * The full Moons from [fromMs] to [toMs], in order. The U.S. Naval Observatory defines the full Moon as the moment when the apparent
     * ecliptic longitude of the Moon exceeds the Sun's by 180° ("Phases of the Moon and Percent of the Moon Illuminated",
     * aa.usno.navy.mil/faq/moon_phases): the passage of that difference through 180°, found on samples every 6 hours (the difference grows
     * by about 3° in that time) and bisected to a second. The distance between the two in the sky ([Moon.elongationDeg]) includes the
     * Moon's ecliptic latitude, and its maximum lies up to half an hour away from that moment (review G3 of the plan for the
     * notifications). The difference wraps from 360° to 0° at each new Moon, which is not a passage through 180°.
     */
    fun fullMoons(fromMs: Long, toMs: Long): List<Long> {
        val step = 6 * HOUR_MS
        val out = ArrayList<Long>()
        var t = fromMs
        var prev = excessDeg(t)
        while (t < toMs) {
            val tn = t + step
            val cur = excessDeg(tn)
            if (prev < 180.0 && cur >= 180.0 && cur - prev < 90.0) {
                var lo = t
                var hi = tn
                while (hi - lo > 1000) {
                    val mid = (lo + hi) / 2
                    if (excessDeg(mid) < 180.0) lo = mid else hi = mid
                }
                val f = (lo + hi) / 2
                if (f in fromMs..toMs) out += f
            }
            prev = cur
            t = tn
        }
        return out
    }

    /** The Moon's ecliptic longitude less the Sun's, 0–360°: 180° at the full Moon. */
    fun excessDeg(epochMillis: Long): Double {
        val d = Moon.eclipticOfDate(epochMillis).lonDeg - Astro.sunLongitudeDeg(epochMillis)
        return ((d % 360.0) + 360.0) % 360.0
    }

    /** The years with a perihelion and an aphelion in [EarthYearData]. */
    val tableYears: IntRange = EarthYearData.FIRST_YEAR until EarthYearData.FIRST_YEAR + EarthYearData.PERIHELION_MS.size

    /** The Earth's perihelion in [year] (USNO, UTC to the minute), or null outside [tableYears]. */
    fun perihelion(year: Int): Long? = if (year in tableYears) EarthYearData.PERIHELION_MS[year - EarthYearData.FIRST_YEAR] else null

    /** The Earth's aphelion in [year] (USNO, UTC to the minute), or null outside [tableYears]. */
    fun aphelion(year: Int): Long? = if (year in tableYears) EarthYearData.APHELION_MS[year - EarthYearData.FIRST_YEAR] else null

    /** The Earth's (Earth–Moon barycentre's) distance from the Sun at [epochMillis], km, from the app's orbit. */
    fun sunDistanceKm(epochMillis: Long): Double = Planets.heliocentricEquatorial(Planets.earth, epochMillis).length * SpaceUnits.KM_PER_AU

    /** The speed relative to the CMB without the Earth's rotation ([Motions.withoutRotation]), km/s. */
    fun cmbSpeedKmS(epochMillis: Long): Double = Motions.withoutRotation(Ctx(epochMillis, 0.0, 0.0)).length

    /** A moment and the speed then. */
    class Extreme(val ms: Long, val kmS: Double)

    /**
     * The fastest and slowest moments of the calendar year [year] (UTC), by [cmbSpeedKmS]: the best of the days at 00:00 UTC, then a
     * golden-section search over the two days around it, to a minute. Null when the year is not wholly inside [Planets.interval], the
     * span the orbit holds for.
     */
    fun speedExtremes(year: Int): Pair<Extreme, Extreme>? {
        val start = Instant.parse("%04d-01-01T00:00:00Z".format(year)).toEpochMilli()
        val end = Instant.parse("%04d-01-01T00:00:00Z".format(year + 1)).toEpochMilli()
        if (start < Planets.interval.first || end > Planets.interval.last) return null
        var fastDay = start
        var slowDay = start
        var fast = cmbSpeedKmS(start)
        var slow = fast
        var t = start + DAY_MS
        while (t < end) {
            val v = cmbSpeedKmS(t)
            if (v > fast) { fast = v; fastDay = t }
            if (v < slow) { slow = v; slowDay = t }
            t += DAY_MS
        }
        fun refine(day: Long, sign: Double): Extreme {
            var lo = maxOf(start, day - DAY_MS)
            var hi = minOf(end - 1, day + DAY_MS)
            val g = 0.6180339887498949
            while (hi - lo > 60_000L) {
                val a = hi - ((hi - lo) * g).toLong()
                val b = lo + ((hi - lo) * g).toLong()
                if (sign * cmbSpeedKmS(a) > sign * cmbSpeedKmS(b)) hi = b else lo = a
            }
            val m = (lo + hi) / 2
            return Extreme(m, cmbSpeedKmS(m))
        }
        return refine(fastDay, 1.0) to refine(slowDay, -1.0)
    }

    /** The UTC year [epochMillis] falls in. */
    fun utcYear(epochMillis: Long): Int = Instant.ofEpochMilli(epochMillis).atOffset(ZoneOffset.UTC).year
}
