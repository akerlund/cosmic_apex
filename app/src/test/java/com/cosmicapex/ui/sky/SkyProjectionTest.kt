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

    private fun lensed(lens: SkyLens, fov: Double = 100.0) =
        SkyProjection().apply { configure(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 0.0, 1.0), Vec3(0.0, 1.0, 0.0), 1080, 2400, fov, 0.6f, lens) }

    /** The level direction [deg] degrees from the view's axis (north), on its right ([side] 1, east) or its left (−1). */
    private fun from(deg: Double, side: Double = 1.0): Vec3 {
        val t = Math.toRadians(deg)
        return Vec3(side * Math.sin(t), Math.cos(t), 0.0)
    }

    @Test fun throughAWideLensADirectionBehindThePlaneIsStillInFront() {
        val fish = lensed(SkyLens.FISHEYE, 98.0)
        val rect = lensed(SkyLens.RECTILINEAR)
        assertTrue(fish.inFront(from(100.0))); assertTrue(fish.project(from(100.0)) != null)
        assertFalse(rect.inFront(from(100.0))); assertEquals(null, rect.project(from(100.0)))
        assertFalse(fish.inFront(from(170.0)))                                   // beyond the cap round the screen
        // the cap is the lens's: 5° past the farthest corner
        assertEquals(SkyLens.FISHEYE.capCos(fish.farthestCorner(), fish.focal), fish.zNear, 1e-12)
        assertTrue(fish.inFront(from(100.0) * 3.0))                              // the length of a direction does not matter
    }

    @Test fun aLongGreatCirclePieceIsDrawnInPiecesOfTwoDegreesThroughTheOtherLenses() {
        val rect = lensed(SkyLens.RECTILINEAR); val stereo = lensed(SkyLens.STEREOGRAPHIC)
        assertEquals(1, rect.pieces(from(0.0), from(40.0)))
        assertEquals(1, stereo.pieces(from(0.0), from(2.9)))
        assertEquals(5, stereo.pieces(from(0.0), from(10.0)))
        assertEquals(20, stereo.pieces(from(0.0), from(40.0)))
        assertEquals(SkyProjection.MAX_PIECES, stereo.pieces(from(0.0), from(179.9)))
        stereo.arcForTest(from(0.0), from(40.0))
        assertEquals(1, stereo.lastArcRuns); assertEquals(21, stereo.lastArcPoints)
    }

    @Test fun aPieceThatPassesBehindTheCameraLeavesTheCapAndComesBack() {
        val fish = lensed(SkyLens.FISHEYE, 98.0)
        val cap = Math.toDegrees(Math.acos(fish.zNear))
        assertTrue("cap $cap°", cap in 120.0..150.0)
        // 120° on the right to 120° on the left, the short way, which is through the point right behind
        fish.arcForTest(from(120.0, 1.0), from(120.0, -1.0))
        assertEquals(2, fish.lastArcRuns)
        // and both cuts are on the cap's rim: as far from the crosshair as the lens puts the rim
        val rimPx = fish.focal * SkyLens.FISHEYE.radius(Math.acos(fish.zNear))
        for (at in listOf(fish.arcRunForTest(0).last, fish.arcRunForTest(1).first)) {
            val p = fish.arcPointForTest(at)
            assertEquals(rimPx, Math.hypot(p[0] - fish.cx.toDouble(), p[1] - fish.cy.toDouble()), 1e-3 * rimPx)
        }
    }

    @Test fun theComponentProjectionIsTheSameAsTheVectorOne() {
        for (lens in SkyLens.entries) {
            val p = lensed(lens, 60.0)
            val w = Vec3(0.3, 0.9, 0.2)
            val a = FloatArray(2); val b = FloatArray(2)
            p.projectInto(w, a); p.projectInto(w.x, w.y, w.z, b)
            assertEquals(a[0], b[0], 0f); assertEquals(a[1], b[1], 0f)
            // and the size of a small disc through pxPerRad is the focal length at the crosshair
            assertEquals(p.focal, p.pxPerRad(Vec3(0.0, 2.0, 0.0)), 1e-9)
        }
    }

    @Test fun theRectilinearLensIsTheSameAsBefore() {
        val w = Vec3(0.2, 0.95, 0.1)
        val p = proj.project(w)!!
        val z = w.y
        assertEquals((proj.cx + proj.focal * w.x / z).toFloat(), p[0], 1e-3f)
        assertEquals((proj.cy - proj.focal * w.z / z).toFloat(), p[1], 1e-3f)
        assertEquals(proj.focal / (w.normalized() dot proj.forward), proj.pxPerRad(w.normalized()), 1e-9)
        assertEquals(SkyLens.RECTILINEAR.focal(1000, 60.0), proj.focal, 1e-9)
    }

    @Test fun theWidestZoomDependsOnTheLensAndWhereTheCrosshairIs() {
        assertEquals(SkyLens.MAX_FOV_DEG, lensed(SkyLens.RECTILINEAR).maxFovDeg(), 0.0)
        val f = lensed(SkyLens.FISHEYE).maxFovDeg()
        assertEquals(SkyLens.FISHEYE.maxFovDeg(1080, SkyProjection.cornerPx(1080, 2400, 540f, 1440f)), f, 1e-9)
        assertTrue(f < SkyLens.MAX_FOV_DEG)
    }

    @Test fun aDiagonalPastACornerErrsTowardsShowing() {
        // the line x + y = -50 never enters the screen, but its bounding box overlaps it: a few frames too many, never a pulse missed
        assertTrue(proj.segmentMayShow(-100f, 50f, 50f, -100f))
    }
}
