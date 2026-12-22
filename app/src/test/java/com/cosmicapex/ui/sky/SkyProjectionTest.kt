package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cheap test of whether a light pulse's segment may show, which decides between 30 and 4 frames a second at rest (review finding F34). */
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

    @Test fun aDiagonalPastACornerErrsTowardsShowing() {
        // the line x + y = -50 never enters the screen, but its bounding box overlaps it: a few frames too many, never a pulse missed
        assertTrue(proj.segmentMayShow(-100f, 50f, 50f, -100f))
    }
}
