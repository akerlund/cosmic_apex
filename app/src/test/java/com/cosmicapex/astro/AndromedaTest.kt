package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos

class AndromedaTest {
    private fun angle(a: Vec3, b: Vec3) = Math.toDegrees(acos((a.normalized() dot b.normalized()).coerceIn(-1.0, 1.0)))

    @Test fun positionMatchesGalacticCoordinates() {
        // M31 lies at galactic l = 121.174°, b = −21.573°. That is an independent cross-check of RA/Dec.
        assertEquals(0.0, angle(Andromeda.dir, Astro.fromGalactic(121.174, -21.573)), 0.05)
    }

    @Test fun isAboutSixMoonsLong() {
        val moons = Andromeda.MAJOR_DEG / Andromeda.MOON_DEG
        assertTrue("$moons", moons in 5.5..6.5)
    }

    /** The comparison Moon is an adopted round value: within 0.005° of the Moon at its mean distance, and inside the Moon's real range. */
    @Test fun comparisonMoonIsAnAdoptedRoundValue() {
        assertEquals(Moon.angularDiameterDeg(384_400.0), Andromeda.MOON_DEG, 0.005)
        assertTrue(Andromeda.MOON_DEG in Moon.angularDiameterDeg(407_000.0)..Moon.angularDiameterDeg(357_000.0))
    }

    @Test fun sizeIsTheRc3D25Ellipse() {
        // HEASARC rc3, NGC 224: log D25 = 3.28 in units of 0.1′ and log R25 = 0.49, worked out by hand: 1905.5 × 0.1′ = 190.55′, / 3.0903 = 61.66′
        assertEquals(190.55, Andromeda.MAJOR_DEG * 60, 0.01)
        assertEquals(61.66, Andromeda.MINOR_DEG * 60, 0.01)
        assertEquals(35.0, Andromeda.POSITION_ANGLE_DEG, 0.0)
    }

    @Test fun axisIsUnitAndTangent() {
        val a = Andromeda.axisDir(Andromeda.POSITION_ANGLE_DEG)
        assertEquals(1.0, a.length, 1e-12)
        assertEquals(0.0, a dot Andromeda.dir, 1e-12)
    }

    @Test fun positionAngleZeroIsNorthAndNinetyIsEast() {
        val tiny = 0.01
        val (_, decN) = Astro.toRaDec((Andromeda.dir + Andromeda.axisDir(0.0) * tiny))
        assertTrue(decN > Andromeda.DEC_DEG)
        val (raE, _) = Astro.toRaDec((Andromeda.dir + Andromeda.axisDir(90.0) * tiny))
        assertTrue(raE > Andromeda.RA_DEG)
    }

    @Test fun distanceIsAbout2Point5MillionLightYears() {
        assertEquals(2.5, Andromeda.DISTANCE_MLY, 0.1)
    }
}

class AndromedaVectorTest {
    @Test fun closingSpeedVectorPointsAtAndromeda() {
        val v = Motions.all.first { it.id == "m31" }
        val c = Ctx(0, 59.33, 18.07)
        assertEquals(0.0, Math.toDegrees(acos(v.direction(c) dot Andromeda.dir)), 1e-6)
        assertEquals(301.0, v.speedKmS(c), 1e-9)
    }

    @Test fun theCardGivesTheErrorOfTheValueItShows() {
        // −301 ± 1 km/s (van der Marel & Guhathakurta 2008, as quoted by van der Marel et al. 2012, arXiv:1205.6864); the ±4 belongs to RC3's −300
        val u = Motions.all.first { it.id == "m31" }.uncertainty
        assertTrue(u, u.startsWith("±1 km/s (van der Marel & Guhathakurta 2008)"))
        assertTrue(u, u.contains("−300 ± 4 (21 cm)"))
    }

    @Test fun approachIsSlowerRelativeToTheGalaxyThanToTheSun() {
        // Both negative (approaching). Relative to the Milky Way as a whole the speed is lower than relative to the Sun.
        assertTrue(Andromeda.RADIAL_VELOCITY_HELIO_KMS < 0 && Andromeda.RADIAL_VELOCITY_MW_KMS < 0)
        assertTrue(-Andromeda.RADIAL_VELOCITY_MW_KMS < -Andromeda.RADIAL_VELOCITY_HELIO_KMS)
    }

    @Test fun totalIsNotAffectedByTheAndromedaVector() {
        val c = Ctx(1_800_000_000_000L, 59.33, 18.07)
        val expected = (c.frame.eastEquatorial * Motions.rotationSpeed(c) + Planets.heliocentricVelocityKmS(Planets.earth, c.epochMillis) +
            Astro.fromGalactic(Motions.CMB_L, Motions.CMB_B) * Motions.CMB_SPEED).length
        assertEquals(expected, Motions.all.first { it.id == "tot" }.speedKmS(c), 1e-9)
    }
}
