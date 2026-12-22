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
        // 1000/parallax pc × 3.2615638 ly/pc; the values are the Hipparcos (1997) parallaxes, which agree with the literature to about 1%.
        assertEquals(8.60, StarFacts.parallax("Sirius")!!.distanceLy, 0.01)
        assertEquals(36.7, StarFacts.parallax("Arcturus")!!.distanceLy, 0.1)
        assertEquals(25.3, StarFacts.parallax("Vega")!!.distanceLy, 0.1)
        assertEquals(4.39, StarFacts.parallax("Rigil Kent")!!.distanceLy, 0.01)
        assertEquals(11.4, StarFacts.parallax("Procyon")!!.distanceLy, 0.1)
    }

    @Test fun distanceIsRoundedToTheSizeOfItsError() {
        assertEquals("8.60 ± 0.04 light-years", StarFacts.distanceText(StarFacts.parallax("Sirius")!!))
        assertEquals("36.7 ± 0.3 light-years", StarFacts.distanceText(StarFacts.parallax("Arcturus")!!))
    }

    @Test fun poorlyMeasuredStarsAreSaidToBePoorlyKnown() {
        // Deneb: 1.01 ± 0.57 mas. A single number would pretend to know more than the parallax does.
        val deneb = StarFacts.distanceText(StarFacts.parallax("Deneb")!!)
        assertTrue(deneb, deneb.startsWith("poorly known"))
        assertTrue(deneb, "light-years" in deneb)
        // Betelgeuse: 7.63 ± 1.64 mas, 21 %: given, but marked
        assertTrue(StarFacts.distanceText(StarFacts.parallax("Betelgeuse")!!).endsWith("(uncertain)"))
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
