package com.cosmicapex.ui.space

import com.cosmicapex.astro.Vec3

/**
 * A polyline in the world as the strokes that are on the screen: cut where it passes the camera's near plane, projected with the camera's basis,
 * and cut at the edges of the screen plus a margin (the margin keeps a stroke that leaves the screen long enough to be dashed or capped properly).
 *
 * It allocates nothing while it works, and it works out each point once, not once for each of the two segments that meet there. The first version
 * made about three objects per segment, which was a few thousand a frame while the camera moved (the rings and the orbits of the solar system).
 * The result is the same, line for line: see the test.
 */
class ScreenPolyline {
    /** Where the strokes go: a path in the view, a list in the tests. */
    interface Sink {
        fun moveTo(x: Float, y: Float)
        fun lineTo(x: Float, y: Float)
    }

    // the camera: where it is (in the unit of the points), its basis, and the projection
    private var eyeX = 0.0; private var eyeY = 0.0; private var eyeZ = 0.0
    private var fX = 0.0; private var fY = 0.0; private var fZ = 1.0
    private var rX = 1.0; private var rY = 0.0; private var rZ = 0.0
    private var uX = 0.0; private var uY = 1.0; private var uZ = 0.0
    private var focal = 1.0
    private var cx = 0.0; private var cy = 0.0          // the centre of the screen, in pixels
    private var near = 0.0
    private var xMin = 0f; private var xMax = 0f; private var yMin = 0f; private var yMax = 0f

    /** Sets the camera for the polylines that follow. [cx] and [cy] are the centre of the screen, [margin] how far outside it the strokes go on. */
    fun setCamera(
        eye: Vec3, forward: Vec3, right: Vec3, up: Vec3, focal: Double, cx: Double, cy: Double, near: Double,
        width: Float, height: Float, margin: Float,
    ) {
        eyeX = eye.x; eyeY = eye.y; eyeZ = eye.z
        fX = forward.x; fY = forward.y; fZ = forward.z
        rX = right.x; rY = right.y; rZ = right.z
        uX = up.x; uY = up.y; uZ = up.z
        this.focal = focal; this.cx = cx; this.cy = cy; this.near = near
        xMin = -margin; xMax = width + margin; yMin = -margin; yMax = height + margin
    }

    /** The same, from the Space camera: its centre is the one every layer uses (a Double, 540.5 for a width of 1,081). */
    fun setCamera(cam: SpaceCamera, near: Double, margin: Float) = setCamera(
        Vec3(cam.eyeX, cam.eyeY, cam.eyeZ), Vec3(cam.fX, cam.fY, cam.fZ), Vec3(cam.rX, cam.rY, cam.rZ), Vec3(cam.uX, cam.uY, cam.uZ),
        cam.focal, cam.centreX, cam.centreY, near, cam.width, cam.height, margin,
    )

    private var t0 = 0.0
    private var t1 = 1.0

    /** One edge of the Liang–Barsky clip. */
    private fun edge(p: Double, q: Double): Boolean {
        if (p == 0.0) return q >= 0
        val r = q / p
        if (p < 0) { if (r > t1) return false; if (r > t0) t0 = r } else { if (r < t0) return false; if (r < t1) t1 = r }
        return true
    }

    /** Sends the strokes of [pts] (joined end to start if [closed]) to [sink]. */
    fun build(pts: List<Vec3>, closed: Boolean, sink: Sink) {
        val n = pts.size
        if (n < 2) return
        val segs = if (closed) n else n - 1
        var open = false
        var ax = pts[0].x - eyeX; var ay = pts[0].y - eyeY; var az = pts[0].z - eyeZ
        var za = ax * fX + ay * fY + az * fZ
        for (i in 0 until segs) {
            val q = pts[if (i + 1 == n) 0 else i + 1]
            val bx = q.x - eyeX; val by = q.y - eyeY; val bz = q.z - eyeZ
            val zb = bx * fX + by * fY + bz * fZ
            val inA = za >= near
            val inB = zb >= near
            if (!inA && !inB) {
                open = false
            } else {
                var sx0 = ax; var sy0 = ay; var sz0 = az
                var sx1 = bx; var sy1 = by; var sz1 = bz
                if (!(inA && inB)) {
                    val k = (near - za) / (zb - za)
                    val mx = ax + (bx - ax) * k; val my = ay + (by - ay) * k; val mz = az + (bz - az) * k
                    if (!inA) { sx0 = mx; sy0 = my; sz0 = mz } else { sx1 = mx; sy1 = my; sz1 = mz }
                }
                val z0 = sx0 * fX + sy0 * fY + sz0 * fZ
                val z1 = sx1 * fX + sy1 * fY + sz1 * fZ
                val x0 = (cx + focal * (sx0 * rX + sy0 * rY + sz0 * rZ) / z0).toFloat()
                val y0 = (cy - focal * (sx0 * uX + sy0 * uY + sz0 * uZ) / z0).toFloat()
                val x1 = (cx + focal * (sx1 * rX + sy1 * rY + sz1 * rZ) / z1).toFloat()
                val y1 = (cy - focal * (sx1 * uX + sy1 * uY + sz1 * uZ) / z1).toFloat()
                // Liang–Barsky against the screen plus the margin
                val dx = (x1 - x0).toDouble(); val dy = (y1 - y0).toDouble()
                t0 = 0.0; t1 = 1.0
                if (edge(-dx, x0 - xMin.toDouble()) && edge(dx, xMax - x0.toDouble()) && edge(-dy, y0 - yMin.toDouble()) && edge(dy, yMax - y0.toDouble())) {
                    val movedStart = t0 > 0.0
                    val movedEnd = t1 < 1.0
                    if (!open || movedStart) sink.moveTo((x0 + t0 * dx).toFloat(), (y0 + t0 * dy).toFloat())
                    sink.lineTo((x0 + t1 * dx).toFloat(), (y0 + t1 * dy).toFloat())
                    // the next segment goes on from this one's end only if neither the near plane nor the screen cut it off
                    open = !(inA && !inB) && !movedEnd
                } else {
                    open = false
                }
            }
            ax = bx; ay = by; az = bz; za = zb
        }
    }
}
