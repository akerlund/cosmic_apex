package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Vec3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ground drawn as a rectangle must be exactly where the directions below the horizon are: the test projects directions and asks both ways. */
class GroundFillTest {
    private val w = 1008
    private val h = 2244
    private val focal = 504.0 / Math.tan(Math.toRadians(100.0) / 2)

    /** A camera with the given axes in east-north-up. */
    private class Cam(val f: Vec3, val r: Vec3, val u: Vec3)

    private fun cam(rnd: Random): Cam {
        val f = Vec3(rnd.nextDouble(-1.0, 1.0), rnd.nextDouble(-1.0, 1.0), rnd.nextDouble(-1.0, 1.0)).normalized()
        val r0 = Vec3(rnd.nextDouble(-1.0, 1.0), rnd.nextDouble(-1.0, 1.0), rnd.nextDouble(-1.0, 1.0))
        val r = (r0 - f * (r0 dot f)).normalized()
        return Cam(f, r, f cross r)
    }

    /** True if the screen point is inside the ground by the plan, using the same transform the canvas applies. */
    private fun inPlan(g: GroundFill, px: Double, py: Double): Boolean = when (g.kind) {
        GroundFill.ALL -> true
        GroundFill.NONE -> false
        else -> {
            val a = Math.toRadians(g.angleDeg.toDouble())
            val dx = px - g.x; val dy = py - g.y
            val lx = dx * cos(a) + dy * sin(a)                 // the inverse of the canvas turning by [angleDeg]
            val ly = -dx * sin(a) + dy * cos(a)
            lx >= g.left && lx <= g.right && ly >= 0 && ly <= g.bottom
        }
    }

    @Test fun theRectangleCoversTheScreenPointsBelowTheHorizonAndNoOthers() = coversTheGround(0.5, 11)

    /** The crosshair lower down ([HorizonPlace]): the same check with the centre of the projection at 60 % and at 70 % of the height. */
    @Test fun theRectangleIsRightWithTheCrosshairLowerDown() { coversTheGround(0.6, 12); coversTheGround(0.7, 13) }

    private fun coversTheGround(fraction: Double, seed: Int) {
        val rnd = Random(seed)
        val cx = w / 2.0; val cy = h * fraction
        var ground = 0; var sky = 0; var partial = 0
        repeat(400) {
            val c = cam(rnd)
            val g = GroundFill()
            g.update(c.r.z, c.u.z, c.f.z, focal, cx, cy, w, h)
            if (g.kind == GroundFill.PART) partial++
            repeat(150) {
                val px = rnd.nextDouble(0.0, w.toDouble()); val py = rnd.nextDouble(0.0, h.toDouble())
                val u = (px - cx) / focal; val v = (cy - py) / focal
                val d = c.f + c.r * u + c.u * v                       // the direction seen at that screen point
                val z = d.z / d.length
                if (kotlin.math.abs(z) < 1e-4) return@repeat           // on the horizon itself: either side is right
                val want = z < 0
                if (want) ground++ else sky++
                assertEquals("camera ${c.f}, point ($px, $py), z = $z", want, inPlan(g, px, py))
            }
        }
        assertTrue("the test must see ground, sky and the horizon crossing the screen", ground > 5000 && sky > 5000 && partial > 50)
    }

    @Test fun aHorizonNearTheFarCornerIsNotTakenForAllGround() {
        // crosshair at 70 %: the top corners are 1650 px from it, half the diagonal is 1230 px. Looking down so that the horizon runs
        // 1400 px above the crosshair, at y = 171, the strip above it is sky: measured from half the diagonal it was all ground.
        val cy = h * 0.7
        val down = Math.atan(1400.0 / focal)
        val g = GroundFill()
        g.update(0.0, cos(down), -sin(down), focal, w / 2.0, cy, w, h)
        assertEquals(GroundFill.PART, g.kind)
        assertEquals(cy - 1400.0, g.y.toDouble(), 0.5)
        assertTrue(inPlan(g, w / 2.0, h - 1.0))
        assertTrue(!inPlan(g, w / 2.0, 50.0) && !inPlan(g, 1.0, 1.0))
    }

    @Test fun lookingStraightDownIsAllGroundAndStraightUpIsNone() {
        val g = GroundFill()
        g.update(0.0, 0.0, -1.0, focal, w / 2.0, h / 2.0, w, h)      // forward straight down; right and up are both horizontal
        assertEquals(GroundFill.ALL, g.kind)
        g.update(0.0, 0.0, 1.0, focal, w / 2.0, h / 2.0, w, h)
        assertEquals(GroundFill.NONE, g.kind)
    }

    @Test fun theHorizonOfAnUprightCameraIsAHorizontalLineAtTheRightHeight() {
        // the camera looks 30° up: the horizon is below the centre by focal·tan(30°) on the screen
        val a = Math.toRadians(30.0)
        val g = GroundFill()
        g.update(0.0, cos(a), sin(a), focal, w / 2.0, h / 2.0, w, h)  // right is level, up tilts back, forward points 30° up
        assertEquals(GroundFill.PART, g.kind)
        assertEquals(h / 2.0 + focal * Math.tan(a), g.y.toDouble(), 0.5)
        assertEquals(0.0, Math.abs(g.angleDeg % 180.0), 1e-3)           // not turned: the edge runs across the screen
        assertTrue(inPlan(g, w / 2.0, h - 1.0) && !inPlan(g, w / 2.0, 1.0))
    }
}
