package com.cosmicapex.ui.space

import com.cosmicapex.astro.SpaceScene
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Stars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

class SpaceLodTest {
    private val logs = (-6..10).flatMap { listOf(it.toDouble(), it + 0.25, it + 0.5, it + 0.75) }
    private val layers = mapOf<String, (Double) -> Double>(
        "solar" to SpaceLod::solarSystem, "stars" to SpaceLod::stars, "milkyWay" to SpaceLod::milkyWay,
        "localGroup" to SpaceLod::localGroup, "nearby" to SpaceLod::nearbyGalaxies, "field" to SpaceLod::galaxyField, "structures" to SpaceLod::structures,
        "starNames" to SpaceLod::starNames, "sun" to SpaceLod::sun,
    )

    @Test fun everyLayerStaysBetweenZeroAndOne() {
        for ((n, f) in layers) for (l in logs) assertTrue("$n at $l", f(l) in 0.0..1.0)
    }

    @Test fun theRightLayersAreOnAtTheRightScales() {
        assertEquals(1.0, SpaceLod.solarSystem(log10(SpaceUnits.au(5.0))), 1e-9)
        assertEquals(0.0, SpaceLod.solarSystem(0.0), 1e-9)
        assertEquals(1.0, SpaceLod.stars(1.5), 1e-9)                       // 30 light-years
        assertEquals(1.0, SpaceLod.milkyWay(5.0), 1e-9)
        assertEquals(1.0, SpaceLod.localGroup(6.0), 1e-9)
        assertEquals(0.0, SpaceLod.galaxyField(5.0), 1e-9)
        assertEquals(1.0, SpaceLod.galaxyField(8.5), 1e-9)
        assertEquals(1.0, SpaceLod.structures(9.0), 1e-9)
    }

    @Test fun layersFadeInAndOutWithoutJumps() {
        for ((n, f) in layers) {
            var prev = f(-6.0)
            var l = -6.0
            while (l < 10.0) { l += 0.01; val v = f(l); assertTrue("$n jumps at $l", Math.abs(v - prev) < 0.06); prev = v }
        }
    }

    @Test fun theStarsAreNamedAmongTheStarsButNotFromTheGalaxyStopOutwards() {
        val stop = SpaceStops.all.associate { it.label to it.logDist }
        assertEquals(1.0, SpaceLod.starNames(stop.getValue("Planets")), 1e-9)
        assertEquals(1.0, SpaceLod.starNames(stop.getValue("Stars")), 1e-9)
        for (s in listOf("Galaxy", "Group", "Virgo", "Cosmos")) assertEquals(s, 0.0, SpaceLod.starNames(stop.getValue(s)), 1e-9)
        // the stars themselves are still drawn at the Galaxy stop (faintly), only their names are gone
        assertTrue(SpaceLod.stars(stop.getValue("Galaxy")) > 0.1)
    }

    @Test fun theSunIsThereOutToTheGalaxyStopAndOutlastsTheSolarSystem() {
        val stop = SpaceStops.all.associate { it.label to it.logDist }
        // among the stars and at the Galaxy stop the arrows and the Sun's path start at the Sun, so it must be drawn there
        for (s in listOf("Earth", "Planets", "Stars", "Galaxy")) assertEquals(s, 1.0, SpaceLod.sun(stop.getValue(s)), 1e-9)
        for (s in listOf("Group", "Virgo", "Cosmos")) assertEquals(s, 0.0, SpaceLod.sun(stop.getValue(s)), 1e-9)
        assertEquals(0.0, SpaceLod.solarSystem(stop.getValue("Stars")), 1e-9)   // the planets are gone there, the Sun is not
        for (l in logs) assertTrue("at $l", SpaceLod.sun(l) >= SpaceLod.solarSystem(l))
    }

    @Test fun everyNamedStarIsCloserThanTheDistanceWhereTheNamesStartToFade() {
        // the names are labelled only for stars brighter than magnitude 1 (SpaceView.drawStars); each of them must still be apart from the Sun
        // on the screen while its name is fully shown, so none may be further than the 3,000 light-years where the names begin to fade
        val named = Stars.all.filter { it.mag < 1.0 }.mapNotNull { SpaceScene.star(it)?.length }
        assertTrue(named.size >= 15)
        assertTrue("furthest named star at ${named.max()} ly", named.max() < 3e3)
        assertEquals(1.0, SpaceLod.starNames(log10(3e3)), 1e-9)
    }

    @Test fun theRampIsMonotone() {
        var prev = 0.0
        for (i in 0..100) { val v = SpaceLod.ramp(i / 100.0, 0.2, 0.7); assertTrue(v >= prev); prev = v }
    }

    /** Near a planet the AU rings go below a screen of 0.1 AU, and the planets' orbits below 50,000 km. */
    @Test fun ringsAndOrbitsGoNearAPlanet() {
        fun forSpan(ly: Double) = log10(ly / SpaceCamera.SPAN_PER_DISTANCE)
        assertEquals(1.0, SpaceLod.auRings(forSpan(SpaceUnits.au(0.1))), 1e-9)
        assertEquals(0.0, SpaceLod.auRings(forSpan(SpaceUnits.au(0.05))), 1e-9)
        assertEquals(0.0, SpaceLod.auRings(SpaceStops.all.first().logDist), 1e-9)            // gone at the Earth level
        assertEquals(1.0, SpaceLod.planetOrbits(SpaceStops.all.first().logDist), 1e-9)       // the Earth's orbit stays there
        assertEquals(1.0, SpaceLod.planetOrbits(forSpan(SpaceUnits.km(50_000.0))), 1e-9)
        assertEquals(0.0, SpaceLod.planetOrbits(SpaceCamera.ABS_MIN_LOG), 1e-9)
    }
}
