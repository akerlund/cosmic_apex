package com.cosmicapex.ui.common

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NearClipTest {
    private val fwd = Vec3(0.0, 0.0, 1.0)
    private val zn = 0.1

    @Test fun segmentInFrontIsUntouched() {
        val a = Vec3(0.0, 0.0, 1.0); val b = Vec3(0.3, 0.0, 0.9)
        val s = NearClip.segment(a, b, fwd, zn)!!
        assertSame(a, s.first); assertSame(b, s.second)
    }

    @Test fun segmentBehindIsDropped() {
        assertNull(NearClip.segment(Vec3(0.0, 0.0, -1.0), Vec3(0.5, 0.0, -0.5), fwd, zn))
    }

    @Test fun segmentCrossingThePlaneIsCutExactlyAtIt() {
        val a = Vec3(0.0, 0.0, 1.0); val b = Vec3(1.0, 0.0, -1.0)
        val s = NearClip.segment(a, b, fwd, zn)!!
        assertSame(a, s.first)
        assertEquals(zn, s.second.z, 1e-12)
        // still on the chord: z = 1 - 2t and x = t
        assertEquals((1.0 - zn) / 2, s.second.x, 1e-12)
        // and the other way round
        val r = NearClip.segment(b, a, fwd, zn)!!
        assertSame(a, r.second)
        assertEquals(zn, r.first.z, 1e-12)
    }

    @Test fun polygonStraddlingThePlaneIsClippedAndStaysInFront() {
        // a square half in front of and half behind the camera plane (as the ground looks when looking straight down with a wide view)
        val sq = listOf(Vec3(-1.0, -1.0, 0.5), Vec3(1.0, -1.0, 0.5), Vec3(1.0, 1.0, -0.5), Vec3(-1.0, 1.0, -0.5))
        val out = NearClip.polygon(sq, fwd, zn)
        assertTrue(out.size >= 3)
        assertTrue(out.all { it.z >= zn - 1e-12 })
        assertEquals(4, out.size)
        assertEquals(2, out.count { Math.abs(it.z - zn) < 1e-12 })
    }

    @Test fun polygonWhollyInFrontIsKeptAndWhollyBehindIsEmpty() {
        val front = listOf(Vec3(0.0, 0.0, 1.0), Vec3(0.2, 0.0, 1.0), Vec3(0.0, 0.2, 1.0))
        assertEquals(front, NearClip.polygon(front, fwd, zn))
        assertTrue(NearClip.polygon(front.map { Vec3(it.x, it.y, -it.z) }, fwd, zn).isEmpty())
    }

    @Test fun nearPlaneNeverCutsIntoTheScreen() {
        // Whatever the zoom, the screen's corner direction must be in front of the near plane, so that the clipping cannot remove anything visible.
        for (fovDeg in listOf(15.0, 40.0, 90.0, 140.0)) {
            val w = 1008.0; val h = 2244.0
            val focal = (minOf(w, h) / 2) / Math.tan(Math.toRadians(fovDeg) / 2)
            val half = Math.hypot(w / 2, h / 2)
            val zNear = NearClip.nearFor(half, focal)
            val zCorner = focal / Math.sqrt(focal * focal + half * half)   // z of the unit vector through the corner
            assertTrue("fov $fovDeg: near $zNear corner $zCorner", zNear < zCorner)
            assertTrue(zNear in 0.02..0.5)
        }
    }

    @Test fun lookingStraightDownTheGroundAroundTheViewIsCovered() {
        // Camera looks at the nadir with a 140° view. A ground quad on the horizon ring (alt 0..-25°) has corners on both sides of the near plane
        // but must still leave a polygon.
        val down = Vec3(0.0, 0.0, -1.0)
        val quad = listOf(
            com.cosmicapex.astro.Astro.fromAltAz(0.0, 0.0), com.cosmicapex.astro.Astro.fromAltAz(6.0, 0.0),
            com.cosmicapex.astro.Astro.fromAltAz(6.0, -25.0), com.cosmicapex.astro.Astro.fromAltAz(0.0, -25.0),
        )
        val out = NearClip.polygon(quad, down, NearClip.nearFor(1122.0, (504.0) / Math.tan(Math.toRadians(70.0))))
        assertNotNull(out)
        assertTrue("the old code dropped this quad: ${out.size}", out.size >= 3)
    }
}
