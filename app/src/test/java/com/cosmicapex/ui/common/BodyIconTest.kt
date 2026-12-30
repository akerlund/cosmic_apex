package com.cosmicapex.ui.common

import com.cosmicapex.R
import com.cosmicapex.astro.Kind
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.SpaceCatalog
import com.cosmicapex.astro.SpaceKind
import com.cosmicapex.ui.sky.SkyLandmarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Which body gets which picture in Sky and Space, the sizes, and that every picture is a drawable made from its SVG. */
class BodyIconTest {

    @Test fun everyPlanetAndEarthHasItsOwnPicture() {
        val all = Planets.all + Planets.earth
        val icons = all.map { BodyIcon.forPlanet(it.id) }
        assertTrue("$icons", icons.none { it == null })
        assertEquals("one picture each", all.size, icons.toSet().size)
        assertEquals(BodyIcon.SATURN, BodyIcon.forPlanet("saturn"))
        assertNull(BodyIcon.forPlanet("pluto"))
    }

    @Test fun theDeepSkyLandmarksHavePicturesAndTheMarksKeepTheirs() {
        val pictured = setOf(Kind.GALAXY, Kind.NEBULA, Kind.CLUSTER, Kind.GLOBULAR, Kind.REGION, Kind.BLACK_HOLE)
        for (lm in Landmarks.all) {
            val icon = BodyIcon.forLandmark(lm.id, lm.kind)
            when {
                lm.kind in pictured -> assertTrue("${lm.id} has no picture", icon != null)
                lm.kind == Kind.POLE || lm.kind == Kind.STAR || lm.kind == Kind.MOON -> assertNull(lm.id, icon)
            }
        }
        assertEquals(BodyIcon.IRREGULAR_GALAXY, BodyIcon.forLandmark("lmc", Kind.GALAXY))
        assertEquals(BodyIcon.IRREGULAR_GALAXY, BodyIcon.forLandmark("smc", Kind.GALAXY))
        assertEquals(BodyIcon.SPIRAL_GALAXY, BodyIcon.forLandmark("m33", Kind.GALAXY))
        assertEquals(BodyIcon.STAR_CLUSTER, BodyIcon.forLandmark("m45", Kind.CLUSTER))
        assertEquals(BodyIcon.NEBULA, BodyIcon.forLandmark("m42", Kind.NEBULA))
        assertEquals(BodyIcon.GLOBULAR_CLUSTER, BodyIcon.forLandmark("ngc5139", Kind.GLOBULAR))
        assertEquals(BodyIcon.GALAXY_CLUSTER, BodyIcon.forLandmark("virgo", Kind.REGION))
        assertEquals(BodyIcon.BLACK_HOLE, BodyIcon.forLandmark("m87bh", Kind.BLACK_HOLE))
    }

    @Test fun ofTheSingleObjectsOnlyTheQuasarAndTheXRayBinaryHavePictures() {
        val objects = Landmarks.all.filter { it.kind == Kind.OBJECT }.associate { it.id to BodyIcon.forLandmark(it.id, it.kind) }
        assertEquals(BodyIcon.QUASAR, objects["3c273"])
        assertEquals(BodyIcon.XRAY_BINARY, objects["cygx1"])
        assertEquals("the probes keep their marks", objects.keys - setOf("3c273", "cygx1"), objects.filterValues { it == null }.keys)
    }

    @Test fun inSpaceTheStructuresAndTheFourLargeGalaxiesHavePictures() {
        for (b in SpaceCatalog.structures) assertTrue("${b.id} has no picture", BodyIcon.forSpace(b.kind, b.id) != null)
        assertEquals(BodyIcon.QUASAR, BodyIcon.forSpace(SpaceKind.QUASAR, "3c273"))
        assertEquals(BodyIcon.BLACK_HOLE, BodyIcon.forSpace(SpaceKind.BLACK_HOLE, "m87bh"))
        val group = SpaceCatalog.localGroup.filter { BodyIcon.forSpace(it.kind, it.id) != null }.map { it.id }.toSet()
        assertEquals(setOf("lg:Andromeda", "lg:Triangulum", "lg:LMC", "lg:SMC"), group)
        assertNull(BodyIcon.forSpace(SpaceKind.NEARBY, "ng:anything"))
    }

    @Test fun aPlanetIsAbout14DpLargerWhenBrightAndGrowsWithTheZoomWithinItsLimits() {
        assertEquals(14f * 1f, BodyIcon.skyPlanetDp(0.5, 1f), 1e-4f)
        assertTrue(BodyIcon.skyPlanetDp(-4.0, 1f) > BodyIcon.skyPlanetDp(0.7, 1f))
        assertTrue(BodyIcon.skyPlanetDp(0.7, 1f) > BodyIcon.skyPlanetDp(7.8, 1f))
        assertEquals("the faintest is 0.85 of it", 14f * 0.85f, BodyIcon.skyPlanetDp(7.8, 1f), 1e-4f)
        assertEquals(BodyIcon.SKY_PLANET_MIN_DP, BodyIcon.skyPlanetDp(7.8, 0.5f), 1e-4f)
        assertEquals(BodyIcon.SKY_PLANET_MAX_DP, BodyIcon.skyPlanetDp(-4.0, 3f), 1e-4f)
        assertTrue(BodyIcon.skyPlanetDp(0.5, 1.4f) > BodyIcon.skyPlanetDp(0.5, 1f))
        assertEquals(28f, BodyIcon.skyDeepDp(18f, 28f, 2f), 0f)
    }

    @Test fun theBitmapsAreLargeEnoughForTheWidestPicture() {
        val widestScale = BodyIcon.entries.maxOf { it.scale }
        assertTrue(BodyIcon.LARGEST_DP >= BodyIcon.SKY_PLANET_MAX_DP * widestScale)
        for (d in listOf(BodyIcon.SPACE_PLANET_DP * widestScale, BodyIcon.SPACE_EARTH_DP, BodyIcon.SPACE_GALAXY_DP, BodyIcon.SPACE_GIANT_DP, BodyIcon.SPACE_DEEP_DP,
                         BodyIcon.SPACE_BLACK_HOLE_DP, BodyIcon.SPACE_CLUSTER_DP,
                         SkyLandmarks.DEEP_MAX_DP, SkyLandmarks.REGION_MAX_DP, SkyLandmarks.BLACK_HOLE_MAX_DP)) assertTrue("$d", d <= BodyIcon.LARGEST_DP)
    }

    /** Each picture is `ic_body_<name>`, made by tools/svg_to_vector.py from `assets/brand/icons/body/<name>.svg`. */
    @Test fun everyPictureIsTheDrawableMadeFromItsSvg() {
        for (icon in BodyIcon.entries) {
            val snake = icon.name.lowercase()
            val field = R.drawable::class.java.getField("ic_body_$snake").getInt(null)
            assertEquals(icon.name, field, icon.res)
            val xml = File("src/main/res/drawable/ic_body_$snake.xml")
            val svg = File("../assets/brand/icons/body/${snake.replace('_', '-')}.svg")
            assertTrue("$svg", svg.isFile)
            assertTrue("$xml is not made from $svg", xml.readText().contains("Made from assets/brand/icons/body/${svg.name} by tools/svg_to_vector.py"))
        }
        val drawables = File("src/main/res/drawable").list()!!.filter { it.startsWith("ic_body_") }.toSet()
        assertEquals(BodyIcon.entries.map { "ic_body_${it.name.lowercase()}.xml" }.toSet(), drawables)
    }

    @Test fun aGiantIsDrawnInTheColourOfItsClassAndSizedByItsBrightness() {
        assertEquals(BodyIcon.RED_GIANT, BodyIcon.forGiant(com.cosmicapex.astro.StarFacts.Colour.RED))
        assertEquals(BodyIcon.YELLOW_GIANT, BodyIcon.forGiant(com.cosmicapex.astro.StarFacts.Colour.YELLOW))
        assertEquals(BodyIcon.BLUE_GIANT, BodyIcon.forGiant(com.cosmicapex.astro.StarFacts.Colour.BLUE_WHITE))
        assertTrue(BodyIcon.skyGiantDp(0.4, 1f) > BodyIcon.skyGiantDp(5.9, 1f))
        assertEquals(BodyIcon.SKY_GIANT_MIN_DP, BodyIcon.skyGiantDp(6.0, 0.3f), 1e-4f)
        assertEquals(BodyIcon.SKY_GIANT_MAX_DP, BodyIcon.skyGiantDp(0.0, 3f), 1e-4f)
        assertTrue(BodyIcon.skyGiantDp(3.0, 1.4f) > BodyIcon.skyGiantDp(3.0, 1f))
        assertTrue(BodyIcon.LARGEST_DP >= BodyIcon.SKY_GIANT_MAX_DP)
    }
}
