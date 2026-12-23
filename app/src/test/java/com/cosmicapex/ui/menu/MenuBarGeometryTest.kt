package com.cosmicapex.ui.menu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuBarGeometryTest {
    /** The numbers of the reference layout, a 393-wide bar: the line under Vectors starts at 23.58 and is 149.34 wide, under Settings it starts at 220.08. */
    @Test fun matchesTheReferenceLayout() {
        val w = 393f
        assertEquals(98.25f, MenuBarGeometry.halfCentre(Panel.VECTORS, w), 0.01f)
        assertEquals(294.75f, MenuBarGeometry.halfCentre(Panel.SETTINGS, w), 0.01f)
        assertEquals(149.34f, MenuBarGeometry.lineWidth(w), 0.01f)
        assertEquals(23.58f, MenuBarGeometry.lineSpan(Panel.VECTORS, w).first, 0.01f)
        assertEquals(220.08f, MenuBarGeometry.lineSpan(Panel.SETTINGS, w).first, 0.01f)
    }

    @Test fun theLineStaysInsideItsOwnHalfAtAnyWidth() {
        for (w in listOf(240f, 320f, 393f, 411f, 600f, 1080f)) {
            val (a, b) = MenuBarGeometry.lineSpan(Panel.VECTORS, w)
            val (c, d) = MenuBarGeometry.lineSpan(Panel.SETTINGS, w)
            assertTrue(a > 0f && b < w / 2f)                      // the left half
            assertTrue(c > w / 2f && d < w)                       // the right half
            assertEquals(MenuBarGeometry.lineWidth(w), b - a, 0.001f)
            assertEquals(w / 2f, MenuBarGeometry.halfCentre(Panel.SETTINGS, w) - MenuBarGeometry.halfCentre(Panel.VECTORS, w), 0.001f)
        }
    }

    /**
     * With the 64 wide search button in the middle of a 393 wide bar, Vectors and Settings each have (393 − 64) / 2 = 164.5: their middles are at
     * 82.25 and 393 − 82.25 = 310.75, and their lines are 0.76 · 164.5 = 125.02 wide. The search button's middle is the bar's, 196.5, and its line
     * is 0.76 · 64 = 48.64 wide.
     */
    @Test fun threeButtonsShareTheBar() {
        val w = 393f; val m = 64f
        assertEquals(82.25f, MenuBarGeometry.halfCentre(Panel.VECTORS, w, m), 0.01f)
        assertEquals(196.5f, MenuBarGeometry.halfCentre(Panel.SEARCH, w, m), 0.01f)
        assertEquals(310.75f, MenuBarGeometry.halfCentre(Panel.SETTINGS, w, m), 0.01f)
        assertEquals(125.02f, MenuBarGeometry.lineWidth(w, m, Panel.VECTORS), 0.01f)
        assertEquals(125.02f, MenuBarGeometry.lineWidth(w, m, Panel.SETTINGS), 0.01f)
        assertEquals(48.64f, MenuBarGeometry.lineWidth(w, m, Panel.SEARCH), 0.01f)
        assertEquals(172.18f, MenuBarGeometry.lineSpan(Panel.SEARCH, w, m).first, 0.01f)
    }

    @Test fun eachLineStaysInsideItsOwnPartWithTheSearchButton() {
        val m = 64f
        for (w in listOf(240f, 320f, 393f, 411f, 600f, 1080f)) {
            val parts = mapOf(Panel.VECTORS to (0f to (w - m) / 2f), Panel.SEARCH to ((w - m) / 2f to (w + m) / 2f), Panel.SETTINGS to ((w + m) / 2f to w))
            for ((p, part) in parts) {
                val (a, b) = MenuBarGeometry.lineSpan(p, w, m)
                assertTrue("$p at $w", a > part.first && b < part.second)
                assertEquals((part.first + part.second) / 2f, (a + b) / 2f, 0.001f)
            }
        }
    }
}
