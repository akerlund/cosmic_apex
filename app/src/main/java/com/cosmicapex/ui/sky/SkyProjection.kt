package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.cosmicapex.astro.DEG
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.NearClip
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.tan

/**
 * The camera of the sky for the current frame: a gnomonic (rectilinear) projection of local east-north-up directions onto the screen.
 * [configure] is called once at the start of every frame; every layer then asks this object where a direction lands.
 * Nothing here allocates except [project] and [projectClipped], which return a new point; [projectInto] writes into a caller's array.
 */
class SkyProjection {
    var right = Vec3(1.0, 0.0, 0.0); private set
    var up = Vec3(0.0, 0.0, 1.0); private set
    var forward = Vec3(0.0, 1.0, 0.0); private set

    /** Focal length in pixels. */
    var focal = 1.0; private set

    /** Near plane for clipping, see [NearClip]. */
    var zNear = 0.02; private set
    var cx = 0f; private set
    var cy = 0f; private set
    var width = 0; private set
    var height = 0; private set

    /**
     * The camera for this frame: its axes in east-north-up, the screen's size, the degrees across its shorter side ([fovDeg]), and how far down
     * the screen the crosshair is ([cyFraction] of the height, see [HorizonPlace]). The crosshair is the centre of the projection, where
     * [forward] lands.
     */
    fun configure(right: Vec3, up: Vec3, forward: Vec3, widthPx: Int, heightPx: Int, fovDeg: Double, cyFraction: Float = 0.5f) {
        this.right = right; this.up = up; this.forward = forward
        width = widthPx; height = heightPx
        cx = widthPx / 2f
        cy = heightPx * cyFraction
        focal = (min(widthPx, heightPx) / 2.0) / tan(fovDeg * DEG / 2)
        zNear = NearClip.nearFor(farthestCorner(), focal)
    }

    /** How far the screen's farthest corner is from the crosshair, in pixels: half the diagonal when the crosshair is in the middle. */
    fun farthestCorner(): Double = hypot(maxOf(cx, width - cx).toDouble(), maxOf(cy, height - cy).toDouble())

    /** The screen point of the direction [w], or null if it is behind the camera (or too close to the plane through it). */
    fun project(w: Vec3): FloatArray? {
        val z = w dot forward
        if (z < 0.02) return null
        return floatArrayOf(
            (cx + focal * (w dot right) / z).toFloat(),
            (cy - focal * (w dot up) / z).toFloat(),
        )
    }

    /** Whether the direction [w] is in front of the near plane, so that [projectInto] gives its place (perhaps off the screen). */
    fun inFront(w: Vec3) = (w dot forward) >= zNear

    /** Projection without the near-plane test, written into [out] (two floats) so that nothing is allocated. */
    fun projectInto(w: Vec3, out: FloatArray) {
        val z = w dot forward
        out[0] = (cx + focal * (w dot right) / z).toFloat()
        out[1] = (cy - focal * (w dot up) / z).toFloat()
    }

    /** Projection without the near-plane test, for points that have already been clipped. */
    fun projectClipped(w: Vec3): FloatArray {
        val z = w dot forward
        return floatArrayOf((cx + focal * (w dot right) / z).toFloat(), (cy - focal * (w dot up) / z).toFloat())
    }

    fun onScreen(p: FloatArray?, margin: Float = 0f) =
        p != null && p[0] > margin && p[0] < width - margin && p[1] > margin && p[1] < height - margin

    /**
     * True if the segment from ([x0], [y0]) to ([x1], [y1]) may show on the screen: its bounding box overlaps the screen widened by [margin].
     * A cheap test that can only err towards true (a long diagonal past a corner), which costs a few frames and never hides anything.
     */
    fun segmentMayShow(x0: Float, y0: Float, x1: Float, y1: Float, margin: Float = 0f) =
        maxOf(x0, x1) > -margin && minOf(x0, x1) < width + margin && maxOf(y0, y1) > -margin && minOf(y0, y1) < height + margin

    /** The screen point of [w] if it is in front of the camera and at least [margin] pixels inside the screen (a negative margin lets it be outside), else null. */
    fun projectOnScreen(w: Vec3, margin: Float = 0f): FloatArray? = project(w)?.takeIf { onScreen(it, margin) }

    private val scratch = FloatArray(2)

    /**
     * Polyline through directions, drawn with [paint]. Segments that cross the near plane are cut there instead of being dropped.
     * [path] is reused by the caller so that nothing is allocated for the usual case, where nothing needs clipping.
     */
    fun polyline(c: Canvas, pts: List<Vec3>, path: Path, paint: Paint) {
        path.reset()
        var open = false
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]
            if ((a dot forward) >= zNear && (b dot forward) >= zNear) {      // the usual case: nothing to clip, nothing to allocate
                if (!open) { projectInto(a, scratch); path.moveTo(scratch[0], scratch[1]) }
                projectInto(b, scratch); path.lineTo(scratch[0], scratch[1])
                open = true
                continue
            }
            val seg = NearClip.segment(a, b, forward, zNear)
            if (seg == null) { open = false; continue }
            if (!open) { val p = projectClipped(seg.first); path.moveTo(p[0], p[1]) }
            val q = projectClipped(seg.second)
            path.lineTo(q[0], q[1])
            open = seg.second === b
        }
        c.drawPath(path, paint)
    }

    /**
     * Dots along a polyline through directions, drawn with [paint] (round caps, so that a point is a round dot), the same way as [polyline] cuts it at the
     * near plane. Each stretch in front of the camera is a piece of its own, and the distance along it starts at 0 where it starts. Only the dots inside
     * the screen and [margin] pixels round it are made; [dots] holds them and is drawn in one call.
     */
    fun dottedPolyline(c: Canvas, pts: List<Vec3>, dots: DotLine, paint: Paint, margin: Float) {
        dots.begin(-margin, width + margin, -margin, height + margin)
        var open = false
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]
            if ((a dot forward) >= zNear && (b dot forward) >= zNear) {
                if (!open) { projectInto(a, scratch); dots.start(scratch[0], scratch[1]) }
                projectInto(b, scratch); dots.lineTo(scratch[0], scratch[1])
                open = true
                continue
            }
            val seg = NearClip.segment(a, b, forward, zNear)
            if (seg == null) { open = false; continue }
            if (!open) { val p = projectClipped(seg.first); dots.start(p[0], p[1]) }
            val q = projectClipped(seg.second)
            dots.lineTo(q[0], q[1])
            open = seg.second === b
        }
        c.drawPoints(dots.points, 0, dots.size, paint)
    }
}
