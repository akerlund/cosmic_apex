package com.cosmicapex.ui.howto

import com.cosmicapex.ui.labels.Box
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where How to use's box goes. A screen 400 × 800 px with the box 300 × 150 and 12 px from its ring; the part between the bars is 100 to 700,
 * and the crosshair's zone is 160–240 × 360–440. Every expected place is worked out by hand from the rule: below the target, above it, the
 * bottom of the part between the bars, its top, each centred and then against the nearer and the farther side, and else the middle.
 */
class HowToLayoutTest {
    private val bounds = Box(0f, 0f, 400f, 800f)
    private val area = Box(0f, 100f, 400f, 700f)
    private val crosshair = Box(160f, 360f, 240f, 440f)
    private val out = FloatArray(2)

    private fun place(ring: Box?, h: Float = 150f, keepOut: List<Box> = listOf(crosshair), b: Box = bounds, a: Box = area) =
        HowToLayout.place(b, a, ring, 300f, h, 12f, keepOut, out)

    @Test fun aBoxGoesJustBelowItsTargetAsCentredOnItAsTheScreenAllows() {
        // the time button at the top right: centred on it the box would reach x = 480, so it keeps to the right edge
        assertTrue(place(Box(300f, 40f, 360f, 90f)))
        assertArrayEquals(floatArrayOf(100f, 102f), out, 1e-4f)
        // a target in the middle of the top: centred under it
        assertTrue(place(Box(170f, 40f, 230f, 90f)))
        assertArrayEquals(floatArrayOf(50f, 102f), out, 1e-4f)
    }

    @Test fun aTargetAtTheBottomHasTheBoxAboveIt() {
        // the menu bar: below it there is no room (772 + 150 > 800), above it the box ends 12 px over it
        assertTrue(place(Box(0f, 700f, 400f, 760f)))
        assertArrayEquals(floatArrayOf(50f, 538f), out, 1e-4f)
    }

    @Test fun aBoxThatJustFitsBelowIsTakenThere() {
        // 638 + 12 + 150 = 800: the box ends exactly at the screen's edge
        assertTrue(place(Box(170f, 600f, 230f, 638f), keepOut = emptyList()))
        assertArrayEquals(floatArrayOf(50f, 650f), out, 1e-4f)
    }

    @Test fun aBoxWithNothingToPointAtGoesAboveTheMenuElseUnderTheTopBar() {
        assertTrue(place(null))
        assertArrayEquals(floatArrayOf(50f, 550f), out, 1e-4f)                // 700 - 150, centred
        // the info box at the crosshair is at the bottom: the top of the part between the bars
        assertTrue(place(null, keepOut = listOf(crosshair, Box(12f, 560f, 388f, 690f))))
        assertArrayEquals(floatArrayOf(50f, 100f), out, 1e-4f)
    }

    @Test fun aBoxNeverCoversItsOwnTargetOrWhatItMustKeepClearOf() {
        // a card open from 72 to 440 with its Aim there at 380–440: below that, not over the card
        val card = Box(12f, 72f, 388f, 440f)
        assertTrue(place(Box(12f, 380f, 200f, 440f), keepOut = listOf(card)))
        assertArrayEquals(floatArrayOf(0f, 452f), out, 1e-4f)                 // centred on x 106 it would start at -44: kept to the left edge
        // the crosshair's ring, which is then not also kept clear as the crosshair's zone: just below it, at 426 + 12
        val ring = Box(174f, 374f, 226f, 426f)
        assertTrue(place(ring, keepOut = emptyList()))
        assertArrayEquals(floatArrayOf(50f, 438f), out, 1e-4f)
        // with the larger zone kept clear too, neither below (438 < 440) nor above (212 + 150 > 360) is clear: the bottom between the bars
        assertTrue(place(ring, keepOut = listOf(crosshair)))
        assertArrayEquals(floatArrayOf(50f, 550f), out, 1e-4f)
    }

    @Test fun onAPhoneOnItsSideTheBoxGoesBesideTheCardNotOverIt() {
        // a screen 1000 × 400 with the card at the left (0–400) and its Aim there at 40–200 × 340–380: below runs off the screen, and above
        // it, centred (kept to x 0), the box would cover the card; against the far side it is clear, at 340 - 12 - 100
        val wide = Box(0f, 0f, 1000f, 400f)
        assertTrue(place(Box(40f, 340f, 200f, 380f), h = 100f, keepOut = listOf(Box(0f, 0f, 400f, 400f)), b = wide, a = wide))
        assertArrayEquals(floatArrayOf(700f, 228f), out, 1e-4f)
        // the same with the card at the right: the side nearer the target is tried first, and it is the left one that is clear
        assertTrue(place(Box(800f, 340f, 960f, 380f), h = 100f, keepOut = listOf(Box(600f, 0f, 1000f, 400f)), b = wide, a = wide))
        assertArrayEquals(floatArrayOf(0f, 228f), out, 1e-4f)
        // no line slants across the card to a ring that is wholly to one side of the box
        assertFalse(HowToLayout.leader(700f, 228f, 1000f, 328f, 40f, 340f, 200f, 380f, 18f, line))
    }

    @Test fun whenNoPlaceIsClearTheBoxIsCentredWithoutALine() {
        // a short screen (700) and a tall box (330) round the crosshair's ring at 325–375: below runs off the screen, above starts at -17, and
        // both places between the bars (290 and 80) cover the ring
        val b = Box(0f, 0f, 400f, 700f); val a = Box(0f, 80f, 400f, 620f)
        assertFalse(place(Box(175f, 325f, 225f, 375f), h = 330f, keepOut = emptyList(), b = b, a = a))
        assertArrayEquals(floatArrayOf(50f, 185f), out, 1e-4f)
        // a box taller than the screen starts at its top
        assertFalse(place(null, h = 900f, keepOut = emptyList()))
        assertArrayEquals(floatArrayOf(50f, 0f), out, 1e-4f)
    }

    @Test fun theSameInputGivesTheSamePlace() {
        val ring = Box(300f, 40f, 360f, 90f)
        place(ring); val first = out.copyOf()
        place(ring)
        assertArrayEquals(first, out, 0f)
    }

    private val line = FloatArray(4)

    @Test fun theLeaderLineJoinsTheFacingEdgesAtTheRingsMiddle() {
        // the box (50, 102)–(350, 252) under a ring 170–230 × 40–90: straight up from x 200
        assertTrue(HowToLayout.leader(50f, 102f, 350f, 252f, 170f, 40f, 230f, 90f, 18f, line))
        assertArrayEquals(floatArrayOf(200f, 102f, 200f, 90f), line, 1e-4f)
        // over the menu bar: down from the box's bottom to the bar's top
        assertTrue(HowToLayout.leader(50f, 538f, 350f, 688f, 0f, 700f, 400f, 760f, 18f, line))
        assertArrayEquals(floatArrayOf(200f, 688f, 200f, 700f), line, 1e-4f)
    }

    @Test fun aRingBesideTheBoxCornerStartsTheLineInsideTheCornerAndOneBesideItHasNone() {
        // a ring whose middle (360) is past the box's right end less the corner (350 - 18): the line starts at 332 and slants to 360
        assertTrue(HowToLayout.leader(50f, 102f, 350f, 252f, 330f, 40f, 390f, 90f, 18f, line))
        assertArrayEquals(floatArrayOf(332f, 102f, 360f, 90f), line, 1e-4f)
        // side by side, or overlapping: no line
        assertFalse(HowToLayout.leader(0f, 100f, 100f, 200f, 150f, 120f, 200f, 180f, 18f, line))
        assertFalse(HowToLayout.leader(0f, 100f, 100f, 200f, 50f, 150f, 90f, 250f, 18f, line))
    }
}
