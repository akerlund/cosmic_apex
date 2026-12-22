package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos

class OrbitPulseTest {
    private val n = Planets.all.size

    @Test fun eachPlanetIsLitForACertainShareOfTheTime() {
        val dt = 0.01
        for (i in 0 until n) {
            var lit = 0; var total = 0
            var t = 0.0
            while (t < 120.0) { if (OrbitPulse.progress(t, i, n) >= 0.0) lit++; total++; t += dt }
            assertEquals(OrbitPulse.ACTIVE_S / OrbitPulse.PERIOD_S, lit.toDouble() / total, 0.01)
        }
    }

    @Test fun atMostTwoPlanetsAreLitAtOnce() {
        var t = 0.0
        var most = 0
        while (t < 120.0) {
            most = maxOf(most, (0 until n).count { OrbitPulse.progress(t, it, n) >= 0.0 })
            t += 0.01
        }
        assertTrue("most lit at once: $most", most in 1..2)
    }

    @Test fun theProgressRisesSmoothlyFromZeroToOneInsideTheWindow() {
        var last = -1.0
        var t = 0.0
        while (t < OrbitPulse.ACTIVE_S - 0.001) {
            val u = OrbitPulse.progress(t, 0, n)
            assertTrue(u >= last && u in 0.0..1.0)
            last = u; t += 0.01
        }
        assertEquals(-1.0, OrbitPulse.progress(OrbitPulse.ACTIVE_S + 0.05, 0, n), 0.0)
    }

    @Test fun theProgressRepeatsAndWorksForNegativeTime() {
        for (i in 0 until n) {
            assertEquals(OrbitPulse.progress(1.3, i, n), OrbitPulse.progress(1.3 + OrbitPulse.PERIOD_S, i, n), 1e-9)
            assertEquals(OrbitPulse.progress(5.0, i, n), OrbitPulse.progress(5.0 - 3 * OrbitPulse.PERIOD_S, i, n), 1e-9)
        }
    }

    @Test fun theBallMovesAlongTheChordAndStaysOnTheUnitSphere() {
        val orbit = listOf(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), Vec3(0.0, 0.0, 1.0))
        val mid = OrbitPulse.pointAt(orbit, 0.5)
        assertEquals(1.0, mid.length, 1e-12)
        assertEquals(mid.x, mid.y, 1e-12)                     // halfway between x and y
        assertEquals(0.0, OrbitPulse.pointAt(orbit, 1.0).minus(orbit[1]).length, 1e-12)
        assertEquals(0.0, OrbitPulse.pointAt(orbit, -3.0).minus(orbit[0]).length, 1e-12)      // clamped at the start
        assertEquals(0.0, OrbitPulse.pointAt(orbit, 9.0).minus(orbit[2]).length, 1e-12)       // and at the end
    }

    @Test fun theOrbitStartsExactlyOnThePlanet() {
        val t = 1_797_900_000_000L
        for (pl in Planets.all) {
            val orbit = Planets.orbitSeenFromEarth(pl, t)
            val here = Planets.directionEquatorial(pl, t)
            assertTrue(pl.id, acos((OrbitPulse.pointAt(orbit, 0.0) dot here).coerceIn(-1.0, 1.0)) < 1e-6)
        }
    }

    /** The pulse leaves the planet the way the planet travels: the orbit's next samples are where the planet gets to a little later (heliocentric, as the orbit is). */
    @Test fun thePulseRunsTheWayThePlanetTravels() {
        val t = 1_797_900_000_000L
        for (pl in Planets.all) {
            val orbit = Planets.orbitHeliocentricEquatorial(pl, t).map { it.normalized() }
            val periodDays = 365.25 * Math.pow(Planets.heliocentricEquatorial(pl, t).length, 1.5)   // Kepler's third law, close enough for a direction test
            val later = Planets.heliocentricEquatorial(pl, t + (periodDays * 3.0 / (orbit.size - 1) * 86_400_000.0).toLong()).normalized()
            val nearest = orbit.indices.minByOrNull { acos((orbit[it] dot later).coerceIn(-1.0, 1.0)) }!!
            assertTrue("${pl.id}: nearest index $nearest", nearest in 2..4)
        }
    }
}
