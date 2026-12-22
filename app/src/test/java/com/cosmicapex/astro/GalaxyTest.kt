package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2

class GalaxyTest {
    private fun angleDeg(a: Vec3, b: Vec3) = Math.toDegrees(acos((a.normalized() dot b.normalized()).coerceIn(-1.0, 1.0)))

    /**
     * The object and the coordinate system are kept apart. The expected values were computed separately from NED's RA 266.4168°,
     * Dec −29.0078° and the IAU defining angles of the galactic system (pole α 192.85948°, δ 27.12825°, l of the celestial pole 122.93192°):
     * l = 359.94424°, b = −0.04613°, 0.072371° from l = b = 0°.
     */
    @Test fun sgrAStarIsNotTheOriginOfTheGalacticCoordinates() {
        assertEquals(0.072371, angleDeg(Galaxy.sgrADir, Galaxy.centreDir), 1e-4)
        val b = Math.toDegrees(asin(Galaxy.sgrADir dot Astro.fromGalactic(0.0, 90.0)))
        val l = Math.toDegrees(atan2(Galaxy.sgrADir dot Astro.fromGalactic(90.0, 0.0), Galaxy.sgrADir dot Astro.fromGalactic(0.0, 0.0)))
        assertEquals(-0.04613, b, 1e-4)
        assertEquals(359.94424 - 360.0, l, 1e-4)
    }

    /**
     * 2πR₀/v for R₀ = 8.178 kpc, computed separately with 1 pc = 648,000/π au, 1 au = 149,597,870.7 km and the Julian year:
     * 218.447 million years at 230 km/s and 207.409 million at the Sun's 242.24 km/s along the orbit (the checklist's 218 and 207).
     */
    @Test fun aLapRoundTheCentreIs218MillionYearsAtTheLocalRotationSpeed() {
        assertEquals(218.447e6, Galaxy.lapYears(230.0), 0.01e6)
        assertEquals(207.409e6, Galaxy.lapYears(242.24), 0.01e6)
        assertEquals(220, Galaxy.lapMillionYears)
    }

    /** Both texts that give the lap say the same, and neither keeps the unsourced 230 million years. */
    @Test fun theTextsGiveTheComputedLap() {
        val texts = listOf(Motions.all.first { it.id == "gal" }.description, Landmarks.byId["sgra"]!!.description)
        for (t in texts) {
            assertTrue(t, t.contains("about 220 million years"))
            assertTrue(t, !t.contains("230 million"))
        }
    }

    @Test fun centreIsInSagittarius() {
        val (ra, dec) = Astro.toRaDec(Galaxy.centreDir)
        assertEquals(266.40, ra, 0.05)
        assertEquals(-28.94, dec, 0.05)
    }

    @Test fun centreDistanceIsAbout26700LightYears() {
        assertEquals(26_674.0, Galaxy.centreDistanceLy, 1.0)
    }

    @Test fun bandPointsLieInTheGalacticPlane() {
        // The galactic north pole (b = 90°) must be perpendicular to every point on the plane.
        val pole = Astro.fromGalactic(0.0, 90.0)
        for (l in 0 until 360 step 7) assertEquals(0.0, Astro.fromGalactic(l.toDouble(), 0.0) dot pole, 1e-9)
    }

    @Test fun bandIsBrightestTowardsCentreAndFaintestOpposite() {
        assertEquals(1.0, Galaxy.bandIntensity(0.0), 1e-12)
        assertEquals(Galaxy.bandIntensity(30.0), Galaxy.bandIntensity(-30.0), 1e-12)
        assertEquals(Galaxy.bandIntensity(350.0), Galaxy.bandIntensity(-10.0), 1e-12)
        assertTrue(Galaxy.bandIntensity(180.0) < 0.31)
        assertTrue((0 until 360).all { Galaxy.bandIntensity(it.toDouble()) in 0.3..1.0 })
    }
}
