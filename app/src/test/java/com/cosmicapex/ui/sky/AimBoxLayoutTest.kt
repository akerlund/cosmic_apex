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
        val top = AimBoxLayout.top(h, safeTop = 180f, safeBottom = 1100f, boxH = 450f, cy = cy, keepClear = clear, margin = margin, cardOpen = false)!!
        assertEquals(180f + margin, top, 0.01f)
        assertTrue(top + 450f < cy - clear)   // and it leaves the crosshair clear
    }

    @Test fun withTheListHiddenTheBoxStaysAtTheBottom() {
        val top = AimBoxLayout.top(h, safeTop = 180f, safeBottom = 0f, boxH = 450f, cy = cy, keepClear = clear, margin = margin, cardOpen = false)!!
        assertEquals(h - margin - 450f, top, 0.01f)
        assertTrue(top > cy + clear)
    }

    @Test fun withALowListTheBoxAboveItDoesNotNeedToMove() {
        // list 500 px high: the box fits between the crosshair and the list
        val top = AimBoxLayout.top(h, 180f, 500f, 300f, cy, clear, margin, false)!!
        assertEquals(h - 500f - margin - 300f, top, 0.01f)
    }

    @Test fun anOpenInfoCardKeepsTheBoxOffTheTop() {
        assertNull(AimBoxLayout.top(h, 180f, 1100f, 450f, cy, clear, margin, cardOpen = true))
        // but a bottom place that is free is still used
        assertEquals(h - margin - 450f, AimBoxLayout.top(h, 180f, 0f, 450f, cy, clear, margin, cardOpen = true)!!, 0.01f)
    }

    // F32: the exact example of the review: height 600, insets 70 (top) and 54 (bottom), margin 10, box height 260, crosshair at 300 ± 24
    @Test fun whenNeitherPlaceLeavesTheCrosshairClearThereIsNoBox() {
        // bottom place 276…536 and top place 80…340 both cover 276…324
        assertNull(AimBoxLayout.top(600f, 70f, 54f, 260f, 300f, 24f, 10f, cardOpen = false))
        assertNull(AimBoxLayout.top(600f, 70f, 54f, 260f, 300f, 24f, 10f, cardOpen = true))
    }

    @Test fun aSmallerBoxInTheSameWindowFitsAtTheBottom() {
        // 200 px: bottom place 600-54-10-200 = 336, just below the protected 324
        assertEquals(336f, AimBoxLayout.top(600f, 70f, 54f, 200f, 300f, 24f, 10f, false)!!, 0.01f)
        // a box whose top lands exactly on the protected edge (324) is accepted, one pixel taller is not
        assertEquals(324f, AimBoxLayout.top(600f, 70f, 54f, 212f, 300f, 24f, 10f, false)!!, 0.01f)
        assertNull(AimBoxLayout.top(600f, 70f, 54f, 213f, 300f, 24f, 10f, false))
    }

    @Test fun aBoxTallerThanTheSafeAreaIsNeverPlacedOverTheListOrTheTopBar() {
        // the safe area is 80…536 = 456 px; a 500 px box fits nowhere, even though the crosshair is not in the way (cy far away)
        assertNull(AimBoxLayout.top(600f, 70f, 54f, 500f, 5000f, 24f, 10f, false))
        // an exactly fitting box is placed
        assertEquals(80f, AimBoxLayout.top(600f, 70f, 54f, 456f, 5000f, 24f, 10f, false)!!, 0.01f)
    }

    @Test fun theTopPlaceMustAlsoStayAboveTheList() {
        // the crosshair blocks the bottom place; the top place 80…(80+150) is fine
        assertEquals(80f, AimBoxLayout.top(600f, 70f, 54f, 150f, 450f, 24f, 10f, false)!!, 0.01f)
        // but with the list so tall that the safe area is only 100 px, a 150 px box does not fit at the top either
        assertNull(AimBoxLayout.top(600f, 70f, 420f, 150f, 450f, 24f, 10f, false))
    }

    @Test fun aShortScreenWithNoSafeInsetsStillKeepsTheCrosshairClear() {
        // landscape-like 360 px high: crosshair at 180 ± 24, box 100 px, no insets: bottom place 250…350 is clear
        assertEquals(250f, AimBoxLayout.top(360f, 0f, 0f, 100f, 180f, 24f, 10f, false)!!, 0.01f)
        // a 160 px box: bottom 190…350 covers the crosshair, top 10…170 covers it too → none
        assertNull(AimBoxLayout.top(360f, 0f, 0f, 160f, 180f, 24f, 10f, false))
    }

    @Test fun asymmetricSafeAreasAreBothRespected() {
        // large bottom inset (a tall list), small top inset
        val t = AimBoxLayout.top(2000f, 100f, 900f, 300f, 1000f, 60f, 20f, false)!!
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
}
