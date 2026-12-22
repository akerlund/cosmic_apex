package com.cosmicapex.ui.space

import com.cosmicapex.astro.Motions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** The geometry and timing of the light trails (style 02): the numbers of the style sheet, the size steps, the pulses and the clipping. */
class LightTrailTest {
    private fun example(len: Double, angle: Double = 0.0) = doubleArrayOf(12.0, 14.0, 12.0 + cos(angle) * len, 14.0 + sin(angle) * len)
    private fun geometryOf(v: DoubleArray, clipped: Boolean = false) = LightTrail.geometry(v[0], v[1], v[2], v[3], clipped)

    @Test fun theStyleSheetValuesAreTheOnesOfStyle02() {
        assertEquals(8.0, LightTrail.HEAD_DEPTH, 0.0)
        assertEquals(5.6, LightTrail.HEAD_HALF_WIDTH, 0.0)
        assertEquals(5.1, LightTrail.HEAD_GAP, 0.0)
        assertEquals(3.1, LightTrail.HEAD_INSET, 0.0)
        assertEquals(1.17, LightTrail.LINE_COLOR_WIDTH, 0.0)
        assertEquals(0.54, LightTrail.LINE_CORE_WIDTH, 0.0)
        assertTrue(doubleArrayOf(0.18, 0.77, 1.0, 1.0).contentEquals(LightTrail.LINE_OPACITY))
        assertTrue(doubleArrayOf(0.0, 0.39, 0.76, 1.0).contentEquals(LightTrail.LINE_STOPS))
        with(LightTrail.LINE_GLOW) { assertEquals(listOf(5.4, 14, 0.93, 1.06), listOf(radius, layers, strength, falloff)) }
        with(LightTrail.HEAD_GLOW) { assertEquals(listOf(6.7, 18, 1.04, 1.26), listOf(radius, layers, strength, falloff)) }
        assertEquals(13.1, LightTrail.HEAD_HALO, 0.0)
        assertEquals(0.43, LightTrail.HEAD_HALO_OPACITY, 0.0)
        assertEquals(2.0, LightTrail.PULSE_TRANSIT, 0.0)
        assertEquals(16.0, LightTrail.PULSE_SPACING, 0.0)
        assertEquals(10, LightTrail.PULSE_LIMIT)
        assertEquals(0.83, LightTrail.PULSE_RADIUS, 0.0)
        assertEquals(5.8, LightTrail.PULSE_HALO_RADIUS, 0.0)
        assertEquals(0.16, LightTrail.PULSE_FADE, 0.0)
        assertEquals(listOf(3.0, 16.0, 32.0, 48.0, 26.0), listOf(LightTrail.SIZE_POINT, LightTrail.SIZE_SINGLE, LightTrail.SIZE_DOUBLE, LightTrail.SIZE_FULL, LightTrail.SIZE_MOVING))
    }

    @Test fun valuesThatAreNotUsableGiveNoTrail() {
        assertNull(geometryOf(example(0.0)))
        assertNull(geometryOf(example(0.0009)))
        assertNull(geometryOf(example(Double.NaN)))
        assertNull(geometryOf(example(Double.POSITIVE_INFINITY)))
        assertNull(LightTrail.geometry(Double.NaN, 0.0, 1.0, 1.0))
        assertNotNull(geometryOf(example(0.01)))
    }

    /** Every length across the steps and 32 directions, the same cases as the reference's own test. */
    @Test fun geometryAndPulsesHoldForEveryLengthAndDirection() {
        var cases = 0
        for (len in listOf(0.01, 2.0, 3.01, 8.0, 15.9, 19.0, 25.9, 26.01, 31.9, 32.01, 44.0, 48.1, 100.0, 199.0, 512.0, 1024.0, 3960.0)) {
            for (i in 0 until 32) {
                val v = example(len, i * Math.PI / 16)
                val g = geometryOf(v)!!
                assertEquals(len, g.length, 1e-8)
                // the tip is exactly at B
                assertEquals(v[2], g.x0 + g.length * cos(g.angle), 1e-8)
                assertEquals(v[3], g.y0 + g.length * sin(g.angle), 1e-8)
                assertTrue(g.shaft <= len + 1e-9 && g.shaft > 0)
                assertEquals(if (len < 3) 0 else if (len < 32) 1 else 2, g.count)
                assertEquals(0, geometryOf(v, clipped = true)!!.count)
                // the head never takes more room than the arrow has
                if (g.count > 0) assertTrue((LightTrail.HEAD_DEPTH + (g.count - 1) * LightTrail.HEAD_GAP) * g.scale < len)

                val start = LightTrail.pulses(g, 0.0, 0.142)
                assertTrue(start.size <= LightTrail.PULSE_LIMIT)
                assertEquals(len < 26, start.isEmpty())
                // a still picture is the same at any time
                assertEquals(LightTrail.pulses(g, 1.0, 0.053, true).map { it.x to it.alpha }, LightTrail.pulses(g, 987.0, 0.0, true).map { it.x to it.alpha })
                val soon = LightTrail.pulses(g, 0.01, 0.142)
                val again = LightTrail.pulses(g, 2.0, 0.142)
                for (j in start.indices) {
                    val p = start[j]
                    assertTrue(p.x > 0 && p.x < g.shaft && p.alpha >= 0 && p.alpha <= 1)
                    assertTrue("the point moves forward", soon[j].x > p.x)
                    assertEquals("a pass takes 2 s", p.x, again[j].x, 1e-8)
                    assertEquals(p.alpha, again[j].alpha, 1e-8)
                }
                cases++
            }
        }
        assertEquals(17 * 32, cases)
    }

    @Test fun theStepsBetweenTheLooksAreWhereTheTableSaysTheyAre() {
        fun count(l: Double) = geometryOf(example(l))!!.count
        assertEquals(0, count(2.99)); assertEquals(1, count(3.0))
        assertEquals(1, count(31.99)); assertEquals(2, count(32.0))
        fun pulses(l: Double) = LightTrail.pulses(geometryOf(example(l)), 0.0).size
        assertEquals(0, pulses(25.99)); assertTrue(pulses(26.0) > 0)
        assertTrue(pulses(32.0) > 0); assertTrue(pulses(48.0) > 0)
        // one head: scale min(0.83, L / 16); two heads: min(1, L / 48)
        assertEquals(0.5, geometryOf(example(8.0))!!.scale, 1e-12)
        assertEquals(0.83, geometryOf(example(25.0))!!.scale, 1e-12)
        assertEquals(40.0 / 48, geometryOf(example(40.0))!!.scale, 1e-12)
        assertEquals(1.0, geometryOf(example(48.0))!!.scale, 1e-12)
        assertEquals(1.0, geometryOf(example(500.0))!!.scale, 1e-12)
    }

    @Test fun theNumberOfPointsIsTheShaftOverTheSpacingClampedToOneAndTheLimit() {
        fun n(l: Double) = LightTrail.pulses(geometryOf(example(l)), 0.0).size
        fun want(l: Double) = Math.round(geometryOf(example(l))!!.shaft / LightTrail.PULSE_SPACING).toInt().coerceIn(1, LightTrail.PULSE_LIMIT)
        assertEquals(1, n(26.0))                                  // the shortest line that carries a point has one
        assertEquals(LightTrail.PULSE_LIMIT, n(1000.0))
        for (l in listOf(26.0, 30.0, 60.0, 110.0, 120.0, 220.0, 300.0, 1000.0)) assertEquals("length $l", want(l), n(l))
        // spread evenly along the line, and always inside it
        val g = geometryOf(example(120.0))!!
        val xs = LightTrail.pulses(g, 0.0, 0.0, reduced = true).map { it.x }
        assertEquals(want(120.0), xs.size)
        assertTrue("a line this long must be between one point and the limit", xs.size in 2 until LightTrail.PULSE_LIMIT)
        val gaps = xs.zipWithNext { a, b -> b - a }
        assertTrue(gaps.all { abs(it - gaps[0]) < 1e-9 })
        assertTrue(xs.all { it > 0 && it < g.shaft })
    }

    @Test fun thePointsFadeInAndOutAtTheEnds() {
        val g = geometryOf(example(200.0))!!
        var sawFaded = false
        var sawFull = false
        for (k in 0 until 200) {
            for (p in LightTrail.pulses(g, k * 0.01)) {
                assertTrue(p.alpha in 0.0..1.0)
                if (p.alpha < 0.05) sawFaded = true
                if (p.alpha > 0.99) sawFull = true
            }
        }
        assertTrue(sawFaded && sawFull)
    }

    @Test fun reducedMotionGivesStillPointsAtTheSameCount() {
        val g = geometryOf(example(150.0))!!
        val moving = LightTrail.pulses(g, 0.4, 0.3)
        val still = LightTrail.pulses(g, 0.4, 0.3, reduced = true)
        assertEquals(moving.size, still.size)
        assertTrue(still.all { it.alpha == 0.7 })
        assertEquals(still.map { it.x }, LightTrail.pulses(g, 55.5, 0.9, reduced = true).map { it.x })
    }

    @Test fun aTimeThatIsNotFiniteGivesNoPoints() {
        val g = geometryOf(example(100.0))!!
        assertTrue(LightTrail.pulses(g, Double.NaN).isEmpty())
        assertTrue(LightTrail.pulses(null, 1.0).isEmpty())
    }

    @Test fun theGlowFallsOffFromTheLineOutwardsAndStaysBetweenZeroAndOne() {
        for (g in listOf(LightTrail.LINE_GLOW, LightTrail.HEAD_GLOW)) {
            var last = 1.0
            for (k in 1..g.layers) {
                val a = LightTrail.glowAlpha(g, k)
                assertTrue(a > 0 && a <= 1)
                assertTrue("an outer layer is never stronger", a < last + 1e-12)
                last = a
                assertEquals(k * g.radius / g.layers, LightTrail.glowRadius(g, k), 1e-12)
            }
            assertEquals(g.radius, LightTrail.glowRadius(g, g.layers), 1e-12)
        }
    }

    /** A part of another motion is drawn fainter than a motion, and a selected arrow, part or not, at full strength. */
    @Test fun thePartsAreFainterUnlessSelected() {
        assertEquals(0.9f, LightTrail.opacity(selected = false, part = false), 0f)
        assertEquals(0.55f, LightTrail.opacity(selected = false, part = true), 0f)
        assertEquals(1f, LightTrail.opacity(selected = true, part = true), 0f)
        assertEquals(1f, LightTrail.opacity(selected = true, part = false), 0f)
    }

    /** The phase only has to be the same every time for the same id (that is what stops the points from jumping when the list is rebuilt). */
    @Test fun thePhaseBelongsToTheIdAndIsTheSameEveryTime() {
        val phases = Motions.all.map { LightTrail.phaseOf(it.id) }
        assertTrue(phases.all { it >= 0.0 && it < 1.0 })
        assertEquals(phases, Motions.all.map { LightTrail.phaseOf(it.id) })
        assertEquals("every vector has a phase of its own", phases.size, phases.toSet().size)
        assertEquals(LightTrail.phaseOf("tot"), LightTrail.phaseOf("to" + "t"), 0.0)
    }

    // ---- clipping

    private fun clip(x0: Double, y0: Double, x1: Double, y1: Double): DoubleArray? {
        val out = DoubleArray(5)
        return if (LightTrail.clip(x0, y0, x1, y1, 0.0, 0.0, 100.0, 200.0, out)) out else null
    }

    @Test fun aSegmentInsideTheScreenIsNotChanged() {
        val r = clip(10.0, 20.0, 90.0, 150.0)!!
        assertEquals(listOf(10.0, 20.0, 90.0, 150.0, 0.0), r.toList())
    }

    @Test fun aSegmentThatLeavesTheScreenIsCutAtTheEdgeAndMarkedClipped() {
        val r = clip(50.0, 100.0, 250.0, 100.0)!!
        assertEquals(100.0, r[2], 1e-9); assertEquals(100.0, r[3], 1e-9); assertEquals(1.0, r[4], 0.0)
        assertEquals(50.0, r[0], 1e-9)
        val d = clip(50.0, 100.0, 150.0, 400.0)!!
        assertEquals(1.0, d[4], 0.0)
        assertTrue(d[2] in 0.0..100.0 && d[3] in 0.0..200.0)
        assertEquals(200.0, d[3], 1e-9)
    }

    @Test fun aSegmentThatStartsOutsideKeepsItsRealEnd() {
        val r = clip(-80.0, 50.0, 60.0, 50.0)!!
        assertEquals(0.0, r[0], 1e-9); assertEquals(60.0, r[2], 1e-9); assertEquals(0.0, r[4], 0.0)
    }

    @Test fun aSegmentThatMissesTheScreenGivesNothing() {
        assertNull(clip(-50.0, -50.0, -10.0, 300.0))
        assertNull(clip(0.0, 250.0, 500.0, 250.0))
        assertNull(clip(Double.NaN, 0.0, 1.0, 1.0))
    }

    @Test fun aCutEndHasNoFalseHeadAtTheEdge() {
        val r = clip(50.0, 100.0, 5000.0, 100.0)!!
        val g = LightTrail.geometry(r[0], r[1], r[2], r[3], endClipped = r[4] == 1.0)!!
        assertEquals(0, g.count)
        assertEquals(50.0, hypot(r[2] - r[0], r[3] - r[1]), 1e-9)
        assertFalse(LightTrail.pulses(g, 0.0).isEmpty())          // the light still runs along what is visible
    }
}
