package com.cosmicapex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimClockTest {
    private var now = 1_000_000L
    private var elapsed = 0L
    private val clock = SimClock({ now }, { elapsed })

    private fun advance(ms: Long) {
        now += ms
        elapsed += ms
    }

    @Test fun fastestRateStopsAtThePlanetLimitAndOneTapReturnsToNow() {
        now = SimClock.END - 604_800L
        repeat(4) { clock.nextRate() }
        assertTrue(clock.advancingFast)
        advance(1)
        assertEquals(SimClock.END, clock.tick())
        assertEquals("Limit", clock.label)
        assertTrue(clock.limited && !clock.advancingFast && !clock.isRealTime)
        advance(50)
        clock.resume()
        assertEquals(SimClock.END, clock.tick())
        clock.nextRate()
        assertTrue(clock.isRealTime)
        assertEquals(now, clock.millis)
    }

    @Test fun aSavedTimeLapseIsTakenUpAtItsRateAndMoment() {
        // the activity is re-created (review finding N03): a new clock takes up the old one's rate and simulated moment, and goes on from there
        val saved = 5_000_000_000L
        val restored = SimClock({ now }, { elapsed })
        restored.restore(3, saved)
        assertEquals("1 day/s", restored.label)
        assertEquals(saved, restored.millis)
        advance(1000)
        assertEquals(saved + 86_400_000L, restored.tick())
    }

    @Test fun realTimeOrAnUnknownRateStartsAgainAtTheRealTime() {
        for (index in listOf(0, -1, 99)) {
            val restored = SimClock({ now }, { elapsed })
            restored.restore(index, 5_000_000_000L)
            assertTrue("index $index", restored.isRealTime)
            assertEquals(now, restored.millis)
        }
    }

    @Test fun aSavedMomentOutsideThePlanetModelIsHeldAtItsLimit() {
        val restored = SimClock({ now }, { elapsed })
        restored.restore(1, Long.MAX_VALUE)
        assertEquals(SimClock.END, restored.millis)
        assertEquals("Limit", restored.label)
    }

    @Test fun aLongGapCannotWrapTheTimeLapse() {
        repeat(4) { clock.nextRate() }
        elapsed = Long.MAX_VALUE
        assertEquals(SimClock.END, clock.tick())
        clock.backToNow()
        assertEquals(now, clock.millis)
    }

    @Test fun wallClockOutsideTheModelIsLabelledAndRecoversInBothDirections() {
        for (limit in listOf(SimClock.START, SimClock.END)) {
            now = if (limit == SimClock.START) Long.MIN_VALUE else Long.MAX_VALUE
            assertEquals(limit, clock.tick())
            assertTrue(clock.limited && !clock.isRealTime)
            now = 0L
            assertEquals(now, clock.tick())
            assertTrue(clock.isRealTime)
        }
    }

    @Test fun timeLapseContinuesAfterTheProbesEnd() {
        now = java.time.Instant.parse("2029-12-31T23:59:59Z").toEpochMilli()
        repeat(4) { clock.nextRate() }
        advance(1000)
        assertEquals(now - 1000 + 604_800_000L, clock.tick())
        assertTrue(clock.advancingFast)
        clock.backToNow()
        assertEquals(now, clock.millis)
    }

    @Test fun realTimeFollowsTheClock() {
        now += 5_000
        assertEquals(1_005_000L, clock.tick())
    }

    @Test fun aTimeLapseRunsFasterByItsFactor() {
        clock.nextRate()                                   // 1 min per second
        advance(2_000)
        assertEquals(1_000_000L + 2_000 * 60, clock.tick())
    }

    @Test fun comingRoundToRealTimeJumpsToNow() {
        repeat(clock.rates.size - 1) { clock.nextRate() }
        advance(1_000)
        clock.tick()
        clock.nextRate()                                   // back to real time
        assertTrue(clock.isRealTime)
        assertEquals(now, clock.millis)
    }

    @Test fun backToNowResetsTheRateAndTheTime() {
        clock.nextRate(); advance(3_000); clock.tick()
        clock.backToNow()
        assertTrue(clock.isRealTime)
        assertEquals(now, clock.millis)
    }

    @Test fun timeAwayIsNotCountedAtTheLapseRate() {
        clock.nextRate()
        advance(10_000_000)                               // the app was paused
        clock.resume()
        advance(1_000)
        assertEquals(1_000_000L + 1_000 * 60, clock.tick())
    }

    @Test fun realTimeCatchesUpOnResume() {
        advance(3_600_000)
        clock.resume()
        assertEquals(4_600_000L, clock.millis)
        advance(16)
        assertEquals(4_600_016L, clock.tick())
    }

    @Test fun switchingRatesAccountsForThePreviousIntervalExactlyOnce() {
        advance(100)
        repeat(3) { clock.nextRate() } // 1 day/s
        advance(15)
        clock.nextRate() // 1 week/s
        assertEquals(1_000_100L + 1_296_000L, clock.millis)
        advance(10)
        assertEquals(1_000_100L + 1_296_000L + 6_048_000L, clock.tick())
    }

    @Test fun wallClockChangesOnlyAffectRealTime() {
        clock.nextRate()
        now -= 3_600_000
        advance(100)
        assertEquals(1_006_000L, clock.tick())
        advance(20)
        clock.backToNow()
        assertEquals(now, clock.millis)
        val restart = now
        clock.nextRate()
        advance(10)
        assertEquals(restart + 600, clock.tick())
    }

    @Test fun cyclingBackToRealTimeBetweenFramesDoesNotCountTheGapTwice() {
        repeat(4) { clock.nextRate() }
        advance(30)
        clock.nextRate()
        advance(5)
        assertEquals(1_000_035L, clock.tick())
    }
}
