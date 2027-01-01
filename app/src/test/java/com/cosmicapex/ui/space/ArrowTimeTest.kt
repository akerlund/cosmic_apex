package com.cosmicapex.ui.space

import com.cosmicapex.astro.Anchor
import com.cosmicapex.astro.BodyVectors
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sqrt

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
        assertEquals("1 year", labels[ArrowTime.YEAR_INDEX]); assertEquals("1 billion years", labels.last())
        assertEquals("100 million years", labels[ArrowTime.LADDER.indexOfFirst { it == 1e8 }])
        assertEquals(listOf("15 seconds", "1 minute", "3 minutes", "10 minutes", "30 minutes", "2 hours", "6 hours", "1 day"), labels.take(8))
        assertEquals(1.0, ArrowTime.LADDER[ArrowTime.YEAR_INDEX], 0.0)
        assertEquals(15.0, ArrowTime.LADDER[0] * 365.25 * 86_400, 1e-9)
    }

    /** The two lengths are blended evenly on the log scale: halfway between 10 and 1,000 px is their geometric mean, 100 px. */
    @Test fun theLengthGoesOverFromToScaleToADirectionEvenlyOnTheLogScale() {
        assertEquals(10.0, ArrowTime.lengthPx(10.0, 1000.0, 0.0), 0.0)
        assertEquals(10.0, ArrowTime.lengthPx(10.0, 1000.0, -0.5), 0.0)
        assertEquals(100.0, ArrowTime.lengthPx(10.0, 1000.0, 0.5), 1e-9)
        assertEquals(1000.0, ArrowTime.lengthPx(10.0, 1000.0, 1.0), 0.0)
        assertEquals(1000.0, ArrowTime.lengthPx(1e6, 1000.0, 1.0), 0.0)      // a long arrow is shortened the same way
        assertEquals(31_622.777, ArrowTime.lengthPx(1e6, 1000.0, 0.5), 0.001)
    }

    /** Lengths to scale at the Stars stop and nearer; directions only from the Galaxy stop outwards. */
    @Test fun theArrowsShowDirectionsOnlyFromTheGalaxyStopOutwards() {
        val stops = SpaceStops.all.associateBy { it.label }
        for (s in listOf("Earth", "Planets", "Stars")) assertEquals(s, 0.0, SpaceLod.directionOnly(stops.getValue(s).logDist), 0.0)
        for (s in listOf("Galaxy", "Group", "Virgo", "Cosmos")) assertEquals(s, 1.0, SpaceLod.directionOnly(stops.getValue(s).logDist), 0.0)
        assertEquals(0.5, SpaceLod.directionOnly(log10(sqrt(3e3 * 3e4))), 1e-12)
        var last = 0.0
        for (i in 0..100) { val w = SpaceLod.directionOnly(3.0 + i * 0.02); assertTrue(w >= last); last = w }
    }

    /**
     * A stub is only drawn where its body is part of the scene: the Earth's and the Sun's near the solar system; the Milky Way's, the Local
     * Group's and the Local Sheet's parts from 3,000 light-years out; Andromeda's never; and one that is selected always. So the Earth, Planets
     * and Stars stops have no stubs far behind the scene, such as "Towards Virgo" at the Local Group's barycentre 1.2 million light-years away.
     */
    @Test fun aStubIsOnlyDrawnWhereItsBodyIsPartOfTheScene() {
        val stops = SpaceStops.all.associateBy { it.label }
        val inner = listOf("Earth", "Planets").map { stops.getValue(it).logDist }
        val stars = stops.getValue("Stars").logDist
        val outer = listOf("Galaxy", "Group", "Virgo", "Cosmos").map { stops.getValue(it).logDist }
        val far = listOf(Anchor.GALAXY, Anchor.LOCAL_GROUP, Anchor.ANDROMEDA)
        for (d in inner + log10(1.58e-5)) {                                                        // and 1 AU out
            assertTrue(ArrowTime.drawsStub(Anchor.EARTH, selected = false, logDist = d))
            assertTrue(ArrowTime.drawsStub(Anchor.SUN, selected = false, logDist = d))
            for (a in far) assertFalse("$a at $d", ArrowTime.drawsStub(a, selected = false, logDist = d))
        }
        for (a in Anchor.entries) assertFalse("$a at the Stars stop", ArrowTime.drawsStub(a, selected = false, logDist = stars))
        for (d in outer) {
            assertTrue(ArrowTime.drawsStub(Anchor.GALAXY, selected = false, logDist = d))
            assertTrue(ArrowTime.drawsStub(Anchor.LOCAL_GROUP, selected = false, logDist = d))
            for (a in listOf(Anchor.EARTH, Anchor.SUN, Anchor.ANDROMEDA)) assertFalse("$a at $d", ArrowTime.drawsStub(a, selected = false, logDist = d))
        }
        // the large-scale ones come in with the blend to directions, at 3,000 light-years
        assertFalse(ArrowTime.drawsStub(Anchor.LOCAL_GROUP, selected = false, logDist = log10(2.9e3)))
        assertTrue(ArrowTime.drawsStub(Anchor.LOCAL_GROUP, selected = false, logDist = log10(3.1e3)))
        for (a in Anchor.entries) for (d in inner + stars + outer) assertTrue("$a at $d", ArrowTime.drawsStub(a, selected = true, logDist = d))
    }

    /**
     * At the Virgo stop (2e8 ly from the Sun, a 1,008 px wide view, 2.625 px per dp) the Local Group's 620 km/s over a billion years is 2.07 million
     * light-years: about 11 px, too short to see, so it would be a stub, which the Local Group's arrow is allowed to be. As a direction it is
     * 56 dp = 147 px long seen from the side, that is 147 · depth / focal in the world from its start along its own direction; this view sees
     * it at a slant, so on the screen it is as long as that segment projects, shorter than 147 px. It is in the same direction as the stub,
     * and it is not a stub.
     */
    @Test fun atTheVirgoStopTheLocalGroupsArrowIsDrawnAsADirection() {
        val cam = SpaceCamera().also { it.focus = Vec3(0.0, 0.0, 0.0); it.logDist = log10(2e8); it.setViewport(1008, 2244) }
        val ctx = Ctx(1_797_854_400_000L, 0.0, 0.0)
        val lg = BodyVectors.all(ctx).first { it.motion.id == "lg" }
        val years = ArrowTime.LADDER.last()
        val end = lg.position + lg.velocityKmS * (SpaceUnits.travelLy(lg.velocityKmS.length, years) / lg.velocityKmS.length)
        assertEquals(2.068e6, (end - lg.position).length, 0.001e6)
        val stub = ArrowTime.STUB_DP * 2.625
        val scaled = ArrowGeometry.place(cam, lg.position.x, lg.position.y, lg.position.z, end.x, end.y, end.z, stub)!!
        assertTrue(scaled.exaggerated)
        assertTrue(ArrowTime.drawsStub(lg.anchor, selected = false, logDist = cam.logDist))
        val px = ArrowTime.lengthPx(stub, ArrowTime.DIRECTION_DP * 2.625, SpaceLod.directionOnly(cam.logDist))
        assertEquals(147.0, px, 1e-9)
        val g = ArrowGeometry.place(cam, lg.position.x, lg.position.y, lg.position.z, end.x, end.y, end.z, stub, px)!!
        assertFalse(g.exaggerated)
        val eye = Vec3(cam.eyeX, cam.eyeY, cam.eyeZ); val f = Vec3(cam.fX, cam.fY, cam.fZ)
        val r = Vec3(cam.rX, cam.rY, cam.rZ); val u = Vec3(cam.uX, cam.uY, cam.uZ)
        fun sx(p: Vec3) = cam.centreX + cam.focal * ((p - eye) dot r) / ((p - eye) dot f)
        fun sy(p: Vec3) = cam.centreY - cam.focal * ((p - eye) dot u) / ((p - eye) dot f)
        val tip = lg.position + (end - lg.position).normalized() * (147.0 * ((lg.position - eye) dot f) / cam.focal)
        assertEquals(hypot(sx(tip) - sx(lg.position), sy(tip) - sy(lg.position)), g.length, 1e-6)
        assertTrue(g.length < 147.0)
        val dirStub = Vec3(scaled.x1 - scaled.x0, scaled.y1 - scaled.y0, 0.0).normalized()
        val dirArrow = Vec3(g.x1 - g.x0, g.y1 - g.y0, 0.0).normalized()
        assertEquals(1.0, dirStub dot dirArrow, 1e-12)
    }

    /**
     * Review: in the blend between lengths to scale and directions, a readout of "speed × T" would be false. Checked with the length that is
     * drawn: where T is given, the drawn length is speed × T on the screen; wherever it differs, T is not given.
     */
    @Test fun theReadoutGivesTOnlyWhereTheDrawnLengthIsSpeedTimesT() {
        val scaled = 101.2                        // px, speed × T × scale for some arrow
        val direction = ArrowTime.DIRECTION_DP * 2.625
        for (ly in listOf(60.0, 1_000.0, 3_000.0, 9_000.0, 29_999.0, 30_000.0, 1.6e5)) {
            val w = SpaceLod.directionOnly(log10(ly))
            val drawn = ArrowTime.lengthPx(scaled, direction, w)
            if (ArrowTime.toScale(w)) assertEquals("$ly ly", scaled, drawn, 1e-9)
            else assertTrue("$ly ly: drawn $drawn px", kotlin.math.abs(drawn - scaled) > 1e-6)
        }
        assertTrue(ArrowTime.toScale(SpaceLod.directionOnly(log10(3_000.0))))        // the blend starts just past 3,000 light-years
        assertFalse(ArrowTime.toScale(SpaceLod.directionOnly(log10(9_000.0))))       // 19 % longer there in the review's case
        assertFalse(ArrowTime.toScale(SpaceLod.directionOnly(log10(30_000.0))))
    }

    @Test fun theReadoutSaysDirectionsOnlyWhereEveryArrowIsOneLength() {
        val direction = ArrowTime.DIRECTION_DP * 2.625
        for (ly in listOf(9_000.0, 29_000.0, 30_000.0, 1.6e5)) {
            val w = SpaceLod.directionOnly(log10(ly))
            val oneLength = listOf(3.0, 101.2, 900.0).all { abs(ArrowTime.lengthPx(it, direction, w) - direction) < 1e-9 }
            assertEquals("$ly ly", oneLength, ArrowTime.notToScaleNote(w).startsWith("Arrows show directions only"))
        }
        assertEquals("Arrows are not to scale here · the speeds are in the labels", ArrowTime.notToScaleNote(SpaceLod.directionOnly(log10(9_000.0))))
    }

    /**
     * At the Earth level (the screen 1.2 million km wide) the arrow of the Earth's orbit, 29.8 km/s, gets 2 hours, and the total motion,
     * 370 km/s, 10 minutes: each about a fifth of the screen.
     */
    @Test fun theEarthLevelHasArrowsOfMinutesAndHours() {
        val c = SpaceCamera().also { it.setViewport(1080, 2400) }
        c.logDist = SpaceStops.all.first().logDist
        val target = 0.22 * 1080
        assertEquals("2 hours", ArrowTime.label(ArrowTime.pick(29.8, c.pxPerLy, target, null)))
        assertEquals("10 minutes", ArrowTime.label(ArrowTime.pick(370.0, c.pxPerLy, target, null)))
        // and at the closest view, 15 seconds for the total
        c.logDist = SpaceCamera.ABS_MIN_LOG
        assertEquals("15 seconds", ArrowTime.label(ArrowTime.pick(370.0, c.pxPerLy, target, null)))
    }
}
