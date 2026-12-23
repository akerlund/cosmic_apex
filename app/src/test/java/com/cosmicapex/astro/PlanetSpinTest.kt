package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanetSpinTest {
    private fun named(id: String) = (Planets.all + Planets.earth).first { it.id == id }

    @Test fun everyPlanetHasItsSpin() {
        for (p in Planets.all + Planets.earth) {
            assertNotNull(p.id, PlanetSpin.equatorKmS(p))
            assertNotNull(p.id, PlanetSpin.periodHours(p))
        }
    }

    @Test fun theEquatorsGoAtTheSpeedsOfTheFactSheetsValues() {
        // 2π × equatorial radius / |sidereal period|, worked out apart from the code from the NSSDCA values (km/s)
        val expected = mapOf(
            "mercury" to 0.003026, "venus" to 0.001811, "earth" to 0.465101, "mars" to 0.240731,
            "jupiter" to 12.571998, "saturn" to 9.871200, "uranus" to 2.587521, "neptune" to 2.682888,
        )
        for ((id, v) in expected) assertEquals(id, v, PlanetSpin.equatorKmS(named(id))!!, 2e-6)
    }

    @Test fun earthsEquatorIsTheSpeedOfTheRotationVector() {
        // the vector "Earth's rotation" uses 0.4651 km/s at the equator; the fact sheet's radius and sidereal day must give the same
        assertEquals(Motions.EARTH_EQ_ROT, PlanetSpin.equatorKmS(Planets.earth)!!, 5e-5)
    }

    @Test fun onlyVenusAndUranusTurnBackwards() {
        val backwards = (Planets.all + Planets.earth).filter { PlanetSpin.periodHours(it)!! < 0 }.map { it.id }.toSet()
        assertEquals(setOf("venus", "uranus"), backwards)
        assertTrue(PlanetSpin.equatorKmS(named("venus"))!! > 0)   // a speed, whichever way it turns
    }
}
