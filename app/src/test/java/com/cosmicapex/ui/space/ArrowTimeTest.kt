package com.cosmicapex.ui.space

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrowTimeTest {
    private val target = 300.0

    private fun lengthPx(speed: Double, pxPerLy: Double, idx: Int) = speed / 299_792.458 * ArrowTime.LADDER[idx] * pxPerLy

    @Test fun theLadderIsIncreasingAndAboutThreeTimesPerStep() {
        for (i in 1 until ArrowTime.LADDER.size) {
            val r = ArrowTime.LADDER[i] / ArrowTime.LADDER[i - 1]
            assertTrue("step $i: $r", r in 2.5..4.3)
        }
    }

    @Test fun theChosenWindowGivesAnArrowNearTheTarget() {
        for (exp in -6..9) {
            val pxPerLy = Math.pow(10.0, -exp.toDouble() + 3)           // from very close to very far
            val idx = ArrowTime.pick(370.0, pxPerLy, target, null)
            val len = lengthPx(370.0, pxPerLy, idx)
            // the ladder's steps are about a factor of three apart, so the arrow is within a factor of 1.9 of the target (unless the ladder ends)
            assertTrue("pxPerLy $pxPerLy: $len px", len in target / 1.9..target * 1.9 || idx == 0 || idx == ArrowTime.LADDER.size - 1)
        }
    }

    @Test fun zoomingOutNeverShortensTheWindow() {
        var last = -1
        for (k in 0..40) {
            val pxPerLy = Math.pow(10.0, 8.0 - k * 0.5)                 // zooming out: fewer pixels per light-year
            val idx = ArrowTime.pick(370.0, pxPerLy, target, null)
            assertTrue("$k: $idx after $last", idx >= last); last = idx
        }
    }

    @Test fun aFasterArrowNeedsAShorterWindow() {
        val slow = ArrowTime.pick(30.0, 1e-3, target, null)
        val fast = ArrowTime.pick(600.0, 1e-3, target, null)
        assertTrue(fast <= slow)
    }

    @Test fun theCurrentWindowIsKeptNearABoundary() {
        // find the zoom where the best index changes, then sit just on both sides of it
        var boundary = Double.NaN
        var prev = ArrowTime.pick(370.0, 1e6, target, null)
        var p = 1e6
        while (p > 1e-9) { p /= 1.01; val i = ArrowTime.pick(370.0, p, target, null); if (i != prev) { boundary = p; break } }
        assertTrue(!boundary.isNaN())
        val before = ArrowTime.pick(370.0, boundary * 1.02, target, null)
        val after = ArrowTime.pick(370.0, boundary * 0.98, target, before)       // already on the new side, but the old window is kept
        assertEquals(before, after)
    }

    @Test fun everyWindowHasALabel() {
        val labels = ArrowTime.LADDER.indices.map { ArrowTime.label(it) }
        assertEquals(labels.size, labels.toSet().size)
        assertEquals("1 year", labels[ArrowTime.YEAR_INDEX]); assertEquals("100 million years", labels[21]); assertEquals("1 billion years", labels.last())
        assertEquals(1.0, ArrowTime.LADDER[ArrowTime.YEAR_INDEX], 0.0)
    }
}
