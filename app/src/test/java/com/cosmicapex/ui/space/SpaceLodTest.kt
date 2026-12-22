package com.cosmicapex.ui.space

import com.cosmicapex.astro.SpaceUnits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

class SpaceLodTest {
    private val logs = (-6..10).flatMap { listOf(it.toDouble(), it + 0.25, it + 0.5, it + 0.75) }
    private val layers = mapOf<String, (Double) -> Double>(
        "solar" to SpaceLod::solarSystem, "stars" to SpaceLod::stars, "milkyWay" to SpaceLod::milkyWay,
        "localGroup" to SpaceLod::localGroup, "nearby" to SpaceLod::nearbyGalaxies, "field" to SpaceLod::galaxyField, "structures" to SpaceLod::structures,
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

    @Test fun theRampIsMonotone() {
        var prev = 0.0
        for (i in 0..100) { val v = SpaceLod.ramp(i / 100.0, 0.2, 0.7); assertTrue(v >= prev); prev = v }
    }
}
