package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TravelArcTest {
    private val apex = Vec3(0.0, 1.0, 0.0)
    private val view = Vec3(0.6, 0.6, 0.529).normalized()
    private val up = Vec3(0.0, 0.0, 1.0)

    private fun close(a: Vec3, b: Vec3) = (a - b).length < 1e-9

    @Test fun runsFromTheAntapexToTheApexAlongUnitVectors() {
        val pts = TravelArc.points(apex, view, up, 48)
        assertEquals(49, pts.size)
        assertTrue(close(pts.first(), -apex))
        assertTrue(close(pts.last(), apex))
        assertTrue(pts.all { Math.abs(it.length - 1.0) < 1e-9 })
    }

    @Test fun movesSteadilyTowardsTheApex() {
        val pts = TravelArc.points(apex, view, up, 48)
        val angles = pts.map { Math.acos((it dot apex).coerceIn(-1.0, 1.0)) }
        assertTrue(angles.zipWithNext().all { (a, b) -> b < a })
    }

    @Test fun passesThroughThePartOfTheSkyYouAreLookingAt() {
        val pts = TravelArc.points(apex, view, up, 48)
        val mid = pts[24]
        assertEquals(0.0, mid dot apex, 1e-9)                    // 90° from the apex
        // and on the same side as the view direction: the half circle lies in the plane through apex and view
        assertTrue((mid dot view) > 0.5)
        // coplanar with apex and view: the scalar triple product is zero
        assertEquals(0.0, (apex cross view) dot mid, 1e-9)
    }

    @Test fun usesTheCameraUpWhenTheApexIsStraightAhead() {
        val pts = TravelArc.points(apex, apex, up, 48)
        val mid = pts[24]
        assertTrue((mid dot up) > 0.99)
        assertTrue(pts.all { !it.x.isNaN() && !it.y.isNaN() && !it.z.isNaN() })
    }

    @Test fun neverFailsWhenViewAndUpAreBothAlongTheApex() {
        val pts = TravelArc.points(apex, apex, apex, 12)
        assertTrue(close(pts.first(), -apex) && close(pts.last(), apex))
    }
}
