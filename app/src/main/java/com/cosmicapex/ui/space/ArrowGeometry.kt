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
 * An arrow that would be less than [stubPx] long on the screen seen from the side (both ends in front of the camera) is *exaggerated*: it is
 * replaced by a stub that long seen from the side and flagged, so that it can be drawn as "not to scale". Only that is a stub: an arrow that
 * is short on the screen because the camera cut it, or because the view looks along it, is not. Far out an arrow can instead be given a
 * length of its own, the same for all, and then only shows a direction. A stub and a direction both run from A along the arrow in the
 * world, so that seen along their length they are shorter, as any line in the scene is, and keep their direction as the camera turns (one
 * drawn that long on the screen outright would swing round A whenever it is seen nearly end-on, and has no direction at all exactly
 * end-on).
 */
object ArrowGeometry {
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
     * [stubPx] is the length of a stub and the length below which an arrow becomes one, both seen from the side at A's distance. A finite
     * [lengthPx] draws the arrow from A in its own direction in the world, whatever its length there, as long as it would be on the screen seen
     * from the side at A's distance: a direction only, not a stub. Seen along its length a stub or a direction is shorter and points to or from
     * the middle of the picture. A must then be in front of the camera.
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
        if (fixed && za < near) return null
        val dx = b[0] - a[0]; val dy = b[1] - a[1]; val dz = b[2] - a[2]
        val l = Math.sqrt(dx * dx + dy * dy + dz * dz)
        // a stub: both ends in front of the camera, and shorter than a stub seen from the side at A's depth
        val exaggerated = !fixed && za >= near && b[0] * cam.fX + b[1] * cam.fY + b[2] * cam.fZ >= near && l * cam.focal / za < stubPx
        if (fixed || exaggerated) {
            // a direction or a stub: B moves along the arrow to where the arrow is that long seen from the side at A's depth
            if (l <= 0.0) return null
            val k = (if (fixed) lengthPx else stubPx) * za / (cam.focal * l)
            b[0] = a[0] + dx * k; b[1] = a[1] + dy * k; b[2] = a[2] + dz * k
        }
        val zb = b[0] * cam.fX + b[1] * cam.fY + b[2] * cam.fZ
        val aIn = za >= near; val bIn = zb >= near
        if (!aIn && !bIn) return null
        val pa = project(cam, a, za); val pb = project(cam, b, zb)
        var sx0: Double; var sy0: Double; var sx1: Double; var sy1: Double
        var startCut = false; var endCut = false
        if (aIn && bIn) {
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
        val tip = if (bIn) pb else doubleArrayOf(Double.NaN, Double.NaN)
        return Placed(
            out[0], out[1], out[2], out[3], startCut, endCut,
            if (aIn) pa[0] else Double.NaN, if (aIn) pa[1] else Double.NaN, tip[0], tip[1], exaggerated,
        )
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
