package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DragTrackerTest {
    private val slop = 21f      // 8 dp at 2.625

    @Test fun aSingleFingerDragReportsEveryStepFromTheLastPosition() {
        val d = DragTracker()
        d.start(7, 100f, 200f)
        assertTrue(d.drag(7, 110f, 195f)); assertEquals(10f, d.dx, 0f); assertEquals(-5f, d.dy, 0f)
        assertTrue(d.drag(7, 112f, 195f)); assertEquals(2f, d.dx, 0f); assertEquals(0f, d.dy, 0f)
    }

    @Test fun aSmallMovementIsATapAndALargeOneIsNot() {
        val d = DragTracker()
        d.start(0, 100f, 100f); d.drag(0, 104f, 102f)
        assertTrue(d.isTap(slop))
        d.drag(0, 140f, 102f)
        assertFalse(d.isTap(slop))
    }

    @Test fun otherPointersAreIgnored() {
        val d = DragTracker()
        d.start(0, 100f, 100f)
        assertFalse(d.drag(5, 900f, 900f))
        assertEquals(0f, d.dx, 0f)
    }

    /**
     * F14. The review's numbers: a finger put down at x = 300 on a 1,000 px wide view at 90° field of view. After the pinch the remaining
     * finger is at x = 700. Without a rebase its first move would be measured from 300: 400 px = 36° of turn in one frame.
     */
    @Test fun afterAPinchTheRemainingFingerContinuesFromWhereItIsNotFromWhereItWas() {
        val d = DragTracker()
        d.start(0, 300f, 500f)
        d.secondFinger()
        d.rebase(0, 700f, 520f)            // finger 1 was lifted; finger 0 is now at 700
        assertTrue(d.drag(0, 703f, 521f))
        assertEquals(3f, d.dx, 0f); assertEquals(1f, d.dy, 0f)
        assertEquals("a 3 px move is 0.27° at 90° over 1,000 px, not 36°", 0.27, 3.0 * 90 / 1000, 0.01)
    }

    @Test fun theFirstFingerCanBeTheOneLifted() {
        val d = DragTracker()
        d.start(0, 100f, 100f)
        d.secondFinger()
        d.rebase(1, 800f, 300f)            // finger 0 up first: finger 1 takes over
        assertFalse("the lifted finger id is no longer followed", d.drag(0, 120f, 100f))
        assertTrue(d.drag(1, 805f, 300f)); assertEquals(5f, d.dx, 0f)
    }

    @Test fun theSecondFingerCanBeTheOneLifted() {
        val d = DragTracker()
        d.start(0, 100f, 100f)
        d.secondFinger()
        d.drag(0, 150f, 100f)              // moves while two fingers are down are not used by the activity, but must not break the state
        d.rebase(0, 160f, 110f)
        assertTrue(d.drag(0, 162f, 110f)); assertEquals(2f, d.dx, 0f)
    }

    @Test fun aPinchIsNeverATapEvenIfTheFingersBarelyMoved() {
        val d = DragTracker()
        d.start(0, 100f, 100f)
        d.secondFinger()
        d.rebase(0, 100f, 100f)
        assertFalse(d.isTap(slop))
    }

    @Test fun aCancelledGestureIsNotATapAndMovesNothing() {
        val d = DragTracker()
        d.start(0, 100f, 100f)
        d.cancel()
        assertFalse(d.isTap(slop))
        assertFalse(d.drag(0, 105f, 100f))
    }

    @Test fun aNewGestureAfterAPinchStartsClean() {
        val d = DragTracker()
        d.start(0, 100f, 100f); d.secondFinger(); d.rebase(0, 300f, 300f)
        d.start(3, 50f, 60f)
        assertTrue(d.isTap(slop))
        assertTrue(d.drag(3, 52f, 60f)); assertEquals(2f, d.dx, 0f)
    }

    @Test fun theViewNeverTurnsMoreThanTheFingerMovedThroughAWholePinchSequence() {
        // a drag, a pinch with both fingers moving, lift finger 0, and carry on dragging with finger 1
        val d = DragTracker()
        val steps = ArrayList<Float>()
        d.start(0, 300f, 800f)
        for (x in 300..340 step 8) { d.drag(0, x.toFloat(), 800f); steps += Math.abs(d.dx) }
        d.secondFinger()
        d.rebase(1, 760f, 900f)
        for (x in 760..820 step 6) { if (d.drag(1, x.toFloat(), 900f)) steps += Math.abs(d.dx) }
        assertTrue("largest step ${steps.max()}", steps.max() <= 8f)
    }
}
