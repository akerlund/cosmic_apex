package com.cosmicapex.ui.space

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ArrowWindowTest {
    private val ladder = ArrowTime.LADDER
    private val year = ArrowTime.YEAR_INDEX                  // 1 year
    private val million = ladder.indexOfFirst { it == 1e6 }   // 1 million years

    /** At rest T is the scene's ladder step, and the readout has a figure. */
    @Test fun atRestTIsALadderStep() {
        val w = ArrowWindow()
        assertEquals(1e6, w.update(false, 1.0, 0, false) { million }!!, 0.0)
        assertEquals(million, w.step)
        assertFalse(w.moving)
    }

    /**
     * Galaxy to Earth: the scale grows by ten orders of magnitude. The old way picked a new step on almost every frame. Now the arrows keep
     * the length they had at the start: T × scale stays 1e6 years × 1e-3 px per light-year = 1,000 px·years per light-year on every frame.
     */
    @Test fun duringAFlightTheArrowsKeepTheirLengthOnTheScreen() {
        val w = ArrowWindow()
        w.update(false, 1e-3, 0, false) { million }
        var px = 1e-3
        for (frame in 1..60) {
            px *= 1.47                                       // 1e-3 · 1.47⁶⁰ ≈ 1e7: ten orders of magnitude
            val years = w.update(true, px, frame * 16L, false) { year }!!
            assertEquals("frame $frame", 1_000.0, years * px, 1e-6 * 1_000.0)
            assertNull(w.step)                               // no figure is true while T follows the zoom
            assertTrue(w.moving)
        }
    }

    /**
     * After the flight T eases to the new scene's step over 300 ms, evenly on the log scale: it starts where the flight left it, halfway it is
     * the geometric mean of the two, and at the end it is the step.
     */
    @Test fun afterTheFlightTEasesToTheNewStep() {
        val w = ArrowWindow()
        w.update(false, 1.0, 0, false) { year }
        w.update(true, 1.0, 16, false) { year }
        val last = w.update(true, 100.0, 32, false) { year }!!     // T = 1 year / 100 = 0.01 years
        assertEquals(0.01, last, 1e-12)
        assertEquals(0.01, w.update(false, 100.0, 1_000, false) { million }!!, 1e-12)   // the arrival frame: no jump
        assertEquals(sqrt(0.01 * 1e6), w.update(false, 100.0, 1_150, false) { million }!!, 1e-6)
        assertNull(w.step)
        assertEquals(1e6, w.update(false, 100.0, 1_300, false) { million }!!, 0.0)
        assertEquals(million, w.step)
        assertFalse(w.moving)
    }

    /** With reduced motion there is no ease: T goes to the step at once. */
    @Test fun reducedMotionSettlesAtOnce() {
        val w = ArrowWindow()
        w.update(false, 1.0, 0, true) { year }
        w.update(true, 10.0, 16, true) { year }
        assertEquals(1e6, w.update(false, 10.0, 32, true) { million }!!, 0.0)
        assertEquals(million, w.step)
        assertFalse(w.moving)
    }

    /** A new flight during the ease goes on from where the ease was, not from either step. */
    @Test fun aFlightDuringTheEaseStartsFromItsValue() {
        val w = ArrowWindow()
        w.update(false, 1.0, 0, false) { year }
        w.update(true, 1.0, 16, false) { year }
        w.update(false, 1.0, 1_000, false) { million }           // ease from 1 year towards 1 million years
        val mid = w.update(false, 1.0, 1_150, false) { million }!!
        assertEquals(1e3, mid, 1e-6)                              // halfway: sqrt(1 · 1e6)
        assertEquals(1e3 / 2, w.update(true, 2.0, 1_166, false) { year }!!, 1e-6)   // the scale doubled, the length stayed
    }

    /** The scene's hysteresis gets the current step at rest; after a flight the new scene is judged afresh. */
    @Test fun thePickGetsTheCurrentStepOnlyAtRest() {
        val w = ArrowWindow()
        val asked = mutableListOf<Int?>()
        w.update(false, 1.0, 0, false) { asked += it; million }
        w.update(false, 1.0, 16, false) { asked += it; million }
        w.update(true, 2.0, 32, false) { asked += it; million }
        w.update(false, 2.0, 48, false) { asked += it; year }
        assertEquals(listOf(null, million, null, null), asked)
    }

    /** Nothing to scale: no arrows. A flight that starts then takes the step of the first scene that has arrows, at the scale it has then. */
    @Test fun withNothingToScaleThereAreNoArrowsUntilThereAre() {
        val w = ArrowWindow()
        assertNull(w.update(false, 1.0, 0, false) { null })
        assertNull(w.update(true, 2.0, 16, false) { null })
        assertEquals(1.0, w.update(true, 4.0, 32, false) { year }!!, 0.0)
        assertEquals(0.5, w.update(true, 8.0, 48, false) { year }!!, 1e-12)
    }

    /**
     * Review: fly to the Stars stop, then pinch further in within the ease. The ease aimed at the step for the arrival; the pinch makes a new scene
     * with another step, and T must settle on that one at once, not finish the ease on the old step and keep it while the camera rests.
     */
    @Test fun aPinchDuringTheEaseSettlesOnTheNewScenesStep() {
        val tenThousand = ladder.indexOfFirst { it == 1e4 }
        val threeThousand = ladder.indexOfFirst { it == 3e3 }
        val w = ArrowWindow()
        w.update(false, 1e-3, 0, false) { million }
        w.update(true, 1.0, 16, false) { tenThousand }                 // the flight
        w.update(false, 1.0, 32, false) { tenThousand }                // it ends: the ease towards 10,000 years begins
        assertTrue(w.moving)
        assertEquals(3e3, w.update(false, 2.5, 48, false) { threeThousand }!!, 0.0)   // pinched in, 100 ms into the ease
        assertEquals(threeThousand, w.step)
        assertFalse(w.moving)
    }

    /** The same when a vector is switched on or off during the ease: the camera is still, but the scene's step is another. */
    @Test fun aVectorSwitchedDuringTheEaseSettlesOnTheNewStep() {
        val w = ArrowWindow()
        w.update(false, 1e-3, 0, false) { million }
        w.update(true, 1.0, 16, false) { year }
        w.update(false, 1.0, 32, false) { year }
        assertTrue(w.moving)
        assertEquals(1e6, w.update(false, 1.0, 48, false) { million }!!, 0.0)
        assertEquals(million, w.step)
        assertFalse(w.moving)
    }
}
