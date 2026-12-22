package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.SunTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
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

    private companion object {
        const val DAY_START_MS = 1797807600000L          // 2026-12-20 23:00 UT = 2026-12-21 00:00 in Stockholm (CET)
    }
}
