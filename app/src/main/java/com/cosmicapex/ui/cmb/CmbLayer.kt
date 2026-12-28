package com.cosmicapex.ui.cmb

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import com.cosmicapex.DebugLog
import com.cosmicapex.astro.CmbMap
import com.cosmicapex.ui.common.OneShotLoad
import com.cosmicapex.ui.sky.SkyLens
import java.io.InputStream

/**
 * Draws the all-sky map of the cosmic microwave background ([CmbMap]) behind everything else, in the Sky view and in the Space view.
 *
 * The map is an equirectangular picture (right ascension × declination), so it is laid over the sphere as a mesh of 90 × 45 cells of 4°:
 * every vertex is a direction in the sky, projected through the view with a plain perspective, and the picture is stretched between
 * them by [Canvas.drawBitmapMesh] (supported by the hardware canvas, no extra library). Within a cell of 4° the error of that stretching
 * is far below a pixel. Vertices behind the camera (or nearly so) cannot be projected; they are pushed out along their own direction
 * in the picture plane to a far distance ([draw]'s `reach`), so the cells next to the view are stretched away from it and never across it.
 *
 * The mesh is cut into 18 × 9 tiles of 20° × 20°, each with a small bitmap of its own and each drawn as a mesh of its own, and a tile that
 * is entirely behind the camera is skipped ([CmbMesh.tileVisible]). Without that, the one cell around the point straight behind the camera
 * became a patch over the whole screen that jumped with every tremor of the phone, and the picture flickered. Adjoining tiles share their
 * vertices, so there is no gap and no double coverage; the only seam is that the picture is sampled with its edge texel repeated at a tile's
 * border, a difference of half a texel.
 *
 * The map is read and turned into bitmaps on a background thread, once for the whole process: the activity and this layer are made anew when
 * the phone is turned, and the new layer takes up the bitmaps that are there. If the reading fails the layer stays empty and is not read again.
 */
class CmbLayer {
    companion object {
        /** How opaque the map is when it is fully shown: dark enough for the stars and the labels to stay readable. */
        const val OPACITY = 0.62f

        private val loader = OneShotLoad<Loaded> { Thread(it, "cmb-map").apply { isDaemon = true }.start() }
    }

    /** The map and one bitmap per tile, row by row from the north pole, [CmbMesh.TILES_X] to a row. */
    private class Loaded(val map: CmbMap, val tiles: Array<Bitmap>)

    val map: CmbMap? get() = loader.result?.map
    val ready: Boolean get() = loader.result != null

    private val dirs = CmbMesh.directions()          // equatorial unit vectors of the mesh's vertices
    private val verts = FloatArray(CmbMesh.VERTICES * 2)
    private val tileVerts = FloatArray(CmbMesh.TILE_VERTICES * 2)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    /**
     * Reads the map from the stream that [open] gives and builds the tile bitmaps, once, on a background thread. [onReady] is called from that
     * thread when the picture can be drawn. If the resource cannot be read or the bitmaps cannot be made, [onFailed] is called instead, once,
     * and the map stays unavailable: a failure no longer ends the app, and a later call does not read the resource again. A call after the map
     * is there is told nothing ([OneShotLoad]): the caller draws it at once.
     */
    fun load(open: () -> InputStream, onReady: () -> Unit, onFailed: () -> Unit) = loader.start({ build(open) }, onReady, onFailed)

    private fun build(open: () -> InputStream): Loaded {
        val t0 = SystemClock.elapsedRealtime()
        val parsed = CmbMap.parse(open().use { it.readBytes() })
        require(parsed.width % CmbMesh.TILES_X == 0 && parsed.height % CmbMesh.TILES_Y == 0) { "the map does not divide into tiles" }
        val argb = parsed.argb()
        val tw = parsed.width / CmbMesh.TILES_X; val th = parsed.height / CmbMesh.TILES_Y
        val tiles = Array(CmbMesh.TILES_X * CmbMesh.TILES_Y) { t ->
            val tx = t % CmbMesh.TILES_X; val ty = t / CmbMesh.TILES_X
            Bitmap.createBitmap(argb, ty * th * parsed.width + tx * tw, parsed.width, tw, th, Bitmap.Config.ARGB_8888)
        }
        DebugLog.write("CMB map read: ${parsed.width} × ${parsed.height}, ${tiles.size} tiles, in ${SystemClock.elapsedRealtime() - t0} ms")
        return Loaded(parsed, tiles)
    }

    /**
     * @param rot nine numbers: the rows are the view's right, up and forward directions, each written in equatorial x, y, z
     * @param reach distance in pixels to which directions at or behind the picture plane are pushed
     * @param lens the Sky view's projection ([CmbMesh.project]); the Space view keeps the perspective
     * @param front the forward component a tile needs a vertex above to be drawn ([CmbMesh.tileVisible]): the cap's cosine for another lens
     */
    fun draw(
        c: Canvas, alpha: Float, rot: DoubleArray, cx: Float, cy: Float, focal: Double, reach: Float,
        lens: SkyLens = SkyLens.RECTILINEAR, front: Double = CmbMesh.FRONT,
    ) {
        val bitmaps = loader.result?.tiles ?: return
        if (alpha <= 0.01f) return
        CmbMesh.project(dirs, rot, cx, cy, focal, reach, verts, lens)
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        for (ty in 0 until CmbMesh.TILES_Y) for (tx in 0 until CmbMesh.TILES_X) {
            if (!CmbMesh.tileVisible(dirs, rot, tx, ty, front)) continue
            CmbMesh.copyTile(verts, tx, ty, tileVerts)
            c.drawBitmapMesh(bitmaps[ty * CmbMesh.TILES_X + tx], CmbMesh.TILE_CELLS, CmbMesh.TILE_CELLS, tileVerts, 0, null, 0, paint)
        }
    }
}
