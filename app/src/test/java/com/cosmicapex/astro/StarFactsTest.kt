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
        // none of the 103 stars is poorly known with the better reduction
        assertTrue(Stars.all.none { StarFacts.parallax(it.name)!!.relativeError > 0.3 })
    }

    @Test fun eachStarHasTheMorePreciseReduction() {
        assertEquals(StarFacts.Reduction.VAN_LEEUWEN_2007, StarFacts.parallax("Deneb")!!.reduction)
        assertEquals(2.31, StarFacts.parallax("Deneb")!!.mas, 1e-9)
        assertEquals(StarFacts.Reduction.ESA_1997, StarFacts.parallax("Rigil Kent")!!.reduction)
        assertEquals(742.12, StarFacts.parallax("Rigil Kent")!!.mas, 1e-9)
        assertEquals(13, Stars.all.count { StarFacts.parallax(it.name)!!.reduction == StarFacts.Reduction.ESA_1997 })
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
}
