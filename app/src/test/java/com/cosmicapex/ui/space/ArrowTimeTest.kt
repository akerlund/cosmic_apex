package com.cosmicapex.ui.space

import com.cosmicapex.astro.BodyVectors
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

class ArrowTimeTest {
    private val target = 300.0

    private fun lengthPx(speed: Double, pxPerLy: Double, idx: Int) = speed / 299_792.458 * ArrowTime.LADDER[idx] * pxPerLy

    @Test fun theLadderIsIncreasingAndAboutThreeTimesPerStep() {
        for (i in 1 until ArrowTime.LADDER.size) {
            val r = ArrowTime.LADDER[i] / ArrowTime.LADDER[i - 1]
            assertTrue("step $i: $r", r in 2.5..4.3)
        }
    }

    @Test fun theChosenWindowGivesAnArrowNearTheTarget() {
        for (exp in -6..9) {
            val pxPerLy = Math.pow(10.0, -exp.toDouble() + 3)           // from very close to very far
            val idx = ArrowTime.pick(370.0, pxPerLy, target, null)
            val len = lengthPx(370.0, pxPerLy, idx)
            // the ladder's steps are about a factor of three apart, so the arrow is within a factor of 1.9 of the target (unless the ladder ends)
            assertTrue("pxPerLy $pxPerLy: $len px", len in target / 1.9..target * 1.9 || idx == 0 || idx == ArrowTime.LADDER.size - 1)
        }
    }

    @Test fun zoomingOutNeverShortensTheWindow() {
        var last = -1
        for (k in 0..40) {
            val pxPerLy = Math.pow(10.0, 8.0 - k * 0.5)                 // zooming out: fewer pixels per light-year
            val idx = ArrowTime.pick(370.0, pxPerLy, target, null)
            assertTrue("$k: $idx after $last", idx >= last); last = idx
        }
    }

    @Test fun aFasterArrowNeedsAShorterWindow() {
        val slow = ArrowTime.pick(30.0, 1e-3, target, null)
        val fast = ArrowTime.pick(600.0, 1e-3, target, null)
        assertTrue(fast <= slow)
    }

    @Test fun theCurrentWindowIsKeptNearABoundary() {
        // find the zoom where the best index changes, then sit just on both sides of it
        var boundary = Double.NaN
        var prev = ArrowTime.pick(370.0, 1e6, target, null)
        var p = 1e6
        while (p > 1e-9) { p /= 1.01; val i = ArrowTime.pick(370.0, p, target, null); if (i != prev) { boundary = p; break } }
        assertTrue(!boundary.isNaN())
        val before = ArrowTime.pick(370.0, boundary * 1.02, target, null)
        val after = ArrowTime.pick(370.0, boundary * 0.98, target, before)       // already on the new side, but the old window is kept
        assertEquals(before, after)
    }

    @Test fun everyWindowHasALabel() {
        val labels = ArrowTime.LADDER.indices.map { ArrowTime.label(it) }
        assertEquals(labels.size, labels.toSet().size)
        assertEquals("1 year", labels[ArrowTime.YEAR_INDEX]); assertEquals("100 million years", labels[21]); assertEquals("1 billion years", labels.last())
        assertEquals(1.0, ArrowTime.LADDER[ArrowTime.YEAR_INDEX], 0.0)
    }

    /** Below the top of the ladder every arrow is to scale down to the 10 dp stub; at the top the Local Group's stops at 48 dp. */
    @Test fun onlyTheLargeScaleArrowsGetALongerMinimumAndOnlyAtTheTop() {
        val top = ArrowTime.LADDER.last()
        assertEquals(10.0, ArrowTime.minLengthDp(false, top, 620.0), 0.0)
        assertEquals(10.0, ArrowTime.minLengthDp(true, ArrowTime.LADDER[ArrowTime.LADDER.size - 2], 620.0), 0.0)
        assertEquals(48.0, ArrowTime.minLengthDp(true, top, 620.0), 0.0)
        assertEquals(48.0, ArrowTime.minLengthDp(true, 3e10, 620.0), 0.0)           // during a flight T can pass the top
    }

    /**
     * At the top the large-scale arrows keep their speeds' proportions: 48 dp for 620 km/s is 0.07742 dp per km/s, so the Milky Way's 557 km/s
     * is 43.1 dp and the large-scale pull's 455 km/s 35.2 dp; the fall towards Virgo, 185 km/s, would be 14.3 dp; and 100 km/s (7.7 dp) is
     * held at the 10 dp stub.
     */
    @Test fun atTheTopTheLargeScaleArrowsKeepTheirSpeedsProportions() {
        val top = ArrowTime.LADDER.last()
        assertEquals(43.123, ArrowTime.minLengthDp(true, top, 557.0), 0.001)
        assertEquals(35.226, ArrowTime.minLengthDp(true, top, 455.0), 0.001)
        assertEquals(14.323, ArrowTime.minLengthDp(true, top, 185.0), 0.001)
        assertEquals(10.0, ArrowTime.minLengthDp(true, top, 100.0), 0.0)
    }

    /** Far out a stub is only drawn when it is the Milky Way's or the Local Group's, or selected; near the solar system every stub is drawn. */
    @Test fun farOutOnlyTheLargeScaleOrSelectedStubsAreDrawn() {
        val farOut = SpaceLod.solarSystem(log10(2e8))
        assertEquals(0.0, farOut, 0.0)
        assertTrue(ArrowTime.drawsStub(largeScale = true, selected = false, solarSystem = farOut))
        assertTrue(ArrowTime.drawsStub(largeScale = false, selected = true, solarSystem = farOut))
        assertFalse(ArrowTime.drawsStub(largeScale = false, selected = false, solarSystem = farOut))
        assertFalse(ArrowTime.drawsStub(largeScale = false, selected = false, solarSystem = 0.29))
        assertTrue(ArrowTime.drawsStub(largeScale = false, selected = false, solarSystem = 0.3))
        assertTrue(ArrowTime.drawsStub(largeScale = false, selected = false, solarSystem = SpaceLod.solarSystem(log10(1.58e-5))))   // 1 AU out
    }

    /**
     * At the Virgo stop (2e8 ly from the Sun, a 1,008 px wide view, 2.625 px per dp) the Local Group's 620 km/s over a billion years is 2.07 million
     * light-years: about 11 px, too short to see. It is drawn at 48 dp = 126 px, flagged as not to scale.
     */
    @Test fun atTheVirgoStopTheLocalGroupsArrowIsDrawnAtTheMinimumLength() {
        val cam = SpaceCamera().also { it.focus = Vec3(0.0, 0.0, 0.0); it.logDist = log10(2e8); it.setViewport(1008, 2244) }
        val ctx = Ctx(1_797_854_400_000L, 0.0, 0.0)
        val lg = BodyVectors.all(ctx).first { it.motion.id == "lg" }
        val years = ArrowTime.LADDER.last()
        val end = lg.position + lg.velocityKmS * (SpaceUnits.travelLy(lg.velocityKmS.length, years) / lg.velocityKmS.length)
        assertEquals(2.068e6, (end - lg.position).length, 0.001e6)
        val px = ArrowTime.minLengthDp(lg.anchor.largeScale, years, lg.velocityKmS.length) * 2.625
        val g = ArrowGeometry.place(cam, lg.position.x, lg.position.y, lg.position.z, end.x, end.y, end.z, px)!!
        assertTrue(g.exaggerated)
        assertEquals(126.0, g.length, 1e-6)
    }
}
