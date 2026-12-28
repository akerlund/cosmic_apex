package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * The ground through the lenses other than the rectilinear one ([LensGround]), tested point by point: every point of a grid over the screen
 * gets its direction back through the lens, and the point is ground exactly when that direction is below the horizon.
 */
class LensGroundTest {
    private class Camera(val right: Vec3, val up: Vec3, val forward: Vec3)

    /** A camera looking at azimuth [azDeg] and altitude [altDeg], turned [rollDeg] about its axis. */
    private fun camera(azDeg: Double, altDeg: Double, rollDeg: Double): Camera {
        val az = Math.toRadians(azDeg); val al = Math.toRadians(altDeg); val ro = Math.toRadians(rollDeg)
        val f = Vec3(sin(az) * cos(al), cos(az) * cos(al), sin(al))
        val r0 = Vec3(cos(az), -sin(az), 0.0)
        val u0 = Vec3(-sin(az) * sin(al), -cos(az) * sin(al), cos(al))
        return Camera(r0 * cos(ro) + u0 * sin(ro), u0 * cos(ro) - r0 * sin(ro), f)
    }

    private val kinds = IntArray(4)

    /** Checks one view; returns how many points were compared. */
    private fun check(lens: SkyLens, cam: Camera, w: Int, h: Int, fov: Double, frac: Double, what: String): Int {
        val cx = w / 2.0; val cy = h * frac
        val corner = hypot(maxOf(cx, w - cx), maxOf(cy, h - cy))
        val f = lens.focal(min(w, h), fov)
        val ground = LensGround()
        ground.update(cam.right, cam.up, cam.forward, lens.capCos(corner, f))
        kinds[ground.kind]++
        // the outline on the screen
        val xs = DoubleArray(ground.size); val ys = DoubleArray(ground.size)
        for (i in 0 until ground.size) {
            val px = ground.points[3 * i]; val py = ground.points[3 * i + 1]; val pz = ground.points[3 * i + 2]
            val x = px * cam.right.x + py * cam.right.y + pz * cam.right.z
            val y = px * cam.up.x + py * cam.up.y + pz * cam.up.z
            val z = px * cam.forward.x + py * cam.forward.y + pz * cam.forward.z
            val s = lens.scale(x, y, z, f)
            xs[i] = cx + s * x; ys[i] = cy - s * y
        }
        var compared = 0
        val n = 28
        for (j in 0..n) for (i in 0..n) {
            val sx = w * i / n.toDouble(); val sy = h * j / n.toDouble()
            val dx = (sx - cx) / f; val dy = (cy - sy) / f
            val r = hypot(dx, dy)
            val t = lens.angle(r)
            val k = if (r < 1e-12) 0.0 else sin(t) / r
            val dir = cam.forward * cos(t) + cam.right * (k * dx) + cam.up * (k * dy)
            if (abs(dir.z) < sin(Math.toRadians(0.5))) continue                     // on the horizon itself: either is right
            val expected = dir.z < 0
            val got = when (ground.kind) {
                LensGround.NONE -> false
                LensGround.ALL -> true
                else -> inside(sx, sy, xs, ys, ground.size, ground.secondStart)
            }
            assertEquals("$what: the point ($sx, $sy), ${Math.toDegrees(Math.asin(dir.z))}° up, kind ${ground.kind}", expected, got)
            compared++
        }
        return compared
    }

    /** Even-odd test of ([x], [y]) against one or two closed outlines (the second from [second] on). */
    private fun inside(x: Double, y: Double, xs: DoubleArray, ys: DoubleArray, size: Int, second: Int): Boolean {
        var inside = false
        fun loop(from: Int, to: Int) {
            var j = to - 1
            for (i in from until to) {
                if ((ys[i] > y) != (ys[j] > y) && x < xs[j] + (y - ys[j]) * (xs[i] - xs[j]) / (ys[i] - ys[j])) inside = !inside
                j = i
            }
        }
        if (second > 0) { loop(0, second); loop(second, size) } else loop(0, size)
        return inside
    }

    @Test fun theGroundIsExactlyWhatIsBelowTheHorizonForManyViews() {
        val rnd = java.util.Random(20261228L)
        var compared = 0
        val lenses = listOf(SkyLens.STEREOGRAPHIC, SkyLens.FISHEYE, SkyLens.EQUAL_AREA)
        for (lens in lenses) for ((w, h) in listOf(1080 to 2400, 2400 to 1080)) for (frac in listOf(0.5, 0.6, 0.7)) {
            val corner = hypot(w / 2.0, maxOf(h * frac, h * (1 - frac)))
            val max = lens.maxFovDeg(min(w, h), corner)
            repeat(40) {
                val fov = SkyLens.MIN_FOV_DEG + (max - SkyLens.MIN_FOV_DEG) * rnd.nextDouble()
                val cam = camera(360 * rnd.nextDouble(), -90 + 180 * rnd.nextDouble(), -30 + 60 * rnd.nextDouble())
                compared += check(lens, cam, w, h, fov, frac, "$lens $w×$h at $frac, $fov°")
            }
            // straight up, straight down and at the horizon, narrow and at the widest
            for (alt in listOf(90.0, -90.0, 0.0, 89.9, -89.9, 30.0, -30.0)) for (fov in listOf(SkyLens.MIN_FOV_DEG, 60.0, max)) {
                compared += check(lens, camera(123.0, alt, 0.0), w, h, minOf(fov, max), frac, "$lens $w×$h at $frac, alt $alt, $fov°")
            }
        }
        assertTrue("compared $compared", compared > 100_000)
        // every kind of outline came up, so that each was tested
        for (k in 0..3) assertTrue("kind $k never came up: ${kinds.toList()}", kinds[k] > 0)
    }

    @Test fun lookingUpThroughAWideLensTheGroundIsABandRoundTheEdge() {
        val g = LensGround()
        val cam = camera(0.0, 90.0, 0.0)
        g.update(cam.right, cam.up, cam.forward, cos(Math.toRadians(120.0)))
        assertEquals(LensGround.RING, g.kind)
        assertTrue(g.secondStart > 0 && g.secondStart < g.size)
        g.update(cam.right, cam.up, cam.forward, cos(Math.toRadians(60.0)))
        assertEquals(LensGround.NONE, g.kind)
        val down = camera(0.0, -90.0, 0.0)
        g.update(down.right, down.up, down.forward, cos(Math.toRadians(60.0)))
        assertEquals(LensGround.ALL, g.kind)
        g.update(down.right, down.up, down.forward, cos(Math.toRadians(120.0)))
        assertEquals(LensGround.LOOP, g.kind)
        assertEquals(-1, g.secondStart)
    }

    @Test fun theOutlineFitsInItsRoomForEveryView() {
        val g = LensGround()
        for (alt in -90..90 step 5) for (cap in listOf(10.0, 60.0, 95.0, 145.0, 179.0)) {
            val cam = camera(40.0, alt.toDouble(), 10.0)
            g.update(cam.right, cam.up, cam.forward, cos(Math.toRadians(cap)))
            assertTrue("alt $alt, cap $cap: ${g.size}", g.size < LensGround.CAPACITY)
            for (i in 0 until g.size) {
                val l = hypot(hypot(g.points[3 * i], g.points[3 * i + 1]), g.points[3 * i + 2])
                assertEquals(1.0, l, 1e-9)
            }
        }
    }
}
