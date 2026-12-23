package com.cosmicapex.ui.space

import kotlin.math.hypot

/**
 * Where an arrow of the Space view (a body's velocity times a time window) is on the screen. Pure maths, no Android.
 *
 * The arrow is a segment A–B in the world. It is cut in 3D against the camera's near plane first, because a point behind the camera has no
 * place on the screen and its projection would put the arrow on the wrong side; only then are the two remaining ends projected, and the
 * projected segment is cut to the screen. The result says which ends are the real A and B and which are cuts, so that a cut end gets no
 * arrowhead, and what the user can tap is exactly the visible segment.
 *
 * An arrow that is less than [stubPx] long on the screen (both ends in front of the camera) is *exaggerated*: it is replaced by a stub of that
 * length in the arrow's direction and flagged, so that it can be drawn as "not to scale". Only that is a stub: an arrow that is short on the screen
 * because the camera cut it is not. Far out an arrow can instead be given a length of its own, the same for all, and then only shows a
 * direction: it is that long on the screen seen from the side, and shorter seen along its length, as any line in the scene is.
 */
object ArrowGeometry {
    /**
     * The shortest projected length, in px, that still gives a direction. Screen coordinates are around 10^3 and a double resolves 10^-13 there, so
     * 10^-6 px leaves seven digits of the direction; anything shorter is rounding noise.
     */
    private const val MIN_DIRECTION_PX = 1e-6

    class Placed(
        /** The visible part of the segment, in screen px, from the A side to the B side. */
        val x0: Double, val y0: Double, val x1: Double, val y1: Double,
        /** The end at A / at B is a cut (near plane or screen edge), not the real end. A cut B end gets no head. */
        val startCut: Boolean, val endCut: Boolean,
        /** A and B on the screen (the real ends) if they are in front of the camera, whether or not they are inside the screen; else NaN. */
        val startX: Double, val startY: Double, val tipX: Double, val tipY: Double,
        /** Drawn as a stub of fixed length because the real arrow is too short to see: not to scale. */
        val exaggerated: Boolean,
    ) {
        val length get() = hypot(x1 - x0, y1 - y0)
    }

    /**
     * The arrow from A=([ax],[ay],[az]) to B=([bx],[by],[bz]) (light-years) as seen by [cam], or null if no part of it can be seen.
     * [stubPx] is the length of a stub and the length below which an arrow becomes one. A finite [lengthPx] draws the arrow from A in its own
     * direction in the world, whatever its length there, as long as it would be on the screen seen from the side at A's distance: a direction
     * only, not a stub. Seen along its length it is shorter and points to or from the middle of the picture, and it keeps its direction as the
     * camera turns (one drawn that long on the screen outright would swing round A whenever it is seen nearly end-on). A must then be in front
     * of the camera.
     */
    fun place(
        cam: SpaceCamera, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, stubPx: Double, lengthPx: Double = Double.NaN,
    ): Placed? {
        val near = nearPlane(cam)
        // camera-relative coordinates, depth along the view direction
        val a = doubleArrayOf(ax - cam.eyeX, ay - cam.eyeY, az - cam.eyeZ)
        val b = doubleArrayOf(bx - cam.eyeX, by - cam.eyeY, bz - cam.eyeZ)
        val za = a[0] * cam.fX + a[1] * cam.fY + a[2] * cam.fZ
        val fixed = lengthPx.isFinite()
        if (fixed) {
            // a direction only: B moves along the arrow to where the arrow is lengthPx long seen from the side at A's depth
            if (za < near) return null
            val dx = b[0] - a[0]; val dy = b[1] - a[1]; val dz = b[2] - a[2]
            val l = Math.sqrt(dx * dx + dy * dy + dz * dz)
            if (l <= 0.0) return null
            val k = lengthPx * za / (cam.focal * l)
            b[0] = a[0] + dx * k; b[1] = a[1] + dy * k; b[2] = a[2] + dz * k
        }
        val zb = b[0] * cam.fX + b[1] * cam.fY + b[2] * cam.fZ
        val aIn = za >= near; val bIn = zb >= near
        if (!aIn && !bIn) return null
        val pa = project(cam, a, za); val pb = project(cam, b, zb)
        var exaggerated = false
        var sx0: Double; var sy0: Double; var sx1: Double; var sy1: Double
        var startCut = false; var endCut = false
        val len = if (aIn && bIn) hypot(pb[0] - pa[0], pb[1] - pa[1]) else Double.NaN
        if (!fixed && aIn && bIn && len < stubPx) {
            // too short to see (a stub): a segment of the stub's length in the screen direction of the arrow at A
            val u = screenDirection(cam, a, b, near, pa, pb) ?: return null
            exaggerated = true
            sx0 = pa[0]; sy0 = pa[1]; sx1 = pa[0] + u[0] * stubPx; sy1 = pa[1] + u[1] * stubPx
        } else if (aIn && bIn) {
            sx0 = pa[0]; sy0 = pa[1]; sx1 = pb[0]; sy1 = pb[1]
        } else {
            // one end behind the near plane: cut the 3D segment where it crosses the plane, then project the cut
            val k = (near - za) / (zb - za)
            val m = doubleArrayOf(a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k)
            val pm = project(cam, m, near)
            if (aIn) { sx0 = pa[0]; sy0 = pa[1]; sx1 = pm[0]; sy1 = pm[1]; endCut = true }
            else { sx0 = pm[0]; sy0 = pm[1]; sx1 = pb[0]; sy1 = pb[1]; startCut = true }
        }
        val out = DoubleArray(5)
        if (!LightTrail.clip(sx0, sy0, sx1, sy1, 0.0, 0.0, cam.width.toDouble(), cam.height.toDouble(), out)) return null
        if (out[0] != sx0 || out[1] != sy0) startCut = true
        if (out[4] > 0.5) endCut = true
        val tip = if (exaggerated) doubleArrayOf(sx1, sy1) else if (bIn) pb else doubleArrayOf(Double.NaN, Double.NaN)
        return Placed(
            out[0], out[1], out[2], out[3], startCut, endCut,
            if (aIn) pa[0] else Double.NaN, if (aIn) pa[1] else Double.NaN, tip[0], tip[1], exaggerated,
        )
    }

    /**
     * The unit direction on the screen of the arrow from A ([a], camera-relative, on the screen at [pa]) towards B ([b], on the screen at [pb]),
     * or null for an arrow of no length. It is found from a point further along the arrow, at 2 % of the camera's
     * distance; where that point is too close to A on the screen (or behind the near plane) the projected A–B is the same line and gives the same
     * direction. Only an arrow that points exactly along the line of sight has neither, and is drawn upwards.
     */
    private fun screenDirection(cam: SpaceCamera, a: DoubleArray, b: DoubleArray, near: Double, pa: DoubleArray, pb: DoubleArray): DoubleArray? {
        val dx = b[0] - a[0]; val dy = b[1] - a[1]; val dz = b[2] - a[2]
        val l = Math.sqrt(dx * dx + dy * dy + dz * dz)
        if (l <= 0.0) return null
        val k = cam.distanceLy * 0.02 / l
        val c = doubleArrayOf(a[0] + dx * k, a[1] + dy * k, a[2] + dz * k)
        val zc = c[0] * cam.fX + c[1] * cam.fY + c[2] * cam.fZ
        val pc = if (zc >= near) project(cam, c, zc) else null
        val sl = if (pc != null) hypot(pc[0] - pa[0], pc[1] - pa[1]) else 0.0
        if (pc != null && sl >= MIN_DIRECTION_PX) return doubleArrayOf((pc[0] - pa[0]) / sl, (pc[1] - pa[1]) / sl)
        val len = hypot(pb[0] - pa[0], pb[1] - pa[1])
        if (len >= MIN_DIRECTION_PX) return doubleArrayOf((pb[0] - pa[0]) / len, (pb[1] - pa[1]) / len)
        return doubleArrayOf(0.0, -1.0)
    }

    /**
     * How long the arrow from A to B would be on the screen seen from the side at A's distance, in px: its length in the world times the
     * camera's focal length over A's depth. NaN if A is behind the camera's near plane. The length a direction only is given ([place]'s
     * lengthPx) is measured in the same way, so that an arrow going over from its length to scale to a direction changes smoothly.
     */
    fun sideOnPx(cam: SpaceCamera, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double): Double {
        val za = (ax - cam.eyeX) * cam.fX + (ay - cam.eyeY) * cam.fY + (az - cam.eyeZ) * cam.fZ
        if (za < nearPlane(cam)) return Double.NaN
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        return Math.sqrt(dx * dx + dy * dy + dz * dz) * cam.focal / za
    }

    /** The camera's near plane, in light-years in front of the eye: a thousandth of its distance from the focus. */
    private fun nearPlane(cam: SpaceCamera) = cam.distanceLy * 1e-3

    private fun project(cam: SpaceCamera, r: DoubleArray, z: Double): DoubleArray = doubleArrayOf(
        cam.centreX + cam.focal * (r[0] * cam.rX + r[1] * cam.rY + r[2] * cam.rZ) / z,
        cam.centreY - cam.focal * (r[0] * cam.uX + r[1] * cam.uY + r[2] * cam.uZ) / z,
    )
}
