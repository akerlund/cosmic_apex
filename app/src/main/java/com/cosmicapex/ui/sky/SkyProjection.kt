package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.cosmicapex.astro.DEG
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.NearClip
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The camera of the sky for the current frame: a projection of local east-north-up directions onto the screen through one of the [SkyLens]es,
 * centred on the crosshair. [configure] is called once at the start of every frame; every layer then asks this object where a direction lands.
 *
 * With [SkyLens.RECTILINEAR] (gnomonic) a great circle is a straight line on the screen, so a chord between two directions is cut at the near
 * plane and drawn straight ([NearClip]). With the other lenses it is a curve: a great-circle piece longer than [SPLIT_DEG] is drawn in pieces
 * of at most [PIECE_DEG], each cut where it leaves the cap round the crosshair that holds the whole screen ([SkyLens.capCos], which [zNear] is
 * then). Nothing here allocates except [project] and [projectClipped], which return a new point, and the rectilinear clipping of a chord;
 * [projectInto] writes into a caller's array.
 */
class SkyProjection {
    var right = Vec3(1.0, 0.0, 0.0); private set
    var up = Vec3(0.0, 0.0, 1.0); private set
    var forward = Vec3(0.0, 1.0, 0.0); private set

    /** How the sphere is laid onto the screen (the side menu's "Projection"). */
    var lens = SkyLens.RECTILINEAR; private set
    private var rectilinear = true

    /** Focal length in pixels: [SkyLens.focal] of the shorter side and the field of view. */
    var focal = 1.0; private set

    /**
     * What is drawn: for [SkyLens.RECTILINEAR] the near plane `w · forward ≥ zNear` that chords are cut at ([NearClip]), and for the other
     * lenses the cosine of the cap round the crosshair, `w · forward ≥ zNear · |w|` ([SkyLens.capCos]), which may be negative.
     */
    var zNear = 0.02; private set
    var cx = 0f; private set
    var cy = 0f; private set
    var width = 0; private set
    var height = 0; private set

    /**
     * The camera for this frame: its axes in east-north-up, the screen's size, the degrees across its shorter side ([fovDeg]), how far down
     * the screen the crosshair is ([cyFraction] of the height, see [HorizonPlace]) and the [lens]. The crosshair is the centre of the
     * projection, where [forward] lands.
     */
    fun configure(
        right: Vec3, up: Vec3, forward: Vec3, widthPx: Int, heightPx: Int, fovDeg: Double, cyFraction: Float = 0.5f, lens: SkyLens = SkyLens.RECTILINEAR,
    ) {
        this.right = right; this.up = up; this.forward = forward
        this.lens = lens; rectilinear = lens == SkyLens.RECTILINEAR
        width = widthPx; height = heightPx
        cx = widthPx / 2f
        cy = heightPx * cyFraction
        focal = lens.focal(min(widthPx, heightPx), fovDeg)
        zNear = if (rectilinear) NearClip.nearFor(farthestCorner(), focal) else lens.capCos(farthestCorner(), focal)
    }

    /** How far the screen's farthest corner is from the crosshair, in pixels: half the diagonal when the crosshair is in the middle. */
    fun farthestCorner(): Double = cornerPx(width, height, cx, cy)

    /** The widest zoom the lens allows on this screen ([SkyLens.maxFovDeg]), as the last [configure] set it up. */
    fun maxFovDeg(): Double = lens.maxFovDeg(min(width, height), farthestCorner())

    /** The screen point of the direction [w], or null if it is behind the camera (or too close to the plane through it), or outside the cap. */
    fun project(w: Vec3): FloatArray? {
        val z = w dot forward
        if (if (rectilinear) z < 0.02 else z < zNear * w.length) return null
        return FloatArray(2).also { put(w.x, w.y, w.z, it, 0) }
    }

    /** Whether the direction [w] is in front of the near plane (inside the cap), so that [projectInto] gives its place (perhaps off the screen). */
    fun inFront(w: Vec3): Boolean {
        val z = w dot forward
        return if (rectilinear) z >= zNear else z >= zNear * w.length
    }

    /** Projection without the near-plane test, written into [out] (two floats) so that nothing is allocated. */
    fun projectInto(w: Vec3, out: FloatArray) = put(w.x, w.y, w.z, out, 0)

    /** Projection of the direction ([x], [y], [z]) in east-north-up, of any length, without the near-plane test, written into [out]. */
    fun projectInto(x: Double, y: Double, z: Double, out: FloatArray) = put(x, y, z, out, 0)

    /** Projection without the near-plane test, for points that have already been clipped. */
    fun projectClipped(w: Vec3): FloatArray = FloatArray(2).also { put(w.x, w.y, w.z, it, 0) }

    /** The screen point of the direction ([wx], [wy], [wz]) in east-north-up, of any length, written at [out] `[i]` and `[i + 1]`. */
    private fun put(wx: Double, wy: Double, wz: Double, out: FloatArray, i: Int) {
        val x = wx * right.x + wy * right.y + wz * right.z
        val y = wx * up.x + wy * up.y + wz * up.z
        val z = wx * forward.x + wy * forward.y + wz * forward.z
        val s = if (rectilinear) focal / z else lens.scale(x, y, z, focal)
        out[i] = (cx + s * x).toFloat()
        out[i + 1] = (cy - s * y).toFloat()
    }

    /**
     * Pixels per radian of the sky at the direction [w], across the direction from the crosshair ([SkyLens.pxPerRad]): a disc of angular
     * radius r there is `pxPerRad · tan r` pixels across. For [SkyLens.RECTILINEAR] and a unit [w] that is `focal / (w · forward)`.
     */
    fun pxPerRad(w: Vec3): Double {
        val n = w.length
        val z = (w dot forward) / n
        return if (rectilinear) focal / z else lens.pxPerRad(acos(z.coerceIn(-1.0, 1.0)), focal)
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
    private val scratch2 = FloatArray(2)
    private val linePath by lazy(LazyThreadSafetyMode.NONE) { Path() }      // made when first drawn, so that the tests need no Android

    // ---------- great-circle pieces through a lens other than the rectilinear one ([arc])
    private val arcPts = FloatArray(2 * (MAX_PIECES + 4))
    private val arcRuns = IntArray(MAX_PIECES + 3)      // the index in arcPts (in points) where each run starts
    private var arcRunCount = 0
    private var arcPtCount = 0
    private var arcStartsIn = false                     // whether the piece's start, and its end, are inside the cap
    private var arcEndsIn = false

    /** How many pieces the great-circle piece from [a] to [b] is drawn in: one up to [SPLIT_DEG], else pieces of at most [PIECE_DEG]. */
    fun pieces(a: Vec3, b: Vec3): Int {
        if (rectilinear) return 1
        val deg = acos(((a dot b) / sqrt((a dot a) * (b dot b))).coerceIn(-1.0, 1.0)) / DEG
        return if (deg <= SPLIT_DEG) 1 else min(MAX_PIECES, ceil(deg / PIECE_DEG).toInt())
    }

    /**
     * Fills [arcPts] with the screen points of the great-circle piece from [a] to [b] where it is inside the cap, as runs ([arcRuns]): in
     * [pieces] steps along the chord (a point on the chord is a direction on the great circle, and the lens does not mind its length), and
     * where a step leaves or enters the cap, at the crossing, found along that step (at most [PIECE_DEG] long). A piece that passes behind
     * the camera can leave the cap and come back, which makes two runs.
     */
    private fun arc(a: Vec3, b: Vec3) {
        arcRunCount = 0; arcPtCount = 0
        val n = pieces(a, b)
        val fx = forward.x; val fy = forward.y; val fz = forward.z
        var px = 0.0; var py = 0.0; var pz = 0.0; var pd = 0.0
        var inPrev = false; var open = false
        for (k in 0..n) {
            val t = k.toDouble() / n
            val x = a.x + (b.x - a.x) * t; val y = a.y + (b.y - a.y) * t; val z = a.z + (b.z - a.z) * t
            val d = x * fx + y * fy + z * fz - zNear * sqrt(x * x + y * y + z * z)     // ≥ 0 inside the cap
            val inNow = d >= 0
            if (k == 0) arcStartsIn = inNow
            if (k > 0 && inNow != inPrev) {
                val u = pd / (pd - d)
                if (!inPrev) { arcRuns[arcRunCount++] = arcPtCount; open = true }
                put(px + (x - px) * u, py + (y - py) * u, pz + (z - pz) * u, arcPts, 2 * arcPtCount++)
                if (inPrev) open = false
            }
            if (inNow) {
                if (!open) { arcRuns[arcRunCount++] = arcPtCount; open = true }
                put(x, y, z, arcPts, 2 * arcPtCount++)
            }
            px = x; py = y; pz = z; pd = d; inPrev = inNow
        }
        arcEndsIn = inPrev
    }

    private fun runEnd(r: Int) = if (r + 1 < arcRunCount) arcRuns[r + 1] else arcPtCount

    /**
     * Draws the great-circle piece from [a] to [b] with [paint]: cut at the near plane ([SkyLens.RECTILINEAR]) or at the cap and curved
     * (the other lenses). A rectilinear piece longer than [maxLenPx] on the screen is left out.
     */
    fun line(c: Canvas, a: Vec3, b: Vec3, paint: Paint, maxLenPx: Float = Float.MAX_VALUE) {
        if (rectilinear) {
            val seg = NearClip.segment(a, b, forward, zNear) ?: return
            projectInto(seg.first, scratch); projectInto(seg.second, scratch2)
            if (hypot(scratch2[0] - scratch[0], scratch2[1] - scratch[1]) > maxLenPx) return
            c.drawLine(scratch[0], scratch[1], scratch2[0], scratch2[1], paint)
            return
        }
        arc(a, b)
        for (r in 0 until arcRunCount) {
            val s = arcRuns[r]; val e = runEnd(r)
            if (e - s < 2) continue
            if (e - s == 2) { c.drawLine(arcPts[2 * s], arcPts[2 * s + 1], arcPts[2 * s + 2], arcPts[2 * s + 3], paint); continue }
            linePath.reset()
            linePath.moveTo(arcPts[2 * s], arcPts[2 * s + 1])
            for (i in s + 1 until e) linePath.lineTo(arcPts[2 * i], arcPts[2 * i + 1])
            c.drawPath(linePath, paint)
        }
    }

    /** Adds the great-circle piece from [a] to [b] to [path], cut and curved as [line] draws it, so that many pieces are drawn in one call. */
    fun lineInto(path: Path, a: Vec3, b: Vec3) {
        if (rectilinear) {
            val seg = NearClip.segment(a, b, forward, zNear) ?: return
            projectInto(seg.first, scratch); path.moveTo(scratch[0], scratch[1])
            projectInto(seg.second, scratch); path.lineTo(scratch[0], scratch[1])
            return
        }
        arc(a, b)
        for (r in 0 until arcRunCount) {
            val s = arcRuns[r]; val e = runEnd(r)
            if (e - s < 2) continue
            path.moveTo(arcPts[2 * s], arcPts[2 * s + 1])
            for (i in s + 1 until e) path.lineTo(arcPts[2 * i], arcPts[2 * i + 1])
        }
    }

    /**
     * Polyline through directions, drawn with [paint]. Segments that cross the near plane (or the cap) are cut there instead of being dropped.
     * [path] is reused by the caller so that nothing is allocated for the usual case, where nothing needs clipping.
     */
    fun polyline(c: Canvas, pts: List<Vec3>, path: Path, paint: Paint) {
        path.reset()
        if (!rectilinear) {
            var penDown = false
            for (i in 0 until pts.size - 1) {
                arc(pts[i], pts[i + 1])
                for (r in 0 until arcRunCount) {
                    val s = arcRuns[r]; val e = runEnd(r)
                    val goesOn = r == 0 && penDown && arcStartsIn
                    if (goesOn) path.lineTo(arcPts[2 * s], arcPts[2 * s + 1]) else path.moveTo(arcPts[2 * s], arcPts[2 * s + 1])
                    for (k in s + 1 until e) path.lineTo(arcPts[2 * k], arcPts[2 * k + 1])
                }
                penDown = arcEndsIn
            }
            c.drawPath(path, paint)
            return
        }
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
        if (!rectilinear) {
            var penDown = false
            for (i in 0 until pts.size - 1) {
                arc(pts[i], pts[i + 1])
                for (r in 0 until arcRunCount) {
                    val s = arcRuns[r]; val e = runEnd(r)
                    if (!(r == 0 && penDown && arcStartsIn)) dots.start(arcPts[2 * s], arcPts[2 * s + 1]) else dots.lineTo(arcPts[2 * s], arcPts[2 * s + 1])
                    for (k in s + 1 until e) dots.lineTo(arcPts[2 * k], arcPts[2 * k + 1])
                }
                penDown = arcEndsIn
            }
            c.drawPoints(dots.points, 0, dots.size, paint)
            return
        }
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

    /** The points of the last [arc], for the tests: how many runs, and how many points in all. */
    internal val lastArcRuns get() = arcRunCount
    internal val lastArcPoints get() = arcPtCount

    /** Runs [arc] alone, for the tests, and the points of its runs. */
    internal fun arcForTest(a: Vec3, b: Vec3) = arc(a, b)
    internal fun arcRunForTest(r: Int) = arcRuns[r] until runEnd(r)
    internal fun arcPointForTest(i: Int) = floatArrayOf(arcPts[2 * i], arcPts[2 * i + 1])

    companion object {
        /** A great-circle piece up to this long is drawn straight with every lens. */
        const val SPLIT_DEG = 3.0

        /** A longer one is drawn in pieces of at most this. */
        const val PIECE_DEG = 2.0

        /** At most this many pieces (180° in steps of 2°). */
        const val MAX_PIECES = 90

        /** How far the farthest corner of a [w] × [h] screen is from the crosshair at ([x], [y]). */
        fun cornerPx(w: Int, h: Int, x: Float, y: Float): Double = hypot(maxOf(x, w - x).toDouble(), maxOf(y, h - y).toDouble())
    }
}
