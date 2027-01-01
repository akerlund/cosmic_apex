package com.cosmicapex.ui.labels

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HitTargetsTest {
    private val dp = 2.625f
    private val radius = 34 * dp

    // F31: a 120 dp wide, 36 dp tall pill centred at x = 400, y = 300. The old target was the 34 dp circle round the centre.
    private fun withPill(): HitTargets = HitTargets().apply {
        addRect(400f - 60 * dp, 300f - 18 * dp, 400f + 60 * dp, 300f + 18 * dp, "pill")
    }

    @Test fun bothEndsOfAWideLabelAreHits() {
        val h = withPill()
        assertEquals("pill", h.pick(400f - 59 * dp, 300f, radius))      // 59 dp left of the centre: the old circle reached 34
        assertEquals("pill", h.pick(400f + 59 * dp, 300f, radius))
        assertEquals("pill", h.pick(400f + 45 * dp, 300f, radius))      // the review's example, 45 dp from the centre
        assertEquals("pill", h.pick(400f + 59 * dp, 300f + 17 * dp, radius))
    }

    @Test fun justOutsideTheLabelIsAMissEvenWithTheTouchRadiusAndAMarkerNearItsEdge() {
        val h = withPill()
        h.addPoint(400f + 66 * dp, 300f, "marker")                          // a marker 6 dp beyond the pill's right edge
        assertNull(h.pick(400f + 100 * dp, 300f, 5 * dp))                    // nothing near
        assertEquals("marker", h.pick(400f + 62 * dp, 300f, radius))          // just outside the pill: the marker, not the pill
        assertEquals("pill", h.pick(400f + 59.9f * dp, 300f, radius))         // just inside: the pill, though the marker is nearer
        assertNull(withPill().pick(400f + 62 * dp, 300f, 1f))                // the pill alone has no touch radius of its own
    }

    @Test fun howToUseFindsAMotionsPillInFrontOrElseItsMarker() {
        val h = HitTargets()
        h.addPoint(120f, 80f, "cmb")                                       // its marker
        h.addSegment(0f, 0f, 50f, 50f, "lg")                               // an arrow alone is not a place to point at
        h.addRect(10f, 20f, 110f, 60f, "cmb")                               // its pill as it glides away, then where it is now, in front
        h.addRect(200f, 300f, 330f, 340f, "cmb")
        val out = FloatArray(4)
        assertTrue(h.boundsOf("cmb", out))
        assertArrayEquals(floatArrayOf(200f, 300f, 330f, 340f), out, 0f)
        val markers = HitTargets().apply { addPoint(120f, 80f, "mw") }
        assertTrue(markers.boundsOf("mw", out))
        assertArrayEquals(floatArrayOf(120f, 80f, 120f, 80f), out, 0f)      // a point: left = right, top = bottom
        assertFalse(h.boundsOf("lg", out))
        assertFalse(h.boundsOf("rot", out))
        h.clear()
        assertFalse(h.boundsOf("cmb", out))                                 // nothing from an earlier frame
    }

    @Test fun aLabelInFrontBeatsAMarkerBehindIt() {
        val h = HitTargets()
        h.addPoint(400f, 300f, "marker")                                   // a marker that happens to be under the pill
        h.addRect(300f, 280f, 500f, 320f, "pill")
        assertEquals("pill", h.pick(402f, 301f, radius))                   // the marker is nearer, but the label is in front
    }

    @Test fun whenLabelsOverlapTheOneDrawnLastWins() {
        val h = HitTargets()
        h.addRect(100f, 100f, 300f, 200f, "back")
        h.addRect(250f, 150f, 450f, 250f, "front")
        assertEquals("front", h.pick(280f, 180f, radius))
        assertEquals("back", h.pick(150f, 120f, radius))
    }

    @Test fun anAnimatedLabelIsHitWhereItIsDrawnNowNotWhereItIsGoing() {
        val h = HitTargets()
        // frame 1: the pill is still at the left, frame 2 it has glided 30 px to the right; each frame builds its list again
        h.addRect(100f, 100f, 300f, 140f, "p")
        assertEquals("p", h.pick(110f, 120f, radius))
        h.clear()
        h.addRect(130f, 100f, 330f, 140f, "p")
        assertNull("the vacated strip is not a target", h.pick(110f, 120f, 0f))
        assertEquals("p", h.pick(320f, 120f, radius))
    }

    @Test fun theNearestPointWithinTheRadiusWinsAndAnythingFartherIsAMiss() {
        val h = HitTargets()
        h.addPoint(100f, 100f, "a"); h.addPoint(130f, 100f, "b")
        assertEquals("a", h.pick(110f, 100f, radius))
        assertEquals("b", h.pick(120f, 100f, radius))
        assertNull(h.pick(100f + radius + 1, 100f, 0.5f))
        assertNull(HitTargets().pick(0f, 0f, radius))
    }

    @Test fun clearRemovesEveryTargetAndTheListGrowsPastItsInitialSize() {
        val h = HitTargets()
        for (i in 0 until 300) h.addPoint(i * 10f, 0f, "p$i")
        assertEquals(300, h.size)
        assertEquals("p299", h.pick(2990f, 0f, 5f))
        h.clear()
        assertEquals(0, h.size)
        assertNull(h.pick(2990f, 0f, 50f))
        for (i in 0 until 70) h.addRect(0f, i * 10f, 50f, i * 10f + 9f, "r$i")
        assertEquals("r69", h.pick(10f, 695f, radius))
    }

    // ---- SP08: arrows are line segments

    @Test fun segmentDistanceIsMeasuredToTheNearestPointOfTheSegment() {
        assertEquals(3f, HitTargets.segmentDistance(0f, 0f, 10f, 0f, 4f, 3f), 1e-6f)      // beside the middle
        assertEquals(5f, HitTargets.segmentDistance(0f, 0f, 10f, 0f, 13f, 4f), 1e-6f)     // beyond the end: to the end point (3-4-5)
        assertEquals(5f, HitTargets.segmentDistance(0f, 0f, 10f, 0f, -3f, -4f), 1e-6f)    // beyond the start
        assertEquals(0f, HitTargets.segmentDistance(0f, 0f, 10f, 10f, 5f, 5f), 1e-6f)     // on a diagonal
        assertEquals(5f, HitTargets.segmentDistance(2f, 2f, 2f, 2f, 5f, 6f), 1e-6f)       // a degenerate segment is a point
    }

    @Test fun theWholeVisibleShaftIsATargetFromTailThroughMiddleToTip() {
        val h = HitTargets()
        h.addSegment(100f, 500f, 900f, 500f, "arrow")                                    // 800 px long: the old targets were the middle and the tip
        for (x in listOf(105f, 250f, 500f, 750f, 895f)) assertEquals("x=$x", "arrow", h.pick(x, 500f + 20f, radius))
        assertEquals("arrow", h.pick(100f - 30f, 500f, radius))                           // the touch radius reaches a little beyond the ends
        assertNull(h.pick(100f - radius - 5f, 500f, radius))
        assertNull(h.pick(500f, 500f + radius + 5f, radius))
    }

    @Test fun onlyTheVisiblePartIsTappableBecauseOnlyItIsAdded() {
        val h = HitTargets()
        h.addSegment(0f, 500f, 300f, 500f, "clipped")                                    // the visible 300 px of an arrow that goes on beyond the screen
        assertEquals("clipped", h.pick(250f, 500f, radius))
        assertNull(h.pick(900f, 500f, radius))
    }

    @Test fun overlappingArrowsGoToTheNearestShaft() {
        val h = HitTargets()
        h.addSegment(100f, 100f, 900f, 100f, "flat")
        h.addSegment(500f, 40f, 500f, 400f, "upright")
        assertEquals("flat", h.pick(300f, 110f, radius))
        assertEquals("upright", h.pick(512f, 300f, radius))
        assertEquals("upright", h.pick(502f, 104f, radius))                              // at the crossing the nearer of the two wins
        assertEquals("flat", h.pick(520f, 102f, radius))
    }

    @Test fun aLabelBeatsAnArrowBehindItAndAMarkerBeatsAFartherShaft() {
        val h = HitTargets()
        h.addSegment(0f, 200f, 1000f, 200f, "arrow")
        h.addPoint(500f, 230f, "marker")
        assertEquals("marker", h.pick(500f, 228f, radius))
        assertEquals("arrow", h.pick(500f, 190f, radius))
        h.addRect(400f, 180f, 600f, 220f, "pill")
        assertEquals("pill", h.pick(500f, 200f, radius))
        assertEquals("arrow", h.pick(300f, 200f, radius))
    }

    @Test fun addAllKeepsTheOrderAndKindsOfEveryTarget() {
        val src = HitTargets(); src.addSegment(0f, 0f, 10f, 0f, "s"); src.addPoint(50f, 50f, "p"); src.addRect(100f, 100f, 200f, 200f, "r1"); src.addRect(150f, 150f, 250f, 250f, "r2")
        val dst = HitTargets(); dst.addAll(src)
        assertEquals(4, dst.size)
        assertEquals("s", dst.pick(5f, 1f, 5f)); assertEquals("p", dst.pick(52f, 50f, 5f))
        assertEquals("r2", dst.pick(180f, 180f, 5f)); assertEquals("r1", dst.pick(120f, 120f, 5f))
    }

    @Test fun aTapOnAMarkerAtTheTailOfAnArrowMeansTheMarkerNotTheArrow() {
        // Earth's own arrows start exactly at Earth's marker: the arrow is added first (drawn first), the marker after
        val h = HitTargets()
        h.addSegment(500f, 500f, 700f, 500f, "vector:orbit"); h.addPoint(500f, 500f, "planet:earth")
        val r = 34f * 2.625f
        assertEquals("planet:earth", h.pick(500f, 500f, r))
        assertEquals("planet:earth", h.pick(497f, 503f, r))
        assertEquals("planet:earth", h.pick(490f, 500f, r))          // behind the tail, as before
        assertEquals("the shaft away from the marker is still the arrow", "vector:orbit", h.pick(620f, 505f, r))
        assertEquals("a tap 30 px along the shaft is past the marker's head start", "vector:orbit", h.pick(530f, 500f, r))
        // whichever was added first
        val g = HitTargets()
        g.addPoint(500f, 500f, "planet:earth"); g.addSegment(500f, 500f, 700f, 500f, "vector:orbit")
        assertEquals("planet:earth", g.pick(500f, 500f, r))
    }

    // ---- R03: the marker's head start ranks it against arrows; it does not make the marker reachable from further away

    @Test fun aMarkerIsHitOnlyWithinTheTouchRadiusWhateverItsHeadStart() {
        val h = HitTargets().apply { addPoint(100f, 100f, "marker") }
        assertEquals("marker", h.pick(133f, 100f, 34f))
        assertNull("1 unit beyond the radius", h.pick(135f, 100f, 34f))
        assertNull("exactly at the radius is out of reach", h.pick(134f, 100f, 34f))
        assertNull("5.1 units beyond: where the head start used to reach", h.pick(139f, 100f, 34f))
        assertNull(h.pick(100f, 139f, 34f))
        assertNull(h.pick(100f - 28f, 100f - 28f, 34f))        // 39.6 away diagonally
    }

    @Test fun aMarkerOutOfReachNeverBeatsAnArrowThatIsInReach() {
        val h = HitTargets()
        h.addPoint(100f, 100f, "marker"); h.addSegment(0f, 167f, 300f, 167f, "arrow")
        // the tap at (100, 135) is 35 from the marker (out of reach by 1) and 32 from the arrow (in reach). With the head start of 5.1 the marker
        // would have ranked 29.9 and won, although it cannot be hit at all.
        assertEquals("arrow", h.pick(100f, 135f, 34f))
    }

    @Test fun aMarkerInReachStillBeatsAnArrowThatIsSlightlyNearer() {
        val h = HitTargets()
        h.addPoint(100f, 100f, "marker"); h.addSegment(0f, 163f, 300f, 163f, "arrow")
        // the tap at (100, 133): 33 from the marker (rank 33 - 5.1 = 27.9), 30 from the arrow: the marker's head start decides it
        assertEquals("marker", h.pick(100f, 133f, 34f))
        // a tap clearly nearer the arrow is still the arrow
        assertEquals("arrow", h.pick(100f, 150f, 34f))
        // an arrow that starts at the marker: the marker wins its own head, the shaft further along is the arrow
        val g = HitTargets()
        g.addPoint(100f, 100f, "marker"); g.addSegment(100f, 100f, 300f, 100f, "arrow")
        assertEquals("marker", g.pick(103f, 100f, 34f))
        assertEquals("arrow", g.pick(160f, 100f, 34f))
    }

    @Test fun aPassiveLabelOrGlowTakesATapButOpensNothing() {
        // the Andromeda Galaxy's own label and the glow round Sgr A*: pick never returns them, occupied says something is there
        val h = HitTargets().apply { addPassiveRect(100f, 100f, 200f, 140f); addPassivePoint(400f, 400f); addPoint(420f, 400f, "marker") }
        assertNull(h.pick(150f, 120f, radius))
        assertTrue(h.occupied(150f, 120f, 30 * dp))
        assertTrue(h.occupied(400f + 10 * dp, 400f, 30 * dp))
        assertFalse(h.occupied(400f + 31 * dp, 400f, 30 * dp))
        assertFalse(h.occupied(300f, 120f, 30 * dp))
        assertEquals("marker", h.pick(410f, 400f, radius))                // a real target nearby still wins the pick
        val out = FloatArray(4)
        assertFalse(h.boundsOf("", out))                                    // and How to use never points at one
    }

    /** A planet's disc: a tap anywhere in it means the planet, unless a moon's dot is within 12 dp of the tap; outside it, nothing. */
    @Test fun aDiscIsHitAnywhereInsideButAMoonNearTheTapWins() {
        val h = HitTargets()
        h.addPoint(500f, 500f, "planet"); h.addDisc(500f, 500f, 300f, 12 * dp, "planet")
        h.addPoint(700f, 500f, "moon")
        assertEquals("planet", h.pick(500f, 750f, radius))                 // far from its centre, inside the disc
        assertEquals("moon", h.pick(700f + 10 * dp, 500f, radius))         // 10 dp from the moon
        assertEquals("planet", h.pick(700f, 500f - 14 * dp, radius))       // 14 dp from it
        assertNull(h.pick(500f, 900f, radius))                             // outside the disc and out of reach
    }
}
