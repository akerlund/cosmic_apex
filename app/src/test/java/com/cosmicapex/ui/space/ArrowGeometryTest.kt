package com.cosmicapex.ui.space

import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * The camera looks at the origin of a 1,000 × 2,000 px view from 100 light-years, so the picture's middle is (500, 1000) and a point that is
 * x light-years to the right of the focus is at 500 + x/100 · focal px (focal = 500 / tan 25° = 1072.2). The near plane is 0.1 ly in front of the eye.
 */
class ArrowGeometryTest {
    private val cam = SpaceCamera().also { it.focus = Vec3(0.0, 0.0, 0.0); it.logDist = 2.0; it.setViewport(1000, 2000) }
    private val focal = 500.0 / Math.tan(Math.toRadians(25.0))
    private val right = Vec3(cam.rX, cam.rY, cam.rZ)
    private val fwd = Vec3(cam.fX, cam.fY, cam.fZ)
    private val up = Vec3(cam.uX, cam.uY, cam.uZ)
    private val eye = Vec3(cam.eyeX, cam.eyeY, cam.eyeZ)
    private val stub = 26.0

    private fun place(a: Vec3, b: Vec3) = ArrowGeometry.place(cam, a.x, a.y, a.z, b.x, b.y, b.z, stub)
    private fun screenX(x: Double, depth: Double) = 500.0 + focal * x / depth

    @Test fun anArrowInViewIsDrawnFromTailToTipWithBothEndsReal() {
        val g = place(right * -5.0, right * 5.0)!!
        val half = focal * 5 / 100
        assertEquals(500 - half, g.x0, 1e-6); assertEquals(500 + half, g.x1, 1e-6); assertEquals(1000.0, g.y0, 1e-6)
        assertFalse(g.startCut); assertFalse(g.endCut); assertFalse(g.exaggerated)
        assertEquals(g.x1, g.tipX, 1e-9); assertEquals(g.x0, g.startX, 1e-9)
    }

    @Test fun theStartBehindTheCameraKeepsTheVisiblePartFromTheEdgeToTheTip() {
        // A is 50 ly behind the camera and 20 to the side; B is the focus. The 3D segment crosses z = 0.1 at 13.32 ly to the side, far off the screen.
        val a = eye + fwd * -50.0 + right * 20.0
        val g = place(a, Vec3(0.0, 0.0, 0.0))!!
        assertTrue(g.startCut); assertFalse(g.endCut)
        assertEquals(1000.0, g.x0, 1e-6)                        // the visible shaft begins at the right-hand edge of the screen
        assertEquals(500.0, g.x1, 1e-6); assertEquals(1000.0, g.y1, 1e-6)    // and ends at B, the middle
        assertEquals(500.0, g.tipX, 1e-6)                       // a real tip: B is in front and on the screen
        assertTrue(g.startX.isNaN())                            // A has no place on the screen
        // the crossing, worked out independently: k = (0.1 + 50) / 150, x = 20 (1 − k) = 13.32, projected at depth 0.1
        val k = (0.1 + 50.0) / 150.0
        assertTrue(screenX(20 * (1 - k), 0.1) > 100_000)
    }

    @Test fun theEndBehindTheCameraIsCutAtThePlaneAndGetsNoHead() {
        val b = eye + fwd * -50.0 + right * 20.0
        val g = place(Vec3(0.0, 0.0, 0.0), b)!!
        assertFalse(g.startCut); assertTrue(g.endCut)
        assertEquals(500.0, g.x0, 1e-6); assertEquals(1000.0, g.x1, 1e-6)
        assertTrue("a cut end has no tip", g.tipX.isNaN())
        assertTrue("this is a long arrow, not a stub: ${g.length}", g.length > 400 && !g.exaggerated)
    }

    @Test fun bothEndsBehindTheCameraGiveNothing() {
        assertNull(place(eye + fwd * -10.0, eye + fwd * -20.0 + right * 5.0))
        assertNull(place(eye + fwd * 0.01, eye + fwd * 0.05))           // both in front of the camera but nearer than the near plane (0.1)
    }

    @Test fun bothEndsOutsideTheScreenButTheShaftCrossingItIsCutAtBothEdges() {
        val g = place(right * -200.0, right * 200.0)!!
        assertEquals(0.0, g.x0, 1e-9); assertEquals(1000.0, g.x1, 1e-9)
        assertTrue(g.startCut); assertTrue(g.endCut)
        assertFalse("the real tip is 2,644 px away", g.tipX in 0.0..1000.0)
        assertFalse(g.exaggerated)
    }

    @Test fun anArrowFarOffTheSideThatNeverEntersTheScreenIsNull() {
        assertNull(place(right * 500.0 + up * 5.0, right * 600.0 + up * 5.0))
    }

    @Test fun theMidpointOfTheOriginalArrowCanLieOutsideTheVisiblePart() {
        // A is 50 px... far left of the screen, B on the screen: the middle of A–B is off the screen, the visible part is the right-hand end
        val a = right * -300.0; val b = right * 3.0
        val g = place(a, b)!!
        val mid = (screenX(-300.0, 100.0) + screenX(3.0, 100.0)) / 2
        assertTrue(mid < 0)
        assertEquals(0.0, g.x0, 1e-9); assertEquals(screenX(3.0, 100.0), g.x1, 1e-6)
        assertTrue(g.startCut); assertFalse(g.endCut)
    }

    @Test fun aVectorThatIsGenuinelyShortBecomesAStubOfFixedLengthInItsOwnDirection() {
        val g = place(right * 1.0, right * 1.0 + right * 0.001)!!      // 0.001 ly = 0.01 px
        assertTrue(g.exaggerated)
        assertEquals(stub, g.length, 1e-6)
        assertTrue("points to the right like the vector", g.x1 > g.x0 && Math.abs(g.y1 - g.y0) < 1e-6)
        assertEquals(g.x1, g.tipX, 1e-9)
        // the opposite direction gives the opposite stub: the orientation of every vector is kept
        val h = place(right * 1.0, right * 1.0 - right * 0.001)!!
        assertTrue(h.exaggerated && h.x1 < h.x0)
        // and a vertical one
        val v = place(up * 2.0, up * 2.0 + up * 0.0005)!!
        assertTrue(v.y1 < v.y0)                                         // screen y runs downwards: up on the screen is smaller y
    }

    @Test fun aLongArrowThatIsCutDownToAFewPixelsByTheScreenEdgeIsNotAStub() {
        // the shaft runs along the right edge: only 5 px of it are on the screen, but the arrow itself is 2,000 px long
        val a = right * 46.6 + up * 0.0                                 // x = 500 + 499.7 ≈ 999.7 px
        val b = right * 46.6 + right * 60.0
        val g = place(a, b)!!
        assertFalse(g.exaggerated)
        assertTrue(g.endCut)
    }

    @Test fun anArrowThatJustTouchesTheNearPlaneStaysFiniteAndIsCutWhereItCrossesIt() {
        // almost parallel to the plane z = near: A is 1e-9 in front of it, B 1e-9 behind, so the cut is half way and 1e-4 ly to the side
        val near = 0.1
        val g = place(eye + fwd * (near + 1e-9) + right * 0.0001, eye + fwd * (near - 1e-9) + right * 0.0003)!!
        assertEquals(500.0 + focal * 0.0001 / near, g.x0, 1e-3)            // A, 107.2 px to the right of the middle
        assertEquals(500.0 + focal * 0.0002 / near, g.x1, 1e-3)            // the cut, half way between A and B sideways: 214.4 px
        assertTrue(g.endCut && !g.startCut)
        for (v in listOf(g.x0, g.y0, g.x1, g.y1)) assertTrue(v.isFinite())
    }

    @Test fun theCutFallsWhereTheLineCrossesTheNearPlaneInBothDirections() {
        // A is 50 ly behind the camera on its axis, B is 100 ly in front and 0.05 ly to the side. The line crosses z = 0.1 at k = 50.1 / 150 of the way,
        // 0.05 · k = 0.01670 ly to the side, which is 179.1 px to the right of the middle: on the screen, so the cut can be checked, not just the edge.
        val a = eye + fwd * -50.0; val b = eye + fwd * 100.0 + right * 0.05
        val expected = 500.0 + focal * (0.05 * 50.1 / 150.0) / 0.1
        val g = place(a, b)!!
        assertTrue(g.startCut); assertFalse(g.endCut)
        assertEquals(expected, g.x0, 1e-6); assertEquals(1000.0, g.y0, 1e-6)
        assertEquals(500.0 + focal * 0.05 / 100.0, g.x1, 1e-6)
        val h = place(b, a)!!                                            // the other way round: the same picture, the cut at the other end
        assertTrue(h.endCut); assertFalse(h.startCut)
        assertEquals(expected, h.x1, 1e-6); assertEquals(g.x1, h.x0, 1e-9)
    }

    @Test fun theCutAndTheUncutProjectionsAgreeWhereBothExist() {
        // B and a point in front of the camera on the line to it, and the same line pushed back through the camera: the part that stays in front is the same picture
        val b = right * 4.0
        val a0 = eye + fwd * 50.0                                          // 50 ly in front of the camera, on its axis
        val front = place(a0, b)!!
        val behindA = b + (a0 - b) * 3.0                                    // depth 100 + 3 · (50 − 100) = −50: behind the camera, on the same line
        val cut = place(behindA, b)!!
        assertTrue(cut.startCut && !front.startCut)
        assertEquals(front.x1, cut.x1, 1e-6); assertEquals(front.y1, cut.y1, 1e-6)
        // both are pieces of one straight line on the screen, and the cut piece reaches the screen edge or beyond A's place
        val cross = (front.x1 - front.x0) * (cut.y1 - cut.y0) - (front.y1 - front.y0) * (cut.x1 - cut.x0)
        assertEquals(0.0, cross, 1e-6 * front.length * cut.length)
    }

    @Test fun anArrowPointingStraightAtTheCameraIsStillAStub() {
        // the tail is on the axis, the head 0.0001 ly nearer: its projection is a point, so there is no direction on the screen; it is drawn upwards
        val g = place(eye + fwd * 50.0, eye + fwd * 49.9999)!!
        assertTrue(g.exaggerated)
        assertEquals(stub, g.length, 1e-6)
        assertEquals(500.0, g.x0, 1e-6); assertEquals(1000.0, g.y0, 1e-6)
    }

    @Test fun anArrowPointingAtTheCameraKeepsItsSideOfTheScreen() {
        // a body 3 ly to the right of the axis moving 0.0001 ly towards the camera and sideways 0.0001: the stub points to the right
        val a = eye + fwd * 50.0 + right * 3.0
        val g = place(a, a + fwd * -0.0001 + right * 0.0001)!!
        assertTrue(g.exaggerated && g.x1 > g.x0)
    }

    @Test fun anOddViewportPutsTheMiddleOnAHalfPixel() {
        val odd = SpaceCamera().also { it.focus = Vec3(0.0, 0.0, 0.0); it.logDist = 2.0; it.setViewport(1081, 2243) }
        val r = Vec3(odd.rX, odd.rY, odd.rZ)
        val g = ArrowGeometry.place(odd, 0.0, 0.0, 0.0, r.x * 5, r.y * 5, r.z * 5, stub)!!
        assertEquals(540.5, g.x0, 1e-9); assertEquals(1121.5, g.y0, 1e-9)           // the focus is in the middle of 1081 × 2243: (540.5, 1121.5), not (540, 1121)
        assertEquals(540.5 + 540.5 / Math.tan(Math.toRadians(25.0)) * 5 / 100, g.x1, 1e-6)     // the 50° field of view spans the shorter side, 1081 px
    }

    // ---- R02: a stub keeps the screen direction of the real arrow whenever that direction can be seen at all

    /** Logarithmic distance 0 is 1 ly from the focus; the near plane is then 0.001 ly in front of the eye, and the focus is in the middle of 1000 × 1800 px. */
    private val close = SpaceCamera().also { it.focus = Vec3(0.0, 0.0, 0.0); it.logDist = 0.0; it.setViewport(1000, 1800) }
    private val closeFocal = 500.0 / Math.tan(Math.toRadians(25.0))

    /** The arrow from the focus to a point 0.005 ly in front of the eye, [side] to the right and [rise] above the axis there, with a 10 px stub. */
    private fun closeStub(side: Double, rise: Double): ArrowGeometry.Placed {
        val r = Vec3(close.rX, close.rY, close.rZ); val f = Vec3(close.fX, close.fY, close.fZ); val u = Vec3(close.uX, close.uY, close.uZ)
        val e = Vec3(close.eyeX, close.eyeY, close.eyeZ)
        val b = e + f * 0.005 + r * side + u * rise
        return ArrowGeometry.place(close, 0.0, 0.0, 0.0, b.x, b.y, b.z, 10.0)!!
    }

    @Test fun aStubFollowsTheProjectedDirectionEvenWhenTheFurtherPointProjectsToAlmostTheSameSpot() {
        // the reported case: B is 0.005 ly in front of the eye and 0.00001 ly to the right, so on the screen A (500, 900) → B (502.1445, 900)
        assertEquals(500.0 + closeFocal * 0.00001 / 0.005, 502.1445, 1e-3)
        val g = closeStub(0.00001, 0.0)
        assertTrue(g.exaggerated)
        assertEquals(500.0, g.x0, 1e-9); assertEquals(900.0, g.y0, 1e-9)
        assertEquals(510.0, g.x1, 1e-6); assertEquals("not upwards", 900.0, g.y1, 1e-6)
    }

    @Test fun aStubPointsDownWhenTheRealArrowDoes() {
        val g = closeStub(0.0, -0.00001)                    // below the axis at the eye: the screen's y grows downwards
        assertTrue(g.exaggerated)
        assertEquals(500.0, g.x1, 1e-6); assertEquals(910.0, g.y1, 1e-6)
    }

    @Test fun aStubPointsAlongADiagonal() {
        val g = closeStub(0.00001, 0.00001)                 // to the right and up: x grows, y falls
        val d = 10.0 / Math.sqrt(2.0)
        assertEquals(500.0 + d, g.x1, 1e-6); assertEquals(900.0 - d, g.y1, 1e-6)
        val h = closeStub(-0.00001, 0.00001)                // to the left and up
        assertEquals(500.0 - d, h.x1, 1e-6); assertEquals(900.0 - d, h.y1, 1e-6)
    }

    @Test fun aStubKeepsAProjectedDirectionThatIsOnlyAFewMicropixelsLong() {
        // 1e-9 ly sideways at 0.005 ly: the projected segment is 2.1e-4 px long, far below a pixel but still a direction
        val g = closeStub(1e-9, 0.0)
        assertEquals(510.0, g.x1, 1e-6); assertEquals(900.0, g.y1, 1e-6)
    }

    @Test fun anArrowOnTheLineOfSightHasNoDirectionAndIsDrawnUpwards() {
        val g = closeStub(0.0, 0.0)
        assertTrue(g.exaggerated)
        assertEquals(500.0, g.x1, 1e-9); assertEquals(890.0, g.y1, 1e-9)
        // 1e-12 ly sideways projects to 2e-7 px: below what a direction can be taken from
        val h = closeStub(1e-12, 0.0)
        assertEquals(500.0, h.x1, 1e-9); assertEquals(890.0, h.y1, 1e-9)
    }

    // ---- a direction only

    private fun direction(a: Vec3, b: Vec3, px: Double) = ArrowGeometry.place(cam, a.x, a.y, a.z, b.x, b.y, b.z, stub, px)

    /** A short arrow to the right, 1 ly long (10.7 px to scale), drawn as a 100 px direction: from A to 100 px right of it, not a stub. */
    @Test fun aDirectionIsDrawnAtTheGivenLengthFromTheStart() {
        val g = direction(Vec3(0.0, 0.0, 0.0), right * 1.0, 100.0)!!
        assertEquals(500.0, g.x0, 1e-6); assertEquals(1000.0, g.y0, 1e-6)
        assertEquals(600.0, g.x1, 1e-6); assertEquals(1000.0, g.y1, 1e-6)
        assertFalse(g.exaggerated); assertFalse(g.startCut); assertFalse(g.endCut)
        assertEquals(600.0, g.tipX, 1e-6); assertEquals(1000.0, g.tipY, 1e-6)
    }

    /** A long arrow upwards, 30 ly (321.7 px to scale), is shortened to the given 100 px in the same direction (up the screen). */
    @Test fun aLongArrowIsShortenedToTheGivenLength() {
        val g = direction(Vec3(0.0, 0.0, 0.0), up * 30.0, 100.0)!!
        assertEquals(500.0, g.x1, 1e-6); assertEquals(900.0, g.y1, 1e-6)
        assertEquals(100.0, g.length, 1e-6)
    }

    /**
     * An arrow straight at the camera, whose end is behind it, as a direction 80 px long: it is 80 · 100 / focal = 7.46 ly long in the world, so
     * it ends in front of the camera at the depth 100 - 7.46 and keeps its head. Seen along its length it is short on the screen: from x 10 ly
     * at the depth 100 to the same x at that depth, running away from the middle, to the right.
     */
    @Test fun aDirectionStraightAtTheCameraIsShortenedInTheWorldAndForeshortened() {
        val a = right * 10.0
        val g = direction(a, a + fwd * -200.0, 80.0)!!
        assertFalse(g.endCut); assertFalse(g.exaggerated)
        val depth = 100.0 - 80.0 * 100.0 / focal
        assertEquals(screenX(10.0, 100.0), g.x0, 1e-6)
        assertEquals(screenX(10.0, depth), g.x1, 1e-6)
        assertEquals(1000.0, g.y0, 1e-6); assertEquals(1000.0, g.y1, 1e-6)
        assertEquals(g.x1, g.tipX, 1e-6)
        assertTrue(g.length < 10.0)
    }

    /**
     * An arrow at the focus seen nearly from behind, 1° off the line of sight, as a direction 100 px long (9.33 ly): its end is 9.33 · sin 1° to
     * the side at the depth 100 + 9.33 · cos 1°, so it is 1.6 px long and points the way it leans. Leaning to the right or up, it is as long and
     * its tip is as close to its start: turning the camera a little moves the tip by a pixel or two. (Drawn 100 px on the screen in the
     * direction it happened to project to, it swung right round its start.)
     */
    @Test fun aDirectionSeenNearlyFromBehindIsShortAndDoesNotSwingRoundItsStart() {
        val tilt = Math.toRadians(1.0)
        val l = 100.0 * 100.0 / focal
        val side = focal * l * Math.sin(tilt) / (100.0 + l * Math.cos(tilt))
        val toRight = direction(Vec3(0.0, 0.0, 0.0), fwd * Math.cos(tilt) + right * Math.sin(tilt), 100.0)!!
        assertEquals(500.0, toRight.x0, 1e-6); assertEquals(1000.0, toRight.y0, 1e-6)
        assertEquals(500.0 + side, toRight.x1, 1e-6); assertEquals(1000.0, toRight.y1, 1e-6)
        val upwards = direction(Vec3(0.0, 0.0, 0.0), fwd * Math.cos(tilt) + up * Math.sin(tilt), 100.0)!!
        assertEquals(500.0, upwards.x1, 1e-6); assertEquals(1000.0 - side, upwards.y1, 1e-6)
        assertEquals(1.6, side, 0.05)
        assertTrue(hypot(toRight.x1 - upwards.x1, toRight.y1 - upwards.y1) < 3.0)
    }

    /** The length seen from the side is the length in the world times focal over the start's depth, whichever way the arrow points. */
    @Test fun theLengthSeenFromTheSideDoesNotDependOnTheArrowsDirection() {
        fun sideOn(a: Vec3, b: Vec3) = ArrowGeometry.sideOnPx(cam, a.x, a.y, a.z, b.x, b.y, b.z)
        assertEquals(focal * 2.0 / 100.0, sideOn(Vec3(0.0, 0.0, 0.0), right * 2.0), 1e-9)
        assertEquals(focal * 2.0 / 100.0, sideOn(Vec3(0.0, 0.0, 0.0), fwd * -2.0), 1e-9)
        assertEquals(focal * 2.0 / 50.0, sideOn(fwd * -50.0, fwd * -50.0 + up * 2.0), 1e-9)   // at half the depth, twice as long
        assertTrue(sideOn(eye + fwd * -5.0, Vec3(0.0, 0.0, 0.0)).isNaN())
    }

    /** With its start behind the camera an arrow has no start on the screen to be drawn from, so there is no direction to show. */
    @Test fun aDirectionWithItsStartBehindTheCameraIsNotDrawn() {
        assertNull(direction(eye + fwd * -5.0, Vec3(0.0, 0.0, 0.0), 80.0))
    }

    /** A direction that runs off the screen is cut at the edge like any arrow, and its end is then a cut. A is at x = 950 px, 100 px to go. */
    @Test fun aDirectionRunningOffTheScreenIsCutAtTheEdge() {
        val g = direction(right * (450.0 * 100 / focal), right * (500.0 * 100 / focal), 100.0)!!
        assertEquals(950.0, g.x0, 1e-6)
        assertEquals(1000.0, g.x1, 1e-6)
        assertTrue(g.endCut)
    }
}
