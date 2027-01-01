package com.cosmicapex.ui.space

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceCameraTest {
    private fun camera(): SpaceCamera = SpaceCamera().also { it.setViewport(1000, 2000) }

    @Test fun theFocusProjectsToTheCentreOfTheScreen() {
        val c = camera(); val out = FloatArray(2)
        val z = c.project(c.focus, out)
        assertEquals(c.distanceLy, z, c.distanceLy * 1e-9)
        assertEquals(500f, out[0], 0.01f); assertEquals(1000f, out[1], 0.01f)
    }

    @Test fun thesameSizeLooksTheSameAtEveryDistance() {
        // a segment of one hundredth of the viewing distance, across the view, is the same number of pixels at 5 AU and at 5 million light-years
        val widths = listOf(5 * SpaceUnits.LY_PER_AU, 5e3, 5e6).map { dist ->
            val c = camera(); c.logDist = Math.log10(dist); c.zoomBy(1.0)
            val a = FloatArray(2); val b = FloatArray(2)
            val right = Vec3(c.rX, c.rY, c.rZ) * (0.01 * dist)
            c.project(c.focus, a); c.project(c.focus + right, b)
            (b[0] - a[0]).toDouble()
        }
        assertEquals(widths[0], widths[1], 0.01); assertEquals(widths[0], widths[2], 0.01)
        assertTrue(widths[0] > 10)
    }

    @Test fun aPointBehindTheCameraIsNotProjected() {
        val c = camera(); val out = FloatArray(2)
        val behind = Vec3(c.eyeX, c.eyeY, c.eyeZ) + Vec3(-c.fX, -c.fY, -c.fZ) * c.distanceLy
        assertTrue(c.project(behind, out) < 0)
    }

    @Test fun zoomingIsLogarithmicAndClamped() {
        val c = camera(); val before = c.logDist
        c.zoomBy(0.1)
        assertEquals(before + 1.0, c.logDist, 1e-9)
        c.zoomBy(1e-30); assertEquals(SpaceCamera.MAX_LOG, c.logDist, 1e-12)
        c.zoomBy(1e30); assertEquals(SpaceCamera.MIN_LOG, c.logDist, 1e-12)
    }

    @Test fun orbitingKeepsThePitchBelowThePoles() {
        val c = camera()
        c.orbit(0f, 100_000f); assertEquals(89.0, c.pitchDeg, 1e-9)
        c.orbit(0f, -300_000f); assertEquals(-89.0, c.pitchDeg, 1e-9)
        c.orbit(1_000f, 0f); assertTrue(c.yawDeg in 0.0..360.0)
    }

    @Test fun theBasisStaysOrthonormal() {
        val c = camera()
        for (pitch in listOf(-80.0, 0.0, 45.0, 85.0)) {
            c.pitchDeg = pitch; c.orbit(0f, 0f)
            val f = Vec3(c.fX, c.fY, c.fZ); val r = Vec3(c.rX, c.rY, c.rZ); val u = Vec3(c.uX, c.uY, c.uZ)
            assertEquals(1.0, f.length, 1e-12); assertEquals(1.0, r.length, 1e-12); assertEquals(1.0, u.length, 1e-12)
            assertEquals(0.0, f dot r, 1e-12); assertEquals(0.0, f dot u, 1e-12); assertEquals(0.0, r dot u, 1e-12)
            // right-handed: right × up = −forward (towards the viewer)
            assertEquals(0.0, ((r cross u) + f).length, 1e-12)
        }
    }

    @Test fun flyingGetsThereInAboutASecondOrTwo() {
        val c = camera(); c.flyTo(Vec3(1000.0, 0.0, 0.0), 6.0)
        var t = 0.0
        while (c.isFlying && t < 10) { c.update(1.0 / 60); t += 1.0 / 60 }
        assertTrue("took $t s", t in 0.8..4.0)
        assertEquals(6.0, c.logDist, 1e-9)
        assertEquals(0.0, (c.focus - Vec3(1000.0, 0.0, 0.0)).length, 1e-6)
    }

    @Test fun theEclipticIsFlatWhenSeenFromAbove() {
        val c = camera(); c.pitchDeg = 89.0; c.orbit(0f, 0f)
        // the ecliptic's north pole points at the viewer, so the up vector lies in the ecliptic plane
        val pole = com.cosmicapex.astro.Astro.fromEcliptic(0.0, 90.0)
        assertEquals(0.0, Vec3(c.uX, c.uY, c.uZ) dot pole, 0.02)
    }

    // ---- the camera's use of flights (SP02, SP04)

    @Test fun anInterruptingFlightStartsFromWhereTheCameraIsNow() {
        val c = camera(); c.flyTo(Vec3(1000.0, 0.0, 0.0), 6.0)
        repeat(40) { c.update(1.0 / 60) }
        val mid = c.focus; val midLog = c.logDist
        assertTrue(c.isFlying)
        c.flyTo(Vec3(0.0, 1000.0, 0.0), 2.0)
        assertEquals(0.0, (c.focus - mid).length, 0.0)                 // nothing jumps when the new flight is ordered
        assertEquals(midLog, c.logDist, 0.0)
        c.update(1.0 / 60)
        assertTrue((c.focus - mid).length < 1.0 && abs(c.logDist - midLog) < 0.2)   // and it begins gently
        while (c.isFlying) c.update(1.0 / 60)
        assertEquals(0.0, (c.focus - Vec3(0.0, 1000.0, 0.0)).length, 1e-9); assertEquals(2.0, c.logDist, 1e-12)
    }

    @Test fun orderingTheSameDestinationAgainDoesNotRestartTheFlight() {
        val c = camera(); val to = Vec3(500.0, 0.0, 0.0)
        c.flyTo(to, 5.0)
        repeat(60) { c.update(1.0 / 60) }
        val before = c.logDist
        // a control that is never re-ordered takes the same step: a restart would take a step from rest, about a hundredth of that
        val control = camera(); control.flyTo(to, 5.0); repeat(60) { control.update(1.0 / 60) }
        c.flyTo(to, 5.0); c.flyTo(to, 5.0)
        c.update(1.0 / 60); control.update(1.0 / 60)
        assertEquals("restarted: $before → ${c.logDist}", control.logDist, c.logDist, 1e-12)
        assertTrue(abs(c.logDist - before) > 0.01)
        // a different distance for the same place is a new order
        c.flyTo(to, 3.0)
        var t = 0; while (c.isFlying && t++ < 1000) c.update(1.0 / 60)
        assertEquals(3.0, c.logDist, 1e-12)
    }

    @Test fun aPinchEndsTheFlightWhereItIs() {
        val c = camera(); c.flyTo(Vec3(1000.0, 0.0, 0.0), 6.0)
        repeat(30) { c.update(1.0 / 60) }
        c.zoomBy(1.1)
        assertFalse(c.isFlying)
        val f = c.focus
        c.update(1.0)
        assertEquals(0.0, (c.focus - f).length, 0.0)
    }

    @Test fun rotatingDuringAFlightDoesNotStopIt() {
        val c = camera(); c.flyTo(Vec3(1000.0, 0.0, 0.0), 6.0)
        repeat(10) { c.update(1.0 / 60); c.orbit(5f, 0f) }
        assertTrue(c.isFlying)
    }

    @Test fun reducedMotionGoesThereAtOnceAndDoesNotFollowTheBodyAfterwards() {
        val c = camera(); var p = Vec3(10.0, 0.0, 0.0)
        c.flyTo({ p }, 4.0, key = "mercury", instant = true)
        assertFalse(c.isFlying)
        assertEquals(0.0, (c.focus - Vec3(10.0, 0.0, 0.0)).length, 0.0); assertEquals(4.0, c.logDist, 0.0)
        p = Vec3(99.0, 0.0, 0.0); c.update(1.0)
        assertEquals(10.0, c.focus.x, 0.0)                              // no permanent tracking
    }

    @Test fun aFlightKeepsTheBasisFinite() {
        val c = camera(); c.flyTo(Vec3(1e9, -2e8, 5e8), 9.0)
        while (c.isFlying) { c.update(1.0 / 60); assertTrue(c.eyeX.isFinite() && c.fX.isFinite() && c.rX.isFinite()) }
    }

    // ---- SP15: one projection centre

    @Test fun theCentreOfAnOddViewportIsAHalfPixelAndEveryProjectionUsesIt() {
        val c = SpaceCamera().also { it.setViewport(1081, 2243) }
        assertEquals(540.5, c.centreX, 0.0); assertEquals(1121.5, c.centreY, 0.0)
        val out = FloatArray(2)
        c.project(c.focus, out)                                          // the focus is the middle of the picture, by definition
        assertEquals(540.5f, out[0], 0f); assertEquals(1121.5f, out[1], 0f)
    }

    // ---- following a body

    private fun follow(id: String, at: () -> Vec3, floorKm: Double = 25_000.0) =
        SpaceCamera.Follow(id, kotlin.math.log10(SpaceUnits.km(floorKm)), at)

    @Test fun theFloorIsTwoPointSixRadiiButNeverUnder25000Km() {
        assertEquals(kotlin.math.log10(SpaceUnits.km(185_879.2)), SpaceCamera.floorLogFor(71_492.0), 1e-12)
        assertEquals(kotlin.math.log10(SpaceUnits.km(25_000.0)), SpaceCamera.floorLogFor(3_396.2), 1e-12)
        assertEquals(SpaceCamera.ABS_MIN_LOG, SpaceCamera.floorLogFor(1_737.4), 1e-12)
        assertEquals(0.9326, SpaceCamera.SPAN_PER_DISTANCE, 1e-4)
    }

    @Test fun aFlightToABodyFollowsItWhenItArrives() {
        val c = camera(); var p = Vec3(1e-5, 0.0, 0.0)
        val f = follow("planet:mars", { p })
        c.flyTo({ p }, -7.0, key = "planet:mars", then = f)
        assertEquals(null, c.follow); assertEquals("planet:mars", c.followTarget?.id)
        while (c.isFlying) c.update(1.0 / 60)
        assertEquals("planet:mars", c.follow?.id)
        p = Vec3(2e-5, 1e-6, 0.0); c.update(1.0 / 60)
        assertEquals(p, c.focus)                                           // the body is kept at the focus as it moves
        c.orbit(30f, 10f); c.zoomBy(1.5); c.update(1.0 / 60)
        assertEquals("planet:mars", c.follow?.id)                          // dragging and pinching keep it
    }

    @Test fun withReducedMotionTheBodyIsFollowedAtOnce() {
        val c = camera(); var p = Vec3(1e-5, 0.0, 0.0)
        c.flyTo({ p }, -7.0, key = "moon:io", instant = true, then = follow("moon:io", { p }))
        assertEquals("moon:io", c.follow?.id)
        p = Vec3(3e-5, 0.0, 0.0); c.update(0.0)
        assertEquals(p, c.focus)
    }

    @Test fun aPinchDuringTheFlightMeansNoFollowing() {
        val c = camera(); val p = Vec3(1e-5, 0.0, 0.0)
        c.flyTo({ p }, -7.0, key = "x", then = follow("planet:mars", { p }))
        repeat(10) { c.update(1.0 / 60) }
        c.zoomBy(1.1)
        assertEquals(null, c.followTarget)
    }

    @Test fun anotherFlightOrFollowingNothingEndsIt() {
        val c = camera(); val p = Vec3(1e-5, 0.0, 0.0)
        c.followNow(follow("planet:mars", { p }))
        assertEquals(p, c.focus)
        c.flyTo(Vec3(1000.0, 0.0, 0.0), 6.0)
        assertEquals(null, c.followTarget)
        c.followNow(follow("planet:mars", { p })); c.followNow(null)
        assertEquals(null, c.follow)
        c.followNow(follow("planet:mars", { p })); c.stopFollowing()
        assertEquals(null, c.follow)
    }

    /** Following, a pinch goes no nearer than the body's floor; without a body no nearer than 0.3 AU, but a camera nearer is not pushed out. */
    @Test fun aPinchStopsAtTheFloor() {
        val c = camera(); val p = Vec3(1e-5, 0.0, 0.0)
        val floor = kotlin.math.log10(SpaceUnits.km(185_879.0))
        c.logDist = floor + 1; c.followNow(follow("planet:jupiter", { p }, 185_879.0))
        c.zoomBy(1e9)
        assertEquals(floor, c.logDist, 1e-12)
        c.stopFollowing()
        c.zoomBy(10.0); assertEquals(floor, c.logDist, 1e-12)              // not pushed out to 0.3 AU
        c.zoomBy(0.1); assertEquals(floor + 1, c.logDist, 1e-12)            // but free to go out
        c.logDist = 0.0; c.zoomBy(1e30); assertEquals(SpaceCamera.MIN_LOG, c.logDist, 1e-12)
    }

    @Test fun aFlightKeepsAboveTheFloorOfTheBodyItWillFollow() {
        val c = camera(); val p = Vec3(1e-5, 0.0, 0.0)
        c.flyTo({ p }, -20.0, key = "j", instant = true, then = follow("planet:jupiter", { p }, 185_879.0))
        assertEquals(kotlin.math.log10(SpaceUnits.km(185_879.0)), c.logDist, 1e-12)
        c.flyTo({ p }, -20.0, key = "s", instant = true)
        assertEquals(SpaceCamera.MIN_LOG, c.logDist, 1e-12)
    }
}
