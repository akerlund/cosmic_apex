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
}
