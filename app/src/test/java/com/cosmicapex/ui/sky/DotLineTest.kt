package com.cosmicapex.ui.sky

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DotLineTest {
    private fun DotLine.dots(): List<Pair<Float, Float>> = (0 until size step 2).map { points[it] to points[it + 1] }

    private fun run(period: Double, offset: Double, rect: FloatArray, curves: List<List<Pair<Float, Float>>>): List<Pair<Float, Float>> {
        val d = DotLine(period, offset)
        d.begin(rect[0], rect[1], rect[2], rect[3])
        for (curve in curves) { d.start(curve[0].first, curve[0].second); for (p in curve.drop(1)) d.lineTo(p.first, p.second) }
        return d.dots()
    }

    private val big = floatArrayOf(-1e9f, 1e9f, -1e9f, 1e9f)

    @Test fun dotsAreEquallySpacedFromTheOffset() {
        val d = run(10.0, 2.0, big, listOf(listOf(0f to 0f, 100f to 0f)))
        assertEquals((0 until 10).map { 2f + 10 * it }, d.map { it.first })
        assertTrue(d.all { it.second == 0f })
    }

    @Test fun theDistanceGoesOnRoundACorner() {
        // 15 along, then 15 up: dots at 5, 15 and 25 of 30
        val d = run(10.0, 5.0, big, listOf(listOf(0f to 0f, 15f to 0f, 15f to 15f)))
        assertEquals(listOf(5f to 0f, 15f to 0f, 15f to 10f), d)        // the dot at exactly 15 is made once, not at the end of one segment and the start of the next
    }

    @Test fun aNewPieceStartsAgainAtZero() {
        val d = run(10.0, 3.0, big, listOf(listOf(0f to 0f, 25f to 0f), listOf(0f to 50f, 25f to 50f)))
        assertEquals(listOf(3f to 0f, 13f to 0f, 23f to 0f, 3f to 50f, 13f to 50f, 23f to 50f), d)
    }

    @Test fun onlyDotsInsideTheRectangleAreMadeButTheDistanceCountsEverything() {
        val rect = floatArrayOf(50f, 80f, -5f, 5f)
        val d = run(10.0, 2.0, rect, listOf(listOf(0f to 0f, 100f to 0f)))
        assertEquals(listOf(52f, 62f, 72f), d.map { it.first })           // the same dots as without the rectangle, the ones that are inside it
    }

    @Test fun cuttingToARectangleGivesTheSameDotsAsCuttingThemAfterwards() {
        val rnd = Random(5)
        repeat(300) {
            val rect = floatArrayOf(rnd.nextFloat() * -300, 300 + rnd.nextFloat() * 300, rnd.nextFloat() * -500, 500 + rnd.nextFloat() * 500)
            val period = rnd.nextDouble(3.0, 40.0); val offset = rnd.nextDouble(0.0, period)
            val curves = List(rnd.nextInt(1, 4)) { List(rnd.nextInt(2, 40)) { rnd.nextFloat() * 4000 - 2000 to rnd.nextFloat() * 6000 - 3000 } }
            val all = run(period, offset, big, curves)
            val want = all.filter { it.first >= rect[0] && it.first <= rect[1] && it.second >= rect[2] && it.second <= rect[3] }
            val got = run(period, offset, rect, curves)
            // a dot that is within a hair of the edge may fall either side of it; the others must be the same, in the same order
            val near = { p: Pair<Float, Float> -> minOf(abs(p.first - rect[0]), abs(p.first - rect[1]), abs(p.second - rect[2]), abs(p.second - rect[3])) < 1e-2 }
            val a = want.filterNot(near); val b = got.filterNot(near)
            assertEquals(a.size, b.size)
            for (i in a.indices) { assertEquals(a[i].first, b[i].first, 1e-2f); assertEquals(a[i].second, b[i].second, 1e-2f) }
        }
    }

    @Test fun aVeryLongSegmentCostsOnlyTheDotsInTheRectangle() {
        val d = DotLine(6.5, 0.75)
        d.begin(-60f, 1100f, -60f, 2300f)
        d.start(-1e9f, 1000f); d.lineTo(1e9f, 1000f)
        assertEquals(1160 / 6.5, d.size / 2.0, 1.5)                          // about 178 dots, from a line two thousand million pixels long
    }

    @Test fun dotsAreSpacedAlongTheCurveAndNotAlongTheAxes() {
        val a = 0.7
        val d = run(8.0, 1.0, big, listOf(listOf(0f to 0f, (200 * cos(a)).toFloat() to (200 * sin(a)).toFloat()))).map { it.first.toDouble() to it.second.toDouble() }
        for (i in 1 until d.size) assertEquals(8.0, hypot(d[i].first - d[i - 1].first, d[i].second - d[i - 1].second), 1e-3)
    }

    @Test fun pointsThatAreNotNumbersEndThePieceWithoutHarm() {
        val d = DotLine(10.0, 0.0)
        d.begin(-100f, 100f, -100f, 100f)
        d.start(0f, 0f); d.lineTo(Float.NaN, 5f); d.lineTo(50f, 0f); d.lineTo(60f, 0f)
        assertTrue(d.size % 2 == 0 && d.points.take(d.size).all { it.isFinite() })
        d.start(Float.POSITIVE_INFINITY, 0f); d.lineTo(5f, 5f)
        assertTrue(d.points.take(d.size).all { it.isFinite() })
    }

    @Test fun theArrayGrowsWhenThereAreManyDots() {
        val d = DotLine(1.0, 0.0)
        d.begin(-1e6f, 1e6f, -1e6f, 1e6f)
        d.start(0f, 0f); d.lineTo(5000f, 0f)
        assertEquals(5000, d.size / 2)
    }
}
