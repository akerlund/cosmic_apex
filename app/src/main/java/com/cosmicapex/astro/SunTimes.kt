package com.cosmicapex.astro

import java.time.Instant
import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * When the Sun rises, is highest and sets, for the local calendar day that contains a moment, at a place on Earth.
 *
 * The Sun's position is the same low-precision one the sky view uses (the Astronomical Almanac's formula for the apparent longitude, with
 * the obliquity of date), put through the sidereal time. Rise and set are the moments when the Sun's centre crosses an altitude of
 * −50′ (−0.8333°): the Sun's radius, 16′, plus the standard refraction at the horizon, 34′. That is the convention of the U.S. Naval
 * Observatory, whose online calculator the tests are checked against (within 2 minutes). Pure Kotlin.
 */
object SunTimes {
    const val HORIZON_ALT_DEG = -50.0 / 60.0

    enum class State { NORMAL, ALWAYS_UP, ALWAYS_DOWN }

    /** [rise] and [set] are epoch milliseconds or null if the Sun does not cross the horizon that way during the day. [noon] is the moment of the highest altitude, [noonAltDeg] its height. */
    class Day(val rise: Long?, val set: Long?, val noon: Long, val noonAltDeg: Double, val state: State) {
        /** Length of the daylight in milliseconds, when both a rise and a later set are in the day. */
        val daylightMs: Long? get() = if (rise != null && set != null && set > rise) set - rise else null
    }

    /** The Sun's altitude above the horizon in degrees, from latitude, east longitude and the moment. */
    fun altitudeDeg(epochMillis: Long, latDeg: Double, lonDeg: Double): Double {
        val lam = Astro.sunLongitudeDeg(epochMillis) * DEG
        val n = Astro.julianDay(epochMillis) - 2451545.0
        val eps = (Astro.OBLIQUITY_J2000_DEG - 0.0000004 * n) * DEG
        val ra = atan2(cos(eps) * sin(lam), cos(lam))
        val dec = asin(sin(eps) * sin(lam))
        val hourAngle = Astro.localSiderealTime(epochMillis, lonDeg) - ra
        val phi = latDeg * DEG
        return asin(sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(hourAngle)) / DEG
    }

    fun forDay(epochMillis: Long, latDeg: Double, lonDeg: Double, zone: ZoneId): Day {
        val date = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        fun alt(t: Long) = altitudeDeg(t, latDeg, lonDeg)
        fun f(t: Long) = alt(t) - HORIZON_ALT_DEG
        val step = 6 * 60_000L

        // Where the altitude crosses the horizon value between two moments (bisection to a second).
        fun cross(a: Long, b: Long): Long {
            var lo = a; var hi = b
            val rising = f(a) < 0
            while (hi - lo > 1000) {
                val mid = (lo + hi) / 2
                if ((f(mid) >= 0) == rising) hi = mid else lo = mid
            }
            return (lo + hi) / 2
        }

        var rise: Long? = null; var set: Long? = null
        var best = start; var bestAlt = alt(start)
        var t = start; var prev = f(t)
        while (t < end) {
            val tn = min(t + step, end)
            val cur = f(tn)
            if (prev < 0 && cur >= 0 && rise == null) rise = cross(t, tn)
            if (prev >= 0 && cur < 0 && set == null) set = cross(t, tn)
            val a = cur + HORIZON_ALT_DEG
            if (a > bestAlt) { bestAlt = a; best = tn }
            prev = cur; t = tn
        }
        // the highest point: a ternary search around the best sample
        var lo = maxOf(start, best - step); var hi = minOf(end, best + step)
        while (hi - lo > 1000) {
            val m1 = lo + (hi - lo) / 3; val m2 = hi - (hi - lo) / 3
            if (alt(m1) < alt(m2)) lo = m1 else hi = m2
        }
        val noon = (lo + hi) / 2
        val noonAlt = alt(noon)
        val state = when {
            rise != null || set != null -> State.NORMAL
            noonAlt > HORIZON_ALT_DEG -> State.ALWAYS_UP
            else -> State.ALWAYS_DOWN
        }
        return Day(rise, set, noon, noonAlt, state)
    }
}
