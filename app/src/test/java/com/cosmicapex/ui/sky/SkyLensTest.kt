package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** The four ways of laying the sky onto the screen ([SkyLens]): where a direction lands, and the zoom each allows. */
class SkyLensTest {
    private val others = listOf(SkyLens.STEREOGRAPHIC, SkyLens.FISHEYE, SkyLens.EQUAL_AREA)

    /** The screen offset from the crosshair (x right, y up) of the direction ([x], [y], [z]) in camera axes. */
    private fun place(lens: SkyLens, x: Double, y: Double, z: Double, focal: Double): DoubleArray {
        val s = lens.scale(x, y, z, focal)
        return doubleArrayOf(s * x, s * y)
    }

    /** The direction (camera axes, unit length) that lands at the offset ([px], [py]) from the crosshair. */
    private fun direction(lens: SkyLens, px: Double, py: Double, focal: Double): DoubleArray {
        val r = hypot(px, py)
        if (r < 1e-12) return doubleArrayOf(0.0, 0.0, 1.0)
        val t = lens.angle(r / focal)
        return doubleArrayOf(sin(t) * px / r, sin(t) * py / r, cos(t))
    }

    @Test fun theDirectionAheadLandsOnTheCrosshairThroughEveryLens() {
        for (lens in SkyLens.entries) {
            val p = place(lens, 0.0, 0.0, 1.0, 800.0)
            assertEquals(0.0, p[0], 1e-9); assertEquals(0.0, p[1], 1e-9)
        }
    }

    @Test fun halfTheShorterSideIsHalfTheZoomFromTheCrosshair() {
        for (lens in SkyLens.entries) for (fov in listOf(15.0, 30.0, 60.0, 100.0, 140.0)) {
            if (lens == SkyLens.RECTILINEAR && fov >= 140.0) continue      // 70° is as far as the screen's side goes; it is still finite
            val f = lens.focal(1080, fov)
            val t = Math.toRadians(fov / 2)
            val p = place(lens, sin(t), 0.0, cos(t), f)
            assertEquals("$lens at $fov°", 540.0, p[0], 1e-6)
            val q = place(lens, 0.0, -sin(t), cos(t), f)                     // and the same downwards: the lenses are round
            assertEquals("$lens at $fov°", -540.0, q[1], 1e-6)
        }
    }

    @Test fun aDirectionComesBackFromWhereItLandsWithin140Degrees() {
        val rnd = java.util.Random(20261228L)
        for (lens in SkyLens.entries) {
            val f = lens.focal(1080, 60.0)
            val limit = if (lens == SkyLens.RECTILINEAR) 85.0 else 140.0
            repeat(2000) {
                val t = Math.toRadians(rnd.nextDouble() * limit); val a = rnd.nextDouble() * 2 * Math.PI
                val n = 0.3 + 3 * rnd.nextDouble()                                // any length: the lenses do not mind it
                val w = doubleArrayOf(sin(t) * cos(a), sin(t) * sin(a), cos(t))
                val p = place(lens, n * w[0], n * w[1], n * w[2], f)
                val back = direction(lens, p[0], p[1], f)
                // the angle between them, from the cross product (acos of a dot product near 1 is not good to 1e-6°)
                val dot = w[0] * back[0] + w[1] * back[1] + w[2] * back[2]
                val cross = hypot(hypot(w[1] * back[2] - w[2] * back[1], w[2] * back[0] - w[0] * back[2]), w[0] * back[1] - w[1] * back[0])
                val off = Math.toDegrees(Math.atan2(cross, dot))
                assertTrue("$lens: $off° off", off < 1e-6)
                // and it lands radius(θ) focal lengths out, in its own direction from the crosshair
                assertEquals(f * lens.radius(t), hypot(p[0], p[1]), 1e-6 * f)
            }
        }
    }

    @Test fun nearTheCrosshairEveryLensHasTheFocalLengthAsItsScale() {
        for (lens in SkyLens.entries) {
            assertEquals(700.0, lens.pxPerRad(0.0, 700.0), 1e-9)
            assertEquals(700.0, lens.pxPerRad(1e-5, 700.0), 1e-3)
            val p = place(lens, 1e-5, 0.0, 1.0, 700.0)
            assertEquals(700.0 * 1e-5, p[0], 1e-9)
        }
    }

    @Test fun theScaleAcrossTheRadiusIsWhatASmallDiscIsDrawnWith() {
        for (lens in SkyLens.entries) for (deg in listOf(10.0, 40.0, 80.0)) {
            val f = lens.focal(1080, 100.0)
            val t = Math.toRadians(deg); val d = 1e-6
            // a step d across the direction from the crosshair: the screen moves pxPerRad · d
            val a = place(lens, sin(t), 0.0, cos(t), f)
            val b = place(lens, sin(t) * cos(d), sin(d), cos(t) * cos(d), f)
            assertEquals("$lens at $deg°", lens.pxPerRad(t, f) * d, hypot(b[0] - a[0], b[1] - a[1]), 1e-6 * lens.pxPerRad(t, f) * d)
        }
    }

    @Test fun theWidestZoomKeepsTheFarthestCornerWithin140Degrees() {
        for (lens in others) for ((w, h, frac) in listOf(Triple(1080, 2400, 0.6), Triple(1080, 2400, 0.7), Triple(2400, 1080, 0.5), Triple(1600, 2560, 0.6))) {
            val corner = hypot(w / 2.0, maxOf(h * frac, h * (1 - frac)))
            val max = lens.maxFovDeg(minOf(w, h), corner)
            val f = lens.focal(minOf(w, h), max)
            val deg = lens.cornerDeg(corner, f)
            assertTrue("$lens $w×$h: max $max°", max <= SkyLens.MAX_FOV_DEG + 1e-9)
            assertTrue("$lens $w×$h: corner $deg°", deg <= SkyLens.MAX_CORNER_DEG + 1e-6)
            if (max < SkyLens.MAX_FOV_DEG - 1e-6) assertEquals(SkyLens.MAX_CORNER_DEG, deg, 1e-6)   // the corner is the limit
        }
        assertEquals(SkyLens.MAX_FOV_DEG, SkyLens.RECTILINEAR.maxFovDeg(1080, 1400.0), 0.0)        // held by its own near plane
    }

    @Test fun onATallPhoneTheLimitsAreAsThePlanSays() {
        val corner = hypot(540.0, 2400 * 0.6)
        assertEquals(140.0, SkyLens.STEREOGRAPHIC.maxFovDeg(1080, corner), 1e-9)
        assertEquals(98.0, SkyLens.FISHEYE.maxFovDeg(1080, corner), 1.5)
        assertEquals(77.0, SkyLens.EQUAL_AREA.maxFovDeg(1080, corner), 1.5)
    }

    @Test fun theCapReachesFiveDegreesPastTheCornerAndNeverToTheAntipode() {
        for (lens in others) {
            val f = lens.focal(1080, 60.0)
            val corner = hypot(540.0, 1440.0)
            assertEquals(lens.cornerDeg(corner, f) + 5, Math.toDegrees(acos(lens.capCos(corner, f))), 1e-9)
            assertTrue(lens.capCos(1e6, f) >= cos(Math.toRadians(179.0)) - 1e-12)
        }
    }

    @Test fun theSavedNameIsReadBackAndAnUnknownOneIsTheDefault() {
        for (lens in SkyLens.entries) assertEquals(lens, SkyLens.parse(lens.name.lowercase()))
        assertEquals(SkyLens.EQUAL_AREA, SkyLens.parse("equal_area"))
        assertEquals(SkyLens.DEFAULT, SkyLens.parse("mercator"))
        assertEquals(SkyLens.DEFAULT, SkyLens.parse(null))
        assertEquals(SkyLens.RECTILINEAR, SkyLens.DEFAULT)
    }

    @Test fun rightBehindTheCameraTheScaleIsLargeButFinite() {
        for (lens in others) {
            val s = lens.scale(0.0, 0.0, -1.0, 500.0)
            assertTrue("$lens: $s", s.isFinite())
            val t = lens.scale(1e-3, 0.0, -sqrt(1 - 1e-6), 500.0)
            assertTrue("$lens: $t", t.isFinite() && t > 0)
        }
    }
}
