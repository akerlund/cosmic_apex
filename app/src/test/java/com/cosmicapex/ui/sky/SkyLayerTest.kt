package com.cosmicapex.ui.sky

import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Kind
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Stars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which layer of the Sky view a thing is in ([SkyLayer]), for the search, the pinned box, the crosshair and the guide. */
class SkyLayerTest {
    @Test fun everyKindOfLandmarkIsInOneLayerExceptTheMoon() {
        for (k in Kind.entries) {
            val l = SkyLayer.of(k)
            if (k == Kind.MOON) assertNull(l) else assertTrue(k.name, l != null)
        }
        assertEquals(SkyLayer.STARS, SkyLayer.of(Kind.STAR))
        assertEquals(SkyLayer.GRID, SkyLayer.of(Kind.POLE))
        for (k in listOf(Kind.GALAXY, Kind.NEBULA, Kind.CLUSTER, Kind.GLOBULAR, Kind.REGION, Kind.OBJECT, Kind.BLACK_HOLE)) assertEquals(k.name, SkyLayer.DEEP_SKY, SkyLayer.of(k))
    }

    @Test fun theIdsOfTheSearchHaveTheLayerThatDrawsThem() {
        assertEquals(SkyLayer.MILKY_WAY, SkyLayer.ofId("sgra"))            // no marker of its own: its glow is the galactic centre
        assertEquals(SkyLayer.DEEP_SKY, SkyLayer.ofId("m87bh"))
        assertEquals(SkyLayer.DEEP_SKY, SkyLayer.ofId("lg:Andromeda"))     // the picture
        assertEquals(SkyLayer.DEEP_SKY, SkyLayer.ofId("m42"))
        assertEquals(SkyLayer.DEEP_SKY, SkyLayer.ofId("v1"))               // Voyager 1, a marker among the objects
        assertEquals(SkyLayer.STARS, SkyLayer.ofId("star:Vega"))
        assertEquals(SkyLayer.STARS, SkyLayer.ofId("barnard"))
        assertEquals(SkyLayer.PLANETS, SkyLayer.ofId("planet:mars"))
        assertEquals(SkyLayer.GRID, SkyLayer.ofId("ngp"))
        assertEquals(SkyLayer.GRID, SkyLayer.ofId("sep"))
    }

    @Test fun whatIsAlwaysShownOrOnlyInSpaceHasNoLayer() {
        assertNull(SkyLayer.ofId("m31"))           // the motion, chosen under Vectors
        assertNull(SkyLayer.ofId("sun"))
        assertNull(SkyLayer.ofId("moon"))
        assertNull(SkyLayer.ofId("lg:Triangulum"))  // a galaxy of the Space view
        assertNull(SkyLayer.ofId("cmb"))
        assertNull(SkyLayer.ofId("no such thing"))
    }

    @Test fun eachSearchableLandmarkWithAMarkerHasALayer() {
        for (lm in Landmarks.all) {
            val l = SkyLayer.ofId(lm.id)
            if (lm.kind == Kind.MOON) assertNull(lm.id, l) else assertTrue(lm.id, l != null)
        }
    }

    @Test fun whatTheCrosshairOrATapTakesHasTheSameLayerAsItsId() {
        assertEquals(SkyLayer.STARS, SkyLayer.ofRef(Stars.all.first()))
        assertEquals(SkyLayer.PLANETS, SkyLayer.ofRef(Planets.all.first()))
        assertEquals(SkyLayer.DEEP_SKY, SkyLayer.ofRef(AimFacts.ANDROMEDA))
        assertEquals(SkyLayer.MILKY_WAY, SkyLayer.ofRef(Landmarks.byId.getValue("sgra")))
        assertEquals(SkyLayer.GRID, SkyLayer.ofRef(Landmarks.byId.getValue("ngp")))
        assertNull(SkyLayer.ofRef(AimFacts.MOON))
        assertNull(SkyLayer.ofRef(null))
    }

    @Test fun theLayersStartShownAndAreSetOneByOne() {
        val l = SkyLayers()
        for (x in SkyLayer.entries) assertTrue(l[x])
        l[SkyLayer.GRID] = false
        assertFalse(l[SkyLayer.GRID])
        for (x in SkyLayer.entries) if (x != SkyLayer.GRID) assertTrue(x.name, l[x])
    }

    @Test fun theKeysAreUnique() {
        assertEquals(SkyLayer.entries.size, SkyLayer.entries.map { it.key }.toSet().size)
    }
}
