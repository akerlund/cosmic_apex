package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalaxyTest {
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
