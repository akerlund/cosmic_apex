package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AimTurnTest {
    /** Runs the turn at 60 frames a second from ([az], [alt]) until it ends (or 20 s) and returns the final camera and the frames used. */
    private fun run(t: AimTurn, az: Double, alt: Double): Triple<Double, Double, Int> {
        var a = az; var h = alt; var n = 0
        while (t.step(a, h, 1.0 / 60) && n < 1200) { a = t.camAz; h = t.camAlt; n++ }
        return Triple(a, h, n)
    }

    @Test fun anInactiveTurnDoesNothing() {
        assertFalse(AimTurn().step(10.0, 10.0, 0.016))
    }

    @Test fun itEndsExactlyOnTheTargetAndThenStops() {
        val t = AimTurn(); t.start(200.0, 40.0)
        val (az, alt, n) = run(t, 150.0, 25.0)
        assertEquals(200.0, az, 0.0); assertEquals(40.0, alt, 0.0)
        assertTrue(n in 20..400)
        assertFalse(t.active)
    }

    // F15: dragging stops at ±89°; the old automatic turn stopped at −80° and +85°
    @Test fun targetsNearBothPolesAreReachedAsFarAsDraggingCanGo() {
        for ((target, expected) in listOf(-85.0 to -85.0, -89.0 to -89.0, -90.0 to -89.0, 85.0 to 85.0, 89.0 to 89.0, 90.0 to 89.0)) {
            val t = AimTurn(); t.start(10.0, target)
            val (_, alt, _) = run(t, 10.0, 0.0)
            assertEquals("target $target", expected, alt, 0.0)
        }
        assertEquals(89.0, CameraLimits.MAX_ALT_DEG, 0.0)
    }

    @Test fun aTargetBelow85DegreesNorthOrSouthIsNotClippedAnyMore() {
        val t = AimTurn(); t.start(0.0, -85.0)
        assertEquals(-85.0, run(t, 0.0, 0.0).second, 0.0)       // was clamped to −80
    }

    @Test fun azimuthTakesTheShortWayRoundTheZeroLine() {
        val t = AimTurn(); t.start(5.0, 0.0)
        var a = 355.0; var minDist = 360.0; var prev = a; var n = 0
        while (t.step(a, 0.0, 1.0 / 60) && n++ < 600) {
            a = t.camAz
            // never swings the long way: each step moves at most a few degrees, and never from 355 through 180
            assertTrue("step from $prev to $a", abs(((a - prev + 540) % 360) - 180) < 5.0)
            prev = a; minDist = minOf(minDist, abs(a - 180))
        }
        assertEquals(5.0, a, 0.0)
        assertTrue(minDist > 100)
        // and the other way
        val u = AimTurn(); u.start(355.0, 0.0)
        assertEquals(355.0, run(u, 5.0, 0.0).first, 0.0)
    }

    @Test fun aCameraAzimuthOutsideTheNormalRangeStillTakesTheShortWay() {
        val t = AimTurn(); t.start(10.0, 0.0)
        t.step(-350.0, 0.0, 0.1)                    // −350 is the same direction as 10: already there
        assertEquals(10.0, t.camAz, 0.0)
        val u = AimTurn(); u.start(350.0, 0.0)
        u.step(-5.0, 0.0, 0.1)                      // −5 = 355: 5° away from 350, not 355° the other way
        assertTrue(u.camAz in 0.0..360.0)
        assertTrue(abs(((u.camAz - 355 + 540) % 360) - 180) <= 5.0)
    }

    @Test fun cancellingStopsAtOnceAndAFreshStartDoesNotResumeTheOldTarget() {
        val t = AimTurn(); t.start(200.0, 60.0)
        assertTrue(t.step(100.0, 10.0, 0.016))
        t.cancel()
        assertFalse(t.active)
        assertFalse(t.step(t.camAz, t.camAlt, 0.016))
        // a new target replaces the old one completely
        t.start(20.0, -30.0)
        val (az, alt, _) = run(t, 100.0, 10.0)
        assertEquals(20.0, az, 0.0); assertEquals(-30.0, alt, 0.0)
    }

    @Test fun twoHalfStepsEqualOneWholeStepSoTheSpeedDoesNotDependOnTheFrameRate() {
        val a = AimTurn(); a.start(120.0, 40.0); a.step(100.0, 10.0, 0.032)
        val b = AimTurn(); b.start(120.0, 40.0); b.step(100.0, 10.0, 0.016); val az = b.camAz; val alt = b.camAlt; b.step(az, alt, 0.016)
        assertEquals(a.camAz, b.camAz, 1e-9); assertEquals(a.camAlt, b.camAlt, 1e-9)
    }

    @Test fun wrapAndClampHelpers() {
        assertEquals(350.0, CameraLimits.wrapAz(-10.0), 1e-12)
        assertEquals(0.0, CameraLimits.wrapAz(720.0), 1e-12)
        assertEquals(89.0, CameraLimits.clampAlt(120.0), 0.0)
        assertEquals(-89.0, CameraLimits.clampAlt(-120.0), 0.0)
    }
}
