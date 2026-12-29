package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StarFactsTest {
    @Test fun everyStarInTheCatalogueHasAParallax() {
        val missing = Stars.all.filter { StarFacts.parallax(it.name) == null }.map { it.name }
        assertTrue("no parallax for $missing", missing.isEmpty())
    }

    @Test fun distancesMatchWellKnownValues() {
        // 1000/parallax pc × 3.2615638 ly/pc, from the more precise of the two Hipparcos reductions (van Leeuwen 2007 for most, ESA 1997 for
        // Rigil Kent and Procyon, which are double stars).
        assertEquals(8.60, StarFacts.parallax("Sirius")!!.distanceLy, 0.01)
        assertEquals(36.7, StarFacts.parallax("Arcturus")!!.distanceLy, 0.1)
        assertEquals(25.0, StarFacts.parallax("Vega")!!.distanceLy, 0.1)
        assertEquals(4.39, StarFacts.parallax("Rigil Kent")!!.distanceLy, 0.01)
        assertEquals(11.4, StarFacts.parallax("Procyon")!!.distanceLy, 0.1)
    }

    @Test fun distanceIsRoundedToTheSizeOfItsError() {
        assertEquals("8.60 ± 0.04 light-years", StarFacts.distanceText(StarFacts.parallax("Sirius")!!))
        assertEquals("36.7 ± 0.2 light-years", StarFacts.distanceText(StarFacts.parallax("Arcturus")!!))
    }

    @Test fun poorlyMeasuredStarsAreSaidToBePoorlyKnown() {
        // Deneb's 1997 parallax, 1.01 ± 0.57 mas. A single number would pretend to know more than the parallax does.
        val poor = StarFacts.distanceText(StarFacts.Parallax(102098, 1.01, 0.57, StarFacts.Reduction.ESA_1997))
        assertTrue(poor, poor.startsWith("poorly known"))
        assertTrue(poor, "light-years" in poor)
        // Betelgeuse: 6.55 ± 0.83 mas (2007), 13 %: given, but marked
        assertTrue(StarFacts.distanceText(StarFacts.parallax("Betelgeuse")!!).endsWith("(uncertain)"))
        // none of the 103 bright stars is poorly known with the better reduction
        assertTrue(Stars.bright.none { StarFacts.parallax(it.name)!!.relativeError > 0.3 })
    }

    @Test fun eachStarHasTheMorePreciseReduction() {
        assertEquals(StarFacts.Reduction.VAN_LEEUWEN_2007, StarFacts.parallax("Deneb")!!.reduction)
        assertEquals(2.31, StarFacts.parallax("Deneb")!!.mas, 1e-9)
        assertEquals(StarFacts.Reduction.ESA_1997, StarFacts.parallax("Rigil Kent")!!.reduction)
        assertEquals(742.12, StarFacts.parallax("Rigil Kent")!!.mas, 1e-9)
        assertEquals(13, Stars.bright.count { StarFacts.parallax(it.name)!!.reduction == StarFacts.Reduction.ESA_1997 })
    }

    @Test fun everyMassNamesItsPublicationAndMethodAndIsForARealStar() {
        val names = Stars.all.map { it.name }.toSet()
        for (n in names) {
            val m = StarFacts.mass(n) ?: continue
            assertTrue("$n: ${m.source}", "arXiv:" in m.source)
            assertTrue(n, m.method.isNotBlank() && m.value.isNotBlank())
            assertFalse(n, listOf(m.source, m.method).any { "wikipedia" in it.lowercase() })
        }
        // the masses given are for stars in the catalogue, not for a misspelt name
        val withMass = listOf("Sirius", "Arcturus", "Rigil Kent", "Vega", "Capella", "Procyon", "Achernar", "Betelgeuse", "Altair", "Antares", "Spica",
            "Pollux", "Aldebaran", "Fomalhaut", "Deneb", "Polaris", "Hadar", "Menkalinan", "Acrux", "Alnitak")
        for (n in withMass) assertNotNull(n, StarFacts.mass(n))
        assertTrue(names.containsAll(withMass))
    }

    @Test fun starsWithoutAPublishedMassHaveNone() {
        assertNull(StarFacts.mass("Canopus"))
        assertNull(StarFacts.mass("Rigel"))
    }

    // Radii: the angular diameter in JMDC (tools/make_sky_objects.py chose it) over 2 × the parallax, × 215.03 solar radii per AU.
    // Betelgeuse: 42.28 ± 0.41 mas (limb-darkened, K band, Montargès et al. 2014) and 6.55 ± 0.83 mas: 21.14 / 6.55 × 215.03 = 694,
    // ± hypot(0.41 / 42.28, 0.83 / 6.55) = 13 %. 694 solar radii are 3.23 AU, past Mars's orbit (1.52) and short of Jupiter's (5.20).
    @Test fun sizeIsTheRadiusInSunsWithItsErrorAndTheOrbitItWouldReach() {
        assertEquals("690 times the Sun's radius (± 13 %). In the Sun's place it would reach past Mars's orbit", StarFacts.sizeText("Betelgeuse"))
        assertEquals(694.0, StarFacts.radius("Betelgeuse")!!.rsun, 1.0)
        // Sirius: 6.12 ± 0.10 mas (Hanbury Brown et al. 1967) at 379.21 mas: 1.7 Suns, inside Mercury's orbit, so no orbit is named
        assertEquals("1.7 times the Sun's radius (± 2 %)", StarFacts.sizeText("Sirius"))
        assertEquals("25 times the Sun's radius (± 1 %)", StarFacts.sizeText("Arcturus"))
    }

    @Test fun aGiantWithAPoorDistanceGetsTheRangeItsParallaxAllows() {
        // The Garnet Star (Mu Cephei): 0.55 ± 0.20 mas, 36 %. Its size is only known to within the range 1 / (0.55 ± 0.20) allows.
        val mu = StarFacts.sizeText("Garnet Star")!!
        assertEquals("poorly known, as its distance is: roughly 3,000 to 6,300 times the Sun's radius. " +
            "In the Sun's place it would reach at least past Saturn's orbit", mu)
        // UU Aurigae: 0.38 ± 0.41 mas, an error larger than the parallax, so there is no upper bound
        val uu = StarFacts.sizeText("UU Aurigae")!!
        assertTrue(uu, uu.startsWith("poorly known, as its distance is: at least "))
        assertTrue(StarFacts.radius("UU Aurigae")!!.hiRsun.isInfinite())
    }

    @Test fun starsWithoutAMeasuredDiameterHaveNoSize() {
        assertNull(StarFacts.diameter("Hadar"))
        assertNull(StarFacts.sizeText("Hadar"))
        // Capella's measured disc is the two giants together: its card gives the two radii of Torres et al. 2009 instead
        assertNull(StarFacts.diameter("Capella"))
        assertTrue(StarFacts.sizeText("Capella")!!.startsWith("11.87 ± 0.56 and 8.75 ± 0.32 times the Sun's radius"))
    }

    @Test fun theOrbitReachedIsTheOutermostPlanetInside() {
        assertNull(StarFacts.orbitPassed(50.0))                                 // 0.23 AU, inside Mercury's 0.387
        assertEquals("Mercury's", StarFacts.orbitPassed(100.0))                 // 0.47 AU
        assertEquals("Venus's", StarFacts.orbitPassed(StarFacts.RSUN_PER_AU))   // 1 AU, just short of the Earth's 1.0000026
        assertEquals("Earth's", StarFacts.orbitPassed(300.0))                   // 1.40 AU
        assertEquals("Neptune's", StarFacts.orbitPassed(10_000.0))              // 46.5 AU
        assertEquals(215.032, StarFacts.RSUN_PER_AU, 0.001)
    }

    @Test fun theColourFollowsTheSpectralClass() {
        assertEquals(StarFacts.Colour.RED, StarFacts.colourOf("M1-2Ia-Iab"))
        assertEquals(StarFacts.Colour.RED, StarFacts.colourOf("K5III"))
        assertEquals(StarFacts.Colour.RED, StarFacts.colourOf("C6,3e"))      // a carbon star
        assertEquals(StarFacts.Colour.RED, StarFacts.colourOf("S3.5/2-"))    // an S star
        assertEquals(StarFacts.Colour.YELLOW, StarFacts.colourOf("G2Ib"))
        assertEquals(StarFacts.Colour.YELLOW, StarFacts.colourOf("F0Ia"))
        assertEquals(StarFacts.Colour.BLUE_WHITE, StarFacts.colourOf("A2Ia"))
        assertEquals(StarFacts.Colour.BLUE_WHITE, StarFacts.colourOf("B8Ia"))
        assertEquals(StarFacts.Colour.BLUE_WHITE, StarFacts.colourOf("kA2hA5mA7V"))   // a metallic-line star: its class letter comes after the prefix
        assertEquals(StarFacts.Colour.RED, StarFacts.colourOf("gM3"))
        assertNull(StarFacts.colourOf(""))
        assertNull(StarFacts.colourOf("DA2"))                                // a white dwarf is no giant
    }

    @Test fun theBrightStarsThatAreGiantsAreTheTenMeasuredLarger() {
        val giants = Stars.bright.filter { StarFacts.isGiant(it.name) }.map { it.name }.toSet()
        assertEquals(setOf("Betelgeuse", "Antares", "Deneb", "Wezen", "Atria", "Sadr", "Enif", "Scheat", "Menkar", "Tarazed"), giants)
        for (n in giants) assertNotNull(n, StarFacts.colour(n))
        assertEquals(StarFacts.Colour.BLUE_WHITE, StarFacts.colour("Deneb"))
        assertEquals(StarFacts.Colour.RED, StarFacts.colour("Betelgeuse"))
        assertEquals(StarFacts.Colour.YELLOW, StarFacts.colour("Wezen"))
    }
}
