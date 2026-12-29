package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The giants and diameters that tools/make_sky_objects.py wrote, and how the star lists use them. */
class SkyObjectsDataTest {
    private val giants = SkyObjectsData.GIANTS

    @Test fun theBrightStarsAndTheGiantsMakeTheList() {
        assertEquals(103, Stars.bright.size)
        assertEquals(74, giants.size)
        assertEquals(Stars.bright.size + giants.size, Stars.all.size)
        assertEquals(Stars.all.size, Stars.all.map { it.name }.toSet().size)        // no name twice
        // no giant is a bright star again under another name
        val brightHip = Stars.bright.map { StarFacts.parallax(it.name)!!.hip }.toSet()
        assertTrue(giants.none { it.hip in brightHip })
        assertEquals(giants.size, giants.map { it.hip }.toSet().size)
    }

    @Test fun everyGiantIsNakedEyeAtLeastAHundredSunsAndHasAColour() {
        for (g in giants) {
            assertTrue(g.name, g.vmag <= 6.0)
            assertTrue(g.name, StarFacts.isGiant(g.name))
            assertTrue(g.name, StarFacts.radius(g.name)!!.rsun >= StarFacts.GIANT_RSUN)
            assertNotNull(g.name, StarFacts.spectralType(g.name))
            assertNotNull(g.name, StarFacts.colour(g.name))
            assertNotNull(g.name, StarFacts.sizeText(g.name))
            assertTrue(g.name, g.plxMas > 0 && g.errMas > 0)
            assertTrue(g.name, g.raDeg in 0.0..360.0 && g.decDeg in -90.0..90.0)
        }
    }

    @Test fun everyGiantHasANameAndItsConstellation() {
        // an IAU name, a Bayer or Flamsteed designation written out, a variable star's name, or at least the HR number
        for (g in giants) {
            assertTrue(g.name, g.name.isNotBlank() && g.name == g.name.trim() && "  " !in g.name)
            assertFalse(g.name, Regex("""^V0\d""").containsMatchIn(g.name))       // V509 Cassiopeiae, not V0509
            assertTrue(g.name, g.constellation.isNotBlank() && g.constellation.first().isUpperCase())
        }
        val names = giants.associateBy { it.name }
        assertEquals("Cepheus", names.getValue("Garnet Star").constellation)
        assertEquals("Hercules", names.getValue("Rasalgethi").constellation)
        assertEquals("Dorado", names.getValue("R Doradus").constellation)
        assertEquals("Taurus", names.getValue("119 Tauri").constellation)
        assertEquals("Cassiopeia", names.getValue("Rho Cassiopeiae").constellation)
        assertTrue(names.containsKey("La Superba"))
    }

    @Test fun diametersAreMeasuredWithAnErrorAndPlausible() {
        assertTrue(SkyObjectsData.DIAMETERS.size >= 100)
        for ((hip, d) in SkyObjectsData.DIAMETERS) {
            assertTrue("$hip", d.mas > 0 && d.errMas > 0 && d.errMas < d.mas)
            assertTrue("$hip: ${d.method}", d.method in setOf("optical interferometry", "lunar occultation", "intensity interferometry"))
            d.band?.let { assertTrue("$hip: $it", it.matches(Regex("the [UBVRIJHK] band"))) }        // no mid-infrared dust shells
            d.bibcode?.let { assertEquals("$hip: $it", 19, it.length) }
        }
        val betelgeuse = StarFacts.diameter("Betelgeuse")!!
        assertEquals(42.28, betelgeuse.mas, 1e-9)
        assertEquals(0.41, betelgeuse.errMas, 1e-9)
        assertTrue(betelgeuse.limbDarkened)
        assertEquals("the K band", betelgeuse.band)
        assertEquals("2014A&A...572A..17M", betelgeuse.bibcode)
    }

    @Test fun aLimbDarkenedValueThatIsNotADiameterIsNotUsed() {
        // JMDC's rows from van Belle et al. 2009 carry the conversion factor (about 1.02) in the limb-darkened column. Aldebaran's
        // 1991 row (uniform 19.689 mas, "limb-darkened" 12.21) is such a mix-up; the diameter used is a plausible one, near 20 mas.
        val aldebaran = StarFacts.diameter("Aldebaran")!!
        assertEquals(20.2, aldebaran.mas, 1.0)
        assertFalse(aldebaran.bibcode == "1991AJ....101.2207M" && aldebaran.mas < 13)
    }

    @Test fun theSpectralTypesAreForStarsOfTheApp() {
        val hips = (Stars.bright.map { StarFacts.parallax(it.name)!!.hip } + giants.map { it.hip }).toSet()
        assertTrue(SkyObjectsData.SPECTRAL_TYPES.keys.all { it in hips })
        assertEquals("M1-2Ia-Iab", StarFacts.spectralType("Betelgeuse"))
        assertNull(StarFacts.spectralType("No such star"))
    }

    @Test fun theNearestStarForACardIsABrightOne() {
        // the cards say where a body is by the nearest bright star, one a reader can find: a giant beside it is not used
        val garnet = Stars.giants.single { it.name == "Garnet Star" }
        val (star, _) = Stars.nearest(garnet.dir)
        assertTrue(star.name, Stars.bright.contains(star))
        assertEquals(giants.map { it.name }, Stars.giants.map { it.name })
    }
}
