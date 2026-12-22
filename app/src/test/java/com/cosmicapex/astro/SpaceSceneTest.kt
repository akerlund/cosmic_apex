package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos

class SpaceSceneTest {
    private val jan2026 = 1_767_225_600_000L          // 2026-01-01T00:00Z
    private val july2026 = 1_782_864_000_000L         // 2026-07-01T00:00Z
    private fun angleDeg(a: Vec3, b: Vec3) = Math.toDegrees(acos((a.normalized() dot b.normalized()).coerceIn(-1.0, 1.0)))

    @Test fun earthIsAboutOneAuFromTheSunAllYear() {
        for (t in listOf(jan2026, july2026)) {
            val au = SpaceScene.earth(t).length / SpaceUnits.LY_PER_AU
            assertTrue("distance $au AU", au in 0.983..1.017)
        }
    }

    @Test fun earthIsNearPerihelionInJanuaryAndAphelionInJuly() {
        assertTrue(SpaceScene.earth(jan2026).length < SpaceScene.earth(july2026).length)
    }

    @Test fun theOrbitArrowIsTangentToTheOrbit() {
        val ctx = Ctx(jan2026, 57.7, 11.9)
        val earth = SpaceScene.earth(ctx.epochMillis)
        val v = BodyVectors.velocity(Motions.all.first { it.id == "orb" }, ctx)
        // a circle gives exactly 90°; the eccentricity (0.0167) allows about 1°, so 2° is generous
        assertEquals(90.0, angleDeg(earth, v), 2.0)
    }

    @Test fun theGalacticCentreIsAbout26700LightYearsAway() {
        assertEquals(26_674.0, SpaceScene.galacticCentre.length, 5.0)
    }

    /** The galaxy's centre in Space is Sgr A* itself (NED), as the Sky marker and the card are, and not the origin of the coordinates. */
    @Test fun theGalacticCentreIsSgrAStar() {
        assertEquals(0.0, angleDeg(SpaceScene.galacticCentre, Astro.fromRaDec(266.4168, -29.0078)), 1e-9)
        assertTrue(angleDeg(SpaceScene.galacticCentre, Astro.fromGalactic(0.0, 0.0)) > 0.07)
    }

    /** The disc's axes are square and of length one, and the Sun's dashed circle (radius R₀ round the centre) passes through the Sun. */
    @Test fun theSunsCircleGoesThroughTheSun() {
        val x = SpaceScene.discX; val y = SpaceScene.discY
        assertEquals(1.0, x.length, 1e-12); assertEquals(1.0, y.length, 1e-12); assertEquals(0.0, x dot y, 1e-12)
        val nearest = SpaceScene.galacticCentre - x * Galaxy.centreDistanceLy
        assertEquals(0.0, nearest.length, 1e-6)                                  // light-years; the old axes missed by about 34 ly
        assertTrue(angleDeg(y, Astro.fromGalactic(90.0, 0.0)) < 0.1)              // still the direction of l = 90°
    }

    @Test fun andromedaIsAt2Point56MillionLightYearsInTheRightDirection() {
        assertEquals(2.56e6, SpaceScene.andromeda.length, 1.0)
        assertEquals(0.0, angleDeg(SpaceScene.andromeda, Andromeda.dir), 1e-6)
    }

    @Test fun theLocalGroupBarycentreIsTheMidpoint() {
        val mid = (SpaceScene.galacticCentre + SpaceScene.andromeda) * 0.5
        assertEquals(0.0, (SpaceScene.localGroupBarycentre - mid).length, 1e-6)
        assertTrue(SpaceScene.localGroupBarycentre.length in 1.2e6..1.3e6)
    }

    @Test fun starsGetTheirHipparcosDistance() {
        val sirius = Stars.all.first { it.name == "Sirius" }
        val p = SpaceScene.star(sirius)
        assertNotNull(p)
        p!!
        assertEquals(8.6, p.length, 0.2)
        assertEquals(0.0, angleDeg(p, sirius.dir), 1e-6)
    }

    @Test fun theLocalGroupRadiusIsMcConnachiesZeroVelocitySurface() {
        assertEquals(3.46e6, SpaceScene.LOCAL_GROUP_RADIUS_LY, 0.01e6)       // 1,060 kpc
    }
}
