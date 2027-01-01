package com.cosmicapex.ui.space

import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class OrbitPieceTest {
    /** A point at [angle] round a circle of [radius] in a plane tilted 30° about the x axis. */
    private fun onTilted(angle: Double, radius: Double = 5.2): Vec3 {
        val x = radius * cos(angle); val y = radius * sin(angle)
        return Vec3(x, y * cos(PI / 6), y * sin(PI / 6))
    }

    private fun angleOf(p: Vec3): Double = atan2(p.y / cos(PI / 6), p.x)

    private fun coarse(): List<Vec3> = (0..OrbitPiece.COARSE_STEPS).map { k -> onTilted(0.37 + 2 * PI * k / OrbitPiece.COARSE_STEPS) }

    /** A dense piece from [from] to [to] (radians), planet at [at], 0.004 rad apart; its points and the planet's index. */
    private fun dense(from: Double, at: Double, to: Double): Pair<List<Vec3>, Int> {
        val behind = generateSequence(at - 0.004) { it - 0.004 }.takeWhile { it > from }.toList().reversed()
        val ahead = generateSequence(at + 0.004) { it + 0.004 }.takeWhile { it < to }.toList()
        return (behind + at + ahead).map { onTilted(it) } to behind.size
    }

    private fun turns(pts: List<Vec3>): Double {
        var total = 0.0
        for (i in pts.indices) {
            var d = angleOf(pts[(i + 1) % pts.size]) - angleOf(pts[i])
            while (d <= -PI) d += 2 * PI
            while (d > PI) d -= 2 * PI
            assertTrue("the line runs backwards at point $i", d > 0)
            total += d
        }
        return total
    }

    @Test fun theJoinedLineGoesRoundOnceTheWayThePlanetGoes() {
        for (at in listOf(0.0, 1.0, 3.0, -3.1, PI - 0.05)) {
            val (d, centre) = dense(at - 0.31, at, at + 0.27)
            val line = OrbitPiece.join(coarse(), d, centre)
            assertEquals("planet at $at", 2 * PI, turns(line), 1e-9)
            assertEquals(d, line.subList(0, d.size))
        }
    }

    @Test fun noCoarsePointIsDrawnWhereTheDensePieceIs() {
        val (d, centre) = dense(1.5, 1.8, 2.2)
        val line = OrbitPiece.join(coarse(), d, centre)
        val rest = line.subList(d.size, line.size)
        for (p in rest) assertTrue(angleOf(p) !in 1.5..2.2)
        val outside = coarse().dropLast(1).count { angleOf(it) !in 1.5..2.2 }
        assertEquals(outside, rest.size)
    }

    @Test fun theStepGrowsWithTheSquareRootOfTheDistance() {
        val r = 778e6; val f = 1158.0
        val s = OrbitPiece.step(r, 4e6, f, 0.0)
        assertEquals(sqrt(8 * r * 4e6 * OrbitPiece.MAX_BEND_PX / f), s, 1e-6)
        assertEquals(2 * s, OrbitPiece.step(r, 16e6, f, 0.0), 1e-6)
        // the chord bends away by the most allowed, seen from that distance
        assertEquals(OrbitPiece.MAX_BEND_PX, f * s * s / (8 * r) / 4e6, 1e-9)
        assertEquals(5e6, OrbitPiece.step(r, 4e6, f, 5e6), 0.0)
    }

    @Test fun theCoarseStepIsTheChordBetweenTwoOfTheCoarsePoints() {
        val c = coarse()
        assertEquals(OrbitPiece.coarseStep(5.2), (c[1] - c[0]).length, 1e-12)
    }
}
