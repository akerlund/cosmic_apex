package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cheap test of whether a light pulse's segment may show, which decides between 30 and 4 frames a second at rest (review finding F34),
 * and the crosshair below the middle ([HorizonPlace]).
 */
class SkyProjectionTest {
    private val proj = SkyProjection().apply {
        configure(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 0.0, 1.0), Vec3(0.0, 1.0, 0.0), 1000, 2000, 60.0)
    }

    @Test fun aSegmentInsideTheScreenShows() {
        assertTrue(proj.segmentMayShow(100f, 200f, 300f, 400f))
    }

    @Test fun aSegmentCrossingTheScreenWithBothEndsOutsideShows() {
        assertTrue(proj.segmentMayShow(-100f, 500f, 1100f, 520f))     // across, left to right
        assertTrue(proj.segmentMayShow(500f, 2100f, 520f, -100f))     // across, bottom to top
    }

    @Test fun aSegmentOnAnySideOfTheScreenDoesNotShow() {
        assertFalse(proj.segmentMayShow(-50f, 500f, -10f, 900f))      // left
        assertFalse(proj.segmentMayShow(1010f, 500f, 1400f, 900f))    // right
        assertFalse(proj.segmentMayShow(100f, -80f, 900f, -5f))       // above
        assertFalse(proj.segmentMayShow(100f, 2005f, 900f, 2300f))    // below
    }

    @Test fun theMarginWidensTheScreenForTheStrokeWidth() {
        // a 6 px wide stroke whose centre line runs 2 px left of the screen still paints its right half onto the screen
        assertFalse(proj.segmentMayShow(-2f, 500f, -2f, 900f))
        assertTrue(proj.segmentMayShow(-2f, 500f, -2f, 900f, margin = 3f))
        assertFalse(proj.segmentMayShow(-4f, 500f, -4f, 900f, margin = 3f))
    }

    @Test fun theCrosshairLowerDownIsWhereTheViewPointsAndTheZoomIsUnchanged() {
        val low = SkyProjection().apply { configure(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 0.0, 1.0), Vec3(0.0, 1.0, 0.0), 1000, 2000, 60.0, 0.6f) }
        assertEquals(500f, low.cx, 1e-3f); assertEquals(1200f, low.cy, 1e-3f)
        val ahead = low.project(Vec3(0.0, 1.0, 0.0))!!
        assertEquals(500f, ahead[0], 1e-3f); assertEquals(1200f, ahead[1], 1e-3f)
        assertEquals(proj.focal, low.focal, 1e-9)                       // the same degrees across the shorter side
        // 10° up lands as far above the crosshair as it does in the middle
        val up = Vec3(0.0, Math.cos(Math.toRadians(10.0)), Math.sin(Math.toRadians(10.0)))
        assertEquals(proj.cy - proj.project(up)!![1], low.cy - low.project(up)!![1], 1e-3f)
    }

    @Test fun theNearPlaneIsSetByTheCornerFarthestFromTheCrosshair() {
        assertEquals(Math.hypot(500.0, 1000.0), proj.farthestCorner(), 1e-9)       // in the middle: half the diagonal
        val low = SkyProjection().apply { configure(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 0.0, 1.0), Vec3(0.0, 1.0, 0.0), 1000, 2000, 60.0, 0.7f) }
        assertEquals(Math.hypot(500.0, 1400.0), low.farthestCorner(), 1e-3)        // the top corners, 1400 px above it
        assertEquals(com.cosmicapex.ui.common.NearClip.nearFor(low.farthestCorner(), low.focal), low.zNear, 1e-12)
        assertTrue(low.zNear <= proj.zNear)                              // a farther corner needs a plane nearer the camera
    }

    @Test fun aDiagonalPastACornerErrsTowardsShowing() {
        // the line x + y = -50 never enters the screen, but its bounding box overlaps it: a few frames too many, never a pulse missed
        assertTrue(proj.segmentMayShow(-100f, 50f, 50f, -100f))
    }
}
