package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Vec3
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.sin

/** Pure helpers for a body's path across the local sky during one day (no Android). */
object DayPath {
    const val STEP_MS = 600_000L

    private const val HOUR_MS = 3_600_000L

    /** [sampleCount] ten-minute samples from [startMs], with the hours read in [zone]: what a path across the sky is drawn from. */
    open class Span(val startMs: Long, val sampleCount: Int, val zone: ZoneId) {
        fun sampleTime(index: Int) = startMs + index * STEP_MS

        fun position(epochMillis: Long) = (epochMillis - startMs).toDouble() / STEP_MS

        /**
         * The samples at which the clocks of [zone] show a whole hour, with that hour: where the hours along a path are marked. From a whole
         * hour that is every sixth sample, but after the clocks change by part of an hour (Lord Howe's half hour) the hours fall between
         * those, and every sixth sample would mark 02:30 as 2 (review finding R14-C).
         */
        val hourMarks: List<HourMark> by lazy {
            (0 until sampleCount).mapNotNull { i ->
                val t = sampleTime(i)
                val local = t + zone.rules.getOffset(Instant.ofEpochMilli(t)).totalSeconds * 1000L
                if (Math.floorMod(local, HOUR_MS) != 0L) null else HourMark(i, Math.floorMod(Math.floorDiv(local, HOUR_MS), 24L).toString())
            }
        }
    }

    /** A sample of a [Span] that falls on a whole hour, and the hour as it is written on the path. */
    class HourMark(val index: Int, val label: String)

    /** A local day of ten-minute samples shared by the Sun and planets at the same observing site. */
    class Window private constructor(ctx: Ctx, zone: ZoneId, date: LocalDate) :
        Span(date.atStartOfDay(zone).toInstant().toEpochMilli(), samplesInDay(date, zone), zone) {
        constructor(ctx: Ctx, zone: ZoneId) : this(ctx, zone, Instant.ofEpochMilli(ctx.epochMillis).atZone(zone).toLocalDate())

        // The exact place, as the samples and the times of rise and set are worked out for it: a place rounded to 0.1° kept a day near
        // the polar circles with a sunrise at one edge of the band and none at the other (review finding R15). A new place comes at most
        // every 10 minutes (LocationTracker), so this rebuilds the Sun's day and the planets' paths at most that often.
        private val latDeg = ctx.latDeg
        private val lonDeg = ctx.lonDeg
        private val endMs = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val supportsPlanetPaths get() = startMs >= Planets.interval.first && endMs <= Planets.interval.last

        fun matches(ctx: Ctx, currentZone: ZoneId): Boolean =
            zone == currentZone && ctx.epochMillis >= startMs && ctx.epochMillis < endMs && latDeg == ctx.latDeg && lonDeg == ctx.lonDeg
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
     *
     * A Moon that grazes the horizon can dip past the limit and back between two samples, and that set and rise are not seen (review
     * finding R14-D: 8 minutes at 69.686° N, 18° E on 1 August 2027, from 22:31 to 22:39 UTC). Such a dip is shallow. It lasts less than
     * the 10 minutes between two samples, so it goes at most as far past the limit as the altitude curves in 5 minutes: ½·ω²·cos φ·cos δ·
     * (5 min)², with ω the Moon's 360° in 24 h 50 min, about 19″ where the Moon first grazes the horizon (φ near 62°). A scan every 10
     * seconds over 2026 and 2027 from 60° to 90° north and south found 73, at most 13″ deep; the independent review found one of 18″ and
     * 9.9 minutes at 62.17° N on 19 May 2026. The Moon's position is good to about 0.04° (144″) and the sky leaves out 0.36° of
     * precession. Finding the dips would take finer samples at every graze, chosen from the fixed ones so that all passes still agree, to
     * show a set and a rise that the model's own error could as well remove.
     */
    fun moonPass(nowMs: Long, latDeg: Double, lonDeg: Double, zone: ZoneId): MoonPass {
        val passMs = PASS_HOURS * HOUR_MS
        val first = Math.floorDiv(nowMs - passMs - HOUR_MS, STEP_MS) * STEP_MS
        val n = ((nowMs + passMs - first) / STEP_MS).toInt() + 2
        val dirs = arrayOfNulls<Vec3>(n)
        val aboveLimit = moonAboveLimit(first, n, latDeg, lonDeg, dirs)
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

    /**
     * The sine of the Moon's altitude less that of its limit ([moonH0Deg]) at [n] samples every [STEP_MS] from [first]: above zero while
     * its upper limb is above the horizon. With [dirs], the topocentric directions are kept there too.
     */
    private fun moonAboveLimit(first: Long, n: Int, latDeg: Double, lonDeg: Double, dirs: Array<Vec3?>? = null): DoubleArray {
        val aboveLimit = DoubleArray(n)
        for (i in 0 until n) {
            // the direction and the distance from one vector: the same numbers as Moon.topocentricEnu and topocentricDistanceKm give
            val v = Moon.topocentricVector(Ctx(first + i * STEP_MS, latDeg, lonDeg))
            val dir = v.normalized()
            if (dirs != null) dirs[i] = dir
            aboveLimit[i] = dir.z - sin(Math.toRadians(moonH0Deg(v.length * Moon.EARTH_RADIUS_KM)))
        }
        return aboveLimit
    }

    /** A rise ([rising]) or set of the Moon's upper limb at [ms]. */
    class MoonEvent(val ms: Long, val rising: Boolean)

    /**
     * Every rise and set of the Moon from [fromMs] to [toMs], in order: from the same samples, every 10 minutes since the epoch, as
     * [moonPass] takes them, so that each falls on the same millisecond as the rise or set the sky shows (review G4 of the plan for the
     * notifications: the pass gives only the rise and set of the arc it draws, and a full Moon's nearest rise can lie outside it).
     */
    fun moonEvents(fromMs: Long, toMs: Long, latDeg: Double, lonDeg: Double): List<MoonEvent> {
        val first = Math.floorDiv(fromMs, STEP_MS) * STEP_MS
        val n = ((toMs - first) / STEP_MS).toInt() + 2
        return crossingsOf(moonAboveLimit(first, n, latDeg, lonDeg), first, STEP_MS)
            .filter { it.ms in fromMs..toMs }.map { MoonEvent(it.ms, it.rising) }
    }

    /** Whether the Moon's upper limb is above the horizon at the sample at or before [epochMillis], by the same rule as [moonEvents]. */
    fun moonUp(epochMillis: Long, latDeg: Double, lonDeg: Double): Boolean =
        moonAboveLimit(Math.floorDiv(epochMillis, STEP_MS) * STEP_MS, 1, latDeg, lonDeg)[0] > 0.0

    /** Hours in a Moon pass: the 24 h 50 min of a mean lunar day, from the whole hour before the last rise or set, and an hour to spare. */
    const val PASS_HOURS = 26L

    /**
     * The last moment at or before [t] when the clocks of [zone] show a whole hour. Within one UTC offset that comes every hour; if the
     * clocks changed less than an hour before [t] and showed no whole hour since, it is the last one before the change, in the offset that
     * held then. So it is less than two hours before [t] however far the clocks moved: three hours forward (Casey, 2021), a day back
     * (Alaska, 1867) or part of an hour (Lord Howe, Chatham). Truncating the local time to the hour gave a moment after [t] when the
     * hour fell in a gap the clocks skipped, and one a day early when the local day was repeated (review finding R14-A).
     */
    private fun hourBefore(t: Long, zone: ZoneId): Long {
        val rules = zone.rules
        var at = t
        while (true) {
            val offsetMs = rules.getOffset(Instant.ofEpochMilli(at)).totalSeconds * 1000L
            val hour = Math.floorDiv(at + offsetMs, HOUR_MS) * HOUR_MS - offsetMs
            val change = rules.previousTransition(Instant.ofEpochMilli(at + 1))?.instant?.toEpochMilli() ?: return hour   // the last change at or before `at`
            if (hour >= change) return hour
            at = change - 1
        }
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
