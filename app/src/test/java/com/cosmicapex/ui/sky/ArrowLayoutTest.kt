package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class ArrowLayoutTest {
    // Visible area: below the top bar (y = 300) and above the list (y = 1000), with a 26 px margin at the sides.
    private val left = 26f; private val top = 300f; private val right = 982f; private val bottom = 1000f

    private fun place(deg: Double, placed: List<FloatArray> = emptyList()) =
        ArrowLayout.place(cos(Math.toRadians(deg)), sin(Math.toRadians(deg)), left, top, right, bottom, placed, 20f, 22f)

    @Test fun arrowsNeverLeaveTheVisibleRectangle() {
        for (deg in 0 until 360 step 3) {
            val p = place(deg.toDouble())
            assertTrue("$deg: $p", p[0] in left..right && p[1] in top..bottom)
        }
    }

    @Test fun straightUpStopsBelowTheTopBarAndStraightDownAboveTheList() {
        assertEquals(top, place(270.0)[1], 0.01f)      // y down: 270° = straight up
        assertEquals(bottom, place(90.0)[1], 0.01f)    // straight down
        assertEquals(left, place(180.0)[0], 0.01f)
        assertEquals(right, place(0.0)[0], 0.01f)
    }

    @Test fun theRayStartsAtTheCrosshairWhenItIsBelowTheMiddle() {
        // crosshair at (504, 860), lower than the middle of the rectangle (650)
        val ox = 504f; val oy = 860f
        fun at(deg: Double) = ArrowLayout.place(cos(Math.toRadians(deg)), sin(Math.toRadians(deg)), left, top, right, bottom, emptyList(), 20f, 22f, ox, oy)
        assertEquals(ox, at(270.0)[0], 0.01f); assertEquals(top, at(270.0)[1], 0.01f)       // straight up, from the crosshair
        assertEquals(ox, at(90.0)[0], 0.01f); assertEquals(bottom, at(90.0)[1], 0.01f)
        for (deg in 0 until 360 step 7) {
            val p = at(deg.toDouble())
            assertTrue("$deg: inside", p[0] in left - 0.01f..right + 0.01f && p[1] in top - 0.01f..bottom + 0.01f)
            // on the ray from the crosshair: the direction from it to the arrow is the one asked for
            val d = Math.toDegrees(Math.atan2((p[1] - oy).toDouble(), (p[0] - ox).toDouble()))
            val diff = ((d - deg) % 360 + 540) % 360 - 180
            assertEquals("$deg", 0.0, diff, 0.05)
            // and on the edge
            assertTrue("$deg: on the edge", minOf(p[0] - left, right - p[0], p[1] - top, bottom - p[1]) < 0.01f)
        }
        // 45° down and right meets the bottom edge (140 px below) before the right one (478 px across)
        val dr = at(45.0)
        assertEquals(bottom, dr[1], 0.01f); assertEquals(ox + 140f, dr[0], 0.05f)
    }

    @Test fun overlappingArrowsSlideApartButStayInside() {
        val placed = mutableListOf<FloatArray>()
        repeat(6) {
            val p = place(180.0, placed)                 // all point to the left
            assertTrue(p[0] in left..right && p[1] in top..bottom)
            placed += p
        }
        for (i in placed.indices) for (j in i + 1 until placed.size)
            assertTrue("$i,$j", hypot(placed[i][0] - placed[j][0], placed[i][1] - placed[j][1]) >= 20f)
    }
}
