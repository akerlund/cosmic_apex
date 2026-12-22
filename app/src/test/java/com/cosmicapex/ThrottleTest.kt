package com.cosmicapex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThrottleTest {
    @Test fun theFirstCallIsDue() {
        assertTrue(Throttle().due(0L, 250L))
        assertTrue(Throttle().due(123_456L, 250L))
    }

    @Test fun aCallInsideTheIntervalIsNotDueAndOneAfterItIs() {
        val t = Throttle()
        assertTrue(t.due(1_000L, 250L))
        assertFalse(t.due(1_100L, 250L))
        assertFalse(t.due(1_249L, 250L))
        assertTrue(t.due(1_250L, 250L))                  // exactly one interval
        assertFalse(t.due(1_300L, 250L))                 // counted from the run at 1,250, not from the first one
    }

    @Test fun aRunMadeForAnotherReasonRestartsTheInterval() {
        val t = Throttle()
        t.due(1_000L, 250L)
        t.ran(1_900L)                                    // e.g. a frame drawn because a time-lapse is running
        assertFalse(t.due(2_000L, 250L))
        assertTrue(t.due(2_150L, 250L))
    }

    /**
     * The failure this replaces: the interval was measured on the wall clock. With the clock set back one hour, `now − last` was −3,600,000 and
     * stayed negative, so nothing was due for an hour. The throttle gets the time from its caller, so the same step is replayed here: it must cost
     * at most one extra run and then carry on at the normal rate.
     */
    @Test fun aClockThatStepsBackDoesNotStallTheWork() {
        val hour = 3_600_000L
        val t = Throttle()
        var runs = 0
        fun at(ms: Long) { if (t.due(ms, 250L)) runs++ }
        at(10 * hour); at(10 * hour + 300)               // two runs before the step
        assertEquals(2, runs)
        val back = 9 * hour                              // the clock is set back an hour
        at(back); at(back + 100); at(back + 300); at(back + 600)
        assertEquals(2 + 3, runs)                        // due at once, not for 100 ms, then again after the interval
        at(back + 700)
        assertEquals(5, runs)
    }

    @Test fun anIntervalOfZeroIsAlwaysDue() {
        val t = Throttle()
        assertTrue(t.due(5L, 0L)); assertTrue(t.due(5L, 0L))
    }
}
