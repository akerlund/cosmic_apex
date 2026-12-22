package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Ctx
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.util.TimeZone

class FactsFreshnessTest {
    // The facts' dates are in the system zone: pin it, so that the tests do not depend on where they run.
    private val zone0 = TimeZone.getDefault()
    @Before fun pinZone() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Stockholm"))
    @After fun restoreZone() = TimeZone.setDefault(zone0)

    private val sim0 = 1_797_854_400_000L
    private val ctx0 = Ctx(sim0, 57.7, 11.9)
    private val built get() = FactsFreshness.stamp(ctx0, 10_000L)        // made after the zone is pinned

    private fun fresh(ctx: Ctx, nowMs: Long) = FactsFreshness.isFresh(built, ctx, nowMs)

    @Test fun nothingBuiltYetIsNotFresh() {
        assertFalse(FactsFreshness.isFresh(null, ctx0, 10_000L))
    }

    @Test fun inRealTimeTheFactsLastAHalfSecond() {
        assertTrue(fresh(Ctx(sim0 + 400, 57.7, 11.9), 10_400L))
        assertTrue(fresh(Ctx(sim0 + 500, 57.7, 11.9), 10_500L))
        assertFalse(fresh(Ctx(sim0 + 501, 57.7, 11.9), 10_501L))
    }

    /** One week a second: a frame (36 ms) is 6 hours of simulated time, and 500 ms was 3.5 days. */
    @Test fun aFastTimeLapseRebuildsOnEveryFrame() {
        val week = 604_800_000L
        assertFalse(fresh(Ctx(sim0 + week * 36 / 1000, 57.7, 11.9), 10_036L))
        assertFalse(fresh(Ctx(sim0 + week / 2, 57.7, 11.9), 10_500L))
    }

    @Test fun aSlowTimeLapseRebuildsOnlyWhenTheSimulatedTimeHasMovedFarEnough() {
        val minPerSec = 60_000L
        assertTrue(fresh(Ctx(sim0 + minPerSec * 100 / 1000, 57.7, 11.9), 10_100L))    // 6 s of simulated time
        assertFalse(fresh(Ctx(sim0 + minPerSec * 200 / 1000, 57.7, 11.9), 10_200L))   // 12 s
    }

    @Test fun theDriftLimitIsInclusive() {
        assertTrue(fresh(Ctx(sim0 + FactsFreshness.MAX_SIM_DRIFT_MS, 57.7, 11.9), 10_100L))
        assertFalse(fresh(Ctx(sim0 + FactsFreshness.MAX_SIM_DRIFT_MS + 1, 57.7, 11.9), 10_100L))
    }

    @Test fun aJumpBackToNowIsNotFresh() {
        val day = 86_400_000L
        val lapsed = FactsFreshness.stamp(Ctx(sim0 + 30 * day, 57.7, 11.9), 10_000L)
        assertFalse(FactsFreshness.isFresh(lapsed, Ctx(sim0, 57.7, 11.9), 10_040L))
    }

    @Test fun aNewObserverIsNotFresh() {
        assertFalse(fresh(Ctx(sim0, 57.8, 11.9), 10_100L))
        assertFalse(fresh(Ctx(sim0, 57.7, 12.0), 10_100L))
        assertTrue(fresh(Ctx(sim0, 57.7, 11.9), 10_100L))
    }

    @Test fun aRealClockThatReadsEarlierThanTheBuildIsNotFresh() {
        assertFalse(fresh(ctx0, 9_000L))
    }

    // ---- the local date and the zone
    private val stockholm = ZoneId.of("Europe/Stockholm")
    private val midnight = 1_797_894_000_000L            // 00:00 on 22 December 2026 in Stockholm (23:00 UTC the day before)

    @Test fun aFewSecondsAcrossLocalMidnightAreNotFresh() {
        val before = FactsFreshness.stamp(Ctx(midnight - 3_000, 57.7, 11.9), 10_000L, stockholm)
        // 6 s of simulated time, under the 10 s limit, but another day: the Sun's rise, set and highest point are the next day's
        assertFalse(FactsFreshness.isFresh(before, Ctx(midnight + 3_000, 57.7, 11.9), 10_100L, stockholm))
    }

    @Test fun theSameFewSecondsInsideOneDayAreFresh() {
        val noon = midnight + 12 * 3_600_000L
        val a = FactsFreshness.stamp(Ctx(noon - 3_000, 57.7, 11.9), 10_000L, stockholm)
        assertTrue(FactsFreshness.isFresh(a, Ctx(noon + 3_000, 57.7, 11.9), 10_100L, stockholm))
    }

    @Test fun theLastAndFirstInstantOfADayAreDifferentDays() {
        val a = FactsFreshness.stamp(Ctx(midnight - 1, 57.7, 11.9), 10_000L, stockholm)
        assertFalse(FactsFreshness.isFresh(a, Ctx(midnight, 57.7, 11.9), 10_000L, stockholm))
        val b = FactsFreshness.stamp(Ctx(midnight, 57.7, 11.9), 10_000L, stockholm)
        assertTrue(FactsFreshness.isFresh(b, Ctx(midnight + 1_000, 57.7, 11.9), 10_000L, stockholm))
    }

    @Test fun aNewZoneIsNotFreshEvenAtTheSameMoment() {
        val ctx = Ctx(midnight - 30 * 60_000L, 57.7, 11.9)                        // 23:30 in Stockholm, 07:30 the next day in Tokyo
        val s = FactsFreshness.stamp(ctx, 10_000L, stockholm)
        assertFalse(FactsFreshness.isFresh(s, ctx, 10_100L, ZoneId.of("Asia/Tokyo")))
        // the same date in another zone is still another zone: the offset of its events differs
        val noon = Ctx(midnight + 12 * 3_600_000L, 57.7, 11.9)
        assertFalse(FactsFreshness.isFresh(FactsFreshness.stamp(noon, 10_000L, stockholm), noon, 10_100L, ZoneId.of("America/New_York")))
    }

    @Test fun theDayFollowsTheClockChangeNotAFixedLengthOfDay() {
        // 28 March 2027: Stockholm changes to summer time at 01:00 UTC, so the local day started at 23:00 UTC the day before and has 23 hours
        val start = java.time.LocalDate.of(2027, 3, 28).atStartOfDay(stockholm).toInstant().toEpochMilli()
        val s = FactsFreshness.stamp(Ctx(start + 1_000, 57.7, 11.9), 10_000L, stockholm)
        assertTrue(FactsFreshness.isFresh(s, Ctx(start + 5_000, 57.7, 11.9), 10_100L, stockholm))
        val end = java.time.LocalDate.of(2027, 3, 29).atStartOfDay(stockholm).toInstant().toEpochMilli()
        assertFalse(FactsFreshness.isFresh(FactsFreshness.stamp(Ctx(end - 1_000, 57.7, 11.9), 10_000L, stockholm), Ctx(end + 1_000, 57.7, 11.9), 10_100L, stockholm))
    }
}
