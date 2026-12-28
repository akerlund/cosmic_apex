package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AimBoxLayoutTest {
    // A Pixel 8 Pro in px at density 2.625: 1008 × 2244, the list starts at about the middle of the screen.
    private val h = 2244f
    private val cy = 1122f
    private val clear = 63f
    private val margin = 26f

    @Test fun withTheListAtTheCrosshairTheBoxGoesToTheTop() {
        val top = AimBoxLayout.top(h, safeTop = 180f, safeBottom = 1100f, boxH = 450f, cy = cy, keepClear = clear, margin = margin, cardBottom = null)!!
        assertEquals(180f + margin, top, 0.01f)
        assertTrue(top + 450f < cy - clear)   // and it leaves the crosshair clear
    }

    @Test fun withTheListHiddenTheBoxStaysAtTheBottom() {
        val top = AimBoxLayout.top(h, safeTop = 180f, safeBottom = 0f, boxH = 450f, cy = cy, keepClear = clear, margin = margin, cardBottom = null)!!
        assertEquals(h - margin - 450f, top, 0.01f)
        assertTrue(top > cy + clear)
    }

    @Test fun withALowListTheBoxAboveItDoesNotNeedToMove() {
        // list 500 px high: the box fits between the crosshair and the list
        val top = AimBoxLayout.top(h, 180f, 500f, 300f, cy, clear, margin, null)!!
        assertEquals(h - 500f - margin - 300f, top, 0.01f)
    }

    @Test fun anOpenInfoCardKeepsTheBoxOffTheTop() {
        // a card under the top bar, 180…700
        assertNull(AimBoxLayout.top(h, 180f, 1100f, 450f, cy, clear, margin, cardBottom = 700f))
        // but a bottom place that is free is still used
        assertEquals(h - margin - 450f, AimBoxLayout.top(h, 180f, 0f, 450f, cy, clear, margin, cardBottom = 700f)!!, 0.01f)
    }

    // A Pixel 8 Pro on its side: 1008 px high, no top bar and no list, so no insets; crosshair at 504 ± 63. A 400 px box fits at the bottom,
    // 582…982, below the crosshair's 567.
    @Test fun onAPhoneOnItsSideTheBoxStaysBelowTheCard() {
        assertEquals(582f, AimBoxLayout.top(1008f, 0f, 0f, 400f, 504f, clear, margin, cardBottom = null)!!, 0.01f)
        // a card down to 500: the bottom place starts 82 px below it, more than the margin
        assertEquals(582f, AimBoxLayout.top(1008f, 0f, 0f, 400f, 504f, clear, margin, cardBottom = 500f)!!, 0.01f)
        // a card down to 556 leaves exactly the margin above 582; one down to 557 leaves less
        assertEquals(582f, AimBoxLayout.top(1008f, 0f, 0f, 400f, 504f, clear, margin, cardBottom = 556f)!!, 0.01f)
        assertNull(AimBoxLayout.top(1008f, 0f, 0f, 400f, 504f, clear, margin, cardBottom = 557f))
        // a card down to 650 (as with Jupiter's card on its side) would hide the box's title: no box, rather than one under the card
        assertNull(AimBoxLayout.top(1008f, 0f, 0f, 400f, 504f, clear, margin, cardBottom = 650f))
    }

    // F32: the exact example of the review: height 600, insets 70 (top) and 54 (bottom), margin 10, box height 260, crosshair at 300 ± 24
    @Test fun withTheCrosshairLowerDownTheBoxGoesWhereItLeavesItClear() {
        // a tall phone, 2244 px, the list from 1950 down (safeBottom 294) and the top bar to 205: a box of 400 px at the bottom runs from
        // 1540 to 1940. The crosshair at 60 % (1346 ± 63) is clear of it; at 70 % (1571 ± 63) it is not, and the box goes to the top.
        val tall = 2244f
        val at60 = AimBoxLayout.top(tall, 205f, 294f, 400f, tall * 0.6f, 63f, margin, null)!!
        assertEquals(tall - 294f - margin - 400f, at60, 0.01f)
        val at70 = AimBoxLayout.top(tall, 205f, 294f, 400f, tall * 0.7f, 63f, margin, null)!!
        assertEquals(205f + margin, at70, 0.01f)
        assertTrue(at70 + 400f < tall * 0.7f - 63f)
    }

    @Test fun whenNeitherPlaceLeavesTheCrosshairClearThereIsNoBox() {
        // bottom place 276…536 and top place 80…340 both cover 276…324
        assertNull(AimBoxLayout.top(600f, 70f, 54f, 260f, 300f, 24f, 10f, cardBottom = null))
        assertNull(AimBoxLayout.top(600f, 70f, 54f, 260f, 300f, 24f, 10f, cardBottom = 200f))
    }

    @Test fun aSmallerBoxInTheSameWindowFitsAtTheBottom() {
        // 200 px: bottom place 600-54-10-200 = 336, just below the protected 324
        assertEquals(336f, AimBoxLayout.top(600f, 70f, 54f, 200f, 300f, 24f, 10f, null)!!, 0.01f)
        // a box whose top lands exactly on the protected edge (324) is accepted, one pixel taller is not
        assertEquals(324f, AimBoxLayout.top(600f, 70f, 54f, 212f, 300f, 24f, 10f, null)!!, 0.01f)
        assertNull(AimBoxLayout.top(600f, 70f, 54f, 213f, 300f, 24f, 10f, null))
    }

    @Test fun aBoxTallerThanTheSafeAreaIsNeverPlacedOverTheListOrTheTopBar() {
        // the safe area is 80…536 = 456 px; a 500 px box fits nowhere, even though the crosshair is not in the way (cy far away)
        assertNull(AimBoxLayout.top(600f, 70f, 54f, 500f, 5000f, 24f, 10f, null))
        // an exactly fitting box is placed
        assertEquals(80f, AimBoxLayout.top(600f, 70f, 54f, 456f, 5000f, 24f, 10f, null)!!, 0.01f)
    }

    @Test fun theTopPlaceMustAlsoStayAboveTheList() {
        // the crosshair blocks the bottom place; the top place 80…(80+150) is fine
        assertEquals(80f, AimBoxLayout.top(600f, 70f, 54f, 150f, 450f, 24f, 10f, null)!!, 0.01f)
        // but with the list so tall that the safe area is only 100 px, a 150 px box does not fit at the top either
        assertNull(AimBoxLayout.top(600f, 70f, 420f, 150f, 450f, 24f, 10f, null))
    }

    @Test fun aShortScreenWithNoSafeInsetsStillKeepsTheCrosshairClear() {
        // landscape-like 360 px high: crosshair at 180 ± 24, box 100 px, no insets: bottom place 250…350 is clear
        assertEquals(250f, AimBoxLayout.top(360f, 0f, 0f, 100f, 180f, 24f, 10f, null)!!, 0.01f)
        // a 160 px box: bottom 190…350 covers the crosshair, top 10…170 covers it too → none
        assertNull(AimBoxLayout.top(360f, 0f, 0f, 160f, 180f, 24f, 10f, null))
    }

    @Test fun asymmetricSafeAreasAreBothRespected() {
        // large bottom inset (a tall list), small top inset
        val t = AimBoxLayout.top(2000f, 100f, 900f, 300f, 1000f, 60f, 20f, null)!!
        assertTrue(t >= 120f && t + 300f <= 2000f - 900f - 20f)
        assertTrue(t + 300f <= 1000f - 60f || t >= 1000f + 60f)
    }

    @Test fun theBoxWidthIsNeverNegativeAndNarrowWindowsHaveNone() {
        val dp = 2.625f
        for (w in listOf(0f, 1f, 100f, 200f, 300f, 400f)) {
            val p = AimBoxLayout.panelWidth(w, dp)
            if (p != null) assertTrue("$w -> $p", p >= 120f * dp)
        }
        assertNull(AimBoxLayout.panelWidth(140f * dp, dp))            // 140 dp: too narrow for a readable box
        assertEquals(176f * dp, AimBoxLayout.panelWidth(200f * dp, dp)!!, 0.01f)    // 200 dp minus 2 × 12 dp margins
        assertEquals(380f * dp, AimBoxLayout.panelWidth(412f * dp, dp)!!, 0.01f)     // capped at 380 dp
    }

    @Test fun theLabelColumnNeverTakesMoreThanFortyPercentOfTheText() {
        val dp = 2.625f
        assertEquals((92 * dp).toInt(), AimBoxLayout.labelWidth((350 * dp).toInt(), dp))
        val inner = (96 * dp).toInt()                                           // the narrowest box: 120 dp - 2 × 12 dp padding
        val l = AimBoxLayout.labelWidth(inner, dp)
        assertTrue(l <= inner * 0.4f && inner - l > 0)
        assertEquals(1, AimBoxLayout.labelWidth(1, dp))
    }

    @Test fun withTheSideMenuOpenTheBoxIsCentredInWhatTheMenuLeaves() {
        // 1008 px wide with a 380 dp box (997 px is too wide: the box is as wide as the screen allows): the menu's 64 dp move it right
        val dp = 2.625f
        val w = 1008f - 64 * dp
        val panel = AimBoxLayout.panelWidth(w, dp)!!
        val left = AimBoxLayout.left(1008f, 64 * dp, panel)
        assertTrue(left >= 64 * dp)
        assertEquals(1008f, left + panel + (left - 64 * dp), 0.01f)           // as much room on either side of it
        assertEquals((1008f - 400f) / 2, AimBoxLayout.left(1008f, 0f, 400f), 0f)  // without the menu, in the middle as before
    }
}
