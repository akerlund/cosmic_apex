package com.cosmicapex.notify

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.EarthYear
import com.cosmicapex.astro.SunTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * When the notifications come (the plan for the notifications, sections 3 and 4, and the review's G1–G9). Moonrises, sunsets and full
 * Moons are checked against the U.S. Naval Observatory's API (aa.usno.navy.mil/api/rstt/oneday and api/moon/phases/year), fetched
 * 2026-12-29.
 */
class NotifyPlanTest {
    private val stockholm = NotifyPlace(59.33, 18.07)
    private val sthlm: ZoneId = ZoneId.of("Europe/Stockholm")
    private val oslo: ZoneId = ZoneId.of("Europe/Oslo")
    private val tromso = NotifyPlace(69.65, 18.96)
    private val north68 = NotifyPlace(68.0, 18.96)

    private fun local(text: String, zone: ZoneId = sthlm) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    private fun utc(text: String) = Instant.parse(text).toEpochMilli()
    private fun localTime(ms: Long, zone: ZoneId = sthlm) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
    private fun minutes(a: Long, b: Long) = abs(a - b) / 60_000.0

    // ------------------------------------------------------------------------------------------------- the Great Attractor's sky

    @Test fun the_lowest_moment_is_where_the_hour_angle_is_180_and_the_marker_lowest() {
        val t = GaSky.times(GaMoment.LOWEST, utc("2026-12-29T00:00:00Z"), utc("2026-12-30T00:00:00Z"), 59.33, 18.07).single()
        // the plan's review found 20:28:54 UTC from Astro.localSiderealTime
        assertEquals(0.0, minutes(t, utc("2026-12-29T20:28:54Z")), 0.05)
        val h = Math.toDegrees(Astro.localSiderealTime(t, 18.07)) - GaSky.raDeg
        assertEquals(180.0, ((h % 360) + 360) % 360, 1e-4)
        val alt = GaSky.altAz(t, 59.33, 18.07).second
        assertTrue(alt < GaSky.altAz(t - 120_000, 59.33, 18.07).second && alt < GaSky.altAz(t + 120_000, 59.33, 18.07).second)
        assertEquals(GaSky.lowestAltDeg(59.33), alt, 1e-6)
    }

    @Test fun each_moment_comes_once_a_sidereal_day() {
        val ts = GaSky.times(GaMoment.HIGHEST, utc("2027-01-01T00:00:00Z"), utc("2027-01-11T00:00:00Z"), 59.33, 18.07)
        assertEquals(10, ts.size)
        for ((a, b) in ts.zipWithNext()) assertEquals(86_164_091.0, (b - a).toDouble(), 1000.0)
    }

    @Test fun how_near_it_comes_at_the_plans_places() {
        assertEquals(1.5, 90 + GaSky.lowestAltDeg(59.33), 0.05)       // Stockholm: from straight down
        assertEquals(-30.2, GaSky.highestAltDeg(59.33), 0.05)
        assertEquals(9.4, 90 + GaSky.lowestAltDeg(51.5), 0.05)        // London
        assertEquals(23.1, 90 - GaSky.highestAltDeg(-37.8), 0.05)     // Melbourne: from straight up
        assertEquals(29.13309, GaSky.horizonLatDeg, 1e-5)
        assertNotNull(GaSky.horizonHourAngleDeg(19.1))                 // Mumbai: rises and sets
        assertNull(GaSky.horizonHourAngleDeg(29.14))
        assertNotNull(GaSky.horizonHourAngleDeg(29.13))
        assertNull(GaSky.horizonHourAngleDeg(-33.9))                   // Cape Town: never sets
    }

    @Test fun the_rise_is_on_the_horizon() {
        val rise = GaSky.times(GaMoment.RISE, utc("2027-01-01T00:00:00Z"), utc("2027-01-02T00:00:00Z"), 19.1, 72.9).single()
        val (az, alt) = GaSky.altAz(rise, 19.1, 72.9)
        assertEquals(0.0, alt, 1e-4)
        assertEquals(158.0, az, 0.5)
        assertTrue(GaSky.altAz(rise + 600_000, 19.1, 72.9).second > 0)
    }

    @Test fun automatic_and_in_front_of_you_where_it_never_meets_the_horizon() {
        assertEquals(GaWhere.BELOW, GaSky.resolve(GaWhere.AUTOMATIC, 59.33))
        assertEquals(GaWhere.ABOVE, GaSky.resolve(GaWhere.AUTOMATIC, -37.8))
        assertEquals(GaWhere.HORIZON, GaSky.resolve(GaWhere.AUTOMATIC, 19.1))
        assertEquals(GaWhere.BELOW, GaSky.resolve(GaWhere.HORIZON, 59.33))
        assertEquals(GaWhere.ABOVE, GaSky.resolve(GaWhere.HORIZON, -33.9))
        assertEquals(GaWhere.ABOVE, GaSky.resolve(GaWhere.ABOVE, 59.33))
        assertEquals(GaWhere.AUTOMATIC, GaWhere.parse("nonsense"))
        assertTrue(GaSky.describe(GaWhere.HORIZON, 59.33, 18.07).startsWith("It never reaches the horizon here, so Automatic is used."))
        assertTrue(GaSky.describe(GaWhere.BELOW, 59.33, 18.07).startsWith("At its lowest it is 1.5° from straight down here."))
        assertTrue(GaSky.describe(GaWhere.BELOW, 59.33, 18.07).endsWith("even if it is still below the horizon."))
        assertTrue(GaSky.describe(GaWhere.AUTOMATIC, -37.8, 145.0).startsWith("Here that is over your head. At its highest it is 23.1°"))
        assertTrue(GaSky.describe(GaWhere.HORIZON, 19.1, 72.9).startsWith("It rises in the south-south-east here."))
    }

    // ------------------------------------------------------------------------------------------------- the Great Attractor's events

    @Test fun the_lowest_point_in_the_day_and_the_highest_when_it_falls_at_night() {
        val aug6 = NotifyPlan.gaEvent(LocalDate.of(2027, 8, 6), stockholm, sthlm, GaWhere.AUTOMATIC)!!
        assertEquals(GaMoment.LOWEST, aug6.gaMoment)
        // 7 August: the lowest point falls at 07:59:58, before the quiet hours end (review G9), so the highest one comes instead
        val low = GaSky.times(GaMoment.LOWEST, local("2027-08-07T00:00"), local("2027-08-08T00:00"), 59.33, 18.07).single()
        assertEquals(LocalTime.of(7, 59, 58), localTime(low).toLocalTime().withNano(0))
        val aug7 = NotifyPlan.gaEvent(LocalDate.of(2027, 8, 7), stockholm, sthlm, GaWhere.AUTOMATIC)!!
        assertEquals(GaMoment.HIGHEST, aug7.gaMoment)
        assertEquals(LocalTime.of(19, 58), localTime(aug7.plannedMs).toLocalTime().withSecond(0).withNano(0))
        // 21 December: the lowest at 22:01, the highest the same day at 10:03, not twelve hours later (G7)
        val dec21 = NotifyPlan.gaEvent(LocalDate.of(2027, 12, 21), stockholm, sthlm, GaWhere.AUTOMATIC)!!
        assertEquals(GaMoment.HIGHEST, dec21.gaMoment)
        assertEquals(LocalTime.of(10, 3), localTime(dec21.plannedMs).toLocalTime().withSecond(0).withNano(0))
    }

    @Test fun one_great_attractor_a_day_all_through_2027_in_stockholm() {
        var d = LocalDate.of(2027, 1, 1)
        while (d.year == 2027) {
            val e = NotifyPlan.gaEvent(d, stockholm, sthlm, GaWhere.AUTOMATIC)
            assertNotNull(d.toString(), e)
            val t = localTime(e!!.plannedMs)
            assertEquals(d, t.toLocalDate())
            assertTrue("$d $t", t.hour in 8..21)
            assertEquals("ga:$d", e.id)
            assertTrue(e.validUntilMs <= NotifyPlan.at(d, 22, 0, sthlm))
            d = d.plusDays(1)
        }
    }

    @Test fun once_a_week_is_the_first_day_of_each_week_that_has_one() {
        // In Stockholm every day has an event, so once a week is every Monday: 1 January 2027 is a Friday in the week that began on
        // 28 December 2026, so 2027's first is on 4 January, and its last on 27 December
        val days = ArrayList<LocalDate>()
        var d = LocalDate.of(2027, 1, 1)
        while (d.year == 2027) {
            val e = NotifyPlan.gaEvent(d, stockholm, sthlm, GaWhere.AUTOMATIC, GaEvery.WEEK)
            if (e != null) {
                days += d
                assertEquals("ga:$d", e.id)
            }
            d = d.plusDays(1)
        }
        assertEquals(52, days.size)
        assertTrue(days.all { it.dayOfWeek == java.time.DayOfWeek.MONDAY })
        assertEquals(LocalDate.of(2027, 1, 4), days.first())
        assertEquals(LocalDate.of(2027, 12, 27), days.last())
        // on a Wednesday, the next wake-up is the next Monday's
        val r = NotifyPlan.run(stockholm, sthlm, local("2027-03-03T12:00"), setOf(NotifyKind.GA), GaWhere.AUTOMATIC, emptySet(), GaEvery.WEEK)
        assertTrue(r.due.isEmpty())
        assertEquals(LocalDate.of(2027, 3, 8), localTime(r.nextWakeMs!!).toLocalDate())
    }

    @Test fun the_alarm_comes_in_time_however_late_android_lets_each_step_come() {
        val min = 60_000L
        for (gapMin in listOf(5L, 16L, 17L, 45L, 6 * 60L, 24 * 60L, 400 * 24 * 60L)) {
            for (latest in listOf(false, true)) {
                // each wake-up comes at its set time, or as late as Android allows: three quarters of the time until it after it
                val event = 1_800_000_000_000L
                var now = event - gapMin * min
                var wakes = 0
                while (true) {
                    val at = NotifyPlan.wakeAt(now, event)
                    assertTrue(at > now || at == event)
                    val fired = if (latest) at + ((at - now) * NotifyPlan.WINDOW_SHARE).toLong() else at
                    wakes++
                    if (at == event) {
                        assertTrue("$gapMin min, $wakes wake-ups: ${(fired - event) / min} min late", fired - event <= 12 * min)
                        break
                    }
                    assertTrue("a step comes after the event", fired <= event - NotifyPlan.STEP_MS)
                    now = fired
                }
                assertTrue("$gapMin min: $wakes wake-ups", wakes <= if (gapMin <= 24 * 60) 9 else 20)   // 16 for 400 days
            }
        }
        // at most 16 minutes ahead it is the event itself
        assertEquals(1_000L + 16 * min, NotifyPlan.wakeAt(1_000L, 1_000L + 16 * min))
    }

    @Test fun the_choices_read_back_and_anything_unknown_is_the_default() {
        for (w in GaWhere.entries) assertEquals(w, GaWhere.parse(w.key))
        for (e in GaEvery.entries) assertEquals(e, GaEvery.parse(e.key))
        assertEquals(GaWhere.AUTOMATIC, GaWhere.parse(null))
        assertEquals(GaEvery.DAY, GaEvery.parse("fortnight"))
    }

    // ------------------------------------------------------------------------------------------------- sunsets

    @Test fun the_sunset_warning_is_a_quarter_of_an_hour_before_and_never_after_21_45() {
        val e = NotifyPlan.sunsetEvent(LocalDate.of(2027, 3, 5), stockholm, sthlm)!!
        // USNO: sunset 17:25
        assertEquals(0.0, minutes(e.momentMs, local("2027-03-05T17:25")), 2.0)
        assertEquals(e.momentMs - NotifyPlan.LEAD_MS, e.plannedMs)
        assertEquals(e.momentMs, e.validUntilMs)
        // USNO: 18 June, sunset 22:07; the warning at 21:45, shown until 22:00
        val jun = NotifyPlan.sunsetEvent(LocalDate.of(2027, 6, 18), stockholm, sthlm)!!
        assertEquals(local("2027-06-18T21:45"), jun.plannedMs)
        assertEquals(local("2027-06-18T22:00"), jun.validUntilMs)
        var late = 0
        var d = LocalDate.of(2027, 1, 1)
        while (d.year == 2027) {
            val s = NotifyPlan.sunsetEvent(d, stockholm, sthlm)!!
            if (s.plannedMs == NotifyPlan.at(d, 21, 45, sthlm)) late++
            d = d.plusDays(1)
        }
        assertEquals(28, late)     // the review: sunsets from 22:00 on 10 June to 7 July
    }

    @Test fun no_sunset_in_the_polar_night_or_the_midnight_sun_and_it_comes_back_after() {
        assertNull(NotifyPlan.sunsetEvent(LocalDate.of(2027, 12, 21), tromso, oslo))
        assertNull(NotifyPlan.sunsetEvent(LocalDate.of(2027, 6, 21), tromso, oslo))
        val sunsets = NotifyPlan.events(NotifyKind.SUNSET, tromso, oslo, local("2027-12-21T12:00", oslo), GaWhere.AUTOMATIC)
        val next = sunsets.first { it.plannedMs > local("2027-12-21T12:00", oslo) }
        assertTrue(localTime(next.plannedMs, oslo).toLocalDate().isBefore(LocalDate.of(2028, 1, 31)))
        val day = SunTimes.forDay(next.momentMs, tromso.latDeg, tromso.lonDeg, oslo)
        assertEquals(day.set, next.momentMs)
    }

    // ------------------------------------------------------------------------------------------------- full Moons

    @Test fun the_full_moons_of_2027_within_20_minutes_of_usno() {
        val usno = listOf(
            "2027-01-22T12:17", "2027-02-20T23:23", "2027-03-22T10:44", "2027-04-20T22:27", "2027-05-20T10:59", "2027-06-19T00:44",
            "2027-07-18T15:45", "2027-08-17T07:29", "2027-09-15T23:03", "2027-10-15T13:47", "2027-11-14T03:26", "2027-12-13T16:09",
        ).map { utc("${it}:00Z") }
        val found = EarthYear.fullMoons(utc("2027-01-01T00:00:00Z"), utc("2028-01-01T00:00:00Z"))
        assertEquals(12, found.size)
        for ((u, f) in usno.zip(found)) assertTrue("${Instant.ofEpochMilli(f)}", minutes(u, f) <= 20.0)
        // the largest error, about 6 minutes in the review's check
        assertTrue(usno.zip(found).maxOf { (u, f) -> minutes(u, f) } < 8.0)
    }

    @Test fun the_nearest_moonrise_even_when_it_is_outside_the_arc_the_sky_draws() {
        // 14 November 2027 03:26 UTC: USNO's rises are 13 November 14:20 and 14 November 14:36; the second is nearer (review G4)
        val f = EarthYear.fullMoons(utc("2027-11-13T00:00:00Z"), utc("2027-11-15T00:00:00Z")).single()
        val e = NotifyPlan.moonEvent(f, stockholm, sthlm)!!
        assertEquals(0.0, minutes(e.momentMs, local("2027-11-14T14:36")), 3.0)
        assertEquals(e.momentMs - NotifyPlan.LEAD_MS, e.plannedMs)
        assertEquals(e.momentMs, e.validUntilMs)
    }

    @Test fun a_late_moonrise_is_told_of_at_21_45() {
        // 19 June 2027 00:44 UTC; USNO: rise 18 June 22:40
        val f = EarthYear.fullMoons(utc("2027-06-18T00:00:00Z"), utc("2027-06-20T00:00:00Z")).single()
        val e = NotifyPlan.moonEvent(f, stockholm, sthlm)!!
        assertEquals(0.0, minutes(e.momentMs, local("2027-06-18T22:40")), 3.0)
        assertEquals(local("2027-06-18T21:45"), e.plannedMs)
        assertEquals(local("2027-06-18T22:00"), e.validUntilMs)
    }

    @Test fun an_early_moonrise_is_told_of_the_evening_before_with_its_date() {
        // 18 July 2027 15:45 UTC at 68° N; USNO: down all of 18 July, rise 19 July 00:15 (Norway's summer time)
        val f = EarthYear.fullMoons(utc("2027-07-17T00:00:00Z"), utc("2027-07-20T00:00:00Z")).single()
        val e = NotifyPlan.moonEvent(f, north68, oslo)!!
        assertEquals(0.0, minutes(e.momentMs, local("2027-07-19T00:15", oslo)), 5.0)
        assertEquals(local("2027-07-18T21:45", oslo), e.plannedMs)
        assertEquals(local("2027-07-18T22:00", oslo), e.validUntilMs)
        val text = NotifyText.moon(e, e.plannedMs, north68, oslo)
        assertTrue(text, text.contains("on Monday 19 July"))
    }

    @Test fun up_all_night_only_when_it_is() {
        // 22 January 2027 12:17 UTC in Tromsø; USNO: up all of 21 and 22 January, sets 23 January 10:18, no rise within a day
        val f = EarthYear.fullMoons(utc("2027-01-21T00:00:00Z"), utc("2027-01-23T00:00:00Z")).single()
        val e = NotifyPlan.moonEvent(f, tromso, oslo)!!
        assertTrue(e.moonUpAllNight)
        assertEquals(local("2027-01-22T18:00", oslo), e.plannedMs)
        assertTrue(NotifyText.moon(e, e.plannedMs, tromso, oslo).startsWith("Full Moon tonight. It is up all night"))
    }

    // ------------------------------------------------------------------------------------------------- the Earth's year

    @Test fun perihelion_and_aphelion_on_their_local_day_inside_the_open_hours() {
        val peri = NotifyPlan.apsisEvent(2027, YearMoment.PERIHELION, EarthYear.perihelion(2027)!!, sthlm)
        assertEquals(utc("2027-01-03T02:33:00Z"), peri.momentMs)
        assertEquals(local("2027-01-03T08:00"), peri.plannedMs)
        assertEquals("year:2027:peri", peri.id)
        // 3 July 2028 22:18 UTC is 4 July 00:18 in Stockholm (review G8)
        val aph = NotifyPlan.apsisEvent(2028, YearMoment.APHELION, EarthYear.aphelion(2028)!!, sthlm)
        assertEquals(utc("2028-07-03T22:18:00Z"), aph.momentMs)
        assertEquals(local("2028-07-04T08:00"), aph.plannedMs)
        assertEquals(local("2028-07-04T22:00"), aph.validUntilMs)
        assertEquals("vec:orb", aph.target)
        assertNull(EarthYear.perihelion(2050))
    }

    @Test fun the_fastest_and_slowest_days_of_2027() {
        val (fast, slow) = EarthYear.speedExtremes(2027)!!
        assertEquals(LocalDate.of(2027, 12, 14), localTime(fast.ms).toLocalDate())
        assertEquals(LocalDate.of(2027, 6, 13), localTime(slow.ms).toLocalDate())
        assertEquals(399.54, fast.kmS, 0.01)
        assertEquals(341.10, slow.kmS, 0.01)
        // a scan every 10 minutes around them finds nothing faster or slower
        var t = fast.ms - 86_400_000L
        while (t < fast.ms + 86_400_000L) { assertTrue(EarthYear.cmbSpeedKmS(t) <= fast.kmS + 1e-6); t += 600_000L }
        t = slow.ms - 86_400_000L
        while (t < slow.ms + 86_400_000L) { assertTrue(EarthYear.cmbSpeedKmS(t) >= slow.kmS - 1e-6); t += 600_000L }
        assertNull(EarthYear.speedExtremes(2050))
        val e = NotifyPlan.speedEvent(2027, YearMoment.FASTEST, fast.ms, sthlm)
        assertEquals(local("2027-12-14T12:00"), e.plannedMs)
        assertEquals("vec:tot", e.target)
    }

    // ------------------------------------------------------------------------------------------------- running the plan

    private val all = NotifyKind.entries.toSet()

    @Test fun a_late_wake_up_shows_both_events_that_fell_due() {
        // 5 March 2027: the Great Attractor at 17:09:24 and the sunset warning at 17:10 (review G2)
        val ga = NotifyPlan.gaEvent(LocalDate.of(2027, 3, 5), stockholm, sthlm, GaWhere.AUTOMATIC)!!
        val sun = NotifyPlan.sunsetEvent(LocalDate.of(2027, 3, 5), stockholm, sthlm)!!
        assertEquals(LocalTime.of(17, 9), localTime(ga.plannedMs).toLocalTime().withSecond(0).withNano(0))
        assertEquals(LocalTime.of(17, 10), localTime(sun.plannedMs).toLocalTime().withSecond(0).withNano(0))
        val r = NotifyPlan.run(stockholm, sthlm, local("2027-03-05T17:12"), all, GaWhere.AUTOMATIC, emptySet())
        assertEquals(setOf(ga.id, sun.id), r.due.map { it.id }.toSet())
        // once handled they are not shown again, and the next wake-up is still to come
        val again = NotifyPlan.run(stockholm, sthlm, local("2027-03-05T17:13"), all, GaWhere.AUTOMATIC, r.handled.map { it.id }.toSet())
        assertTrue(again.due.isEmpty())
        assertTrue(again.nextWakeMs!! > local("2027-03-05T17:13"))
    }

    @Test fun a_wake_up_between_them_and_a_very_late_one_after() {
        val first = NotifyPlan.run(stockholm, sthlm, local("2027-03-05T17:09:25"), all, GaWhere.AUTOMATIC, emptySet())
        assertEquals(listOf("ga:2027-03-05"), first.due.map { it.id })
        assertEquals(NotifyPlan.sunsetEvent(LocalDate.of(2027, 3, 5), stockholm, sthlm)!!.plannedMs, first.nextWakeMs)
        // the next alarm comes after the sunset: the warning is thrown away, not shown late
        val done = first.handled.map { it.id }.toSet()
        val late = NotifyPlan.run(stockholm, sthlm, local("2027-03-05T17:40"), all, GaWhere.AUTOMATIC, done)
        assertTrue(late.due.isEmpty())
        assertTrue(late.handled.any { it.id == "sunset:2027-03-05" })
    }

    @Test fun nothing_in_the_quiet_hours_and_nothing_from_yesterday() {
        val e = NotifyEvent("x", NotifyKind.YEAR, local("2027-01-03T08:00"), 0L, local("2027-01-03T22:00"), null, "vec:orb")
        assertFalse(NotifyPlan.deliverable(e, local("2027-01-03T07:59:59"), sthlm))
        assertTrue(NotifyPlan.deliverable(e, local("2027-01-03T08:00"), sthlm))
        assertTrue(NotifyPlan.deliverable(e, local("2027-01-03T21:59:59"), sthlm))
        assertFalse(NotifyPlan.deliverable(e, local("2027-01-03T22:00"), sthlm))
        val longer = NotifyEvent("y", NotifyKind.YEAR, local("2027-01-03T08:00"), 0L, local("2027-01-05T00:00"), null, "vec:orb")
        assertFalse(NotifyPlan.deliverable(longer, local("2027-01-04T09:00"), sthlm))
        // a zone change between planning and delivery: 21:30 in Stockholm is 22:30 in Helsinki
        assertFalse(NotifyPlan.deliverable(e, local("2027-01-03T21:30"), ZoneId.of("Europe/Helsinki")))
        // a wake-up the morning after an evening event shows nothing from yesterday
        val r = NotifyPlan.run(stockholm, sthlm, local("2027-03-06T08:05"), setOf(NotifyKind.SUNSET), GaWhere.AUTOMATIC, emptySet())
        assertTrue(r.due.isEmpty())
        assertTrue(r.handled.any { it.id == "sunset:2027-03-05" })
    }

    @Test fun the_days_the_clocks_change_and_a_half_hour_zone() {
        for (d in listOf(LocalDate.of(2027, 3, 28), LocalDate.of(2027, 10, 31))) {
            val ga = NotifyPlan.gaEvent(d, stockholm, sthlm, GaWhere.AUTOMATIC)!!
            assertTrue(localTime(ga.plannedMs).hour in 8..21)
            val sun = NotifyPlan.sunsetEvent(d, stockholm, sthlm)!!
            assertEquals(sun.momentMs - NotifyPlan.LEAD_MS, sun.plannedMs)
            assertEquals(d, localTime(sun.plannedMs).toLocalDate())
        }
        val lordHowe = ZoneId.of("Australia/Lord_Howe")
        val place = NotifyPlace(-31.55, 159.08)
        for (d in listOf(LocalDate.of(2027, 4, 4), LocalDate.of(2027, 10, 3))) {
            val ga = NotifyPlan.gaEvent(d, place, lordHowe, GaWhere.AUTOMATIC)!!
            val t = localTime(ga.plannedMs, lordHowe)
            assertEquals(d, t.toLocalDate())
            assertTrue(t.hour in 8..21)
        }
    }

    @Test fun the_ids_are_the_same_whenever_the_plan_is_run() {
        val a = NotifyPlan.events(NotifyKind.MOON, stockholm, sthlm, local("2027-11-01T12:00"), GaWhere.AUTOMATIC).map { it.id }
        val b = NotifyPlan.events(NotifyKind.MOON, stockholm, sthlm, local("2027-11-10T09:00"), GaWhere.AUTOMATIC).map { it.id }
        assertTrue(a.intersect(b.toSet()).isNotEmpty())
        val y1 = NotifyPlan.events(NotifyKind.YEAR, stockholm, sthlm, local("2027-01-01T12:00"), GaWhere.AUTOMATIC).map { it.id }
        assertTrue(y1.containsAll(listOf("year:2027:peri", "year:2027:aph", "year:2027:fast", "year:2027:slow")))
        assertEquals(y1.size, y1.toSet().size)
    }

    @Test fun no_year_events_beyond_the_orbit_model() {
        val e = NotifyPlan.events(NotifyKind.YEAR, stockholm, sthlm, local("2049-12-20T12:00"), GaWhere.AUTOMATIC)
        assertTrue(e.all { it.momentMs < utc("2050-01-01T00:00:00Z") })
        val r = NotifyPlan.run(stockholm, sthlm, local("2049-12-31T12:00"), setOf(NotifyKind.YEAR), GaWhere.AUTOMATIC, emptySet())
        assertNull(r.nextWakeMs)
    }

    // ------------------------------------------------------------------------------------------------- the words

    @Test fun the_words_of_each_kind() {
        val low = GaSky.times(GaMoment.LOWEST, utc("2026-12-29T00:00:00Z"), utc("2026-12-30T00:00:00Z"), 59.33, 18.07).single()
        assertEquals(
            "The Great Attractor is 1.5° from straight down now, near its lowest point today. The marker points to the Norma Cluster.",
            NotifyText.ga(GaMoment.LOWEST, low, stockholm),
        )
        val high = GaSky.times(GaMoment.HIGHEST, utc("2027-08-07T00:00:00Z"), utc("2027-08-08T00:00:00Z"), 59.33, 18.07).single()
        assertEquals(
            "The Great Attractor is due south, 30° below the horizon now, near its highest point today. The marker points to the Norma Cluster.",
            NotifyText.ga(GaMoment.HIGHEST, high, stockholm),
        )
        val sun = NotifyPlan.sunsetEvent(LocalDate.of(2027, 3, 5), stockholm, sthlm)!!
        val words = NotifyText.sunset(sun.momentMs, stockholm, sthlm)
        assertTrue(words, words.matches(Regex("The Sun sets at 17:2[4-6] (due west|in the west-[a-z-]+)\\. It is the Earth turning: here it carries you east at 237 m/s\\.")))
        val peri = NotifyPlan.apsisEvent(2027, YearMoment.PERIHELION, EarthYear.perihelion(2027)!!, sthlm)
        val t = NotifyText.year(peri, sthlm)
        assertEquals("Perihelion", t.title)
        assertTrue(t.body, t.body.matches(Regex("Perihelion today at 03:33: the Earth is closest to the Sun this year, about 147\\.\\d million km away\\.")))
        val (fast, _) = EarthYear.speedExtremes(2027)!!
        val f = NotifyText.year(NotifyPlan.speedEvent(2027, YearMoment.FASTEST, fast.ms, sthlm), sthlm)
        assertEquals(
            "Earth's estimated speed relative to the cosmic microwave background peaks today at 399.5 km/s, excluding daily rotation.",
            f.body,
        )
    }
}
