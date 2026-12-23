package com.cosmicapex.ui.labels

import com.cosmicapex.ui.labels.GutterLayout.Edge
import com.cosmicapex.ui.labels.GutterLayout.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * Labels that compete for room on several edges of [GutterLayout], and how they are kept where they are from frame to frame. Small scenes on a
 * 360 px wide screen, with the gap, margin and hysteresis of the views at a density of 1 (4, 8 and 40). Most of them are the scenes of an
 * independent review of the edge rows, which went wrong before.
 */
class GutterLayoutConflictTest {
    private val w = 360f
    private val margin = 8f
    private fun layout() = GutterLayout(gap = 4f, margin = margin, hysteresis = 40f)
    private fun item(id: String, x: Float, y: Float, wide: Float = 100f, h: Float = 45f, prio: Int = 1) = GutterLayout.Item(id, x, y, 6f, wide, h, prio)

    /** The markers, 20 px squares, which no label may cover. */
    private fun markers(items: List<GutterLayout.Item>) = items.map { Box(it.x - 10, it.y - 10, it.x + 10, it.y + 10) }

    private fun Map<String, GutterLayout.Result>.noneOverlap() {
        val all = entries.sortedBy { it.key }
        for (i in all.indices) for (j in i + 1 until all.size) {
            val a = all[i]; val b = all[j]
            assertFalse("${a.key} (${a.value.edge}) and ${b.key} (${b.value.edge})", a.value.box.intersects(b.value.box))
        }
    }

    /** Every label against its own edge: none is ever placed in the middle. */
    private fun Map<String, GutterLayout.Result>.atTheEdges(width: Float, top: Float, bottom: Float) {
        for ((key, r) in this) {
            val b = r.box
            val at = when (r.edge) { Edge.LEFT -> b.left - margin; Edge.RIGHT -> width - margin - b.right; Edge.TOP -> b.top - top; Edge.BOTTOM -> bottom - b.bottom }
            assertEquals("$key ${r.edge}", 0f, at, 0.01f)
        }
    }

    @Test fun aMarkerThatShakesAcrossTheMiddleKeepsItsLabelOnOneSide() {
        // the top row is taken over the marker (an edge arrow), so the label's second choice is a side, and the marker is 1 px either side of
        // the middle: the left and right columns are both 171 or 173 px away
        val l = layout()
        val edges = (0..5).map { k ->
            val a = listOf(item("a", 179f + 2 * (k % 2), 160f, prio = 2))
            l.layout(a, w, 100f, 600f, markers(a) + Box(220f, 105f, 252f, 137f), 1000L + 16 * k, Placement.NEAREST_EDGE).getValue("a").edge
        }
        assertEquals(edges.toString(), 1, edges.toSet().size)
        assertFalse(edges[0].isRow)
    }

    @Test fun theBottomRowKeepsClearOfTheTopRowInAShortArea() {
        // 70 px for labels 45 px tall: one against the top and one against the bottom share 20 px of their height
        val items = listOf(item("a", 200f, 110f), item("b", 200f, 160f))
        for (p in listOf(Placement.SIDES_FIRST, Placement.NEAREST_EDGE)) {
            val r = layout().layout(items, 400f, 100f, 170f, markers(items), 1000, p)
            assertEquals("$p", setOf("a", "b"), r.keys)
            r.noneOverlap()
        }
    }

    @Test fun aMandatoryLabelClosesTheGapsOnAnEdgeBeforeItOverlaps() {
        // six labels whose markers are under the area: two columns of 100 px hold one each, and the bottom row (360 px less the margins)
        // holds the other four only without the gaps between them (4 × 114 + 3 × 4 = 468 px > 344 px > 3 × 114 = 342 px)… the sixth too,
        // where the top row has room
        val items = listOf(100f, 300f, 110f, 120f, 130f, 140f).mapIndexed { i, x -> item("m$i", x, 240f, wide = 114f, h = 50f) }
        for (p in listOf(Placement.SIDES_FIRST, Placement.NEAREST_EDGE)) {
            val r = layout().layout(items, w, 100f, 200f, markers(items), 1000, p)
            assertEquals("$p", 6, r.size)
            r.noneOverlap()
            r.atTheEdges(w, 100f, 200f)
        }
    }

    @Test fun anOptionalLabelNeverBreaksALayoutThatHadNoOverlap() {
        val items = listOf(
            item("a", 20f, 180f, 110f, 60f), item("b", 140f, 250f, 100f, 50f), item("c", 220f, 100f, 100f, 60f), item("d", 60f, 320f, 110f, 60f),
            item("e", 340f, 110f, 110f, 60f, prio = 2),
        )
        val marks = markers(items)   // all five markers are drawn, also while the optional label is not
        val four = layout().layout(items.take(4), w, 100f, 300f, marks, 1000, Placement.NEAREST_EDGE)
        val five = layout().layout(items, w, 100f, 300f, marks, 1000, Placement.NEAREST_EDGE)
        four.noneOverlap()
        five.noneOverlap()
        for (id in listOf("a", "b", "c", "d")) assertEquals(id, four.getValue(id).edge, five.getValue(id).edge)
    }

    @Test fun anOptionalLabelDoesNotMoveTheLabelOfARowThatFitted() {
        // in the right column, level with its marker, the optional label would cut into the corner of the top row's label, which would have
        // to move along the row
        val r = layout().layout(listOf(item("row", 280f, 130f), item("opt", 340f, 160f, prio = 2)), w, 100f, 600f, emptyList(), 1000, Placement.NEAREST_EDGE)
        assertEquals(Edge.TOP, r.getValue("row").edge)
        assertNotEquals(Edge.RIGHT, r["opt"]?.edge)
    }

    @Test fun theWaitBeforeALabelMovesIsForTheEdgeItMovesTo() {
        val l = layout()
        val a = listOf(item("a", 90f, 230f))
        val left = Box(0f, 100f, 35f, 600f)   // over the whole left column
        val top = Box(0f, 100f, 360f, 130f)   // over the whole top row
        fun edge(t: Long, vararg blocked: Box) = l.layout(a, w, 100f, 600f, blocked.toList(), t, Placement.NEAREST_EDGE).getValue("a").edge
        assertEquals(Edge.RIGHT, edge(1000, left, top))
        assertEquals(Edge.RIGHT, edge(2000, left))   // the top row has room from now on
        assertEquals(Edge.RIGHT, edge(2399))         // and the left column, the nearest edge, too: the wait starts again, for that edge
        assertEquals(2799L, l.nextDeadlineMs())
        assertEquals(Edge.RIGHT, edge(2400))         // the top row has had room for 400 ms, but that is no longer where the label goes
        assertEquals(Edge.RIGHT, edge(2798))
        assertEquals(Edge.LEFT, edge(2799))
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
    }

    @Test fun sidesFirstKeepsTheRowUntilTheMarkerIsPastTheMiddleByTheHysteresis() {
        // the left column is taken, so the label goes to a row: the top one, from above the middle (350), and on as the marker goes 5 px
        // below it, and the bottom one once it is more than the hysteresis nearer (391: 291 px from the top, 209 from the bottom)
        val l = layout()
        val blocked = listOf(Box(0f, 100f, 35f, 600f))
        val edges = listOf(345f, 355f, 391f, 355f, 309f).mapIndexed { i, y ->
            l.layout(listOf(item("a", 90f, y, prio = 2)), w, 100f, 600f, blocked, 1000L + i * 16, Placement.SIDES_FIRST).getValue("a").edge
        }
        assertEquals(listOf(Edge.TOP, Edge.TOP, Edge.BOTTOM, Edge.BOTTOM, Edge.TOP), edges)
    }

    @Test fun theSelectedLabelChoosesItsEdgeFirst() {
        // the left column has room for one label, between 295 and 355 (less the gaps, 52 px for labels 45 px tall); both markers want it,
        // and the selected one comes last in the list
        val blocked = listOf(Box(0f, 100f, 120f, 295f), Box(0f, 355f, 120f, 600f))
        val items = listOf(item("other", 150f, 325f), item("selected", 150f, 326f, prio = 0))
        for (p in listOf(Placement.SIDES_FIRST, Placement.NEAREST_EDGE)) {
            val r = layout().layout(items, w, 100f, 600f, markers(items) + blocked, 1000, p)
            assertEquals("$p", Edge.LEFT, r.getValue("selected").edge)
            assertNotEquals("$p", Edge.LEFT, r.getValue("other").edge)
            r.noneOverlap()
        }
    }

    @Test fun labelsOnAllFourEdgesKeepClearOfEachOther() {
        // three markers near each edge, each 75 px or so from it, and the labels of each row wider together than where their markers are:
        // each label at the edge nearest its marker, none on another
        val items = listOf(
            item("l1", 130f, 300f), item("l2", 125f, 450f), item("l3", 130f, 600f),
            item("r1", 230f, 310f), item("r2", 235f, 460f), item("r3", 230f, 610f),
            item("t1", 120f, 175f, wide = 80f), item("t2", 180f, 180f, wide = 80f), item("t3", 240f, 175f, wide = 80f),
            item("b1", 120f, 825f, wide = 80f), item("b2", 180f, 820f, wide = 80f), item("b3", 240f, 825f, wide = 80f),
        )
        val r = layout().layout(items, w, 100f, 900f, markers(items), 1000, Placement.NEAREST_EDGE)
        assertEquals(12, r.size)
        for ((id, res) in r) assertEquals(id, mapOf('l' to Edge.LEFT, 'r' to Edge.RIGHT, 't' to Edge.TOP, 'b' to Edge.BOTTOM)[id[0]], res.edge)
        r.noneOverlap()
        r.atTheEdges(w, 100f, 900f)
    }

    @Test fun anAreaLowerThanALabelStillHasEveryMandatoryLabelAtAnEdge() {
        val items = listOf(item("a", 60f, 110f), item("b", 300f, 115f), item("c", 180f, 112f, prio = 2))
        for (p in Placement.entries) {
            val r = layout().layout(items, w, 100f, 130f, markers(items), 1000, p)   // 30 px for labels 45 px tall
            assertTrue("$p", r.keys.containsAll(listOf("a", "b")))
            r.atTheEdges(w, 100f, 130f)
        }
    }

    /**
     * [items] and edge [arrows] held still for 40 frames, then every marker shaking by 1 px along both axes, every frame, for a second, as a
     * phone's sensor does: the most pairs of labels drawn over each other in any frame, and how many times a label changed edge.
     */
    private fun shake(items: List<GutterLayout.Item>, arrows: List<Box>, top: Float, bottom: Float, p: Placement): Pair<Int, Int> {
        val l = layout()
        var t = 1000L
        var worst = 0
        fun overlaps(r: Map<String, GutterLayout.Result>): Int {
            val all = r.values.toList()
            var n = 0
            for (i in all.indices) for (j in i + 1 until all.size) if (all[i].box.intersects(all[j].box)) n++
            return n
        }
        repeat(40) { t += 16; worst = overlaps(l.layout(items, w, top, bottom, markers(items) + arrows, t, p)) }
        val last = HashMap<String, Edge>()
        var changes = 0
        for (i in 0 until 60) {
            val d = if (i % 2 == 0) 1f else -1f
            val moved = items.map { item(it.id, it.x + d, it.y + d, it.w, it.h, it.priority) }
            t += 16
            val r = l.layout(moved, w, top, bottom, markers(moved) + arrows, t, p)
            for ((id, res) in r) { val was = last.put(id, res.edge); if (was != null && was != res.edge) changes++ }
            worst = maxOf(worst, overlaps(r))
        }
        return worst to changes
    }

    // The six scenes below were found by laying out random scenes with variants of the layout that each leave out one rule, and keeping
    // the smallest scene where the variant does worse.

    @Test fun aLabelWhoseEdgesTakeTurnsAtHavingRoomWaitsBeforeItMoves() {
        // the shaking takes the room on one edge and gives it on another, frame by frame: without the wait the label goes back and forth
        val items = listOf(item("e0", 293.5f, 593.1f, 97.9f, 42.9f, prio = 2), item("e1", 330.6f, 456.1f, 64.8f, 45.9f),
            item("e2", 311.7f, 186.9f, 117.7f, 49.8f), item("e3", 185.6f, 411.8f, 60.7f, 36.8f))
        val (_, changes) = shake(items, listOf(Box(10f, 134.7f, 42f, 166.7f)), 70f, 650f, Placement.SIDES_FIRST)
        assertTrue("$changes changes", changes <= 1)
    }

    @Test fun aMandatoryLabelThatFitsNowhereStaysWhereItWas() {
        // a 120 px area with five mandatory labels: one of them fits on no edge, and would jump to its first choice and back every frame
        val items = listOf(item("e0", 44.4f, 162.8f, 104.2f, 35.5f, prio = 0), item("e1", 95.5f, 73.1f, 63.4f, 34.1f),
            item("e2", 315.6f, 86.6f, 96.6f, 45.3f), item("e3", 68.5f, 90.9f, 62.7f, 42.1f), item("e4", 266.2f, 145.9f, 99.7f, 47.1f))
        val (_, changes) = shake(items, emptyList(), 70f, 190f, Placement.SIDES_FIRST)
        assertTrue("$changes changes", changes <= 1)
    }

    @Test fun aMandatoryLabelDoesNotLandOnARowThatAlreadyOverlaps() {
        // one label is forced to overlap another on the top row; a later one must not take a place on top of them as well
        val items = listOf(item("e0", 177.6f, 113.2f, 77.8f, 46.7f), item("e1", 151.3f, 107.8f, 100.1f, 37.1f),
            item("e2", 210.3f, 44.5f, 94.4f, 34.5f), item("e3", 95.5f, 109.1f, 84.5f, 40f), item("e4", 78.2f, 7.6f, 77.7f, 41.3f))
        val arrows = listOf(Box(241.1f, 80f, 273.1f, 112f), Box(127.3f, 80f, 159.3f, 112f), Box(64.1f, 148f, 96.1f, 180f))
        val (worst, _) = shake(items, arrows, 70f, 190f, Placement.SIDES_FIRST)
        assertTrue("$worst pairs over each other", worst <= 1)
    }

    @Test fun anOptionalLabelThatCanStayWithTheGapsClosedDoesNotFlap() {
        // edges that are only just full: a label that can stay where it is with the gaps closed, or without moving the labels of another
        // edge, stays there
        val items = listOf(item("e0", 19.3f, 194.7f, 97.7f, 37.9f, prio = 2), item("e1", 47.7f, 326.6f, 107.8f, 33.5f),
            item("e2", 58.8f, 118.4f, 111f, 39.1f, prio = 2), item("e3", 52.2f, 333.4f, 111.6f, 47.5f), item("e4", 221.4f, 71.8f, 90.3f, 41.3f, prio = 2),
            item("e5", 234.7f, 177.2f, 89.6f, 36f, prio = 2), item("e6", 81.8f, 262.3f, 117.4f, 44.2f))
        val arrows = listOf(Box(10f, 59.5f, 42f, 91.5f), Box(10f, 104.8f, 42f, 136.8f), Box(10f, 277.5f, 42f, 309.5f))
        val (worst, changes) = shake(items, arrows, 70f, 340f, Placement.NEAREST_EDGE)
        assertTrue("$changes changes", changes <= 1)
        assertEquals(0, worst)
    }

    @Test fun aMandatoryLabelThatCanStayWithTheGapsClosedWaitsBeforeItMoves() {
        val items = listOf(item("e0", 174.8f, 379.1f, 92.7f, 30.2f), item("e1", 247.6f, 274.9f, 107.2f, 33.6f, prio = 2),
            item("e2", 66.7f, 76.2f, 102.1f, 36.1f), item("e3", 271.5f, 288.7f, 86f, 41.6f), item("e4", 328.7f, 273.1f, 70.5f, 35.1f, prio = 2),
            item("e5", 28.2f, 107.4f, 90.9f, 39f), item("e6", 244.5f, 249.4f, 106.2f, 38.1f))
        val arrows = listOf(Box(215.7f, 80f, 247.7f, 112f), Box(46.4f, 298f, 78.4f, 330f), Box(10f, 294.1f, 42f, 326.1f))
        val (worst, changes) = shake(items, arrows, 70f, 340f, Placement.NEAREST_EDGE)
        assertTrue("$changes changes", changes <= 1)
        assertEquals(0, worst)
    }

    @Test fun aMandatoryLabelTakesAnEdgeWithTheGapsClosedRatherThanOverlap() {
        // a 120 px area with seven mandatory labels: where no edge has room with the gaps kept, one with the gaps closed is better than one
        // that would have to overlap
        val items = listOf(item("e0", 40.9f, 138.4f, 60.2f, 47.4f), item("e1", 335.9f, 187.7f, 100.8f, 49f), item("e2", 291.5f, 155.4f, 66f, 45.7f),
            item("e3", 337f, 187.9f, 65.1f, 39f), item("e4", 95.9f, 77f, 88.3f, 30.9f, prio = 2), item("e5", 142.5f, 106.9f, 97.7f, 37.4f),
            item("e6", 333.7f, 72.1f, 112.2f, 32.6f), item("e7", 66.4f, 145.3f, 68.1f, 36.7f))
        val arrows = listOf(Box(10f, 102.6f, 42f, 134.6f), Box(318f, 91.2f, 350f, 123.2f))
        val (worst, _) = shake(items, arrows, 70f, 190f, Placement.NEAREST_EDGE)
        assertTrue("$worst pairs over each other", worst <= 1)
    }

    @Test fun theSameHistoryGivesTheSameLayout() {
        val random = Random(24)
        for (p in Placement.entries) {
            val a = layout(); val b = layout()
            repeat(500) { frame ->
                val labels = List(12) { k -> item("e$k", random.nextInt(360).toFloat(), random.nextInt(720).toFloat(), 110f, 45f, if (k < 6) 1 else 2) }
                fun run(g: GutterLayout) = g.layout(labels, w, 100f, 500f, markers(labels), 1000L + frame * 16, p)
                    .mapValues { (_, r) -> Triple(r.edge, r.box.left, r.box.top) }
                assertEquals(run(a), run(b))
                assertEquals(a.nextDeadlineMs(), b.nextDeadlineMs())
            }
        }
    }

    @Test fun afterAResetTheLayoutIsThatOfAFirstStart() {
        // a history with optional labels waiting to come back and labels waiting to move, then the labels are switched off and on again
        val random = Random(5)
        fun scene() = List(14) { k -> item("e$k", random.nextInt(360).toFloat(), 100f + random.nextInt(500), 110f, 45f, if (k < 7) 1 else 2) }
        val l = layout()
        repeat(30) { l.layout(scene(), w, 100f, 600f, emptyList(), 1000L + it * 16, Placement.NEAREST_EDGE) }
        l.reset()
        val next = scene()
        val again = l.layout(next, w, 100f, 600f, emptyList(), 5000, Placement.NEAREST_EDGE).mapValues { (_, r) -> r.edge to r.box.top }
        val fresh = layout()
        assertEquals(fresh.layout(next, w, 100f, 600f, emptyList(), 5000, Placement.NEAREST_EDGE).mapValues { (_, r) -> r.edge to r.box.top }, again)
        assertEquals(fresh.nextDeadlineMs(), l.nextDeadlineMs())
    }

    @Test fun shakingMarkersNeverPutALabelOffItsEdge() {
        val random = Random(2026)
        for (p in Placement.entries) repeat(150) { scene ->
            val n = 4 + random.nextInt(12)
            val base = List(n) { k ->
                item("s$k", random.nextFloat() * w, 70f + random.nextFloat() * 600f, 60f + random.nextFloat() * 90f, 30f + random.nextFloat() * 30f,
                    if (k == 0 && scene % 3 == 0) 0 else 1 + random.nextInt(2))
            }
            val l = layout()
            repeat(20) { f ->
                val items = base.map { item(it.id, it.x + random.nextFloat() * 2 - 1, it.y + random.nextFloat() * 2 - 1, it.w, it.h, it.priority) }
                val r = l.layout(items, w, 100f, 600f, markers(items), 1000L + 16 * f, p)
                for (it in items) if (it.priority <= 1) assertTrue("$p scene $scene: ${it.id}", it.id in r)
                r.atTheEdges(w, 100f, 600f)
            }
        }
    }

    @Test fun aWindowTooNarrowForTwoReadableColumnsHasNoLabels() {
        val l = layout()
        // a label and the three margins: (width − 24) / 2, less 27 px of padding and dot for the text, which must be 24 px at least
        assertNull(l.textWidth(125f, 200f, 27f, 24f))
        assertEquals(24.5f, l.textWidth(127f, 200f, 27f, 24f)!!, 1e-4f)
        assertEquals(93f, l.textWidth(360f, 120f, 27f, 24f)!!, 1e-4f)   // on a phone the label keeps the width it wants
    }
}
