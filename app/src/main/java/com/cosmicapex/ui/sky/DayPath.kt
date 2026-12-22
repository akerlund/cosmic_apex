package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Vec3
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.sin

/** Pure helpers for a body's path across the local sky during one day (no Android). */
object DayPath {
    const val STEP_MS = 600_000L

    private const val HOUR_MS = 3_600_000L

    /** [sampleCount] ten-minute samples from [startMs], with the hours read in [zone]: what a path across the sky is drawn from. */
    open class Span(val startMs: Long, val sampleCount: Int, val zone: ZoneId) {
        fun sampleTime(index: Int) = startMs + index * STEP_MS

        fun position(epochMillis: Long) = (epochMillis - startMs).toDouble() / STEP_MS
    }

    /** A local day of ten-minute samples shared by the Sun and planets at the same observing site. */
    class Window private constructor(ctx: Ctx, zone: ZoneId, date: LocalDate) :
        Span(date.atStartOfDay(zone).toInstant().toEpochMilli(), samplesInDay(date, zone), zone) {
        constructor(ctx: Ctx, zone: ZoneId) : this(ctx, zone, Instant.ofEpochMilli(ctx.epochMillis).atZone(zone).toLocalDate())

        private val lat = Math.round(ctx.latDeg * 10)
        private val lon = Math.round(ctx.lonDeg * 10)
        private val endMs = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val supportsPlanetPaths get() = startMs >= Planets.interval.first && endMs <= Planets.interval.last

        fun matches(ctx: Ctx, currentZone: ZoneId): Boolean =
            zone == currentZone && ctx.epochMillis >= startMs && ctx.epochMillis < endMs &&
                lat == Math.round(ctx.latDeg * 10) && lon == Math.round(ctx.lonDeg * 10)
    }

    private fun samplesInDay(date: LocalDate, zone: ZoneId): Int {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return ((end - start) / STEP_MS).toInt() + 1
    }

    /**
     * The altitude at which a point source (a planet or a star) counts as rising or setting: atmospheric refraction lifts it by about 34′ at the horizon,
     * so it is seen on the horizon when it is geometrically 34′ below it. (The Sun's rise and set in `SunTimes` also include its 16′ radius.)
     */
    const val POINT_SOURCE_H0_DEG = -34.0 / 60.0

    /**
     * The altitude of the Moon's centre, as seen from the observer, at which its upper limb touches the horizon: the 34′ of refraction
     * of [POINT_SOURCE_H0_DEG] and the Moon's apparent radius below it, for the Moon [distKm] from the observer. The USNO defines moonrise
     * and moonset by the upper limb with 34′ of refraction, from the Earth's centre: a geometric zenith distance of the centre of
     * 90.5666° + radius − horizontal parallax ("Rise, Set, and Twilight Definitions", aa.usno.navy.mil/faq/RST_defs). Seen from the
     * observer, as [Moon.topocentricEnu] gives it, the parallax is already in the direction, and what is left is this.
     */
    fun moonH0Deg(distKm: Double): Double = POINT_SOURCE_H0_DEG - Moon.angularDiameterDeg(distKm) / 2

    /**
     * The Moon's current pass across the sky: its topocentric directions every 10 minutes over [span], so that the path goes through the
     * marker, its [rise] and [set] in the span by the upper limb ([moonH0Deg]), and the moments it holds for: from [validFrom] to
     * [validUntil], when a new pass begins. Those are the rise or set it begins at and the next one; where the Moon stays up or down, an
     * hour of UTC, or the moment an hour before its span ends.
     */
    class MoonPass(val span: Span, val pts: List<Vec3>, val rise: Long?, val set: Long?, val validFrom: Long, val validUntil: Long) {
        /** Whether a pass built at [epochMillis] would be this one: the sky keeps it as long as this holds. */
        fun holds(epochMillis: Long) = epochMillis >= validFrom && epochMillis < validUntil
    }

    /**
     * About a day, as the Sun's path covers one, but following the Moon and not the calendar: the Moon rises some 50 minutes later every
     * day (it comes back to the same place in the sky after 24 h 50 min on average, as it moves 1/29.5 of the way round in a day), so a
     * calendar day often cuts its arc before it sets. The pass starts at the whole hour before the Moon's last rise or set and runs for
     * [PASS_HOURS] hours: when the Moon is up it shows where it rose and where it will set, when it is down where it set and where it will
     * rise. The hours along it then fall on whole hours. Where the pass from the last rise or set would have less than an hour left (the
     * Moon stays up or down for a day or more, far north or south), the span is centred on now, and moves on with each hour.
     *
     * The rises and sets all come from one set of samples: every 10 minutes since the epoch, from 27 hours before now to 26 hours after
     * it, against the limit for the Moon's distance at each sample (which changes by up to about 3 % in a day, its radius by under 0.5′).
     * They are the same instants and the same limits whenever a pass is built, so each crossing falls on the same millisecond, and the
     * last rise or set, the next one, the ones shown and the span all follow from that one list: a pass built at any moment it holds is
     * the same pass, and the first frame after a crossing builds the next. (Review findings in Package 7 and R14: two searches on samples
     * that began at different moments placed the same crossing up to seconds apart, so a pass could miss the crossing it ended at, or
     * take one still to come as its last and begin after now.)
     */
    fun moonPass(nowMs: Long, latDeg: Double, lonDeg: Double, zone: ZoneId): MoonPass {
        val passMs = PASS_HOURS * HOUR_MS
        val first = Math.floorDiv(nowMs - passMs - HOUR_MS, STEP_MS) * STEP_MS
        val n = ((nowMs + passMs - first) / STEP_MS).toInt() + 2
        val dirs = arrayOfNulls<Vec3>(n)
        val aboveLimit = DoubleArray(n)     // the sine of the altitude less that of the limit
        for (i in 0 until n) {
            val ctx = Ctx(first + i * STEP_MS, latDeg, lonDeg)
            val dir = Moon.topocentricEnu(ctx)
            dirs[i] = dir
            aboveLimit[i] = dir.z - sin(Math.toRadians(moonH0Deg(Moon.topocentricDistanceKm(ctx))))
        }
        val all = crossingsOf(aboveLimit, first, STEP_MS)
        val last = all.lastOrNull { it.ms <= nowMs }?.ms
        val next = all.firstOrNull { it.ms > nowMs }?.ms ?: Long.MAX_VALUE
        val start: Long
        val from: Long
        val until: Long
        if (last != null && hourBefore(last, zone) + passMs - HOUR_MS > nowMs) {
            start = hourBefore(last, zone)
            from = last
            until = minOf(next, start + passMs - HOUR_MS)     // an hour before the span ends, to keep some of the way ahead in view
        } else {
            // around the hour of UTC that now is in, so that every moment of that hour gives this span, in zones whose clocks change by
            // part of an hour too (Chatham, Lord Howe)
            val hour = Math.floorDiv(nowMs, HOUR_MS) * HOUR_MS
            start = hourBefore(hour - passMs / 2, zone)
            from = maxOf(hour, last?.let { hourBefore(it, zone) + passMs - HOUR_MS } ?: Long.MIN_VALUE)
            until = minOf(next, hour + HOUR_MS)
        }
        val span = Span(start, (passMs / STEP_MS).toInt() + 1, zone)
        // the span's samples are among those above wherever the zone's offset is a whole number of 10 minutes; elsewhere (+05:45) apart
        val k = Math.floorDiv(start - first, STEP_MS).toInt()
        val pts = if ((start - first) % STEP_MS == 0L && k >= 0 && k + span.sampleCount <= n) List(span.sampleCount) { dirs[k + it]!! }
        else List(span.sampleCount) { Moon.topocentricEnu(Ctx(span.sampleTime(it), latDeg, lonDeg)) }
        // from the last rise or set on: the span starts up to an hour before it, and a Moon that grazes the horizon could set and rise again
        // in that hour, which would show a crossing that is over
        val shownFrom = maxOf(start, last ?: start)
        val end = span.sampleTime(span.sampleCount - 1)
        val rise = all.firstOrNull { it.rising && it.ms in shownFrom..end }?.ms
        val set = all.firstOrNull { !it.rising && it.ms in shownFrom..end }?.ms
        return MoonPass(span, pts, rise, set, from, until)
    }

    /** Hours in a Moon pass: the 24 h 50 min of a mean lunar day, from the whole hour before the last rise or set, and an hour to spare. */
    const val PASS_HOURS = 26L

    /**
     * The whole hour of [zone] at or before [t]. Where the clocks go forward by part of an hour (Chatham: 02:45 to 03:45), the hour that
     * [t] is in may not exist; it is moved on past the gap and so after [t], and the hour before it is the one.
     */
    private fun hourBefore(t: Long, zone: ZoneId): Long {
        val h = Instant.ofEpochMilli(t).atZone(zone).truncatedTo(ChronoUnit.HOURS).toInstant().toEpochMilli()
        return if (h > t) h - HOUR_MS else h
    }

    /** The first moments in the day when the body crosses upwards ([rise]) and downwards ([set]) through the altitude `h0`, as epoch milliseconds, or null. */
    class Crossings(val rise: Long?, val set: Long?)

    /**
     * [sinAlt] is the sine of the altitude (the `z` of the unit vector in the east-north-up frame) at [startMs] + i · [stepMs]. A crossing is
     * placed by linear interpolation between the two samples around it, so the error is far below the step for a path this smooth.
     * A body that stays above or below the altitude all day (polar day or night, circumpolar) gives null.
     */
    fun crossings(sinAlt: DoubleArray, startMs: Long, stepMs: Long, h0Deg: Double = POINT_SOURCE_H0_DEG): Crossings {
        val limit = sin(Math.toRadians(h0Deg))
        val all = crossingsOf(DoubleArray(sinAlt.size) { sinAlt[it] - limit }, startMs, stepMs)
        return Crossings(all.firstOrNull { it.rising }?.ms, all.firstOrNull { !it.rising }?.ms)
    }

    /** A moment when the body passes the limit: upwards ([rising]: it rises) or downwards (it sets). */
    private class Crossing(val ms: Long, val rising: Boolean)

    /**
     * Every moment where [aboveLimit] (at [startMs] + i · [stepMs]) changes sign, in order, placed by linear interpolation between the
     * two samples around it. The fraction of a step is added to the moment of the sample before, so the same two samples give the same
     * millisecond whichever sample the array begins at.
     */
    private fun crossingsOf(aboveLimit: DoubleArray, startMs: Long, stepMs: Long): List<Crossing> {
        val out = ArrayList<Crossing>()
        for (i in 0 until aboveLimit.size - 1) {
            val a = aboveLimit[i]
            val b = aboveLimit[i + 1]
            if ((a > 0.0) == (b > 0.0)) continue
            out += Crossing(startMs + i * stepMs + (a / (a - b) * stepMs).toLong(), b > 0.0)
        }
        return out
    }
}
