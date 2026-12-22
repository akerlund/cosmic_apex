package com.cosmicapex.sensors

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Test

class PoseMathTest {
    private fun az(v: Vec3) = Astro.toAltAz(v).first
    private fun assertVec(expected: Vec3, actual: Vec3) {
        assertEquals(expected.x, actual.x, 1e-12); assertEquals(expected.y, actual.y, 1e-12); assertEquals(expected.z, actual.z, 1e-12)
    }

    // Phone held upright and pointing at magnetic north: device x = east, y = up, z = south (towards the user).
    // Row-major matrix, the columns are the device axes in world coordinates.
    private val upright = floatArrayOf(
        1f, 0f, 0f,
        0f, 0f, -1f,
        0f, 1f, 0f,
    )

    @Test fun forwardIsMinusZAndUpIsPlusY() {
        val (up, fwd) = PoseMath.upAndForward(upright)
        assertVec(Vec3(0.0, 0.0, 1.0), up)
        assertVec(Vec3(0.0, 1.0, 0.0), fwd)
        // Right = forward × up must be east (device +x).
        assertVec(Vec3(1.0, 0.0, 0.0), fwd cross up)
    }

    @Test fun flatFaceUpLooksDownThroughTheBack() {
        val identity = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        val (up, fwd) = PoseMath.upAndForward(identity)
        assertVec(Vec3(0.0, 1.0, 0.0), up)
        assertVec(Vec3(0.0, 0.0, -1.0), fwd)
    }

    @Test fun zeroDeclinationIsIdentity() {
        val v = Vec3(0.3, 0.5, 0.8)
        val t = PoseMath.toTrueNorth(v, 0.0)
        assertEquals(v.x, t.x, 1e-12); assertEquals(v.y, t.y, 1e-12); assertEquals(v.z, t.z, 1e-12)
    }

    @Test fun magneticNorthIsEastOfTrueNorthForPositiveDeclination() {
        // Stockholm: declination about +6°. If the phone points at magnetic north the geographic azimuth should be 6°.
        val (_, fwd) = PoseMath.upAndForward(upright)
        assertEquals(6.0, az(PoseMath.toTrueNorth(fwd, 6.0)), 1e-9)
        // Magnetic east (90° magnetic) becomes 96° geographic.
        assertEquals(96.0, az(PoseMath.toTrueNorth(Vec3(1.0, 0.0, 0.0), 6.0)), 1e-9)
    }

    @Test fun negativeDeclinationWrapsWestOfNorth() {
        assertEquals(350.0, az(PoseMath.toTrueNorth(Vec3(0.0, 1.0, 0.0), -10.0)), 1e-9)
    }

    @Test fun rotationKeepsLengthAndHeight() {
        val v = Vec3(0.2, -0.7, 0.4)
        val t = PoseMath.toTrueNorth(v, 17.3)
        assertEquals(v.length, t.length, 1e-12)
        assertEquals(v.z, t.z, 1e-12)
    }

    // ---- F12: the display's rotation. The sensor axes stay with the phone: x right, y up, z out of the screen (natural orientation).
    private val flatNorth = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)           // identity: device axes = world axes
    // Held upright facing north in the natural orientation: x east, y up, z south. (Same matrix as `upright` above.)

    @Test fun rotation0KeepsDeviceYAsUp() {
        val (up, fwd) = PoseMath.upAndForward(upright, 0)
        assertVec(Vec3(0.0, 0.0, 1.0), up)
        assertVec(Vec3(0.0, 1.0, 0.0), fwd)
    }

    @Test fun aNaturallyLandscapeTabletHeldUprightInPortraitIsNotRolled() {
        // Natural orientation landscape: device x is the long edge to the right, y is the short edge up. In a portrait window
        // (rotation 1 or 3) the screen's up is along the device x axis. Hold the tablet with device x pointing up and facing north:
        // x = up (world z), y = west, z = south (towards the user).
        val r = floatArrayOf(
            0f, -1f, 0f,
            0f, 0f, -1f,
            1f, 0f, 0f,
        )
        // columns: x → (0,0,1), y → (-1,0,0), z → (0,-1,0)
        val (up, fwd) = PoseMath.upAndForward(r, 1)
        assertVec(Vec3(0.0, 0.0, 1.0), up)               // rotation 1: screen up = device +x = world up
        assertVec(Vec3(0.0, 1.0, 0.0), fwd)
        assertVec(Vec3(1.0, 0.0, 0.0), fwd cross up)     // screen right is east
        // The same pose read as if the display were not rotated would put the horizon at 90° to the screen.
        assertVec(Vec3(-1.0, 0.0, 0.0), PoseMath.upAndForward(r, 0).first)
    }

    @Test fun allFourRotationsGiveAnOrthonormalPoseWithTheSameViewingDirection() {
        val r = floatArrayOf(0.8f, -0.36f, 0.48f, 0.6f, 0.48f, -0.64f, 0f, 0.8f, 0.6f)   // a proper rotation matrix
        val fwd0 = PoseMath.upAndForward(r, 0).second
        for (rot in 0..3) {
            val (up, fwd) = PoseMath.upAndForward(r, rot)
            assertVec(fwd0, fwd)
            assertEquals(1.0, up.length, 1e-6); assertEquals(0.0, up dot fwd, 1e-6)
        }
    }

    @Test fun theFourUpAxesAreTheDeviceAxesInTurn() {
        // R = identity, so the columns are the world axes: x = (1,0,0), y = (0,1,0).
        assertVec(Vec3(0.0, 1.0, 0.0), PoseMath.upAndForward(flatNorth, 0).first)
        assertVec(Vec3(1.0, 0.0, 0.0), PoseMath.upAndForward(flatNorth, 1).first)
        assertVec(Vec3(0.0, -1.0, 0.0), PoseMath.upAndForward(flatNorth, 2).first)
        assertVec(Vec3(-1.0, 0.0, 0.0), PoseMath.upAndForward(flatNorth, 3).first)
    }

    @Test fun rotationsOneAndThreeAreOppositeAndTwoIsUpsideDown() {
        val (u0) = PoseMath.upAndForward(upright, 0)
        val (u2) = PoseMath.upAndForward(upright, 2)
        assertVec(-u0, u2)
        assertVec(-PoseMath.upAndForward(upright, 1).first, PoseMath.upAndForward(upright, 3).first)
    }

    @Test fun aRotationOutsideZeroToThreeWrapsAround() {
        assertVec(PoseMath.upAndForward(upright, 1).first, PoseMath.upAndForward(upright, 5).first)
    }
}
