package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * The naked-eye star clusters and nebulae ([DeepSky]), made from the lists that tools/make_sky_objects.py writes. The known values are
 * those of the catalogues: Praesepe in Hunt & Reffert 2024 (dist50 183.5 pc, 183.1 to 183.9 with Gaia's systematic, r50J 1.23252°,
 * r50Jpc 3.9478, NJ 1,224, log age 8.305 to 8.793) and Kharchenko et al. 2009 (V 3.60); ω Centauri in Harris (V_t 3.68, r_h 5.00′) and
 * Baumgardt's database (5.43 ± 0.05 kpc).
 */
class DeepSkyTest {
    private val ctx = Ctx(Instant.parse("2026-12-30T22:00:00Z").toEpochMilli(), 59.33, 18.07)
    private fun card(id: String) = Landmarks.byId.getValue(id).facts(ctx).toMap()

    @Test fun theNumbersAreWrittenAsTheCardsWantThem() {
        assertEquals("598 light-years", DeepSky.lightYears(598.4))
        assertEquals("7,430 light-years", DeepSky.lightYears(7434.9))
        assertEquals("1.23°", DeepSky.angle(1.23252))
        assertEquals("4.5′", DeepSky.angle(0.07454))
        assertEquals("200 million", DeepSky.years(8.305))
        assertEquals("4.1 million", DeepSky.years(6.618))         // 4.15 million: two digits, so the decimal stays
        assertEquals("62 million", DeepSky.years(7.792))
        assertEquals("1.5 billion", DeepSky.years(9.18))
    }

    /** The catalogue's ages stop at log t = 6.4: below 6.5 at the 16th percentile only the upper end is said. */
    @Test fun aYoungClusterIsOnlySaidToBeYoungerThanItsUpperAge() {
        assertTrue(DeepSky.ageText(6.416, 6.618).startsWith("younger than about 4.1 million years"))
        assertEquals("between 200 million and 620 million years (16th to 84th percentile)", DeepSky.ageText(8.305, 8.793))
        assertTrue(card("ic1396").getValue("Age").startsWith("younger than about"))
    }

    @Test fun praesepesCardHasTheCataloguesNumbers() {
        val lm = Landmarks.byId.getValue("m44")
        assertEquals("Praesepe \u00b7 M44", lm.name)
        assertEquals(Kind.CLUSTER, lm.kind)
        assertEquals(3.60, lm.vmag!!, 1e-9)
        assertEquals(2 * 1.23252, lm.sizeDeg, 1e-9)
        assertTrue(lm.aliases.containsAll(listOf("NGC 2632", "Beehive")))
        assertEquals("598 light-years", lm.big(ctx))
        val c = card("m44")
        assertEquals("Open star cluster: 1,224 stars bound to it (Gaia DR3)", c["Type"])
        assertTrue(c["Brightness"], c.getValue("Brightness").startsWith("magnitude 3.6 for the whole cluster (Kharchenko et al. 2009"))
        assertEquals("half of those stars lie within 1.23° of its densest point (13 light-years); the dashed ring is 2.47° across", c["Size on the sky"])
        // the parallax's error is smaller than the cluster: the card says so
        assertTrue(c["Uncertainty"], c.getValue("Uncertainty").startsWith("distance between 597 and 600 light-years"))
        assertTrue(c["Uncertainty"], c.getValue("Uncertainty").contains("the cluster itself is deeper: half of its stars lie within 13 light-years"))
        assertEquals("between 200 million and 620 million years (16th to 84th percentile)", c["Age"])
        assertTrue(c["Source"], c.getValue("Source").contains("Hunt & Reffert 2024") && c.getValue("Source").contains("NGC 2632 there"))
    }

    /** The Hyades, which Kharchenko lacks: their light summed from Perryman et al. 1998's members, and Aldebaran said not to be one. */
    @Test fun theHyadesHaveTheirOwnBrightnessAndAldebaranIsNotAMember() {
        val lm = Landmarks.byId.getValue("melotte25")
        assertEquals("Hyades \u00b7 Melotte 25", lm.name)
        assertEquals(0.66, lm.vmag!!, 1e-9)
        assertEquals(9.88, lm.sizeDeg, 0.01)
        val c = card("melotte25")
        assertTrue(c["Brightness"], c.getValue("Brightness").startsWith("magnitude 0.66 for the whole cluster: its members within 10 pc"))
        assertTrue(c["Aldebaran"], c.getValue("Aldebaran").startsWith("the bright star in front of it is not a member: it is 6"))
        assertTrue(c["Source"], c.getValue("Source").contains("Perryman et al. 1998"))
    }

    @Test fun omegaCentaurisCardHasHarrisAndBaumgardt() {
        val lm = Landmarks.byId.getValue("ngc5139")
        assertEquals("Omega Centauri Cluster \u00b7 NGC 5139", lm.name)
        assertEquals(Kind.GLOBULAR, lm.kind)
        assertEquals(2 * 5.00 / 60, lm.sizeDeg, 1e-9)
        val c = card("ngc5139")
        assertEquals("Globular cluster", c["Type"])
        assertEquals("magnitude 3.7 for the whole cluster", c["Brightness"])
        // 5.43 kpc × tan(5.00′) = 25.8 light-years; 0.05 kpc = 163 light-years
        assertEquals("half of its light lies within 5.0′ of its centre (26 light-years)", c["Size on the sky"])
        assertEquals("distance ±163 light-years", c["Uncertainty"])
        assertTrue(c["Source"], c.getValue("Source").contains("Harris") && c.getValue("Source").contains("Baumgardt"))
    }

    @Test fun theNebulaeListTheirClustersWhichHaveNoMarkersOfTheirOwn() {
        val lagoon = card("m8").getValue("Clusters in it")
        assertTrue(lagoon, lagoon.startsWith("NGC 6530, UBC 338 ("))
        val carina = Landmarks.byId.getValue("ngc3372")
        assertEquals("Carina Nebula \u00b7 NGC 3372", carina.name)
        assertEquals(4.94, carina.vmag!!, 1e-9)
        assertTrue(card("ngc3372").getValue("Clusters in it").startsWith("Trumpler 16, Trumpler 14, Gulliver 52, Trumpler 15, Collinder 228,"))
        assertEquals(10, SkyObjectsData.NEBULAE.first { it.id == "ngc3372" }.clusters.size)
        for (id in listOf("ngc6530", "trumpler16", "trumpler14", "collinder228")) assertNull(id, Landmarks.byId[id])
    }

    /** The decisions by hand: the Pleiades are written in Landmarks.kt, NGC 1746 is not an object in SIMBAD, the Double Cluster is one. */
    @Test fun theClustersLeftOutOrMergedAreNotThere() {
        for (id in listOf("melotte22", "ngc1746", "ngc884", "collinder70", "collinder97")) assertNull(id, Landmarks.byId[id])
        assertEquals("h and \u03c7 Persei \u00b7 NGC 869 & NGC 884", Landmarks.byId.getValue("ngc869").name)
        assertEquals(1, Landmarks.all.count { it.name.startsWith("Pleiades") })
    }

    @Test fun thePleiadesHaveTheRingOfTheOtherClusters() {
        val m45 = Landmarks.byId.getValue("m45")
        assertEquals(2 * SkyObjectsData.PLEIADES_R50J_DEG, m45.sizeDeg, 1e-12)
        assertEquals(3.07, m45.sizeDeg, 0.005)
        assertNull("drawn at any zoom, as before", m45.vmag)
        val size = m45.facts(ctx).toMap().getValue("Size on the sky")
        assertTrue(size, size.startsWith("half of the 1,639 stars bound to it lie within 1.54° of its densest point; the dashed ring is 3.07° across"))
        assertTrue(m45.aliases.contains("Melotte 22"))
    }

    @Test fun everyClusterAndNebulaHasAMagnitudeWithinTheLimitAndItsNames() {
        assertEquals(86, SkyObjectsData.OPEN_CLUSTERS.size)
        assertEquals(8, SkyObjectsData.GLOBULARS.size)
        assertEquals(2, SkyObjectsData.NEBULAE.size)
        assertEquals(96, DeepSky.landmarks.size)
        for (lm in DeepSky.landmarks) {
            val v = lm.vmag
            assertNotNull(lm.id, v)
            assertTrue("${lm.id} $v", v!! <= 6.0)
            assertTrue(lm.id, lm.kind == Kind.CLUSTER || lm.kind == Kind.GLOBULAR || lm.kind == Kind.NEBULA)
            assertTrue(lm.id, lm in Landmarks.all)
            assertFalse(lm.id, lm.aliases.any { it.isBlank() })
            assertTrue(lm.id, lm.facts(ctx).toMap().getValue("Source").contains("SIMBAD"))
        }
        val titles = Landmarks.all.map { it.name }
        assertEquals("every title once", titles.size, titles.toSet().size)
        assertEquals(1, SkyObjectsData.OPEN_CLUSTERS.count { it.hyades })
    }
}
