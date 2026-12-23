package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Planets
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
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class DayPathTest {
    private val step = 600_000L                       // 10 minutes, as in the app

    private fun at(utc: String) = Ctx(Instant.parse(utc).toEpochMilli(), 57.68, 11.89)

    @Test fun planetPathsRequireTheWholeLocalDayInsideTableOne() {
        fun supported(date: String, zone: String) = DayPath.Window(at(date), ZoneId.of(zone)).supportsPlanetPaths
        assertFalse(supported("1800-01-01T00:00:00Z", "+01:00"))
        assertTrue(supported("1800-01-01T00:00:00Z", "UTC"))
        assertTrue(supported("2049-12-31T23:59:59Z", "UTC"))
        assertFalse(supported("2049-12-31T23:59:59Z", "+02:00"))
        assertFalse(supported("2050-01-01T00:00:00Z", "UTC"))
    }

    @Test fun changingZoneOnTheSameLocalDateMovesTheSampleWindow() {
        val morning = at("2026-12-21T05:00:00Z")
        val utc = ZoneId.of("UTC")
        val east = ZoneId.of("+02:00")
        val original = DayPath.Window(morning, utc)
        assertTrue(original.matches(morning, utc))
        assertFalse(original.matches(morning, east))

        val oneAm = at("2026-12-20T23:00:00Z")
        assertEquals(-6.0, original.position(oneAm.epochMillis), 0.0)
        val shifted = DayPath.Window(morning, east)
        assertTrue(shifted.matches(oneAm, east))
        assertEquals(6.0, shifted.position(oneAm.epochMillis), 0.0)
        assertFalse(shifted.matches(Ctx(oneAm.epochMillis, 58.0, 11.89), east))
    }

    // R15: 1 January 2026 at 18.96° E (Europe/Oslo). At 67.85° N the Sun rises and sets; at 67.949° N, in the same 0.1° band, it stays
    // down. A day built at one place must not be kept at the other, or the path shows the old place's sunrise and sunset.
    @Test fun aDayIsKeptOnlyAtTheExactPlaceItWasWorkedOutFor() {
        val zone = ZoneId.of("Europe/Oslo")
        val t = Instant.parse("2026-01-01T11:00:00Z").toEpochMilli()
        val south = Ctx(t, 67.85, 18.96)
        val north = Ctx(t, 67.949, 18.96)
        assertNotNull(SunTimes.forDay(t, south.latDeg, south.lonDeg, zone).rise)
        assertNull(SunTimes.forDay(t, north.latDeg, north.lonDeg, zone).rise)
        val day = DayPath.Window(south, zone)
        assertTrue(day.matches(south, zone))
        assertTrue(day.matches(Ctx(t + 3_600_000L, 67.85, 18.96), zone))       // the same place later in the day keeps it
        assertFalse(day.matches(north, zone))
        assertFalse(day.matches(Ctx(t, 67.85, 18.9601), zone))
    }

    @Test fun localDayIncludesTheNextMidnightSampleButExpiresAtMidnight() {
        val zone = ZoneId.of("Europe/Stockholm")
        fun checkDay(start: String, end: String, samples: Int) {
            val first = at(start)
            val next = at(end)
            val day = DayPath.Window(first, zone)
            assertEquals(first.epochMillis, day.startMs)
            assertEquals(samples, day.sampleCount)
            assertEquals(next.epochMillis, day.sampleTime(samples - 1))
            assertTrue(day.matches(first, zone))
            assertTrue(day.matches(Ctx(next.epochMillis - 1, 57.68, 11.89), zone))
            assertFalse(day.matches(next, zone))
        }
        checkDay("2026-03-28T23:00:00Z", "2026-03-29T22:00:00Z", 139)
        checkDay("2026-10-24T22:00:00Z", "2026-10-25T23:00:00Z", 151)
    }

    /** A body that crosses the horizon at known moments: sin(alt) = sin(h0) + A·cos(2π(t − transit)/day), with the transit at 12:00. */
    private fun synthetic(amplitude: Double, offset: Double): DoubleArray =
        DoubleArray(145) { offset + amplitude * cos(2 * Math.PI * ((it * step - 12 * 3_600_000.0) / 86_400_000.0)) }

    @Test fun aSmoothPathIsCrossedWhereItShouldBe() {
        val limit = sin(Math.toRadians(DayPath.POINT_SOURCE_H0_DEG))
        val z = synthetic(0.5, limit)                 // crosses the limit when cos = 0: at 06:00 (rising) and 18:00 (setting)
        val c = DayPath.crossings(z, 0L, step)
        assertEquals(6 * 3_600_000.0, c.rise!!.toDouble(), 60_000.0)
        assertEquals(18 * 3_600_000.0, c.set!!.toDouble(), 60_000.0)
    }

    @Test fun aBodyThatNeverCrossesGivesNothing() {
        val up = DayPath.crossings(DoubleArray(145) { 0.4 }, 0L, step)
        assertNull(up.rise); assertNull(up.set)
        val down = DayPath.crossings(DoubleArray(145) { -0.4 }, 0L, step)
        assertNull(down.rise); assertNull(down.set)
    }

    @Test fun onlyTheFirstOfEachKindIsReported() {
        val limit = sin(Math.toRadians(DayPath.POINT_SOURCE_H0_DEG))
        // Two full laps in one day, lowest at 00:05 and 12:05: it rises at 03:05 and 15:05 and sets at 09:05 and 21:05. Each crossing lies
        // halfway between two 10-minute samples and at the curve's inflection point, where the curve is symmetric about the crossing, so
        // linear interpolation puts it exactly there: 1 s is room for rounding only. A crossing taken on a sample would be 5 minutes out.
        val minutes = 60_000L
        val z = DoubleArray(145) { limit - 0.5 * cos(2 * Math.PI * (it * step - 5 * minutes) / 43_200_000.0) }
        val c = DayPath.crossings(z, 0L, step)
        assertEquals((3 * 60 + 5) * minutes.toDouble(), c.rise!!.toDouble(), 1_000.0)
        assertEquals((9 * 60 + 5) * minutes.toDouble(), c.set!!.toDouble(), 1_000.0)
    }

    @Test fun theLimitMovesTheCrossingTheRightWay() {
        val z = synthetic(0.5, 0.0)
        val low = DayPath.crossings(z, 0L, step, -10.0)     // a lower limit: rises earlier, sets later
        val high = DayPath.crossings(z, 0L, step, 10.0)
        assertTrue(low.rise!! < high.rise!!)
        assertTrue(low.set!! > high.set!!)
    }

    /** The same helper, run on the Sun with the Sun's own limit (−50′), must agree with the analytic and USNO-checked `SunTimes`. */
    @Test fun theSunAgreesWithSunTimes() {
        val zone = ZoneId.of("Europe/Stockholm")
        val lat = 57.68; val lon = 11.89
        val start = DAY_START_MS
        val z = DoubleArray(145) {
            val t = start + it * step
            LocalFrame(t, lat, lon).toEnu(Astro.fromEcliptic(Astro.sunLongitudeDeg(t))).z
        }
        val mine = DayPath.crossings(z, start, step, -50.0 / 60.0)
        val ref = SunTimes.forDay(start + 12 * 3_600_000L, lat, lon, zone)
        assertNotNull(ref.rise); assertNotNull(ref.set)
        assertEquals(ref.rise!!.toDouble(), mine.rise!!.toDouble(), 3 * 60_000.0)
        assertEquals(ref.set!!.toDouble(), mine.set!!.toDouble(), 3 * 60_000.0)
    }

    /**
     * The planets against JPL Horizons (ssd.jpl.nasa.gov/api/horizons.api, observer at 57.68° N, 11.89° E, sea level, 1-minute table of the
     * refracted elevation, the moments it crosses 0°): 2026-12-21, the local day (CET) from 2026-12-20 23:00 UT. Horizons moments in epoch milliseconds.
     * Measured: every crossing is within 2.4 minutes (the elements' stated accuracy is below 0.2°, about 2 min of time at this latitude, and the path is sampled every
     * 10 minutes), so the tolerance is 4.
     */
    @Test fun thePlanetsRiseAndSetWhenHorizonsSaysTheyDo() {
        val lat = 57.68; val lon = 11.89
        // id -> (rise, set) from Horizons; null where the body does not do it inside the local day
        val horizons = mapOf(
            "mercury" to Pair(1797838522304L, 1797860970542L),
            "venus" to Pair(1797823176786L, 1797856800341L),
            "mars" to Pair(1797885406450L, 1797851613228L),
            "jupiter" to Pair(1797881728377L, 1797849790967L),
            "saturn" to Pair(1797852945018L, 1797811044843L),
            "uranus" to Pair(1797857004847L, 1797832006912L),
            "neptune" to Pair(1797852004799L, 1797808965908L),
        )
        for (pl in Planets.all) {
            val z = DoubleArray(145) {
                val t = DAY_START_MS + it * step
                LocalFrame(t, lat, lon).toEnu(Planets.directionEquatorial(pl, t)).z
            }
            val c = DayPath.crossings(z, DAY_START_MS, step)
            val (rise, set) = horizons.getValue(pl.id)
            assertNotNull("${pl.id} rise", c.rise); assertNotNull("${pl.id} set", c.set)
            val dr = abs(c.rise!! - rise) / 60_000.0
            val ds = abs(c.set!! - set) / 60_000.0
            assertTrue("${pl.id} rise differs by %.1f min".format(dr), dr < 4.0)
            assertTrue("${pl.id} set differs by %.1f min".format(ds), ds < 4.0)
        }
    }

    /** The Moon's apparent radius at its mean distance, asin(1737.4 / 384,400) = 15.54′, below the 34′ of refraction. */
    @Test fun theMoonRisesByItsUpperLimb() {
        assertEquals(-(34.0 + 15.54) / 60.0, DayPath.moonH0Deg(384_400.0), 0.01 / 60.0)
        // nearer, it looks bigger and the centre must be lower: at 356,500 km the radius is 16.75′
        assertEquals(-(34.0 + 16.75) / 60.0, DayPath.moonH0Deg(356_500.0), 0.01 / 60.0)
    }

    /**
     * Moonrise and moonset against the USNO ("Complete Sun and Moon Data for One Day", aa.usno.navy.mil/api/rstt/oneday, time zone +1,
     * read on 22 December 2026), which uses the same upper-limb rule; JPL Horizons' topocentric elevation crosses that limit within 0.4
     * minutes of the USNO's times at four Stockholm events. The bound of 6.5 minutes is the app's own error budget, not a fit: the sky
     * leaves out precession since J2000 (docs/DESIGN.md), 0.36° in 2026, which shifts the hour angle by up to 1.5 minutes and the
     * declination by up to 0.15°; with the Moon's 0.08° against Horizons ([com.cosmicapex.astro.MoonTest]) and an altitude that changes by
     * at least 0.053° a minute at these events, those 0.23° are worth up to 4.3 minutes more, and the USNO rounds to the minute (0.5).
     * Measured here, across the five cases: at most 3.1 minutes, from 3.06 minutes early to 0.57 minutes late (Tromsø's rise). A Moon
     * without parallax (about 0.95° too high) would rise and set some 17 minutes off.
     *
     * Each case is a moment and the pass it falls in: with the Moon up, the rise before it and the set after it (on the next day, too); with
     * the Moon down, the set before it and the rise after it.
     */
    @Test fun theMoonsPassRunsFromItsLastRiseOrSetAndMatchesTheUsno() {
        data class Case(val place: String, val lat: Double, val lon: Double, val now: String, val up: Boolean, val rise: String, val set: String)
        val cases = listOf(
            Case("Stockholm", 59.33, 18.07, "2026-12-24T18:00", true, "2026-12-24T14:34", "2026-12-25T10:24"),   // the set is tomorrow
            Case("Stockholm", 59.33, 18.07, "2026-12-24T12:00", false, "2026-12-24T14:34", "2026-12-24T09:59"),
            Case("Stockholm", 59.33, 18.07, "2026-12-30T12:00", false, "2026-12-31T00:44", "2026-12-30T10:48"),  // no rise on the 30th at all
            Case("Stockholm", 59.33, 18.07, "2027-03-15T12:00", true, "2027-03-15T07:24", "2027-03-16T04:20"),
            Case("Tromsø", 69.65, 18.96, "2027-01-12T15:00", true, "2027-01-12T10:08", "2027-01-12T20:49"),
        )
        for (k in cases) {
            val now = Instant.parse("${k.now}:00+01:00").toEpochMilli()
            val p = DayPath.moonPass(now, k.lat, k.lon, ZoneId.of("+01:00"))
            val label = "${k.place} ${k.now}"
            assertEquals("$label: the Moon is ${if (k.up) "up" else "down"}", k.up, p.pts[p.span.position(now).toInt()].z > 0)
            for ((name, got, want) in listOf(Triple("rise", p.rise, k.rise), Triple("set", p.set, k.set))) {
                assertNotNull("$label $name", got)
                val d = abs(got!! - Instant.parse("$want:00+01:00").toEpochMilli()) / 60_000.0
                assertTrue("$label $name differs by %.1f min".format(d), d <= 6.5)
            }
            // the pass holds until the next rise or set after now, and covers now
            assertTrue("$label: holds for a while", p.validUntil > now && now >= p.span.startMs)
            val nextEvent = listOf(p.rise!!, p.set!!).filter { it > now }.minOrNull()!!
            assertEquals("$label: holds until the next event", nextEvent.toDouble(), p.validUntil.toDouble(), 1.0)
        }
    }

    /** A new pass begins at the next rise or set: just after it, the event that ended the last pass is where the new one starts. */
    @Test fun aNewPassBeginsAtTheNextRiseOrSet() {
        val zone = ZoneId.of("+01:00")
        val first = DayPath.moonPass(Instant.parse("2026-12-24T12:00:00+01:00").toEpochMilli(), 59.33, 18.07, zone)
        val second = DayPath.moonPass(first.validUntil + 60_000, 59.33, 18.07, zone)
        assertEquals("the rise that ended the first pass starts the second", first.rise!!.toDouble(), second.rise!!.toDouble(), 60_000.0)
        assertTrue("the second pass starts at the whole hour before that rise", second.span.startMs <= second.rise!! && second.rise!! - second.span.startMs < 3_600_000L)
        assertTrue("and runs on to the set", second.set!! > second.rise!!)
    }

    /**
     * The next frame after a pass ends starts the new one. The pass ends where its own samples place the crossing, and the search for the
     * last crossing, on samples that end at now, could place it a few seconds later where the altitude curves, so a frame 16 ms after
     * the end once kept the old pass and showed the crossing that had just passed as the coming one, for up to a day. Every rise and
     * set is followed through a frame 16 ms and 1 s after it, in Stockholm in December 2026 and in Madrid across the change to summer time:
     * the new pass begins at the very millisecond the last one ended, and shows that crossing.
     */
    @Test fun theFrameAfterARiseOrSetStartsTheNewPass() {
        fun follow(lat: Double, lon: Double, zone: String, fromUtc: String, events: Int) {
            val z = ZoneId.of(zone)
            var p = DayPath.moonPass(Instant.parse(fromUtc).toEpochMilli(), lat, lon, z)
            repeat(events) { n ->
                val end = p.validUntil
                for (delay in listOf(16L, 1_000L)) {
                    val label = "$zone event $n at ${Instant.ofEpochMilli(end)} + $delay ms"
                    val q = DayPath.moonPass(end + delay, lat, lon, z)
                    assertEquals("$label: the new pass begins at the crossing", end, q.validFrom)
                    assertTrue("$label: its samples from the whole hour before it", q.span.startMs <= end && end - q.span.startMs < 3_600_000L)
                    val shown = listOfNotNull(q.rise, q.set)
                    assertTrue("$label: the crossing is shown", end in shown)
                    assertTrue("$label: and the other one is still to come", shown.all { it >= end })
                    assertTrue("$label: it holds until a later crossing", q.validUntil > end + 3_600_000L)
                }
                p = DayPath.moonPass(end + 16, lat, lon, z)
            }
        }
        follow(59.33, 18.07, "Europe/Stockholm", "2026-12-01T12:00:00Z", 56)
        follow(40.42, -3.70, "Europe/Madrid", "2027-03-14T12:00:00Z", 36)
    }

    /**
     * A Moon that grazes the horizon: in Tromsø late on 1 August 2027 (UTC) it sets about 22:19 and rises again about 22:43, both in the hour
     * before the pass starts from. Ten minutes after the rise the pass must show the set still to come, not the one 30 minutes ago.
     */
    @Test fun aGrazingMoonShowsTheSetToComeAndNotTheDip() {
        val now = Instant.parse("2027-08-01T22:50:00Z").toEpochMilli()
        val p = pass(tromso, now)
        val scan = scanCrossings(tromso, p.span.startMs, now)
        assertEquals("the hour before the pass holds the dip: a set and a rise before now", 2, scan.size)
        assertEquals("the rise shown is the one after the dip", scan[1].toDouble(), p.rise!!.toDouble(), MIN_MS.toDouble())
        assertTrue("the set shown is still to come", p.set!! > now)
    }

    /**
     * A crossing falls on the same millisecond whichever sample the samples begin at, as the Moon's pass needs: here a rise two thirds of
     * the way from −1 to 0.5, 400,000 ms after its sample. Placed from the first sample instead, (1 + 2/3) · 600,000 rounds down to 999,999.
     */
    @Test fun aCrossingIsPlacedFromItsOwnSample() {
        val fromItsSample = DayPath.crossings(doubleArrayOf(-1.0, 0.5), step, step, 0.0)
        val fromTheOneBefore = DayPath.crossings(doubleArrayOf(-0.5, -1.0, 0.5), 0L, step, 0.0)
        assertEquals(step + 400_000L, fromItsSample.rise)
        assertEquals(fromItsSample.rise, fromTheOneBefore.rise)
    }

    /**
     * The samples fall on whole hours of the time zone, so that the hours marked along the path (every sixth sample, where the clocks do
     * not change in the span) are whole hours, and each is the Moon's direction at its moment: in a zone 5 h 45 min from UTC, too, where
     * they are not among the pass's own samples.
     */
    @Test fun aMoonPassStartsOnAWholeHour() {
        for (zone in listOf("+01:00", "+05:30", "+05:45", "Europe/Stockholm")) {
            val p = DayPath.moonPass(Instant.parse("2027-03-15T12:00:00Z").toEpochMilli(), 59.33, 18.07, ZoneId.of(zone))
            val t = Instant.ofEpochMilli(p.span.startMs).atZone(ZoneId.of(zone))
            assertEquals("$zone minutes", 0, t.minute); assertEquals("$zone seconds", 0, t.second)
            assertEquals(DayPath.PASS_HOURS * 6 + 1, p.span.sampleCount.toLong())
            for (i in 0 until p.span.sampleCount) {
                assertEquals("$zone sample $i", Moon.topocentricEnu(Ctx(p.span.sampleTime(i), 59.33, 18.07)), p.pts[i])
            }
        }
    }

    /** In Tromsø the USNO has the Moon "continuously above the horizon" on 24 December 2026 and 18 January 2027, and "continuously below" on 5 January 2027. */
    @Test fun aMoonThatStaysUpOrDownHasNoRiseOrSet() {
        for ((date, up) in listOf("2026-12-24" to true, "2027-01-18" to true, "2027-01-05" to false)) {
            val now = Instant.parse("${date}T12:00:00+01:00").toEpochMilli()
            val p = DayPath.moonPass(now, 69.65, 18.96, ZoneId.of("+01:00"))
            assertNull("$date rise", p.rise); assertNull("$date set", p.set)
            val limit = sin(Math.toRadians(DayPath.moonH0Deg(384_400.0)))
            assertTrue("$date: the whole pass is ${if (up) "above" else "below"} the horizon", p.pts.all { (it.z > limit) == up })
            assertTrue("$date: centred on now", abs(p.span.position(now) - p.span.sampleCount / 2.0) <= 7.0)
            assertTrue("$date: holds for a while", p.validUntil > now)
        }
    }

    private class Place(val name: String, val lat: Double, val lon: Double, zone: String) {
        val zone: ZoneId = ZoneId.of(zone)
    }

    private val stockholm = Place("Stockholm", 59.33, 18.07, "Europe/Stockholm")
    private val tromso = Place("Tromsø", 69.65, 18.96, "Europe/Oslo")

    /** Stretches of passes to follow: from a moment (UTC), for so many days. */
    private val sweeps = listOf(
        Triple(stockholm, "2026-12-01T00:00:00Z", 31),
        Triple(Place("Madrid", 40.42, -3.70, "Europe/Madrid"), "2027-03-25T00:00:00Z", 7),        // summer time from 28 March
        Triple(Place("Sydney", -33.87, 151.21, "Australia/Sydney"), "2026-10-01T00:00:00Z", 7),   // summer time from 4 October
        Triple(tromso, "2026-12-21T00:00:00Z", 18),     // the Moon is up all day on 24 December and down all day on 5 January (USNO)
        Triple(tromso, "2027-07-31T00:00:00Z", 3),      // and grazes the horizon on 1 August (see above)
        Triple(Place("Kathmandu", 27.70, 85.32, "Asia/Kathmandu"), "2026-12-01T00:00:00Z", 3),   // 5 h 45 min from UTC
        Triple(Place("Quito", -0.18, -78.47, "America/Guayaquil"), "2026-12-01T00:00:00Z", 3),   // on the equator
    )

    private fun pass(place: Place, t: Long) = DayPath.moonPass(t, place.lat, place.lon, place.zone)

    /** All that a pass shows and how long it holds, with every one of its samples. */
    private fun DayPath.MoonPass.shown() = listOf(span.startMs, span.sampleCount, rise, set, validFrom, validUntil) + pts

    /** The passes from [fromUtc] on for [days], each built at the moment the one before it ends, as the sky builds them. */
    private fun chain(place: Place, fromUtc: String, days: Int): List<DayPath.MoonPass> {
        val from = Instant.parse(fromUtc).toEpochMilli()
        val out = mutableListOf(pass(place, from))
        while (out.last().validUntil < from + days * DAY_MS) {
            out += pass(place, out.last().validUntil)
            check(out.size < 2_000) { "${place.name}: the passes do not move on" }
        }
        return out
    }

    /**
     * Review finding R14 (Package 8A): in the ten minutes before a rise or set that falls in the first ten minutes after a whole hour,
     * the pass took that crossing as its last one and began at the hour after now, so it did not hold now. The sky built it again every
     * frame until the hour, drew it all as still to come and without its arrowhead, and showed another pass than an app that was
     * already running. Codex's three moments in Stockholm in December 2026.
     */
    @Test fun aRiseOrSetJustAheadIsStillToCome() {
        val zone = stockholm.zone
        for (local in listOf("2026-12-09T09:58", "2026-12-13T18:58", "2026-12-23T08:58")) {
            val now = ZonedDateTime.of(LocalDateTime.parse(local), zone).toInstant().toEpochMilli()
            val p = pass(stockholm, now)
            assertTrue("$local: the pass holds now", p.span.startMs <= now && p.validFrom <= now && now < p.validUntil)
            val coming = listOfNotNull(p.rise, p.set).filter { it > now }
            assertEquals("$local: one of its rise and set is still to come", 1, coming.size)
            assertTrue("$local: within ten minutes", coming[0] - now < 10 * MIN_MS)
            assertEquals("$local: and the pass ends there", coming[0], p.validUntil)
            val running = pass(stockholm, now - 10 * MIN_MS)
            assertTrue("$local: the pass built ten minutes earlier still holds", running.holds(now))
            assertEquals("$local: and is the same", running.shown(), p.shown())
        }
    }

    /**
     * A pass is the same whenever it is built: an app that starts at a moment shows what an app already running shows then. Every pass of
     * each stretch is followed, and at moments through it (at its start, a moment later, in the middle, and in its last ten minutes) a
     * pass built afresh must hold that moment and be the same, to the millisecond.
     */
    @Test fun aPassBuiltAtAnyMomentIsThePassAlreadyShown() {
        for ((place, fromUtc, days) in sweeps) for (w in chain(place, fromUtc, days)) {
            val moments = listOf(0L, 16L, 1_000L).map { w.validFrom + it } + (w.validFrom + w.validUntil) / 2 +
                listOf(11 * MIN_MS, 10 * MIN_MS, 10 * MIN_MS - 1_000, 2 * MIN_MS, 1_000L, 1L).map { w.validUntil - it }
            for (t in moments.filter { it >= w.validFrom && it < w.validUntil }) {
                val label = "${place.name} at ${Instant.ofEpochMilli(t)}"
                val cold = pass(place, t)
                assertTrue("$label: the pass holds the moment it is built at", cold.span.startMs <= t && cold.validFrom <= t && t < cold.validUntil)
                assertEquals("$label: and is the pass already shown", w.shown(), cold.shown())
            }
        }
    }

    /** Where the Moon's centre passes its upper-limb limit, sampled every minute: a check that does not share the passes' samples. */
    private fun scanCrossings(place: Place, fromMs: Long, toMs: Long): List<Long> {
        fun f(t: Long): Double {
            val c = Ctx(t, place.lat, place.lon)
            return Moon.topocentricEnu(c).z - sin(Math.toRadians(DayPath.moonH0Deg(Moon.topocentricDistanceKm(c))))
        }
        val out = mutableListOf<Long>()
        var t = fromMs
        var a = f(t)
        while (t < toMs) {
            val b = f(t + MIN_MS)
            if ((a > 0.0) != (b > 0.0)) out += t + (a / (a - b) * MIN_MS).toLong()
            a = b; t += MIN_MS
        }
        return out
    }

    /**
     * Each pass begins at the moment the one before it ends, so the sky builds one pass per rise or set. In Stockholm in December 2026 a
     * scan of the altitude every minute finds the same rises and sets: each begins a pass within a minute of it, and no pass begins
     * elsewhere. In Tromsø, where the Moon stays up or down for days, a pass also begins on a whole hour, when the span centred on now
     * moves on by an hour.
     */
    @Test fun eachPassBeginsWhereTheLastEndedAtARiseOrSet() {
        for ((place, fromUtc, days) in listOf(sweeps[0], sweeps[3])) {
            val passes = chain(place, fromUtc, days)
            for ((a, b) in passes.zipWithNext()) {
                assertEquals("${place.name}: the pass after ${Instant.ofEpochMilli(a.validUntil)} begins where the last ended", a.validUntil, b.validFrom)
            }
            val begins = passes.drop(1).map { it.validFrom }
            val scan = scanCrossings(place, begins.first() - MIN_MS, begins.last() + MIN_MS)
            for (b in begins) {
                val onTheHour = Instant.ofEpochMilli(b).atZone(place.zone).let { it.minute == 0 && it.second == 0 && it.nano == 0 }
                assertTrue("${place.name}: the pass from ${Instant.ofEpochMilli(b)} begins at a rise or set", scan.any { abs(it - b) <= MIN_MS } || (place === tromso && onTheHour))
            }
            if (place === stockholm) for (c in scan) {
                assertTrue("Stockholm: the crossing at ${Instant.ofEpochMilli(c)} begins a pass", begins.any { abs(it - c) <= MIN_MS })
            }
        }
    }

    /**
     * Back in time (the clock set back, or real time again after a time-lapse ahead): a pass does not hold before the rise or set it begins
     * at, though its samples begin up to an hour earlier, so the sky builds the pass before it, as an app started then would.
     */
    @Test fun aJumpBackBeforeTheCrossingBuildsThePassBeforeIt() {
        val passes = chain(stockholm, "2026-12-01T00:00:00Z", 10)
        val i = (1 until passes.size).first { passes[it].validFrom - passes[it].span.startMs >= 20 * MIN_MS }
        val p = passes[i]
        val back = p.validFrom - 10 * MIN_MS
        assertTrue("the moment is in the pass's samples, before its crossing", back >= p.span.startMs)
        assertFalse("the pass does not hold before its crossing", p.holds(back))
        assertEquals("the pass then is the one before", passes[i - 1].shown(), pass(stockholm, back).shown())
        val ahead = pass(stockholm, p.validFrom + 3 * DAY_MS)
        assertFalse("a pass three days ahead does not hold now", ahead.holds(p.validFrom + 1_000))
        assertEquals("back in real time, the pass is the one before the time-lapse", p.shown(), pass(stockholm, p.validFrom + 1_000).shown())
    }

    /**
     * Zones whose clocks change by part of an hour (the independent review of Package 8A): Lord Howe Island by 30 minutes, the Chatham
     * Islands at 02:45. Where the Moon stays up or down (here at 85° N and S; no real place in those zones sees that), the span around now
     * once followed the zone's hours, from 13 hours before now: 13 hours after the clocks went back it ended a millisecond after now for
     * half an hour, so it was built again every frame, and 13 hours after they went forward it began after now. Every minute of the three
     * hours around each change of 2026 and around 13 hours after it, a pass built afresh holds that minute and is the one already shown.
     * And on Chatham's first day of summer time, a crossing in the quarter-hour after the clocks go forward from 02:45 to 03:45 lies in an
     * hour that does not exist: its pass must still begin at a whole hour before it.
     */
    @Test fun zonesWhoseClocksChangeByPartOfAnHour() {
        for (zid in listOf("Australia/Lord_Howe", "Pacific/Chatham")) {
            val zone = ZoneId.of(zid)
            var change = zone.rules.nextTransition(Instant.parse("2026-01-01T00:00:00Z"))
            repeat(2) {
                for (lat in listOf(85.0, -85.0)) for (after in listOf(-1L, 12L)) {
                    val from = change.instant.toEpochMilli() + after * 3_600_000L
                    var running: DayPath.MoonPass? = null
                    var builds = 0
                    for (t in from until from + 3 * 3_600_000L step MIN_MS) {
                        if (running == null || !running.holds(t)) { running = DayPath.moonPass(t, lat, 0.0, zone); builds++ }
                        val cold = DayPath.moonPass(t, lat, 0.0, zone)
                        val label = "$zid at $lat° at ${Instant.ofEpochMilli(t)}"
                        assertTrue("$label: holds", cold.span.startMs <= cold.validFrom && cold.validFrom <= t && t < cold.validUntil)
                        assertEquals("$label: the pass already shown", running.shown(), cold.shown())
                    }
                    assertTrue("$zid at $lat° from ${Instant.ofEpochMilli(from)}: about one pass an hour, not one a frame ($builds)", builds <= 5)
                }
                change = zone.rules.nextTransition(change.instant)
            }
        }
        val now = Instant.parse("2026-09-26T14:13:08.895Z").toEpochMilli()
        val p = DayPath.moonPass(now, -44.0, -131.5, ZoneId.of("Pacific/Chatham"))
        assertTrue("Chatham, minutes after the clocks go forward: the pass begins before its crossing", p.span.startMs <= p.validFrom)
        assertTrue("and holds now", p.validFrom <= now && now < p.validUntil)
    }

    /**
     * Review finding R14-A (Package 8A.1): the whole hour before a rise or set was its local time cut to the hour, or an hour before that
     * if the cut fell after it, which only allows for clocks that change by an hour or less. Around clock changes of two hours or more, or
     * of a day, a pass could begin after now or end before it. Here are the changes Codex found (Casey's three hours forward in 2021,
     * Nome's day back when Alaska was sold in 1867) and others of each kind: two hours forward (Goose Bay, 1988), a day forward over the
     * date line (Apia skipped 30 December 2011), a quarter of an hour (Kathmandu, 1986), half an hour (Lord Howe), an hour at 02:45
     * (Chatham) and an ordinary one (Stockholm). At moments around each, and 13 hours later (where a pass centred on now begins), at both
     * poles, within the polar circles and further from them, a pass must begin at a whole hour by the clocks and no later than it holds
     * from, hold now, end inside its span, be the same pass to every sample whenever in that time it is built, and meet the passes before
     * and after it.
     */
    @Test fun clockChangesOfHoursOrADayKeepThePassAroundNow() {
        val changes = listOf(
            "Antarctica/Casey" to "2021-09-01T00:00:00Z", "America/Nome" to "1867-10-01T00:00:00Z",
            "America/Goose_Bay" to "1988-04-01T00:00:00Z", "Pacific/Apia" to "2011-12-01T00:00:00Z",
            "Asia/Kathmandu" to "1985-12-01T00:00:00Z", "Europe/Stockholm" to "2026-03-01T00:00:00Z",
            "Australia/Lord_Howe" to "2026-03-01T00:00:00Z", "Pacific/Chatham" to "2026-03-01T00:00:00Z",
        )
        val observers = listOf(90.0 to 0.0, -90.0 to 0.0, 69.65 to 80.0, -66.28 to 110.53, 59.33 to 18.07, -0.18 to -78.47)
        val moments = listOf(-1L, 0L, 1L, 59 * MIN_MS, HOUR_MS, 13 * HOUR_MS, 13 * HOUR_MS + 30 * MIN_MS)
        for ((zid, after) in changes) {
            val zone = ZoneId.of(zid)
            var change = zone.rules.nextTransition(Instant.parse(after))
            assertNotNull("$zid changes its clocks after $after", change)
            repeat(2) {
                val at = change?.instant?.toEpochMilli() ?: return@repeat
                for (d in moments) for ((lat, lon) in observers) {
                    val now = at + d
                    val label = "$zid, $lat° $lon°, at ${Instant.ofEpochMilli(now)}"
                    val p = DayPath.moonPass(now, lat, lon, zone)
                    val end = p.span.sampleTime(p.span.sampleCount - 1)
                    assertTrue("$label: the span begins by the time the pass holds from", p.span.startMs <= p.validFrom)
                    assertTrue("$label: the pass holds now", p.validFrom <= now && now < p.validUntil)
                    assertTrue("$label: and ends inside its span", p.validUntil <= end)
                    val start = Instant.ofEpochMilli(p.span.startMs).atZone(zone)
                    assertTrue("$label: the span begins on a whole hour ($start)", start.minute == 0 && start.second == 0 && start.nano == 0)
                    for (t in listOf(p.validFrom, (p.validFrom + p.validUntil) / 2, p.validUntil - 1)) {
                        assertEquals("$label: the pass built at ${Instant.ofEpochMilli(t)}", p.shown(), DayPath.moonPass(t, lat, lon, zone).shown())
                    }
                    assertEquals("$label: the next pass begins where it ends", p.validUntil, DayPath.moonPass(p.validUntil, lat, lon, zone).validFrom)
                    assertEquals("$label: the last pass ends where it begins", p.validFrom, DayPath.moonPass(p.validFrom - 1, lat, lon, zone).validUntil)
                }
                change = zone.rules.nextTransition(change.instant)
            }
        }
    }

    /**
     * Codex's case for R14-A: at 69.65° N, 80° E the Moon rises at 16:58:41.642 UTC on 2 October 2021, 57 minutes after Casey's clocks
     * went forward from 00:01 to 03:01. The whole hour before the rise was 03:00 by the new clocks, a time that never was, which became
     * 18:00 UTC: the pass began after now and left the rise out, and a pass built an hour later, holding the same time, showed it. The
     * whole hour before is 00:00 by the clocks before the change, 16:00 UTC.
     */
    @Test fun theMoonRisingAnHourAfterCaseysClocksJumpedIsInItsPass() {
        val zone = ZoneId.of("Antarctica/Casey")
        val now = Instant.parse("2021-10-02T16:58:41.642Z").toEpochMilli()
        val p = DayPath.moonPass(now, 69.65, 80.0, zone)
        assertNotNull("a rise", p.rise)
        assertTrue("the rise is the one at the moment, within a minute", abs(p.rise!! - now) <= MIN_MS)
        assertEquals("the pass holds from the rise", p.rise, p.validFrom)
        assertEquals("and its span begins at 00:00 by the clocks before the change", Instant.parse("2021-10-02T16:00:00Z").toEpochMilli(), p.span.startMs)
        assertTrue("it holds an hour later", p.holds(now + HOUR_MS))
        assertEquals("and a pass built then is the same", p.shown(), DayPath.moonPass(now + HOUR_MS, 69.65, 80.0, zone).shown())
    }

    /**
     * Where the clocks change on a whole hour, the change is itself the whole hour before a crossing in the hour after it: in Stockholm
     * the clocks go from 02:00 to 03:00 at 01:00 UTC on 29 March 2026, and from 03:00 to 02:00 at 01:00 UTC on 25 October. At 59.33° N
     * the Moon sets about half an hour after the first change at 53.25° E, and rises about half an hour after the second at 149.25° W:
     * both passes begin at 01:00 UTC, 03:00 and 02:00 by the new clocks, and not an hour earlier by the old ones.
     */
    @Test fun aClockChangeOnTheHourIsTheHourBeforeACrossingAfterIt() {
        val zone = stockholm.zone
        for ((change, lon) in listOf("2026-03-29T01:00:00Z" to 53.25, "2026-10-25T01:00:00Z" to -149.25)) {
            val at = Instant.parse(change).toEpochMilli()
            val p = DayPath.moonPass(at + HOUR_MS - 1, 59.33, lon, zone)
            assertTrue("$change: the pass holds from a rise or set in the half hour around 01:30", abs(p.validFrom - (at + 30 * MIN_MS)) < 15 * MIN_MS)
            assertTrue("$change: which it shows", p.validFrom == p.rise || p.validFrom == p.set)
            assertEquals("$change: its span begins at the change", at, p.span.startMs)
        }
    }

    /**
     * Review finding R14-C: the hours along a path were written at every sixth sample from its start, which is a whole hour. Where the clocks
     * change by half an hour (Lord Howe Island, from 02:00 to 02:30 on 4 October 2026 and back from 02:00 to 01:30 on 5 April) every sixth
     * sample after the change is half past, and 02:30 was marked 2. The hours are now marked where the clocks show one. On Lord Howe's
     * short day there is no 2 and the 3 comes 15 samples after midnight; on its long day 1 o'clock comes once (the repeated half hour runs
     * from 01:30 to 02:00) and the 2 also 15 samples after midnight. In Stockholm, every sixth sample, from 0 to 0.
     */
    @Test fun theHoursAlongAPathAreTheHoursTheClocksShow() {
        val lordHowe = ZoneId.of("Australia/Lord_Howe")
        fun day(date: String, zone: ZoneId) = DayPath.Window(Ctx(LocalDate.parse(date).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), -31.55, 159.08), zone)
        val short = day("2026-10-04", lordHowe)
        assertEquals(listOf("0", "1") + (3..23).map { "$it" } + "0", short.hourMarks.map { it.label })
        assertEquals(listOf(0, 6, 15, 21), short.hourMarks.take(4).map { it.index })
        val long = day("2026-04-05", lordHowe)
        assertEquals((0..23).map { "$it" } + "0", long.hourMarks.map { it.label })
        assertEquals(listOf(0, 6, 15, 21), long.hourMarks.take(4).map { it.index })
        val stockholmDay = day("2026-12-21", stockholm.zone)
        assertEquals((0..24).map { it * 6 }, stockholmDay.hourMarks.map { it.index })
        assertEquals((0..23).map { "$it" } + "0", stockholmDay.hourMarks.map { it.label })

        // the Moon's passes around Codex's two moments, against the clocks read through java.time
        for (utc in listOf("2026-10-03T16:00:00Z", "2026-04-04T15:15:00Z")) {
            val p = DayPath.moonPass(Instant.parse(utc).toEpochMilli(), -31.55, 159.08, lordHowe)
            val marks = p.span.hourMarks.associateBy { it.index }
            for (i in 0 until p.span.sampleCount) {
                val clock = Instant.ofEpochMilli(p.span.sampleTime(i)).atZone(lordHowe)
                val whole = clock.minute == 0 && clock.second == 0
                assertEquals("$utc: sample $i at $clock is marked", whole, i in marks)
                if (whole) assertEquals("$utc: sample $i at $clock", "${clock.hour}", marks.getValue(i).label)
            }
        }
    }

    private companion object {
        const val DAY_START_MS = 1797807600000L          // 2026-12-20 23:00 UT = 2026-12-21 00:00 in Stockholm (CET)
        const val MIN_MS = 60_000L
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 86_400_000L
    }
}
