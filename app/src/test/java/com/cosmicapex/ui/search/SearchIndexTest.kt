package com.cosmicapex.ui.search

import com.cosmicapex.astro.Ctx
import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.panels.Cards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

class SearchIndexTest {
    private fun names(q: String) = SearchIndex.find(q).map { it.name }

    @Test fun caseAccentsAndApostrophesDoNotMatter() {
        assertEquals("bootes", SearchIndex.fold("Boötes"))
        assertEquals("barnards star", SearchIndex.fold("Barnard\u2019s Star"))
        assertEquals("barnards star", SearchIndex.fold("Barnard's Star"))
        assertEquals("m87 first black hole imaged", SearchIndex.fold("M87* (first black hole imaged)"))
        assertEquals(names("BARNARDS"), names("barnard's"))
    }

    @Test fun aNameThatBeginsWithTheQueryComesFirst() {
        assertEquals("Sirius", names("sir").first())
        assertEquals("Jupiter", names("jup").first())
        assertEquals("Moon", names("mo").first())                       // the Moon before the stars and galaxies that begin with "mo"
        assertEquals("Orion Nebula \u00b7 M42", names("orion").first())
    }

    @Test fun aConstellationFindsItsStarsAfterTheNamesThatMatch() {
        val orion = names("orion")
        for (star in listOf("Rigel", "Betelgeuse", "Bellatrix", "Alnilam")) assertTrue(star, star in orion)
        assertTrue(orion.indexOf("Orion Nebula \u00b7 M42") < orion.indexOf("Rigel"))
        assertTrue("Arcturus" in names("bootes"))
    }

    @Test fun everyWordOfTheQueryMustBeginAWord() {
        assertEquals(listOf("Large Magellanic Cloud"), names("large mag"))
        assertTrue(names("magellanic").containsAll(listOf("Large Magellanic Cloud", "Small Magellanic Cloud")))
        assertEquals("Orion Nebula \u00b7 M42", names("m42").first())
        assertTrue(names("xyzzy").isEmpty())
    }

    @Test fun anEmptyQueryFindsNothingAndALongListIsCut() {
        assertTrue(SearchIndex.find("").isEmpty())
        assertTrue(SearchIndex.find("  · ").isEmpty())
        assertEquals(SearchIndex.MAX_RESULTS, SearchIndex.find("a").size)
    }

    /**
     * The app writes two names of one thing with " · " between them ("M31 · Andromeda"). A name that is the whole query comes before the names
     * that only begin with it: "andromeda" finds the Andromeda Galaxy before the vector "Andromeda approaching" and the dwarf galaxies Andromeda I,
     * II and so on, and "m33" the Triangulum Galaxy.
     */
    @Test fun aWholeNameComesBeforeNamesThatBeginWithIt() {
        val andromeda = names("andromeda")
        assertEquals("M31 \u00b7 Andromeda", andromeda.first())
        assertTrue(andromeda.indexOf("Andromeda I") > 0 && andromeda.indexOf("Andromeda approaching") > 0)
        assertEquals("Triangulum Galaxy \u00b7 M33", names("m33").first())
        assertEquals("Sirius", names("sirius").first())
    }

    /**
     * A chosen row turns the Sky view to its card's direction. The angle from the celestial pole is 90° minus the declination at any time, so
     * it checks the direction without the app's own sidereal time: at 59.33° N the pole is due north, 59.33° up, that is (E, N, U) =
     * (0, cos 59.33°, sin 59.33°). Sirius, at declination −16.716° (J2000), is 106.716° from it; the Andromeda Galaxy, at +41.269° (NED),
     * 48.731°. The Sun on 21 December is about 23.43° south of the celestial equator, 113.43° from the pole (it moves less than 0.01° that
     * day). Before, these cards pointed straight up.
     */
    @Test fun aFoundCardPointsAtItsThingInTheSky() {
        val c = Ctx(Instant.parse("2026-12-21T09:00:00Z").toEpochMilli(), 59.33, 18.07)
        val lat = Math.toRadians(59.33)
        fun fromPole(id: String): Double {
            val e = Cards.forId(id, SpeedUnit.KM_S, c)!!.enu(c)!!
            val cos = (e.y * cos(lat) + e.z * sin(lat)) / e.length
            return Math.toDegrees(acos(cos))
        }
        assertEquals(106.716, fromPole("star:Sirius"), 0.05)
        assertEquals(48.731, fromPole("lg:Andromeda"), 0.05)
        assertEquals(113.43, fromPole("sun"), 0.05)
        assertTrue("every found card has a direction", SearchIndex.all.all { e -> Cards.forId(e.id, SpeedUnit.KM_S, c)!!.enu(c) != null })
    }

    @Test fun everyEntryIsThereOnceAndOpensACard() {
        val all = SearchIndex.all
        assertEquals(all.size, all.map { it.id }.toSet().size)
        val c = Ctx(Instant.parse("2026-12-23T12:00:00Z").toEpochMilli(), 59.33, 18.07)
        for (e in all) assertNotNull(e.id, Cards.forId(e.id, SpeedUnit.KM_S, c))
    }

    /** A letter word followed by a number is one word, so a catalogue name is found with or without its space. */
    @Test fun aCatalogueNameIsTheSameWithOrWithoutItsSpace() {
        assertEquals("ngc2632", SearchIndex.fold("NGC 2632"))
        assertEquals("ngc2451a", SearchIndex.fold("NGC 2451A"))
        assertEquals("h and persei ngc869 ngc884", SearchIndex.fold("h and \u03c7 Persei \u00b7 NGC 869 & NGC 884"))
        assertEquals("3c 273", SearchIndex.fold("3C 273"))             // a number first: as before
        assertEquals("47 tucanae cluster", SearchIndex.fold("47 Tucanae Cluster"))
    }

    /** A star cluster is found by its other names from SIMBAD and by its catalogue names. */
    @Test fun aStarClusterIsFoundByItsOtherNames() {
        for (q in listOf("beehive", "praesepe", "m44", "m 44", "ngc 2632", "ngc2632")) assertEquals(q, "Praesepe \u00b7 M44", names(q).first())
        assertEquals("Omega Centauri Cluster \u00b7 NGC 5139", names("omega centauri").first())
        assertEquals("Globular cluster", SearchIndex.find("omega centauri").first().what)
        for (q in listOf("platais9", "platais 9")) assertEquals(q, "Platais 9", names(q).first())
        assertEquals("ASCC 79", names("ascc79").first())
        assertEquals("h and \u03c7 Persei \u00b7 NGC 869 & NGC 884", names("chi persei").first())
        assertEquals("Pleiades \u00b7 M45", names("melotte 22").first())
        assertEquals("Lagoon Nebula \u00b7 M8", names("m8").first())
    }

    @Test fun theGiantsAreFoundAndSaidToBeGiants() {
        val garnet = SearchIndex.find("garnet").first()
        assertEquals("Garnet Star", garnet.name)
        assertEquals("star:Garnet Star", garnet.id)
        assertTrue(garnet.what, garnet.what.startsWith("Giant star in Cepheus"))
        assertTrue(names("giant").containsAll(listOf("Betelgeuse", "Antares")))
        // the list stops at 40 rows; with a constellation the giants in it all come, the bright ones among them
        val cygnus = com.cosmicapex.astro.Stars.all.filter { it.constellation == "Cygnus" && com.cosmicapex.astro.StarFacts.isGiant(it.name) }.map { it.name }
        assertEquals(cygnus.toSet(), names("giant cygnus").toSet())
        assertTrue(names("giant cygnus").containsAll(listOf("Deneb", "Sadr")))
        assertTrue(SearchIndex.find("vega").first().what.startsWith("Star in Lyra"))
        assertNotNull(Cards.forId("star:Rasalgethi", SpeedUnit.KM_S, Ctx(1_797_000_000_000L, 57.7, 11.9)))
    }
}
