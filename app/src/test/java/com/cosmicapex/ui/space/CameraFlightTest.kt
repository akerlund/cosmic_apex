package com.cosmicapex.ui.space

import com.cosmicapex.astro.SpaceScene
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

class CameraFlightTest {
    private val earthPos = Vec3(SpaceUnits.LY_PER_AU, 0.0, 0.0)          // 1 AU from the Sun
    private fun stop(name: String) = SpaceStops.all.first { it.label == name }

    /** The states of a flight from stop [a] to the point [to] at [logTo], sampled every frame. */
    private class Trace(val focus: List<Vec3>, val log: List<Double>, val dest: List<Vec3>, val seconds: Double)

    private fun fly(from: Vec3, logFrom: Double, to: () -> Vec3, logTo: Double, dt: Double = 1.0 / 60): Trace {
        val f = CameraFlight(from, logFrom, logTo, to)
        val fs = arrayListOf(from); val ls = arrayListOf(logFrom); val ds = arrayListOf(to())
        var t = 0.0
        while (!f.finished && t < 10) { f.step(dt); t += dt; fs += f.focus; ls += f.logDist; ds += to() }
        return Trace(fs, ls, ds, t)
    }

    /** How far the destination is from the middle of the picture, in viewing distances: |destination − focus| / D. */
    private fun offset(tr: Trace, i: Int) = (tr.dest[i] - tr.focus[i]).length / 10.0.pow(tr.log[i])

    // ---- the review's case, with a model of the old behaviour as the control

    /** The old flight: the distance and the focus each close the gap with the same exponential glide (time constant 0.3 s). */
    private fun oldModel(from: Vec3, logFrom: Double, to: Vec3, logTo: Double, seconds: Double): Pair<Vec3, Double> {
        var focus = from; var log = logFrom; var t = 0.0
        val dt = 1.0 / 60
        while (t < seconds) {
            val k = 1 - exp(-dt / 0.30)
            log += (logTo - log) * k
            focus = focus + (to - focus) * k
            t += dt
        }
        return focus to log
    }

    @Test fun theOldFlightFromGalaxyToEarthLostTheDestinationButTheNewOneKeepsItInView() {
        val g = stop("Galaxy"); val earthLog = log10(SpaceUnits.au(3.0))
        // old model at 3 s: the focus is still ~1 ly from the Sun while the camera is 3 AU away: the Sun is ~20,000 viewing distances off the centre
        val (of, ol) = oldModel(g.focus, g.logDist, SpaceScene.ORIGIN, earthLog, 3.0)
        val oldOffset = (SpaceScene.ORIGIN - of).length / 10.0.pow(ol)
        assertTrue("the control: old offset $oldOffset", oldOffset > 1000)
        // new flight: never more than the starting offset (0.167 viewing distances), at every frame
        val tr = fly(g.focus, g.logDist, { SpaceScene.ORIGIN }, earthLog)
        val start = offset(tr, 0)
        for (i in tr.focus.indices) assertTrue("frame $i: ${offset(tr, i)} > $start", offset(tr, i) <= start * 1.001 + 1e-9)
        assertEquals(26_700.0 / 1.6e5, start, 0.02)
    }

    // ---- every pair of zoom stops, in both directions

    @Test fun everyFlightBetweenTwoStopsIsMonotonicSmoothExactAndFinite() {
        for (a in SpaceStops.all) for (b in SpaceStops.all) {
            if (a === b) continue
            val tr = fly(a.focus, a.logDist, { b.focus }, b.logDist)
            val name = "${a.label}→${b.label}"
            // exact arrival
            assertEquals(name, b.logDist, tr.log.last(), 1e-12)
            assertEquals(name, 0.0, (tr.focus.last() - b.focus).length, 1e-9 * maxOf(1.0, b.focus.length))
            // duration in the stated range
            assertTrue("$name ${tr.seconds}", tr.seconds in 0.45..3.1)
            // everything finite, zoom monotonic towards the target, never overshooting
            val dir = Math.signum(b.logDist - a.logDist)
            for (i in 1 until tr.log.size) {
                assertTrue(name, tr.log[i].isFinite() && tr.focus[i].length.isFinite())
                if (dir != 0.0) assertTrue("$name frame $i", (tr.log[i] - tr.log[i - 1]) * dir >= -1e-12)
                assertTrue("$name overshoot", (tr.log[i] - b.logDist) * dir <= 1e-9)
            }
            // the focus approaches the destination without ever receding
            for (i in 1 until tr.focus.size) assertTrue("$name frame $i", (b.focus - tr.focus[i]).length <= (b.focus - tr.focus[i - 1]).length * (1 + 1e-12) + 1e-12)
            // no abrupt apparent speed: the largest zoom step in a frame is at most 1.7× the average (the cosine ease peaks at π/2 = 1.57)
            val total = abs(b.logDist - a.logDist)
            if (total > 1.0) {
                val avg = total / (tr.log.size - 1)
                val worst = (1 until tr.log.size).maxOf { abs(tr.log[it] - tr.log[it - 1]) }
                assertTrue("$name worst step ${worst / avg}× average", worst <= 1.7 * avg)
            }
        }
    }

    @Test fun inwardFlightsKeepTheDestinationNearTheMiddleAndOutwardFlightsKeepTheStartInView() {
        for ((from, to) in listOf("Galaxy" to "Earth", "Group" to "Galaxy", "Galaxy" to "Stars", "Cosmos" to "Earth", "Virgo" to "Galaxy", "Planets" to "Earth")) {
            val a = stop(from); val b = stop(to)
            val inward = b.logDist < a.logDist
            assertTrue(inward)
            val tr = fly(a.focus, a.logDist, { b.focus }, b.logDist)
            val bound = maxOf(offset(tr, 0), 0.05) * 1.001
            for (i in tr.focus.indices) assertTrue("$from→$to frame $i: ${offset(tr, i)} vs $bound", offset(tr, i) <= bound)
            // and in front of the camera: the destination is at most that far from the focus, so its depth stays positive (> 0.5 D)
            for (i in tr.focus.indices) assertTrue(offset(tr, i) < 0.5)
        }
        for ((from, to) in listOf("Earth" to "Galaxy", "Stars" to "Galaxy", "Galaxy" to "Group", "Earth" to "Cosmos", "Galaxy" to "Cosmos")) {
            val a = stop(from); val b = stop(to)
            val tr = fly(a.focus, a.logDist, { b.focus }, b.logDist)
            // the mirror image: the place the flight started from stays within the same bound of the picture's middle
            val bound = maxOf((a.focus - b.focus).length / 10.0.pow(b.logDist), 0.05) * 1.001
            for (i in tr.focus.indices) {
                val back = (a.focus - tr.focus[i]).length / 10.0.pow(tr.log[i])
                assertTrue("$from→$to frame $i: $back vs $bound", back <= bound)
            }
        }
    }

    @Test fun theFocusMovesInProportionToTheDistanceNotTheProgress() {
        // the strategy stated in the class comment: p(s) = (D(s) − D0)/(D1 − D0), computed here straight from the definition
        val d0 = 1.6e5; val d1 = SpaceUnits.au(3.0)
        for (s in listOf(0.1, 0.25, 0.5, 0.75, 0.9)) {
            val d = 10.0.pow(log10(d0) + s * (log10(d1) - log10(d0)))
            assertEquals((d - d0) / (d1 - d0), CameraFlight.panFraction(s, log10(d1) - log10(d0)), 1e-12)
        }
        // outwards is the same formula
        val e0 = d1; val e1 = d0
        for (s in listOf(0.2, 0.6)) {
            val d = 10.0.pow(log10(e0) + s * (log10(e1) - log10(e0)))
            assertEquals((d - e0) / (e1 - e0), CameraFlight.panFraction(s, log10(e1) - log10(e0)), 1e-12)
        }
        assertEquals(0.0, CameraFlight.panFraction(0.0, 9.0), 0.0); assertEquals(1.0, CameraFlight.panFraction(1.0, 9.0), 1e-12)
        assertEquals(0.37, CameraFlight.panFraction(0.37, 0.0), 0.0)             // a pure pan: the progress itself
        assertEquals(0.37, CameraFlight.panFraction(0.37, 1e-12), 1e-9)          // and continuous into it
        // just above the shortcut's limit the expm1 ratio is used: it is still the progress itself to about ΔL / 2
        assertEquals(0.37, CameraFlight.panFraction(0.37, 1e-8), 1e-8)
    }

    @Test fun aPurePanBetweenNearbyObjectsIsQuickAndStraight() {
        val a = Vec3(0.0, 0.0, 0.0); val b = Vec3(SpaceUnits.au(0.5), 0.0, 0.0)
        val log = log10(SpaceUnits.au(3.0))
        val tr = fly(a, log, { b }, log)
        assertTrue("${tr.seconds}", tr.seconds in CameraFlight.MIN_SECONDS..1.3)   // a short hop is a short flight
        for (i in 1 until tr.focus.size) { assertEquals(0.0, tr.focus[i].y, 1e-18); assertTrue(tr.focus[i].x >= tr.focus[i - 1].x - 1e-18) }
        assertEquals(log, tr.log.last(), 0.0)
        // the same destination again: nothing to do, finished after the minimum time
        val none = CameraFlight(b, log, log, { b })
        assertEquals(CameraFlight.MIN_SECONDS, none.duration, 0.0)
    }

    // ---- moving destinations

    @Test fun aMovingDestinationIsReachedWhereItIsOnArrivalEvenWhenItMovesFast() {
        // a body that goes 0.7 AU a second across the view: far more than the flight's own pan
        var clock = 0.0
        val speed = Vec3(0.0, SpaceUnits.au(0.7), 0.0)
        val body = { earthPos + speed * clock }
        val f = CameraFlight(Vec3(0.0, 0.0, 0.0), log10(SpaceUnits.au(100.0)), log10(SpaceUnits.au(2.0)), body)
        var worst = 0.0; var last = 0.0
        while (!f.finished) {
            clock += 1.0 / 60; f.step(1.0 / 60)
            val gap = (f.focus - body()).length / 10.0.pow(f.logDist)          // at every moment the body is near the middle of the picture
            worst = max(worst, gap); last = gap
        }
        assertTrue("the body is never far from the middle: $worst view distances", worst < 0.75)
        assertEquals("no snap in the last frame", 0.0, last, 1e-12)
        assertEquals(0.0, (f.focus - body()).length, 1e-15)
        assertEquals(log10(SpaceUnits.au(2.0)), f.logDist, 1e-12)
        // on the way it was aimed at where the body was at each moment, not at where it started
        assertTrue((body() - earthPos).length > SpaceUnits.au(1.0))
    }

    @Test fun aStationaryDestinationGivesTheSameFlightWhetherItIsAFunctionOrAConstant() {
        val a = stop("Galaxy"); val b = stop("Earth")
        val t1 = fly(a.focus, a.logDist, { b.focus }, b.logDist)
        var calls = 0
        val t2 = fly(a.focus, a.logDist, { calls++; b.focus }, b.logDist)
        assertEquals(t1.focus.size, t2.focus.size)
        for (i in t1.focus.indices) assertEquals(0.0, (t1.focus[i] - t2.focus[i]).length, 0.0)
        assertTrue(calls > 0)
    }

    @Test fun durationFollowsTheOldGlideAndIsClamped() {
        assertEquals(2.55, CameraFlight.durationFor(10.1, 0.0, 1.0), 0.05)       // ten decades: about 2.5 s, as before
        assertEquals(CameraFlight.MIN_SECONDS, CameraFlight.durationFor(0.0, 0.0, 1.0), 0.0)
        assertEquals(CameraFlight.MAX_SECONDS, CameraFlight.durationFor(40.0, 1e9, 1.0), 0.0)
        assertTrue(CameraFlight.durationFor(3.0, 0.0, 1.0) < CameraFlight.durationFor(9.0, 0.0, 1.0))
    }

    @Test fun easeIsZeroAtTheStartOneAtTheEndAndSmoothBetween() {
        assertEquals(0.0, CameraFlight.ease(0.0), 0.0); assertEquals(1.0, CameraFlight.ease(1.0), 1e-15)
        assertEquals(0.5, CameraFlight.ease(0.5), 1e-15)
        assertEquals(0.0, CameraFlight.ease(-3.0), 0.0); assertEquals(1.0, CameraFlight.ease(7.0), 1e-15)
        // the first step is small: no jump in speed at the start
        assertTrue(CameraFlight.ease(0.01) < 0.001)
        assertFalse(CameraFlight(Vec3(0.0, 0.0, 0.0), 0.0, 3.0, { Vec3(1.0, 0.0, 0.0) }).finished)
    }
}
