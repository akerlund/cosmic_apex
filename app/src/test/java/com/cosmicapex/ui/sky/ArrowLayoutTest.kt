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
