package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapPickTest {
    private val xs = floatArrayOf(100f, 140f, 500f)
    private val ys = floatArrayOf(100f, 100f, 900f)

    @Test fun picksTheNearestObject() {
        assertEquals(1, TapPick.nearest(xs, ys, 3, 132f, 104f, 60f))
        assertEquals(0, TapPick.nearest(xs, ys, 3, 110f, 100f, 60f))
    }

    @Test fun nothingNearEnoughGivesMinusOne() {
        assertEquals(-1, TapPick.nearest(xs, ys, 3, 300f, 500f, 60f))
    }

    @Test fun onlyTheFirstNEntriesCount() {
        // the arrays hold stale entries from the previous frame beyond n
        assertEquals(-1, TapPick.nearest(xs, ys, 2, 500f, 900f, 60f))
    }

    @Test fun tapInsideTheBoxIsDetected() {
        val box = floatArrayOf(10f, 200f, 400f, 380f)
        assertTrue(TapPick.inside(box, 200f, 300f))
        assertFalse(TapPick.inside(box, 200f, 100f))
        assertFalse(TapPick.inside(box, 450f, 300f))
    }
}
