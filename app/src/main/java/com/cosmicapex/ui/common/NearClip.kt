package com.cosmicapex.ui.common

import com.cosmicapex.astro.Vec3
import kotlin.math.sqrt

/**
 * Clipping against the camera's near plane, done in 3D before the projection.
 *
 * The gnomonic projection maps straight lines in space to straight lines in the image (a great circle becomes a line),
 * so a chord between two directions can be cut where it crosses the plane `z = zNear` (z = distance along the viewing direction)
 * and the two remaining halves projected as usual. Without this, every segment with one end behind the camera plane
 * disappeared, which showed up as missing ground, horizon and lines when looking straight down with a wide view.
 */
object NearClip {
    /** The part of the chord a-b with z >= [zNear], or null if none of it is in front. An unclipped end is returned as the very same object. */
    fun segment(a: Vec3, b: Vec3, forward: Vec3, zNear: Double): Pair<Vec3, Vec3>? {
        val za = a dot forward
        val zb = b dot forward
        if (za < zNear && zb < zNear) return null
        if (za >= zNear && zb >= zNear) return a to b
        val m = a + (b - a) * ((zNear - za) / (zb - za))
        return if (za < zNear) m to b else a to m
    }

    /** Sutherland–Hodgman against the plane z = [zNear]. The result is empty if the whole polygon is behind it. */
    fun polygon(pts: List<Vec3>, forward: Vec3, zNear: Double): List<Vec3> {
        val out = ArrayList<Vec3>(pts.size + 2)
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            val za = a dot forward
            val zb = b dot forward
            val inA = za >= zNear
            val inB = zb >= zNear
            if (inA) out += a
            if (inA != inB) out += a + (b - a) * ((zNear - za) / (zb - za))
        }
        return out
    }

    /**
     * How close to the camera plane the clipping needs to be: points in front of the screen's corner direction are enough, because everything nearer
     * the plane projects outside the screen. Using this instead of a tiny constant keeps the projected coordinates small.
     * [halfDiagonalPx] is the distance from the centre to a corner, [focalPx] the focal length in pixels.
     */
    fun nearFor(halfDiagonalPx: Double, focalPx: Double): Double {
        val cosCorner = 1.0 / sqrt(1.0 + (halfDiagonalPx / focalPx) * (halfDiagonalPx / focalPx))
        return (cosCorner * 0.8).coerceIn(0.02, 0.5)
    }
}
