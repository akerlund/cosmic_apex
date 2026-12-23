package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class GuideArrowTest {
    // The phone looks north at the horizon: right is east, up is the zenith (ENU).
    private val right = Vec3(1.0, 0.0, 0.0)
    private val up = Vec3(0.0, 0.0, 1.0)
    private val forward = Vec3(0.0, 1.0, 0.0)
    private fun altAz(altDeg: Double, azDeg: Double): Vec3 {
        val a = Math.toRadians(altDeg); val z = Math.toRadians(azDeg)
        return Vec3(cos(a) * sin(z), cos(a) * cos(z), sin(a))
    }
    private fun way(target: Vec3) = FloatArray(2).also { GuideArrow.screenDir(right, up, target, it) }

    @Test fun theAngleIsTheSeparationOnTheSky() {
        assertEquals(0.0, GuideArrow.angleDeg(forward, forward), 1e-9)
        assertEquals(48.0, GuideArrow.angleDeg(forward, altAz(48.0, 0.0)), 1e-9)     // straight up from the north point
        assertEquals(90.0, GuideArrow.angleDeg(forward, altAz(0.0, 90.0)), 1e-9)     // east
        assertEquals(180.0, GuideArrow.angleDeg(forward, altAz(0.0, 180.0)), 1e-9)   // south, behind the phone
        // 30° up and 40° east of north: cos d = cos 30° cos 40° (the north point and the target share no other part), d = 48.44°
        assertEquals(48.44, GuideArrow.angleDeg(forward, altAz(30.0, 40.0)), 0.01)
        assertEquals(48.0, GuideArrow.angleDeg(forward * 3.0, altAz(48.0, 0.0) * 0.5), 1e-9)   // lengths do not matter
    }

    @Test fun theArrowPointsTheWayToTurnOnTheScreen() {
        val upward = way(altAz(40.0, 0.0)); assertEquals(0f, upward[0], 1e-6f); assertEquals(-1f, upward[1], 1e-6f)
        val east = way(altAz(0.0, 30.0)); assertEquals(1f, east[0], 1e-6f); assertEquals(0f, east[1], 1e-6f)
        val down = way(altAz(-20.0, 0.0)); assertEquals(0f, down[0], 1e-6f); assertEquals(1f, down[1], 1e-6f)
        // up and to the right at once: the parts along right and up are 1 and 1, so the way is 45° up to the right
        val diagonal = way(Vec3(1.0, 2.0, 1.0)); assertEquals(0.7071f, diagonal[0], 1e-4f); assertEquals(-0.7071f, diagonal[1], 1e-4f)
    }

    @Test fun behindThePhoneTheArrowStillTakesTheShorterWay() {
        // south-west, behind a phone that looks north: turning left (through west) is 135°, turning right (through east) 225°
        val sw = way(altAz(0.0, 225.0)); assertEquals(-1f, sw[0], 1e-6f); assertEquals(0f, sw[1], 1e-6f)
        val se = way(altAz(0.0, 135.0)); assertEquals(1f, se[0], 1e-6f)
        // straight behind, every way is as short: up
        val behind = way(altAz(0.0, 180.0)); assertEquals(0f, behind[0], 1e-6f); assertEquals(-1f, behind[1], 1e-6f)
    }
}
