package com.cosmicapex.ui.cmb

import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.sky.SkyLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.tan

class CmbMeshTest {
    private val dirs = CmbMesh.directions()
    private val out = FloatArray(CmbMesh.VERTICES * 2)
    private val focal = 600.0
    // a view looking along +x of the grid's axes: right = +y, up = +z, forward = +x
    private val lookAlongX = doubleArrayOf(0.0, 1.0, 0.0, 0.0, 0.0, 1.0, 1.0, 0.0, 0.0)

    /** The rows are 4° apart from +90° down to −90°, so they lie at 90, 86, …, 6, 2, −2, −6, …: there is no row on the equator itself. */
    private fun vertex(raDeg: Int, decDeg: Int): Int {
        require((90 - decDeg) % 4 == 0 && raDeg % 4 == 0) { "($raDeg, $decDeg) is not on the grid" }
        return ((90 - decDeg) / 4) * (CmbMesh.COLS + 1) + raDeg / 4
    }

    @Test fun theGridHasTheDocumentedShapeAndUnitDirections() {
        assertEquals((91) * (46), CmbMesh.VERTICES)
        for (v in 0 until CmbMesh.VERTICES) {
            val l = hypot(hypot(dirs[v * 3], dirs[v * 3 + 1]), dirs[v * 3 + 2])
            assertEquals(1.0, l, 1e-12)
        }
        // the first vertex is the north celestial pole, the last the south pole
        assertEquals(1.0, dirs[2], 1e-12)
        assertEquals(-1.0, dirs[(CmbMesh.VERTICES - 1) * 3 + 2], 1e-12)
        // (RA 0°, Dec 2°) is just above +x
        val v = vertex(0, 2)
        assertEquals(Math.cos(Math.toRadians(2.0)), dirs[v * 3], 1e-12); assertEquals(Math.sin(Math.toRadians(2.0)), dirs[v * 3 + 2], 1e-12)
    }

    @Test fun theViewAxisIsTheCentreAndOtherDirectionsFollowThePerspective() {
        CmbMesh.project(dirs, lookAlongX, 500f, 900f, focal, 10_000f, out)
        // (RA 0°, Dec 2°) is 2° above the axis: straight above the centre by focal · tan(2°) (y is down)
        val c = vertex(0, 2)
        assertEquals(500.0, out[c * 2].toDouble(), 1e-3); assertEquals(900.0 - focal * tan(Math.toRadians(2.0)), out[c * 2 + 1].toDouble(), 1e-2)
        // 40° of right ascension to the east is to the right by focal · tan(40°), whatever the declination
        val e = vertex(40, 2)
        assertEquals(500.0 + focal * tan(Math.toRadians(40.0)), out[e * 2].toDouble(), 1e-2)
        // 22° of declination up on the meridian of the view: focal · tan(22°) above the centre
        val up = vertex(0, 22)
        assertEquals(900.0 - focal * tan(Math.toRadians(22.0)), out[up * 2 + 1].toDouble(), 1e-2)
        assertEquals(500.0, out[up * 2].toDouble(), 1e-3)
    }

    @Test fun directionsBehindTheViewAreStretchedAwayAndNeverAcrossIt() {
        CmbMesh.project(dirs, lookAlongX, 500f, 900f, focal, 4_000f, out)
        // RA 180° is behind the view: it is pushed to the reach, along its own direction in the picture plane (up by 2°: straight up)
        val behind = vertex(180, 2)
        assertEquals(4_000.0, hypot((out[behind * 2] - 500f).toDouble(), (out[behind * 2 + 1] - 900f).toDouble()), 1.0)
        assertEquals(500f, out[behind * 2], 1f); assertTrue(out[behind * 2 + 1] < 900f)
        // RA 120° is behind to the right: at the reach, along its own direction in the picture plane (right = y, up = z of the grid's axes)
        val rightBehind = vertex(120, 2)
        val r = dirs[rightBehind * 3 + 1]; val u = dirs[rightBehind * 3 + 2]; val rho = hypot(r, u)
        assertEquals(500.0 + 4_000.0 * r / rho, out[rightBehind * 2].toDouble(), 1e-2)
        assertEquals(900.0 - 4_000.0 * u / rho, out[rightBehind * 2 + 1].toDouble(), 1e-2)
        assertTrue(out[rightBehind * 2] > 500f + 3_900f)                        // far to the right, not near the centre
        val leftBehind = vertex(240, 2)
        assertTrue(out[leftBehind * 2] < 500f - 3_900f)
        // along the equator the distance from the centre never decreases as the direction turns away from the view, up to the far side
        var prev = 0.0
        for (ra in 0..120 step 4) {
            val v = vertex(ra, 2)
            val d = hypot((out[v * 2] - 500f).toDouble(), (out[v * 2 + 1] - 900f).toDouble())
            assertTrue("RA $ra: $d after $prev", d >= prev - 1e-3)
            prev = d
        }
        // no vertex is farther than the reach
        for (v in 0 until CmbMesh.VERTICES) assertTrue(hypot((out[v * 2] - 500f).toDouble(), (out[v * 2 + 1] - 900f).toDouble()) <= 4_000.5)
    }

    @Test fun theSeamAtRightAscensionZeroAndThreeSixtyIsOnePointOnTheScreen() {
        CmbMesh.project(dirs, lookAlongX, 500f, 900f, focal, 10_000f, out)
        for (dec in -86..86 step 4) {
            val a = vertex(0, dec); val b = vertex(360, dec)
            assertEquals(out[a * 2], out[b * 2], 1e-2f); assertEquals(out[a * 2 + 1], out[b * 2 + 1], 1e-2f)
        }
    }

    /**
     * The Sky view builds the rows from its camera in local axes: row = (toEnu(e_k) · camera axis). The picture must then land exactly where
     * the Sky view's own projection puts a direction: x = cx + f (w · right) / (w · forward), with w the direction in local axes.
     */
    @Test fun theRowsBuiltFromTheLocalFrameAgreeWithTheDirectProjection() {
        val frame = LocalFrame(1_797_854_400_000L, 57.68, 11.89)
        val cr = Vec3(0.6, 0.8, 0.0); val cu = Vec3(-0.4, 0.3, 0.866).normalized(); val cf = (cr cross cu).normalized()
        val axes = arrayOf(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), Vec3(0.0, 0.0, 1.0))
        val rot = DoubleArray(9)
        for (k in 0..2) { val e = frame.toEnu(axes[k]); rot[k] = e dot cr; rot[3 + k] = e dot cu; rot[6 + k] = e dot cf }
        CmbMesh.project(dirs, rot, 540f, 1100f, 300.0, 1e6f, out)
        var checked = 0
        for (v in 0 until CmbMesh.VERTICES step 7) {
            val w = frame.toEnu(Vec3(dirs[v * 3], dirs[v * 3 + 1], dirs[v * 3 + 2]))
            val z = w dot cf
            if (z < 0.2) continue
            assertEquals(540.0 + 300.0 * (w dot cr) / z, out[v * 2].toDouble(), 1e-2)
            assertEquals(1100.0 - 300.0 * (w dot cu) / z, out[v * 2 + 1].toDouble(), 1e-2)
            checked++
        }
        assertTrue("$checked vertices compared", checked > 100)
    }

    // ---- the tiles ----

    private fun tileVertex(tx: Int, ty: Int, a: Int, b: Int) = (ty * CmbMesh.TILE_CELLS + b) * (CmbMesh.COLS + 1) + tx * CmbMesh.TILE_CELLS + a

    @Test fun theTilesCoverTheGridExactlyAndShareTheirEdges() {
        assertEquals(CmbMesh.COLS, CmbMesh.TILES_X * CmbMesh.TILE_CELLS)
        assertEquals(CmbMesh.ROWS, CmbMesh.TILES_Y * CmbMesh.TILE_CELLS)
        assertEquals(36, CmbMesh.TILE_VERTICES)
        CmbMesh.project(dirs, lookAlongX, 500f, 900f, focal, 10_000f, out)
        val a = FloatArray(CmbMesh.TILE_VERTICES * 2); val b = FloatArray(CmbMesh.TILE_VERTICES * 2)
        // a tile's vertices are the grid's, row by row
        CmbMesh.copyTile(out, 3, 2, a)
        for (row in 0 until CmbMesh.TILE_SIDE) for (col in 0 until CmbMesh.TILE_SIDE) {
            val g = tileVertex(3, 2, col, row)
            assertEquals(out[g * 2], a[(row * CmbMesh.TILE_SIDE + col) * 2], 0f)
            assertEquals(out[g * 2 + 1], a[(row * CmbMesh.TILE_SIDE + col) * 2 + 1], 0f)
        }
        // the right-hand column of a tile is the left-hand column of the next one, bit for bit: no gap, no overlap
        CmbMesh.copyTile(out, 4, 2, b)
        for (row in 0 until CmbMesh.TILE_SIDE) {
            val right = (row * CmbMesh.TILE_SIDE + CmbMesh.TILE_CELLS) * 2; val left = (row * CmbMesh.TILE_SIDE) * 2
            assertEquals(a[right], b[left], 0f); assertEquals(a[right + 1], b[left + 1], 0f)
        }
        // and the bottom row of a tile is the top row of the one below
        CmbMesh.copyTile(out, 3, 3, b)
        for (col in 0 until CmbMesh.TILE_SIDE) {
            val bottom = (CmbMesh.TILE_CELLS * CmbMesh.TILE_SIDE + col) * 2; val top = col * 2
            assertEquals(a[bottom], b[top], 0f); assertEquals(a[bottom + 1], b[top + 1], 0f)
        }
        // the last tile ends on the south pole and on right ascension 360°, the same direction as 0° on the screen
        CmbMesh.copyTile(out, CmbMesh.TILES_X - 1, CmbMesh.TILES_Y - 1, a)
        CmbMesh.copyTile(out, 0, CmbMesh.TILES_Y - 1, b)
        assertEquals(a[(CmbMesh.TILE_SIDE * 3 + CmbMesh.TILE_CELLS) * 2], b[(CmbMesh.TILE_SIDE * 3) * 2], 1e-2f)
    }

    @Test fun aTileIsDrawnExactlyWhenSomeVertexIsInFront() {
        // looking along +x: the tile around right ascension 0° is in front, the one around 180° is behind
        assertTrue(CmbMesh.tileVisible(dirs, lookAlongX, 0, 4)); assertTrue(CmbMesh.tileVisible(dirs, lookAlongX, 17, 4))
        assertTrue(!CmbMesh.tileVisible(dirs, lookAlongX, 9, 4))
        // the north polar tiles are in front where cos(70°) cos(RA) is above 0.02, i.e. around RA 0° and not around 180°
        assertTrue(CmbMesh.tileVisible(dirs, lookAlongX, 0, 0)); assertTrue(!CmbMesh.tileVisible(dirs, lookAlongX, 9, 0))
        // the rule, vertex by vertex, over the whole grid
        for (ty in 0 until CmbMesh.TILES_Y) for (tx in 0 until CmbMesh.TILES_X) {
            var any = false
            for (b in 0 until CmbMesh.TILE_SIDE) for (a in 0 until CmbMesh.TILE_SIDE) {
                val v = tileVertex(tx, ty, a, b)
                if (dirs[v * 3] > 0.02) any = true                     // forward = +x
            }
            assertEquals("tile $tx,$ty", any, CmbMesh.tileVisible(dirs, lookAlongX, tx, ty))
        }
    }

    /** Right-handed orthonormal view (right, up, forward) from a seeded random generator: nine numbers as the mesh takes them. */
    private fun randomView(rnd: java.util.Random): DoubleArray {
        fun unit(): DoubleArray { val v = DoubleArray(3) { rnd.nextGaussian() }; val l = Math.sqrt(v.sumOf { it * it }); return DoubleArray(3) { v[it] / l } }
        val right = unit()
        val t = unit(); val d = t[0] * right[0] + t[1] * right[1] + t[2] * right[2]
        val up0 = DoubleArray(3) { t[it] - d * right[it] }; val ul = Math.sqrt(up0.sumOf { it * it }); val up = DoubleArray(3) { up0[it] / ul }
        val fwd = doubleArrayOf(right[1] * up[2] - right[2] * up[1], right[2] * up[0] - right[0] * up[2], right[0] * up[1] - right[1] * up[0])
        return right + up + fwd
    }

    /** Distance from the point (px, py) to the segment (ax, ay)–(bx, by). */
    private fun distanceToSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy
        val t = if (l2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0.0, 1.0)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    /** True when the screen (a rectangle of [w] × [h] with its corners within [hd] of the centre) can be touched by the quadrilateral. */
    private fun quadTouchesScreen(xs: DoubleArray, ys: DoubleArray, cx: Double, cy: Double, hd: Double): Boolean {
        for (k in 0..3) if (distanceToSegment(cx, cy, xs[k], ys[k], xs[(k + 1) % 4], ys[(k + 1) % 4]) <= hd) return true
        // the centre inside the quadrilateral (even-odd rule)
        var inside = false
        for (k in 0..3) {
            val l = (k + 1) % 4
            if ((ys[k] > cy) != (ys[l] > cy) && cx < (xs[l] - xs[k]) * (cy - ys[k]) / (ys[l] - ys[k]) + xs[k]) inside = !inside
        }
        return inside
    }

    /**
     * The flicker. For every view, count the cells with all four corners behind the camera whose quadrilateral reaches the screen: in the
     * old single mesh there was one in every view (the cell around the point straight behind the camera), and in the tiles that are drawn
     * there is none.
     */
    @Test fun noCellBehindTheCameraReachesTheScreenInAnyDrawnTile() {
        val w = 1080.0; val h = 2400.0; val reach = (3 * 2400).toFloat(); val hd = Math.hypot(w, h) / 2
        val rnd = java.util.Random(20261221L)
        var viewsWithAGhostInTheOldMesh = 0
        for (view in 0 until 200) {
            val rot = randomView(rnd)
            CmbMesh.project(dirs, rot, (w / 2).toFloat(), (h / 2).toFloat(), 600.0, reach, out)
            var ghostsOld = 0; var ghostsDrawn = 0
            for (ty in 0 until CmbMesh.TILES_Y) for (tx in 0 until CmbMesh.TILES_X) {
                val drawn = CmbMesh.tileVisible(dirs, rot, tx, ty)
                for (cb in 0 until CmbMesh.TILE_CELLS) for (ca in 0 until CmbMesh.TILE_CELLS) {
                    val vs = intArrayOf(tileVertex(tx, ty, ca, cb), tileVertex(tx, ty, ca + 1, cb), tileVertex(tx, ty, ca + 1, cb + 1), tileVertex(tx, ty, ca, cb + 1))
                    if (vs.any { dirs[it * 3] * rot[6] + dirs[it * 3 + 1] * rot[7] + dirs[it * 3 + 2] * rot[8] > CmbMesh.FRONT }) continue   // a cell with a corner in front is genuine
                    val xs = DoubleArray(4) { out[vs[it] * 2].toDouble() }; val ys = DoubleArray(4) { out[vs[it] * 2 + 1].toDouble() }
                    if (quadTouchesScreen(xs, ys, w / 2, h / 2, hd)) { ghostsOld++; if (drawn) ghostsDrawn++ }
                }
            }
            if (ghostsOld > 0) viewsWithAGhostInTheOldMesh++
            assertEquals("view $view: a cell behind the camera reaches the screen in a tile that is drawn", 0, ghostsDrawn)
        }
        // the test is only worth anything if the old mesh really had the fault in these views
        assertTrue("old mesh: $viewsWithAGhostInTheOldMesh of 200 views", viewsWithAGhostInTheOldMesh >= 190)
    }

    @Test fun throughAnotherLensEveryVertexLandsWhereTheLensPutsIt() {
        val rnd = java.util.Random(5L)
        for (lens in listOf(SkyLens.STEREOGRAPHIC, SkyLens.FISHEYE, SkyLens.EQUAL_AREA)) repeat(5) {
            val rot = randomView(rnd)
            CmbMesh.project(dirs, rot, 540f, 1440f, 400.0, 1e7f, out, lens)
            var checked = 0
            for (v in 0 until CmbMesh.VERTICES) {
                val x = dirs[v * 3]; val y = dirs[v * 3 + 1]; val z = dirs[v * 3 + 2]
                val r = rot[0] * x + rot[1] * y + rot[2] * z
                val u = rot[3] * x + rot[4] * y + rot[5] * z
                val f = rot[6] * x + rot[7] * y + rot[8] * z
                if (f < Math.cos(Math.toRadians(173.0))) continue              // never drawn (see below)
                val s = lens.scale(r, u, f, 400.0)
                assertEquals("$lens vertex $v", 540.0 + s * r, out[v * 2].toDouble(), 1e-2)
                assertEquals("$lens vertex $v", 1440.0 - s * u, out[v * 2 + 1].toDouble(), 1e-2)
                checked++
            }
            assertTrue(checked > CmbMesh.VERTICES * 0.9)
        }
    }

    @Test fun throughAnotherLensATileIsDrawnWhenAVertexIsInsideTheCapAndThenNeverReachesTheAntipode() {
        val rnd = java.util.Random(11L)
        var drawnTiles = 0
        for (view in 0 until 200) {
            val rot = randomView(rnd)
            val capDeg = 10 + 135 * rnd.nextDouble()                            // as wide as a lens draws: at most 145°
            val capCos = Math.cos(Math.toRadians(capDeg))
            for (ty in 0 until CmbMesh.TILES_Y) for (tx in 0 until CmbMesh.TILES_X) {
                var anyInside = false; var farthest = 1.0
                for (b in 0 until CmbMesh.TILE_SIDE) for (a in 0 until CmbMesh.TILE_SIDE) {
                    val v = tileVertex(tx, ty, a, b)
                    val f = rot[6] * dirs[v * 3] + rot[7] * dirs[v * 3 + 1] + rot[8] * dirs[v * 3 + 2]
                    if (f > capCos) anyInside = true
                    farthest = minOf(farthest, f)
                }
                val drawn = CmbMesh.tileVisible(dirs, rot, tx, ty, capCos)
                assertEquals("view $view, tile $tx/$ty", anyInside, drawn)
                if (drawn) {
                    drawnTiles++
                    // within 173° of the view's axis (145° and a tile's 28°): the point right behind is never in a tile that is drawn
                    assertTrue("view $view, tile $tx/$ty: ${Math.toDegrees(Math.acos(farthest))}°", farthest > Math.cos(Math.toRadians(173.5)))
                }
            }
        }
        assertTrue(drawnTiles > 1000)
    }

    @Test fun aboutHalfTheTilesAreDrawnForATypicalView() {
        val rnd = java.util.Random(7L)
        var drawn = 0; var total = 0
        for (view in 0 until 100) {
            val rot = randomView(rnd)
            for (ty in 0 until CmbMesh.TILES_Y) for (tx in 0 until CmbMesh.TILES_X) { total++; if (CmbMesh.tileVisible(dirs, rot, tx, ty)) drawn++ }
        }
        val share = drawn.toDouble() / total
        assertTrue("share drawn $share", share in 0.45..0.65)    // a hemisphere, plus the tiles that straddle its edge
    }
}
