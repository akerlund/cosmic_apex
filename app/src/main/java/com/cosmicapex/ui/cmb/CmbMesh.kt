package com.cosmicapex.ui.cmb

import com.cosmicapex.ui.sky.SkyLens
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The geometry of the CMB mesh, without Android: a grid of directions on the sphere (right ascension and declination, [COLS] × [ROWS] cells of
 * 4°) and the perspective projection of its vertices through a view. [CmbLayer] hands the result to the canvas.
 *
 * The grid is cut into [TILES_X] × [TILES_Y] tiles of 20° × 20° ([TILE_CELLS] × [TILE_CELLS] cells), each drawn as a mesh of its own, and
 * a tile that is entirely behind the camera is not drawn ([tileVisible]). That is what keeps the picture from flickering: a vertex behind
 * the camera is pushed out along its own direction in the picture plane, and that direction is undefined right behind the camera (the
 * antipode of the view axis) and changes wildly with the smallest turn of the phone. In one mesh, the cell containing that point is a
 * quadrilateral whose four corners lie all round the far circle, so it covers the screen with a patch that jumps every frame. A tile that
 * is partly in front never comes within 62° of the antipode (a tile is at most 28° across), where the push is steady.
 *
 * Through a [SkyLens] other than the rectilinear one (the Sky view's "Projection") every vertex has a place of its own, except the antipode
 * itself, so nothing is pushed: a tile is drawn when a vertex of it is inside the cap the lens draws ([SkyLens.capCos], at most 145° from
 * the view's axis), and then all of it is within 173° of the axis, so the antipode is never in a tile that is drawn.
 */
object CmbMesh {
    const val COLS = 90
    const val ROWS = 45
    const val VERTICES = (COLS + 1) * (ROWS + 1)

    /** Cells along one side of a tile. */
    const val TILE_CELLS = 5
    const val TILES_X = COLS / TILE_CELLS
    const val TILES_Y = ROWS / TILE_CELLS
    /** Vertices along one side of a tile, and in all. */
    const val TILE_SIDE = TILE_CELLS + 1
    const val TILE_VERTICES = TILE_SIDE * TILE_SIDE

    /** A direction whose forward component is this or less cannot be projected (about 89° from the view's axis). */
    const val FRONT = 0.02

    /** Equatorial unit vectors x, y, z of the vertices, row by row from declination +90° down to −90°, right ascension 0°..360° along each row. */
    fun directions(): DoubleArray {
        val d = DoubleArray(VERTICES * 3)
        for (j in 0..ROWS) {
            val dec = Math.toRadians(90.0 - 180.0 * j / ROWS)
            for (i in 0..COLS) {
                val ra = Math.toRadians(360.0 * i / COLS)
                val k = (j * (COLS + 1) + i) * 3
                d[k] = cos(dec) * cos(ra); d[k + 1] = cos(dec) * sin(ra); d[k + 2] = sin(dec)
            }
        }
        return d
    }

    /**
     * Whether any vertex of the tile ([tx] along right ascension, [ty] down from the north pole) is in front of the picture plane. A tile with
     * none is entirely behind the camera and is not drawn. Nothing is lost: a direction that near the picture plane projects some
     * 30 000 pixels from the centre, far off any screen.
     *
     * @param rot as in [project]
     * @param front the forward component a vertex must exceed: [FRONT] for the perspective, the cap's cosine for another lens
     */
    fun tileVisible(dirs: DoubleArray, rot: DoubleArray, tx: Int, ty: Int, front: Double = FRONT): Boolean {
        for (b in 0 until TILE_SIDE) for (a in 0 until TILE_SIDE) {
            val v = ((ty * TILE_CELLS + b) * (COLS + 1) + tx * TILE_CELLS + a) * 3
            if (rot[6] * dirs[v] + rot[7] * dirs[v + 1] + rot[8] * dirs[v + 2] > front) return true
        }
        return false
    }

    /** Copies the screen positions of the tile's [TILE_VERTICES] vertices, row by row, from the whole grid's [projected] positions into [out]. */
    fun copyTile(projected: FloatArray, tx: Int, ty: Int, out: FloatArray) {
        var k = 0
        for (b in 0 until TILE_SIDE) for (a in 0 until TILE_SIDE) {
            val v = ((ty * TILE_CELLS + b) * (COLS + 1) + tx * TILE_CELLS + a) * 2
            out[k++] = projected[v]; out[k++] = projected[v + 1]
        }
    }

    /**
     * Screen positions (x, y pairs, y down) of the vertices [dirs].
     *
     * @param rot nine numbers: the rows are the view's right, up and forward directions, each written in the same axes as [dirs]
     * @param reach pixels: no vertex is put farther than this from the centre. A direction at or behind the picture plane (forward component
     *   0.02 or less, about 89° from the view's axis) cannot be projected; it is pushed out to [reach] along its own direction in the picture
     *   plane, so the cells beside the view are stretched away from it and never across it.
     * @param lens how the view lays the sphere onto the screen; through a lens other than [SkyLens.RECTILINEAR] every vertex is put where
     *   the lens puts it (no farther than [reach]), and only the tiles that [tileVisible] passes with the cap's cosine are drawn
     */
    fun project(
        dirs: DoubleArray, rot: DoubleArray, cx: Float, cy: Float, focal: Double, reach: Float, out: FloatArray, lens: SkyLens = SkyLens.RECTILINEAR,
    ) {
        val n = dirs.size / 3
        if (lens != SkyLens.RECTILINEAR) {
            for (v in 0 until n) {
                val x = dirs[v * 3]; val y = dirs[v * 3 + 1]; val z = dirs[v * 3 + 2]
                val r = rot[0] * x + rot[1] * y + rot[2] * z
                val u = rot[3] * x + rot[4] * y + rot[5] * z
                val f = rot[6] * x + rot[7] * y + rot[8] * z
                val s = lens.scale(r, u, f, focal)
                var px = s * r; var py = s * u
                val rad = hypot(px, py)
                if (rad > reach) { px *= reach / rad; py *= reach / rad }
                out[v * 2] = (cx + px).toFloat(); out[v * 2 + 1] = (cy - py).toFloat()
            }
            return
        }
        for (v in 0 until n) {
            val x = dirs[v * 3]; val y = dirs[v * 3 + 1]; val z = dirs[v * 3 + 2]
            val r = rot[0] * x + rot[1] * y + rot[2] * z
            val u = rot[3] * x + rot[4] * y + rot[5] * z
            val f = rot[6] * x + rot[7] * y + rot[8] * z
            var px: Double; var py: Double
            if (f > FRONT) {
                px = focal * r / f; py = focal * u / f
                val rad = hypot(px, py)
                if (rad > reach) { px *= reach / rad; py *= reach / rad }
            } else {
                val rho = hypot(r, u)
                if (rho < 1e-9) { px = 0.0; py = reach.toDouble() } else { px = reach * r / rho; py = reach * u / rho }
            }
            out[v * 2] = (cx + px).toFloat(); out[v * 2 + 1] = (cy - py).toFloat()
        }
    }
}
