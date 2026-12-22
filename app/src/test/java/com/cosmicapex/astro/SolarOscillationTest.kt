package com.cosmicapex.astro

import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.panels.Cards
import com.cosmicapex.ui.space.SpaceStops
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

/**
 * The Sun's up-and-down sine. The expected values were computed separately from the three inputs alone: z₀ = 20.8 pc, W = 7.25 km/s
 * (1 km/s = 1.0227122 pc/Myr, from 1 pc = 3.0856776 × 10¹³ km and the Julian year) and P = 95 Myr, with 1 pc = 3.2615638 ly.
 * They give W/ω = 112.108 pc and an amplitude of 114.021 pc (371.886 ly); the last crossing was 2.7737 Myr ago, the top is 20.9763 Myr
 * ahead and the next crossing 44.7263 Myr ahead. A lap of the circle of R₀ = 8.178 kpc (26,673.07 ly) at 230 km/s takes 218.4468 Myr.
 */
class SolarOscillationTest {
    private val o = SolarOscillation
    private val yearsPerMyr = 1e6

    @Test fun theSineIsFixedByTheHeightTheSpeedAndThePeriod() {
        assertEquals(67.8405, o.heightNowLy, 1e-3)
        assertEquals(o.heightNowLy, o.heightLy(0.0), 1e-9)
        // the slope today is W, in light-years per year: W / c
        val slope = (o.heightLy(1000.0) - o.heightLy(-1000.0)) / 2000.0
        assertEquals(7.25 / 299_792.458, slope, 1e-12)
        assertEquals(371.886, o.amplitudeLy, 0.01)
        assertEquals(o.heightLy(5e6), o.heightLy(5e6 + 95 * yearsPerMyr), 1e-9)
    }

    @Test fun theSunCrossedTheMidplaneNorthwardsAndRisesToItsTop() {
        assertEquals(-2.7737, o.lastCrossingYears / yearsPerMyr, 1e-3)
        assertEquals(20.9763, o.highestInYears / yearsPerMyr, 1e-3)
        assertEquals(44.7263, o.nextCrossingYears / yearsPerMyr, 1e-3)
        assertEquals(0.0, o.heightLy(o.lastCrossingYears), 1e-9)
        assertTrue("rising through it", o.heightLy(o.lastCrossingYears + 1e5) > 0)
        assertEquals(o.amplitudeLy, o.heightLy(o.highestInYears), 1e-9)
        assertEquals(0.0, o.heightLy(o.nextCrossingYears), 1e-9)
        assertTrue("falling through it", o.heightLy(o.nextCrossingYears + 1e5) < 0)
    }

    /** Up is the north galactic pole: the side the Sun is on and moves to (W > 0). */
    @Test fun upIsTheNorthGalacticPole() {
        assertTrue(o.discNormal dot Astro.fromGalactic(0.0, 90.0) > cos(Math.toRadians(0.1)))
    }

    @Test fun theCurveStartsAtTheSunAndGoesRoundTowardsLongitude90() {
        val pts = o.path(95e6, 64)
        assertEquals(65, pts.size)
        assertTrue("at the Sun: ${pts[0].length} ly", pts[0].length < 1e-6)
        // a short step, so that the chord is the tangent: the circle's own step of 2.25° turns the chord 1.1° off it
        val step = o.pointAt(1e4) - pts[0]
        val inPlane = (step - o.discNormal * (step dot o.discNormal)).normalized()
        assertTrue(inPlane dot Astro.fromGalactic(90.0, 0.0) > cos(Math.toRadians(0.1)))
        assertTrue("it rises first", step dot o.discNormal > 0)
    }

    @Test fun theCurveRidesOnTheOrbitsCircleAndIsDrawnTwentyTimesTaller() {
        val gc = SpaceScene.galacticCentre
        for (p in o.path(95e6, 64)) {
            val rel = p - gc
            val flat = rel - o.discNormal * (rel dot o.discNormal)
            assertEquals(26_673.07, flat.length, 0.5)
        }
        // the disc's plane goes through the Sun, so a point's height over it is the drawn change of height since today
        assertEquals(20 * (371.886 - 67.8405), o.pointAt(o.highestInYears) dot o.discNormal, 0.5)
        assertEquals(-20 * 67.8405, o.pointAt(o.lastCrossingYears + 95 * yearsPerMyr) dot o.discNormal, 0.5)
        // the lift is along the normal only, and one lap later the circle is back at the Sun
        val y = 30 * yearsPerMyr
        assertEquals(0.0, ((o.pointAt(y) - o.circleAt(y)).normalized() dot o.discNormal) - 1.0, 1e-12)
        assertTrue("${o.circleAt(218.4468 * yearsPerMyr).length} ly", o.circleAt(218.4468 * yearsPerMyr).length < 2.0)
        assertTrue(o.circleAt(109.2 * yearsPerMyr).length > 2 * 26_673.0 - 2.0)
    }

    @Test fun theCardGivesTheRoundedFiguresAndHasNoPlaceInTheSky() {
        val c = Ctx(1_798_000_000_000L, 59.33, 18.07)
        val card = Cards.forId(SolarOscillation.ID, SpeedUnit.KM_S, c)!!
        assertNull(card.enu(c))
        val text = card.read(c)
        assertEquals("68 light-years above the midplane", text.big)
        val rows = text.facts.toMap()
        // the app gives speeds from 1 to 100 km/s with one decimal
        assertEquals("7.3 km/s north, away from the midplane", rows["Moving"])
        assertEquals("95 million years (85–107)", rows["One cycle"])
        assertEquals("northwards, about 3 million years ago", rows["Crossed it"])
        assertEquals("about 370 light-years above it, in about 21 million years", rows["Highest"])
        assertEquals("southwards, in about 45 million years", rows["Next crossing"])
        assertTrue(rows.getValue("Drawn").startsWith("20 times taller"))
        assertEquals("Galaxy", SpaceStops.galaxy.label)
    }
}
