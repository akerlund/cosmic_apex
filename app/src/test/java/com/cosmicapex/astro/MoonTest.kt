package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The Moon against JPL Horizons (body 301, geocentric and topocentric, ICRF/J2000). Values read on 2026-12-20. */
class MoonTest {
    private fun t(iso: String) = Instant.parse(iso).toEpochMilli()
    private fun sep(a: Vec3, b: Vec3) = Landmarks.separationDeg(a, b)
    private val AU_IN_EARTH_RADII = 149_597_870.7 / Moon.EARTH_RADIUS_KM

    private fun checkGeo(iso: String, raDeg: Double, decDeg: Double, distAu: Double) {
        val e = t(iso)
        val err = sep(Moon.directionJ2000(e), Astro.fromRaDec(raDeg, decDeg))
        assertTrue("$iso: position is off by $err°", err < 0.08)
        val d = Moon.eclipticOfDate(e).distEarthRadii
        assertEquals("$iso: distance", distAu * AU_IN_EARTH_RADII, d, d * 0.003)
    }

    @Test fun geocentricPositionMatchesHorizons() {
        checkGeo("2026-01-03T12:00:00Z", 105.55345, 26.91481, 0.00242334255566)
        checkGeo("2026-09-09T06:00:00Z", 144.27264, 14.96057, 0.00247857081048)
        checkGeo("2026-12-20T12:00:00Z", 34.63731, 19.11125, 0.00247280662161)
        checkGeo("2030-07-01T00:00:00Z", 100.64261, 20.92600, 0.00268413490262)
    }

    /** Gothenburg 11.89° E, 57.68° N. Parallax moves the Moon by up to about 1°, so the test catches it. */
    @Test fun topocentricPositionMatchesHorizons() {
        val cases = listOf(
            Triple("2026-12-20T20:00:00Z", 39.38811, 20.09929),
            Triple("2026-12-21T02:00:00Z", 42.50082, 21.03604),
            Triple("2026-12-22T14:00:00Z", 67.37563, 25.78573),
        )
        for ((iso, ra, dec) in cases) {
            val ctx = Ctx(t(iso), 57.68, 11.89)
            val expected = ctx.frame.toEnu(Astro.fromRaDec(ra, dec))
            val err = sep(Moon.topocentricEnu(ctx), expected)
            assertTrue("$iso: topocentric error $err°", err < 0.08)
            val geoErr = sep(ctx.frame.toEnu(Moon.directionJ2000(ctx.epochMillis)), expected)
            assertTrue("$iso: the parallax should be noticeable ($geoErr°)", geoErr > 0.2)
        }
    }

    @Test fun illuminatedFractionMatchesHorizons() {
        assertEquals(0.8240845, Moon.illuminatedFraction(t("2026-12-20T12:00:00Z")), 0.006)
        assertEquals(0.8342871, Moon.illuminatedFraction(t("2026-12-27T12:00:00Z")), 0.006)
        assertEquals(0.1160493, Moon.illuminatedFraction(t("2026-12-05T12:00:00Z")), 0.006)
    }

    @Test fun waxingAndWaningFollowTheCalendar() {
        assertTrue(Moon.isWaxing(t("2026-12-20T12:00:00Z")))
        assertFalse(Moon.isWaxing(t("2026-12-27T12:00:00Z")))
        assertFalse(Moon.isWaxing(t("2026-12-05T12:00:00Z")))
        assertEquals("Waxing gibbous", Moon.phaseName(t("2026-12-20T12:00:00Z")))
        assertEquals("Waning gibbous", Moon.phaseName(t("2026-12-27T12:00:00Z")))
        assertEquals("Waning crescent", Moon.phaseName(t("2026-12-05T12:00:00Z")))
    }

    /** The total solar eclipse of 2024-04-08 (maximum 18:17 UTC): new Moon, the Moon is in front of the Sun. */
    @Test fun newMoonAtTheEclipse() {
        val e = Moon.elongationDeg(t("2024-04-08T18:17:00Z"))
        assertTrue("elongation $e°", e < 1.0)
        assertEquals("New moon", Moon.phaseName(t("2024-04-08T18:17:00Z")))
    }

    @Test fun angularDiameterIsHalfADegree() {
        assertEquals(0.52, Moon.angularDiameterDeg(384_400.0), 0.01)
    }

    /** NASA NSSDC Moon Fact Sheet: volumetric mean radius 1,737.4 km; semimajor axis 384,400 km; the distance ranges from about 357,000 to 407,000 km. */
    @Test fun radiusAndAngularSizeMatchTheFactSheet() {
        assertEquals(1737.4, Moon.RADIUS_KM, 0.0)
        // by hand: 2 asin(1737.4 / d) = 0.5179° at 384,400 km, 0.5577° at 357,000 km and 0.4892° at 407,000 km
        assertEquals(0.5179, Moon.angularDiameterDeg(384_400.0), 0.0001)
        assertEquals(0.5577, Moon.angularDiameterDeg(357_000.0), 0.0001)
        assertEquals(0.4892, Moon.angularDiameterDeg(407_000.0), 0.0001)
        // the fact sheet's apparent diameter at opposition, seen from the equator at 378,000 km: 1,896″
        assertEquals(1896.0, Moon.angularDiameterDeg(378_000.0) * 3600, 1.0)
    }
}
