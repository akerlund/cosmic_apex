package com.cosmicapex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs the activity's frame schedule with made-up clocks. This is as close to `MainActivity.tick` as the JVM gets: what is not covered is that the
 * activity hands the scheduler `SystemClock.uptimeMillis()` (one line) and that the views react to what it decides.
 */
class TickSchedulerTest {
    private val frame = 16L
    private val space = 250L
    private val panels = 250L

    private class Counts(var draws: Int = 0, var refreshes: Int = 0)

    /** Runs [frames] frames, advancing the clock after each, real time in Space by default, and counts what the scheduler asks for. */
    private fun run(s: TickScheduler, advance: (Long) -> Unit, frames: Int, realTime: Boolean = true, spaceMode: Boolean = true): Counts {
        val c = Counts()
        repeat(frames) {
            val d = s.next(spaceMode, realTime, space, panels)
            if (d.drawSpace) c.draws++
            if (d.refreshPanels) c.refreshes++
            advance(frame)
        }
        return c
    }

    private class Clock(var ms: Long) { fun read() = ms }

    @Test fun spaceAndThePanelsRunAboutFourTimesASecondInRealTime() {
        val clock = Clock(1_000_000L)
        val c = run(TickScheduler(clock::read), { clock.ms += it }, frames = 625)        // 10 s of frames
        assertEquals(40, c.draws, 2.0)
        assertEquals(40, c.refreshes, 2.0)
    }

    /** The failure of N04: an interval measured on the wall clock. The scheduler only reads the clock it was given, so a step of another clock cannot reach it. */
    @Test fun aWallClockSetBackAnHourDoesNotChangeTheScheduleOfAMonotonicClock() {
        val mono = Clock(5_000_000L)
        var wall = 1_797_895_000_000L
        val s = TickScheduler(mono::read)
        val before = run(s, { mono.ms += it; wall += it }, frames = 125)             // 2 s
        wall -= 3_600_000L                                                                         // the user sets the clock back an hour
        val after = run(s, { mono.ms += it; wall += it }, frames = 125)
        assertTrue("${before.draws} ${after.draws}", after.draws >= before.draws - 1)
        assertTrue("${before.refreshes} ${after.refreshes}", after.refreshes >= before.refreshes - 1)
        assertTrue(after.draws > 0 && after.refreshes > 0)
    }

    /** Even a clock that does step back (the old `currentTimeMillis`) must not stall the schedule: it costs one extra run and goes on. */
    @Test fun aSteppingBackClockStillGetsItsDrawsAndRefreshes() {
        val clock = Clock(1_797_895_000_000L)
        val s = TickScheduler(clock::read)
        run(s, { clock.ms += it }, frames = 125)
        clock.ms -= 3_600_000L
        val after = run(s, { clock.ms += it }, frames = 125)
        assertEquals(8, after.draws, 2.0)
        assertEquals(8, after.refreshes, 2.0)
    }

    @Test fun aFastClockDrawsSpaceOnEveryFrameAndStillRefreshesThePanelsAtTheirOwnRate() {
        val clock = Clock(1_000_000L)
        val c = run(TickScheduler(clock::read), { clock.ms += it }, frames = 125, realTime = false)
        assertEquals(125, c.draws)
        assertEquals(8, c.refreshes, 2.0)
    }

    @Test fun backInRealTimeTheNextDrawWaitsAFullIntervalAfterTheLastFastOne() {
        val clock = Clock(1_000_000L)
        val s = TickScheduler(clock::read)
        s.next(true, false, space, panels)                                   // a frame of a time-lapse
        clock.ms += 100
        assertFalse(s.next(true, true, space, panels).drawSpace)
        clock.ms += 150
        assertTrue(s.next(true, true, space, panels).drawSpace)
    }

    @Test fun theSkyIsNeverAskedToDrawSpaceButTheSchedulerStillCountsThePanels() {
        val clock = Clock(1_000_000L)
        val s = TickScheduler(clock::read)
        val c = run(s, { clock.ms += it }, frames = 125, spaceMode = false)
        assertEquals(0, c.draws)
        assertEquals(8, c.refreshes, 2.0)
    }

    private fun assertEquals(expected: Int, actual: Int, delta: Double) = org.junit.Assert.assertEquals(expected.toDouble(), actual.toDouble(), delta)
}
