package com.cosmicapex.ui.labels

import com.cosmicapex.ui.labels.GutterLayout.Edge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LabelMotion]: where a label is drawn on its way to the place the layout gives it. A 400 × 600 screen with the label area from 100 to 500,
 * labels 100 × 45, and 16 ms frames with the views' time constant of 90 ms (animK ≈ 0.163).
 */
class LabelMotionTest {
    private val k = (1 - Math.exp(-0.016 / 0.09)).toFloat()
    private fun box(left: Float, top: Float) = Box(left, top, left + 100f, top + 45f)

    /** One frame with the single label [id]. */
    private fun LabelMotion.frame(target: Box, edge: Edge, id: String = "a", areaTop: Float = 100f, areaBottom: Float = 500f, animK: Float = k) {
        begin(); step(id, target, edge, 45f, areaTop, areaBottom, animK); end()
    }

    @Test fun aNewLabelIsAtItsPlaceAndFadesIn() {
        val m = LabelMotion()
        m.frame(box(150f, 100f), Edge.TOP)
        assertEquals(150f, m.left, 0f); assertEquals(100f, m.top, 0f)
        assertEquals(0.163f, m.alpha, 0.001f)
        assertTrue(m.moving)
    }

    @Test fun alongItsEdgeALabelGlidesToItsPlace() {
        val m = LabelMotion()
        repeat(60) { m.frame(box(20f, 100f), Edge.TOP) }
        assertFalse(m.moving)
        m.frame(box(220f, 100f), Edge.TOP)
        assertEquals(20f + 200f * k, m.left, 0.01f)   // the first step of the glide, at full opacity
        assertEquals(100f, m.top, 0f)
        assertTrue(m.alpha > 0.98f)
        repeat(60) { m.frame(box(220f, 100f), Edge.TOP) }
        assertEquals(220f, m.left, 0f)
        assertFalse(m.moving)
    }

    @Test fun aLabelThatChangesRowsIsNeverDrawnInTheMiddle() {
        // its marker goes from just under the top of the screen to just above the bottom: the label goes from the top row to the bottom row
        val m = LabelMotion()
        repeat(60) { m.frame(box(150f, 100f), Edge.TOP) }
        val tops = ArrayList<Float>()
        var frames = 0
        do {
            m.frame(box(150f, 455f), Edge.BOTTOM)
            tops += m.top
            assertFalse("frame $frames covers the centre", m.alpha > 0f && box(m.left, m.top).let { it.top <= 300f && it.bottom >= 300f })
            frames++
        } while (m.moving && frames < 100)
        assertEquals(setOf(100f, 455f), tops.toSet())   // it is only ever at the one place or the other
        assertTrue("$frames frames", frames < 40)
        assertEquals(455f, m.top, 0f)
        assertTrue(m.alpha > 0.98f)
    }

    @Test fun aLabelFadesOutWhereItIsBeforeItComesIn() {
        val m = LabelMotion()
        repeat(60) { m.frame(box(8f, 300f), Edge.LEFT) }
        val alphas = ArrayList<Float>()
        repeat(4) { m.frame(box(292f, 300f), Edge.RIGHT); alphas += m.alpha }
        // out at (1 − k)² a frame until it is at most 0.1, which takes 7 frames at 60 frames a second: 0.1 s
        for (i in 1 until alphas.size) assertTrue(alphas.toString(), alphas[i] < alphas[i - 1])
        assertEquals(8f, m.left, 0f)
        repeat(3) { m.frame(box(292f, 300f), Edge.RIGHT) }
        assertEquals(292f, m.left, 0f)
    }

    @Test fun aLabelStaysInsideTheAreaAsItShrinks() {
        // an info box opens over the bottom of the screen and the area now ends at 390: a label at 394 is inside it at once, not after its glide
        val m = LabelMotion()
        repeat(60) { m.frame(box(8f, 394f), Edge.LEFT, areaBottom = 600f) }
        m.frame(box(8f, 340f), Edge.LEFT, areaBottom = 390f)
        assertTrue("${m.top}", m.top + 45f <= 390f)
    }

    @Test fun fadingEndsAlsoWhenFramesComeWithNoTimeBetweenThem() {
        val m = LabelMotion()
        repeat(60) { m.frame(box(150f, 100f), Edge.TOP) }
        var frames = 0
        while (m.top != 455f && frames < 100) { m.frame(box(150f, 455f), Edge.BOTTOM, animK = 0f); frames++ }
        assertTrue("$frames frames", frames <= 10)
    }

    @Test fun withoutAnimationALabelIsAtItsPlaceAtOnce() {
        val m = LabelMotion()
        m.frame(box(150f, 100f), Edge.TOP, animK = 1f)
        m.frame(box(150f, 455f), Edge.BOTTOM, animK = 1f)
        assertEquals(455f, m.top, 0f); assertEquals(1f, m.alpha, 0f)
        assertFalse(m.moving)
    }

    @Test fun aLabelThatWasNotShownComesBackAsANewOne() {
        val m = LabelMotion()
        repeat(60) { m.frame(box(8f, 300f), Edge.LEFT) }
        m.begin(); m.end()                                   // a frame without it
        m.frame(box(292f, 200f), Edge.RIGHT)
        assertEquals(292f, m.left, 0f); assertEquals(200f, m.top, 0f)
        assertEquals(0.163f, m.alpha, 0.001f)
        repeat(60) { m.frame(box(292f, 200f), Edge.RIGHT) }
        m.clear()                                            // the labels are switched off and on
        m.frame(box(8f, 100f), Edge.LEFT)
        assertEquals(8f, m.left, 0f); assertEquals(0.163f, m.alpha, 0.001f)
    }

    @Test fun aJumpPutsTheLabelAtItsPlaceAtOnceAndOpaque() {
        // the side menu opened under a label on its way: it goes straight to its new place, with no glide or fade across the menu
        val m = LabelMotion()
        repeat(60) { m.frame(box(20f, 200f), Edge.LEFT) }
        m.begin(); m.step("a", box(280f, 200f), Edge.RIGHT, 45f, 100f, 500f, k)
        assertTrue(m.alpha < 1f); assertEquals(20f, m.left, 0f)             // a step would fade it out where it was, over the menu
        m.jump("a", box(280f, 200f), Edge.RIGHT); m.end()
        assertEquals(280f, m.left, 0f); assertEquals(200f, m.top, 0f); assertEquals(1f, m.alpha, 0f)
        m.frame(box(280f, 200f), Edge.RIGHT)                                  // and it stays there, with nothing left to do
        assertEquals(280f, m.left, 0f); assertEquals(1f, m.alpha, 0f)
        assertFalse(m.moving)
    }
}
