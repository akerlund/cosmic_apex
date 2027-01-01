package com.cosmicapex.ui.space

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeptShapeTest {
    private fun KeptShape.put(vararg v: Float): Boolean { v.copyInto(next); return changed() }

    @Test fun theFirstShapeIsAlwaysBuilt() {
        val k = KeptShape(4)
        assertTrue(k.put(1f, 2f, 3f, 4f))
        assertArrayEquals(floatArrayOf(1f, 2f, 3f, 4f), k.xy, 0f)
    }

    @Test fun aShapeThatMovesLessThanTheToleranceIsKeptAsItWas() {
        val k = KeptShape(4)
        k.put(1f, 2f, 3f, 4f)
        val d = KeptShape.TOLERANCE_PX * 0.9f
        assertFalse(k.put(1f + d, 2f - d, 3f, 4f + d))
        assertArrayEquals(floatArrayOf(1f, 2f, 3f, 4f), k.xy, 0f)
        // the small moves do not add up: each is measured from the shape as it was kept
        assertFalse(k.put(1f + d, 2f - d, 3f, 4f + d))
    }

    @Test fun onePointThatMovesMoreIsEnoughToBuildItAgain() {
        val k = KeptShape(6)
        k.put(0f, 0f, 10f, 10f, 20f, 20f)
        assertTrue(k.put(0f, 0f, 10f, 10f, 20f, 20f + 2 * KeptShape.TOLERANCE_PX))
        assertArrayEquals(floatArrayOf(0f, 0f, 10f, 10f, 20f, 20f + 2 * KeptShape.TOLERANCE_PX), k.xy, 0f)
    }

    @Test fun aShapeWithAnotherNumberOfValuesIsBuiltAgain() {
        // an orbit cut where it passes behind its planet: the same first values, but one step fewer
        val k = KeptShape(9)
        floatArrayOf(0f, 1f, 2f, 1f, 3f, 4f, 1f, 5f, 6f).copyInto(k.next)
        assertTrue(k.changed(9))
        assertTrue(k.changed(6))
        assertEquals(6, k.size)
        assertFalse(k.changed(6))
        assertTrue(k.changed(9))
        assertEquals(9, k.size)
    }

    @Test fun onlyTheCountedValuesAreCompared() {
        val k = KeptShape(6)
        floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f).copyInto(k.next)
        assertTrue(k.changed(4))
        k.next[5] = 60f
        assertFalse(k.changed(4))
        k.next[3] = 40f
        assertTrue(k.changed(4))
        assertArrayEquals(floatArrayOf(1f, 2f, 3f, 40f), k.xy.copyOf(4), 0f)
    }
}
