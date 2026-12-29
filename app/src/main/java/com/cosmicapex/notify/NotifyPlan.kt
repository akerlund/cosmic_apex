package com.cosmicapex.notify

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.EarthYear
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.SunTimes
import com.cosmicapex.ui.sky.DayPath
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/** The four kinds of notification, each with its own switch in Settings and its own channel. */
enum class NotifyKind(val key: String, val title: String) {
    GA("ga", "Great Attractor"),
    SUNSET("sunset", "Sunset"),
    MOON("moon", "Full Moon"),
    YEAR("year", "Earth's year"),
}

/** The four moments of the Earth's year. */
enum class YearMoment(val key: String) { PERIHELION("peri"), APHELION("aph"), FASTEST("fast"), SLOWEST("slow") }

/** The last saved place the notifications are worked out for. */
class NotifyPlace(val latDeg: Double, val lonDeg: Double)

/**
 * One notification the plan has in store.
 *
 * [id] is stable: the same event planned again (after a restart, a new place, a late wake-up) has the same id, so it is shown at most
 * once. [plannedMs] is when it is meant to be shown, [momentMs] the moment it tells of (the sunset, the moonrise, the perihelion), and
 * it may be shown until [validUntilMs]: an alarm can come late, and one that comes after that is thrown away. A shown notification is
 * taken away again at [timeoutAtMs], if there is one. [target] is what a tap on it opens.
 */
class NotifyEvent(
    val id: String,
    val kind: NotifyKind,
    val plannedMs: Long,
    val momentMs: Long,
    val validUntilMs: Long,
    val timeoutAtMs: Long?,
    val target: String,
    val gaMoment: GaMoment? = null,
    val yearMoment: YearMoment? = null,
    val moonUpAllNight: Boolean = false,
)

/**
 * When the notifications come: the rules of the plan for the notifications (section 3), in pure Kotlin. Nothing here asks Android;
 * the caller gives the place, the zone, the moment, the switches and what has been handled.
 *
 * An alarm may come late, up to an hour from Android 12 and later still in Doze (review G1), so the plan does not ask "what is next";
 * it gives every event that is due and still valid, and the moment of the next one (G2). Each local day is the zone's own, from
 * midnight to midnight, however long the clocks make it (G9).
 */
object NotifyPlan {
    /** Nothing is shown before 08:00 or from 22:00, local time. */
    const val OPEN_HOUR = 8
    const val CLOSE_HOUR = 22

    /** The latest time a notification is planned for: a quarter of an hour before the quiet hours, as an alarm can come late. */
    private const val LAST_HOUR = 21
    private const val LAST_MINUTE = 45

    /** The warning before a sunset or a moonrise. */
    const val LEAD_MS = 15 * 60_000L

    /** How long after its moment a Great Attractor notification is still shown, and how long a shown one stays. */
    const val GA_VALID_MS = 20 * 60_000L
    const val GA_TIMEOUT_MS = 60 * 60_000L

    /** How far ahead the plan looks for the next event of a kind: a sunset after the polar night comes back without the app. */
    private const val MAX_DAYS_AHEAD = 400L

    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L

    /** What a run of the plan comes to: the events to show now, the ones to mark as handled (shown or not), and the next wake-up. */
    class Result(val due: List<NotifyEvent>, val handled: List<NotifyEvent>, val nextWakeMs: Long?)

    /**
     * The plan at [nowMs]: of every kind in [kinds], the events whose planned time has come and that are not in [done]. Those are all
     * marked handled, and the ones that may still be shown ([deliverable]) are [Result.due]. The next wake-up is the earliest planned time
     * still to come.
     */
    fun run(
        place: NotifyPlace,
        zone: ZoneId,
        nowMs: Long,
        kinds: Set<NotifyKind>,
        gaWhere: GaWhere,
        done: Set<String>,
        gaEvery: GaEvery = GaEvery.DAY,
    ): Result {
        val all = kinds.flatMap { events(it, place, zone, nowMs, gaWhere, gaEvery) }
        val handled = all.filter { it.plannedMs <= nowMs && it.id !in done }
        val due = handled.filter { deliverable(it, nowMs, zone) }
        val next = all.filter { it.plannedMs > nowMs && it.id !in done }.minOfOrNull { it.plannedMs }
        return Result(due, handled, next)
    }

    /**
     * Whether [e] may be shown at [nowMs]: its time has come, it is still valid, the clock in [zone] is between 08:00 and 22:00, and it
     * is still the local day it was planned for. Checked again just before it is shown, with the zone the phone has then.
     */
    fun deliverable(e: NotifyEvent, nowMs: Long, zone: ZoneId): Boolean {
        if (nowMs < e.plannedMs || nowMs >= e.validUntilMs) return false
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        if (now.hour < OPEN_HOUR || now.hour >= CLOSE_HOUR) return false
        return now.toLocalDate() == Instant.ofEpochMilli(e.plannedMs).atZone(zone).toLocalDate()
    }

    /**
     * When to set the alarm at [nowMs] for an event planned at [eventMs]. Android lets an inexact alarm come as late as three quarters of the
     * time until it ([WINDOW_SHARE]; on the emulator an alarm 42.6 minutes ahead had a window of 32 minutes), so an alarm set hours ahead
     * could come hours late. A far event is therefore reached in steps: each wake-up is set where even its latest is [STEP_MS] before the
     * event, and once the event is at most [LAST_STEP_MS] away the alarm is set for the event itself, which then comes at most 12 minutes
     * late. From a day ahead that is 8 wake-ups.
     */
    fun wakeAt(nowMs: Long, eventMs: Long): Long {
        val gap = eventMs - nowMs
        if (gap <= LAST_STEP_MS) return eventMs
        return nowMs + ((gap - STEP_MS) / (1 + WINDOW_SHARE)).toLong()
    }

    /** The share of the time until an inexact alarm that Android may add to it. */
    const val WINDOW_SHARE = 0.75

    /** How far before the event the latest of a step's wake-up is, and how near the event must be for the alarm to be set for it. */
    const val STEP_MS = 12 * 60_000L
    const val LAST_STEP_MS = 16 * 60_000L

    /** The events of [kind] from yesterday to the first one after [nowMs] (and at least to tomorrow). */
    fun events(
        kind: NotifyKind,
        place: NotifyPlace,
        zone: ZoneId,
        nowMs: Long,
        gaWhere: GaWhere,
        gaEvery: GaEvery = GaEvery.DAY,
    ): List<NotifyEvent> = when (kind) {
        NotifyKind.GA -> daily(zone, nowMs) { gaEvent(it, place, zone, gaWhere, gaEvery) }
        NotifyKind.SUNSET -> daily(zone, nowMs) { sunsetEvent(it, place, zone) }
        NotifyKind.MOON -> moonEvents(place, zone, nowMs)
        NotifyKind.YEAR -> yearEvents(zone, nowMs)
    }

    private fun daily(zone: ZoneId, nowMs: Long, of: (LocalDate) -> NotifyEvent?): List<NotifyEvent> {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val out = ArrayList<NotifyEvent>()
        var d = today.minusDays(1)
        val last = today.plusDays(MAX_DAYS_AHEAD)
        while (!d.isAfter(last)) {
            of(d)?.let { out += it }
            if (d.isAfter(today) && out.any { it.plannedMs > nowMs }) break
            d = d.plusDays(1)
        }
        return out
    }

    /** [date] at [hour]:[minute] in [zone], ms since the epoch. */
    fun at(date: LocalDate, hour: Int, minute: Int, zone: ZoneId): Long = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun open(date: LocalDate, zone: ZoneId) = at(date, OPEN_HOUR, 0, zone)
    private fun close(date: LocalDate, zone: ZoneId) = at(date, CLOSE_HOUR, 0, zone)
    private fun lastPlanned(date: LocalDate, zone: ZoneId) = at(date, LAST_HOUR, LAST_MINUTE, zone)

    /**
     * The Great Attractor's event on [date]: the moment [gaWhere] asks for, if it falls between 08:00 and 22:00 that day; else the
     * moment it falls back to, if that does; else none. Both are looked for within the local day, which can hold two of a kind, as a
     * sidereal day is 23 h 56 min (G7). Once a week ([GaEvery.WEEK]), only the first day of the week, from Monday, that has an event
     * keeps it.
     */
    fun gaEvent(date: LocalDate, place: NotifyPlace, zone: ZoneId, gaWhere: GaWhere, every: GaEvery = GaEvery.DAY): NotifyEvent? {
        if (every == GaEvery.WEEK) {
            var d = date.with(DayOfWeek.MONDAY)
            while (d.isBefore(date)) {
                if (gaEvent(d, place, zone, gaWhere) != null) return null
                d = d.plusDays(1)
            }
        }
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val open = open(date, zone)
        val close = close(date, zone)
        val (main, fallback) = GaSky.momentsFor(GaSky.resolve(gaWhere, place.latDeg))
        fun inWindow(m: GaMoment) = GaSky.times(m, start, end, place.latDeg, place.lonDeg).firstOrNull { it >= open && it < close }
        val moment: GaMoment
        val t: Long
        val first = inWindow(main)
        if (first != null) {
            moment = main; t = first
        } else {
            moment = fallback; t = inWindow(fallback) ?: return null
        }
        return NotifyEvent("ga:$date", NotifyKind.GA, t, t, minOf(t + GA_VALID_MS, close), t + GA_TIMEOUT_MS, "ga", gaMoment = moment)
    }

    /**
     * The sunset's event on [date]: a quarter of an hour before the sunset, at 21:45 at the latest, and only before the sunset itself.
     * None on a day without a sunset (`set` is null also on a day with only a sunrise, G9), nor when the warning would come before 08:00.
     */
    fun sunsetEvent(date: LocalDate, place: NotifyPlace, zone: ZoneId): NotifyEvent? {
        val day = SunTimes.forDay(date.atStartOfDay(zone).toInstant().toEpochMilli(), place.latDeg, place.lonDeg, zone)
        val set = day.set ?: return null
        val planned = minOf(set - LEAD_MS, lastPlanned(date, zone))
        if (planned < open(date, zone)) return null
        return NotifyEvent("sunset:$date", NotifyKind.SUNSET, planned, set, minOf(set, close(date, zone)), set, "sun")
    }

    /** The full Moons' events from three days back to the first one still to come, within [MAX_DAYS_AHEAD]. */
    private fun moonEvents(place: NotifyPlace, zone: ZoneId, nowMs: Long): List<NotifyEvent> {
        val out = ArrayList<NotifyEvent>()
        var from = nowMs - 3 * DAY_MS
        val stop = nowMs + MAX_DAYS_AHEAD * DAY_MS
        while (from < stop) {
            val to = from + 60 * DAY_MS
            for (f in EarthYear.fullMoons(from, to)) moonEvent(f, place, zone)?.let { out += it }
            if (out.any { it.plannedMs > nowMs }) break
            from = to
        }
        return out
    }

    /**
     * The event of the full Moon at [fullMs] (G4): the moonrise nearest to it, within a day either side (the earlier of two as near),
     * warned of a quarter of an hour before, at 21:45 at the latest, and only before the rise. A rise before 08:15 is told of at 21:45
     * the evening before. With no rise within the day either side, the Moon may be up all night: then the notification comes at 18:00,
     * if it is above the horizon all through 18:00 to 06:00 of the night nearest the full Moon; else there is none.
     */
    fun moonEvent(fullMs: Long, place: NotifyPlace, zone: ZoneId): NotifyEvent? {
        val id = "moon:" + Instant.ofEpochMilli(Math.floorDiv(fullMs + HOUR_MS / 2, HOUR_MS) * HOUR_MS)
        val events = DayPath.moonEvents(fullMs - DAY_MS, fullMs + DAY_MS, place.latDeg, place.lonDeg)
        val rise = events.filter { it.rising }.minWithOrNull(compareBy({ abs(it.ms - fullMs) }, { it.ms }))?.ms
        if (rise == null) {
            val evening = Instant.ofEpochMilli(fullMs - 12 * HOUR_MS).atZone(zone).toLocalDate()
            val nightStart = at(evening, 18, 0, zone)
            val nightEnd = at(evening.plusDays(1), 6, 0, zone)
            val up = DayPath.moonUp(nightStart, place.latDeg, place.lonDeg) &&
                DayPath.moonEvents(nightStart, nightEnd, place.latDeg, place.lonDeg).isEmpty()
            if (!up) return null
            return NotifyEvent(id, NotifyKind.MOON, nightStart, fullMs, close(evening, zone), close(evening, zone), "moon", moonUpAllNight = true)
        }
        val day = Instant.ofEpochMilli(rise).atZone(zone).toLocalDate()
        if (rise - LEAD_MS < open(day, zone)) {
            val evening = day.minusDays(1)
            return NotifyEvent(id, NotifyKind.MOON, lastPlanned(evening, zone), rise, close(evening, zone), rise, "moon")
        }
        val planned = minOf(rise - LEAD_MS, lastPlanned(day, zone))
        return NotifyEvent(id, NotifyKind.MOON, planned, rise, minOf(rise, close(day, zone)), rise, "moon")
    }

    /** The year's four events, this UTC year and the next. */
    private fun yearEvents(zone: ZoneId, nowMs: Long): List<NotifyEvent> {
        val y = EarthYear.utcYear(nowMs)
        val out = ArrayList<NotifyEvent>()
        for (year in y..y + 1) {
            EarthYear.perihelion(year)?.let { out += apsisEvent(year, YearMoment.PERIHELION, it, zone) }
            EarthYear.aphelion(year)?.let { out += apsisEvent(year, YearMoment.APHELION, it, zone) }
            EarthYear.speedExtremes(year)?.let { (fast, slow) ->
                out += speedEvent(year, YearMoment.FASTEST, fast.ms, zone)
                out += speedEvent(year, YearMoment.SLOWEST, slow.ms, zone)
            }
        }
        return out
    }

    /** A perihelion or aphelion at [momentMs]: told of at that moment, or at 08:00 or 21:45 that local day if it falls outside. */
    fun apsisEvent(year: Int, moment: YearMoment, momentMs: Long, zone: ZoneId): NotifyEvent {
        val day = Instant.ofEpochMilli(momentMs).atZone(zone).toLocalDate()
        val planned = momentMs.coerceIn(open(day, zone), lastPlanned(day, zone))
        return NotifyEvent("year:$year:${moment.key}", NotifyKind.YEAR, planned, momentMs, close(day, zone), null, "vec:orb", yearMoment = moment)
    }

    /** The fastest or slowest moment of the year: told of at noon that local day, as the extreme is too flat for its hour to mean much. */
    fun speedEvent(year: Int, moment: YearMoment, momentMs: Long, zone: ZoneId): NotifyEvent {
        val day = Instant.ofEpochMilli(momentMs).atZone(zone).toLocalDate()
        return NotifyEvent("year:$year:${moment.key}", NotifyKind.YEAR, at(day, 12, 0, zone), momentMs, close(day, zone), null, "vec:tot", yearMoment = moment)
    }

    /** The Sun's azimuth at [epochMillis], degrees, for the words of a sunset. */
    fun sunAzimuthDeg(epochMillis: Long, place: NotifyPlace): Double =
        Astro.toAltAz(LocalFrame(epochMillis, place.latDeg, place.lonDeg).toEnu(Astro.fromEcliptic(Astro.sunLongitudeDeg(epochMillis)))).first
}
