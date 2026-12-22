package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.abs
import kotlin.math.atan2

class PlanetsTest {
    @Test fun velocitiesAtTheEndpointsPointForwardAndMeetTheCentralDifference() {
        val hour = 3_600_000L
        for ((t, step) in listOf(Planets.interval.first to hour, Planets.interval.last to -hour)) {
            for (p in Planets.all + Planets.earth) {
                val edge = Planets.heliocentricVelocityKmS(p, t)
                val inside = Planets.heliocentricVelocityKmS(p, t + step)
                assertTrue(edge.length in 4.0..61.0 && (edge dot inside) > 0)
                // Mercury is fastest. Even at perihelion the acceleration is below 0.00007 km/s².
                assertTrue((edge - inside).length < 0.00007 * 3600)
                val seam = Planets.heliocentricVelocityKmS(p, t + step - step / hour)
                assertTrue((seam - inside).length < 0.001)
            }
            val c = Ctx(t, -90.0, 180.0)
            assertTrue(Motions.total(c).length in 335.0..405.0)
            assertTrue(Moon.directionJ2000(t).length in 0.999999..1.000001)
            assertTrue(Astro.sunLongitudeDeg(t).isFinite() && c.frame.lst.isFinite())
        }
    }

    private fun ms(iso: String) = Instant.parse(iso).toEpochMilli()
    private fun planet(id: String) = Planets.all.first { it.id == id }
    private fun lonDeg(v: Vec3) = Math.toDegrees(atan2(v.y, v.x))
    private fun elongationLon(id: String, t: Long): Double {
        val d = lonDeg(Planets.geocentricEcliptic(planet(id), t)) - lonDeg(Planets.sunGeocentricEcliptic(t))
        return ((d + 540.0) % 360.0 + 360.0) % 360.0 - 180.0   // −180..180, 0 = conjunction, ±180 = opposition
    }

    @Test fun matchesIndependentPythonImplementation() {
        // Reference values from an independent Python program with the same JPL elements, 2026-12-20 12:00 UTC.
        val t = ms("2026-12-20T12:00:00Z")
        val expected = mapOf(
            "mercury" to (260.5748 to -23.8812), "venus" to (220.7227 to -12.5266), "mars" to (160.2824 to 11.4373),
            "jupiter" to (149.1233 to 13.4823), "saturn" to (8.0699 to 0.7572), "uranus" to (60.2565 to 20.4785),
            "neptune" to (1.6907 to -0.7772),
        )
        for ((id, e) in expected) {
            val (ra, dec) = Astro.toRaDec(Planets.directionEquatorial(planet(id), t))
            assertEquals("$id RA", e.first, ra, 0.01)
            assertEquals("$id Dec", e.second, dec, 0.01)
        }
    }

    @Test fun planetsAreInOppositionOnKnownDates() {
        // Opposition dates (ecliptic longitude differs from the Sun by 180°). The 1.5° tolerance allows a few hours of uncertainty in time.
        val dates = mapOf(
            "mars" to "2025-01-16T12:00:00Z", "jupiter" to "2024-12-07T12:00:00Z", "saturn" to "2025-09-21T12:00:00Z",
            "uranus" to "2025-11-21T12:00:00Z", "neptune" to "2025-09-23T12:00:00Z",
        )
        for ((id, iso) in dates) {
            val e = abs(elongationLon(id, ms(iso)))
            assertTrue("$id: elongation $e", abs(e - 180.0) < 1.5)
        }
    }

    @Test fun venusIsInInferiorConjunctionInLateMarch2025() {
        assertTrue(abs(elongationLon("venus", ms("2025-03-23T12:00:00Z"))) < 1.5)
        assertEquals(0.28, Planets.distanceAu(planet("venus"), ms("2025-03-23T12:00:00Z")), 0.02)
    }

    @Test fun venusIsAtGreatestWesternElongationOnJune1st2025() {
        // Greatest western elongation, about 46° west of the Sun (negative = west).
        assertEquals(-46.0, elongationLon("venus", ms("2025-06-01T12:00:00Z")), 1.0)
    }

    @Test fun earthIsNearPerihelionOnJanuary3rd2026() {
        assertEquals(0.98327, Planets.sunGeocentricEcliptic(ms("2026-01-03T17:00:00Z")).length, 0.001)
    }

    @Test fun sunFromElementsAgreesWithTheAlmanacFormulaAfterPrecession() {
        // The almanac formula gives longitude of date, the elements give J2000. The difference is precession, about 50.29″ per year.
        val t = ms("2026-06-01T12:00:00Z")
        val years = (t - ms("2000-01-01T12:00:00Z")) / (365.25 * 86_400_000.0)
        val ofDate = Astro.sunLongitudeDeg(t)
        val j2000 = ((lonDeg(Planets.sunGeocentricEcliptic(t)) % 360.0) + 360.0) % 360.0
        assertEquals(ofDate % 360.0 - years * 50.29 / 3600.0, j2000, 0.06)
    }

    @Test fun distancesAreSensible() {
        val t = ms("2026-12-20T12:00:00Z")
        assertTrue(Planets.distanceAu(planet("jupiter"), t) in 4.0..6.5)
        assertTrue(Planets.distanceAu(planet("neptune"), t) in 28.9..31.1)
    }
}

class PlanetMarkerTest {
    /**
     * [Planet.typicalMag] is a drawing choice that sets the marker size, but each value must be one the planet really shows. Ranges of the
     * apparent magnitude from JPL Horizons (APmag, geocentric, every 5 days from 2026-01-01 to 2050-01-01, queried 2026-12-22).
     */
    @Test fun typicalMagnitudesLieInsideTheRealRanges() {
        val horizons = mapOf(
            "mercury" to -2.47..6.89, "venus" to -4.91..-3.70, "mars" to -2.83..1.85, "jupiter" to -2.94..-1.66,
            "saturn" to -0.55..1.09, "uranus" to 5.38..5.83, "neptune" to 7.67..7.83,
        )
        for (p in Planets.all) assertTrue("${p.id}: ${p.typicalMag}", p.typicalMag in horizons.getValue(p.id))
        // the brightness order on the sky is kept: Venus, Jupiter, Mercury/Mars/Saturn, Uranus, Neptune
        val m = Planets.all.associate { it.id to it.typicalMag }
        assertTrue(m.getValue("venus") < m.getValue("jupiter") && m.getValue("jupiter") < m.getValue("mercury"))
        assertTrue(maxOf(m.getValue("mercury"), m.getValue("mars"), m.getValue("saturn")) < m.getValue("uranus") && m.getValue("uranus") < m.getValue("neptune"))
    }
}

class PlanetOrbitTest {
    private fun planet(id: String) = Planets.all.first { it.id == id }
    private val now = java.time.Instant.parse("2026-12-20T12:00:00Z").toEpochMilli()

    /** Mars's closest and farthest distance from the Sun: a(1 -/+ e) = 1.381 and 1.666 AU. */
    @Test fun marsOrbitRunsBetweenPerihelionAndAphelion() {
        val r = Planets.orbitHeliocentric(planet("mars"), now).map { it.length }
        org.junit.Assert.assertEquals(1.5237 * (1 - 0.0934), r.min(), 0.003)
        org.junit.Assert.assertEquals(1.5237 * (1 + 0.0934), r.max(), 0.003)
    }

    /** Earth is inside Mars's orbit, so from Earth the orbit goes all the way round the sky: right ascension covers 0-360 degrees. */
    @Test fun marsOrbitSeenFromEarthSurroundsTheSky() {
        val ras = Planets.orbitSeenFromEarth(planet("mars"), now).map { Astro.toRaDec(it).first }
        org.junit.Assert.assertTrue(ras.min() < 20.0 && ras.max() > 340.0)
    }

    /** Venus is inside Earth's orbit: it shows as a ring around the Sun's direction, never farther than the greatest elongation (about 47 degrees). */
    @Test fun venusOrbitStaysWithinItsGreatestElongationOfTheSun() {
        val sun = Astro.fromEcliptic(Astro.sunLongitudeDeg(now))
        val maxElong = Planets.orbitSeenFromEarth(planet("venus"), now).maxOf { Landmarks.separationDeg(it, sun) }
        org.junit.Assert.assertEquals(47.0, maxElong, 1.5)
    }

    @Test fun orbitIsClosedAndPassesThroughThePlanet() {
        for (pl in Planets.all) {
            val orbit = Planets.orbitSeenFromEarth(pl, now)
            org.junit.Assert.assertEquals(145, orbit.size)
            org.junit.Assert.assertEquals(0.0, Landmarks.separationDeg(orbit.first(), orbit.last()), 1e-9)
            org.junit.Assert.assertEquals(0.0, Landmarks.separationDeg(orbit.first(), Planets.directionEquatorial(pl, now)), 1e-9)
        }
    }

    /**
     * The planet moves along the orbit in the order of the points. Point 0 is the planet now and the points are 2.5° of mean longitude
     * apart, so five days later the planet must be nearer point 1 (2.5° ahead) than the penultimate point (2.5° behind). Jupiter moves only
     * about 0.4° in five days and Mercury about 20°, so for every planet both neighbours are a clear distance away. (Point 0 itself is no
     * test: it is the same point whichever way the orbit runs.)
     */
    @Test fun orbitIsTracedInTheDirectionOfMotion() {
        fun forward(orbit: List<Vec3>, later: Vec3) = (later - orbit[1]).length < (later - orbit[orbit.size - 2]).length
        for (pl in Planets.all + Planets.earth) {
            val orbit = Planets.orbitHeliocentric(pl, now)
            val later = Planets.orbitHeliocentric(pl, now + 5 * 86_400_000L)[0]
            org.junit.Assert.assertTrue(pl.id, forward(orbit, later))
            org.junit.Assert.assertFalse("${pl.id} reversed", forward(orbit.reversed(), later))   // the check tells the two directions apart
        }
    }

    /** JPL Horizons heliocentric speeds (VECTORS, centre 500@10, km/s) at 2026-12-21 12:00 UTC. The approximate elements are good to about 1 %. */
    @Test fun orbitalSpeedsMatchHorizons() {
        val t = 1797854400000L
        val horizons = mapOf("mercury" to 38.9763, "venus" to 35.2556, "mars" to 22.3562, "jupiter" to 12.7405, "saturn" to 9.7738, "uranus" to 6.7280, "neptune" to 5.4658)
        for (p in Planets.all) assertEquals(p.id, horizons.getValue(p.id), Planets.orbitalSpeedKmS(p, t), horizons.getValue(p.id) * 0.012)
        assertEquals("Earth–Moon barycentre", 30.2719, Planets.orbitalSpeedKmS(Planets.earth, t), 30.2719 * 0.012)
    }

    @Test fun theVelocityIsPerpendicularToTheSunDirectionForAnAlmostCircularOrbit() {
        val t = 1797854400000L
        val v = Planets.heliocentricVelocityKmS(Planets.earth, t)
        val r = Planets.heliocentricEquatorial(Planets.earth, t)
        val angle = Math.toDegrees(Math.acos(((v dot r) / (v.length * r.length)).coerceIn(-1.0, 1.0)))
        assertEquals(90.0, angle, 1.5)
    }
}
