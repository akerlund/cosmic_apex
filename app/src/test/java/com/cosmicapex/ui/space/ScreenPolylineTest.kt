package com.cosmicapex.ui.space

import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.NearClip
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [ScreenPolyline] must draw exactly what the first version drew: the same strokes, in the same order. The first version is written out here. */
class ScreenPolylineTest {
    private class Rec : ScreenPolyline.Sink {
        val ops = ArrayList<String>()
        override fun moveTo(x: Float, y: Float) { ops += "M $x $y" }
        override fun lineTo(x: Float, y: Float) { ops += "L $x $y" }
    }

    private class Cam(
        val eye: Vec3, val f: Vec3, val r: Vec3, val u: Vec3, val focal: Double, val w: Int, val h: Int, val near: Double, val margin: Float,
    ) {
        fun setOn(p: ScreenPolyline) = p.setCamera(eye, f, r, u, focal, w / 2.0, h / 2.0, near, w.toFloat(), h.toFloat(), margin)
    }

    private fun randomCam(rnd: Random): Cam {
        val yaw = rnd.nextDouble(0.0, 6.28); val pitch = rnd.nextDouble(-1.4, 1.4)
        val f = Vec3(cos(pitch) * cos(yaw), cos(pitch) * sin(yaw), sin(pitch))
        val up0 = Vec3(0.0, 0.0, 1.0)
        val r = (f cross up0).normalized()
        val u = r cross f
        val w = rnd.nextInt(500, 1200); val h = rnd.nextInt(900, 2400)
        return Cam(Vec3(rnd.nextDouble(-3.0, 3.0), rnd.nextDouble(-3.0, 3.0), rnd.nextDouble(-3.0, 3.0)), f, r, u, rnd.nextDouble(300.0, 1500.0), w, h, rnd.nextDouble(0.001, 0.5), 60f * rnd.nextFloat() * 3f)
    }

    /** The first version, as it was in SpaceView: Vec3 objects, NearClip.segment, and a Liang–Barsky clip with a local function. */
    private fun reference(cam: Cam, pts: List<Vec3>, closed: Boolean, sink: ScreenPolyline.Sink) {
        fun rel(p: Vec3) = Vec3(p.x - cam.eye.x, p.y - cam.eye.y, p.z - cam.eye.z)
        fun proj(r: Vec3, out: FloatArray) {
            val z = r.x * cam.f.x + r.y * cam.f.y + r.z * cam.f.z
            out[0] = (cam.w / 2.0 + cam.focal * (r.x * cam.r.x + r.y * cam.r.y + r.z * cam.r.z) / z).toFloat()
            out[1] = (cam.h / 2.0 - cam.focal * (r.x * cam.u.x + r.y * cam.u.y + r.z * cam.u.z) / z).toFloat()
        }
        val out = FloatArray(4)
        var movedStart = false; var movedEnd = false
        fun clip(x0: Float, y0: Float, x1: Float, y1: Float): Boolean {
            val xmin = -cam.margin; val xmax = cam.w + cam.margin; val ymin = -cam.margin; val ymax = cam.h + cam.margin
            val dx = (x1 - x0).toDouble(); val dy = (y1 - y0).toDouble()
            var t0 = 0.0; var t1 = 1.0
            fun edge(p: Double, q: Double): Boolean {
                if (p == 0.0) return q >= 0
                val r = q / p
                if (p < 0) { if (r > t1) return false; if (r > t0) t0 = r } else { if (r < t0) return false; if (r < t1) t1 = r }
                return true
            }
            if (!(edge(-dx, x0 - xmin.toDouble()) && edge(dx, xmax - x0.toDouble()) && edge(-dy, y0 - ymin.toDouble()) && edge(dy, ymax - y0.toDouble()))) return false
            movedStart = t0 > 0.0; movedEnd = t1 < 1.0
            out[0] = (x0 + t0 * dx).toFloat(); out[1] = (y0 + t0 * dy).toFloat(); out[2] = (x0 + t1 * dx).toFloat(); out[3] = (y0 + t1 * dy).toFloat()
            return true
        }
        val a2 = FloatArray(2); val b2 = FloatArray(2)
        var open = false
        val n = if (closed) pts.size else pts.size - 1
        for (i in 0 until n) {
            val a = rel(pts[i]); val b = rel(pts[(i + 1) % pts.size])
            val seg = NearClip.segment(a, b, cam.f, cam.near)
            if (seg == null) { open = false; continue }
            proj(seg.first, a2); proj(seg.second, b2)
            if (!clip(a2[0], a2[1], b2[0], b2[1])) { open = false; continue }
            if (!open || movedStart) sink.moveTo(out[0], out[1])
            sink.lineTo(out[2], out[3])
            open = seg.second === b && !movedEnd
        }
    }

    private fun randomPoints(rnd: Random, n: Int, spread: Double): List<Vec3> =
        List(n) { Vec3(rnd.nextDouble(-spread, spread), rnd.nextDouble(-spread, spread), rnd.nextDouble(-spread, spread)) }

    @Test fun drawsTheSameStrokesAsTheFirstVersion() {
        val rnd = Random(20261221)
        var strokes = 0
        repeat(400) {
            val cam = randomCam(rnd)
            val pts = randomPoints(rnd, rnd.nextInt(2, 160), rnd.nextDouble(0.5, 30.0))
            val closed = rnd.nextBoolean()
            val want = Rec(); reference(cam, pts, closed, want)
            val got = Rec(); val p = ScreenPolyline(); cam.setOn(p); p.build(pts, closed, got)
            assertEquals("run $it (closed=$closed, ${pts.size} points)", want.ops, got.ops)
            strokes += want.ops.size
        }
        assertTrue("the test must draw something to be worth anything", strokes > 2000)
    }

    @Test fun aRingAroundTheCameraIsTheSameToo() {
        // a ring that surrounds the camera: some segments are in front of it and some behind, and the ones that cross the plane are cut
        val rnd = Random(7)
        repeat(100) {
            val cam = randomCam(rnd)
            val r = rnd.nextDouble(0.5, 6.0)
            val ring = List(120) { k -> val t = 2 * Math.PI * k / 120; cam.eye + Vec3(cos(t), sin(t), 0.0) * r }
            val want = Rec(); reference(cam, ring, true, want)
            val got = Rec(); val p = ScreenPolyline(); cam.setOn(p); p.build(ring, true, got)
            assertEquals(want.ops, got.ops)
        }
    }

    @Test fun nothingInTheViewDrawsNothingAndTooFewPointsDrawNothing() {
        val cam = Cam(Vec3(0.0, 0.0, 0.0), Vec3(0.0, 0.0, 1.0), Vec3(1.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), 800.0, 1000, 2000, 0.01, 60f)
        val p = ScreenPolyline(); cam.setOn(p)
        val behind = Rec(); p.build(listOf(Vec3(0.0, 0.0, -5.0), Vec3(1.0, 0.0, -6.0), Vec3(1.0, 1.0, -4.0)), false, behind)
        assertTrue(behind.ops.isEmpty())
        val one = Rec(); p.build(listOf(Vec3(0.0, 0.0, 5.0)), true, one)
        assertTrue(one.ops.isEmpty())
        val none = Rec(); p.build(emptyList(), false, none)
        assertTrue(none.ops.isEmpty())
    }

    // ---- SP15: the polylines and the markers are projected through the same centre

    @Test fun aPointOnTheFocusIsAtTheHalfPixelCentreOfAnOddViewportInThePolylineToo() {
        val cam = SpaceCamera().also { it.setViewport(1081, 2243) }          // odd on both sides: the centre is (540.5, 1121.5)
        val p = ScreenPolyline(); p.setCamera(cam, 1e-3 * cam.distanceLy, 60f)
        val r = Rec()
        // a short segment through the focus along the camera's right axis: it is symmetric about the centre by construction
        val right = Vec3(cam.rX, cam.rY, cam.rZ)
        val e = 0.01 * cam.distanceLy
        p.build(listOf(cam.focus - right * e, cam.focus + right * e), false, r)
        val (x0, y0) = r.ops[0].removePrefix("M ").split(" ").map { it.toFloat() }
        val (x1, y1) = r.ops[1].removePrefix("L ").split(" ").map { it.toFloat() }
        assertEquals(1121.5f, y0, 0.01f); assertEquals(1121.5f, y1, 0.01f)
        assertEquals("symmetric about 540.5, not 540", 540.5f, (x0 + x1) / 2, 0.01f)
        // and the camera's own projection of the same two points gives the same pixels
        val a = FloatArray(2); val b = FloatArray(2)
        cam.project(cam.focus - right * e, a); cam.project(cam.focus + right * e, b)
        assertEquals(a[0], x0, 0.01f); assertEquals(b[0], x1, 0.01f)
    }

    @Test fun markersAndOrbitsCoincideAtEveryViewportSizeEvenAndOdd() {
        val rnd = Random(11)
        for ((w, h) in listOf(1080 to 2244, 1081 to 2243, 1079 to 2245, 321 to 641, 1 to 1)) {
            val cam = SpaceCamera().also { it.yawDeg = rnd.nextDouble(0.0, 360.0); it.pitchDeg = rnd.nextDouble(-60.0, 60.0); it.setViewport(w, h); it.orbit(0f, 0f) }
            val p = ScreenPolyline(); p.setCamera(cam, 1e-3 * cam.distanceLy, 1e6f)
            val up = Vec3(cam.uX, cam.uY, cam.uZ)
            val pts = listOf(cam.focus + up * (0.01 * cam.distanceLy), cam.focus - up * (0.01 * cam.distanceLy))
            val r = Rec(); p.build(pts, false, r)
            val out = FloatArray(2)
            cam.project(pts[0], out)
            val (x0, y0) = r.ops[0].removePrefix("M ").split(" ").map { it.toFloat() }
            assertEquals("$w×$h x", out[0], x0, 0.001f); assertEquals("$w×$h y", out[1], y0, 0.001f)
        }
    }
}
