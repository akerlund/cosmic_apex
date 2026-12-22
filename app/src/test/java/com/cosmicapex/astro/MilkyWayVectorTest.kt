package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos

/** The Milky Way's own velocity relative to the CMB is derived (CMB dipole minus the Sun's orbit), so it is checked two independent ways. */
class MilkyWayVectorTest {
    private val ctx = Ctx(1_767_225_600_000L, 57.7, 11.9)
    private val mw = Motions.all.first { it.id == "mw" }

    private fun angleDeg(a: Vec3, b: Vec3) = Math.toDegrees(acos((a.normalized() dot b.normalized()).coerceIn(-1.0, 1.0)))

    @Test fun matchesAHandCalculationInGalacticAxes() {
        // The Sun's CMB velocity in galactic axes, minus the Sun's velocity around the centre (U, V + 230, W) = (11.1, 242.24, 7.25).
        val l = Math.toRadians(Motions.CMB_L); val b = Math.toRadians(Motions.CMB_B)
        val sunCmb = Vec3(Math.cos(b) * Math.cos(l), Math.cos(b) * Math.sin(l), Math.sin(b)) * Motions.CMB_SPEED
        val gc = sunCmb - Vec3(11.1, 12.24 + 230.0, 7.25)
        assertEquals(gc.length, mw.speedKmS(ctx), 1e-6)
        assertEquals(557.4, mw.speedKmS(ctx), 0.5)
        assertEquals(0.0, angleDeg(Astro.galacticToEquatorial(gc), mw.direction(ctx)), 1e-6)
    }

    @Test fun pointsRoughlyTheWayTheLocalGroupGoes() {
        val lg = Astro.fromGalactic(Motions.LG_L, Motions.LG_B)
        assertTrue(angleDeg(lg, mw.direction(ctx)) < 10.0)
    }

    @Test fun differsFromTheLocalGroupByTheMilkyWaysFallTowardsAndromeda() {
        // Relative to the Local Group's barycentre the Milky Way falls towards Andromeda: tens of km/s, roughly along the line to M31.
        val lgVel = Astro.fromGalactic(Motions.LG_L, Motions.LG_B) * Motions.LG_SPEED
        val mwVel = mw.direction(ctx) * mw.speedKmS(ctx)
        val rel = mwVel - lgVel
        assertTrue("relative speed ${rel.length}", rel.length in 30.0..120.0)
        assertTrue("angle to Andromeda ${angleDeg(rel, Andromeda.dir)}", angleDeg(rel, Andromeda.dir) < 25.0)
    }
}
