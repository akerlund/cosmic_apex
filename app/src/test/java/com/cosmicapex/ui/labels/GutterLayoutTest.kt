package com.cosmicapex.ui.labels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GutterLayoutTest {
    private val W = 1008f
    private val top = 100f
    private val bottom = 1100f
    private fun layout() = GutterLayout(gap = 8f, margin = 20f, hysteresis = 100f)
    private fun item(id: String, x: Float, y: Float, prio: Int = 1, w: Float = 300f, h: Float = 100f) = GutterLayout.Item(id, x, y, 14f, w, h, prio)
    private fun run(l: GutterLayout, items: List<GutterLayout.Item>, t: Long = 1000, forb: List<Box> = emptyList()) = l.layout(items, W, top, bottom, forb, t)

    @Test fun labelsAreAtTheEdgesAndNeverInTheMiddle() {
        val r = run(layout(), listOf(item("a", 200f, 500f), item("b", 800f, 500f), item("c", 504f - 10f, 700f), item("d", 504f + 10f, 300f)))
        for ((_, v) in r) {
            if (v.left) assertEquals(20f, v.box.left, 0.01f) else assertEquals(W - 20f, v.box.right, 0.01f)
            // no label crosses the middle third
            assertTrue(v.box.right < W * 0.5f + 10f || v.box.left > W * 0.5f - 10f)
        }
        assertTrue(r["a"]!!.left); assertFalse(r["b"]!!.left)
    }

    @Test fun aClusterOfMarkersBecomesANonOverlappingStackCentredOnThem() {
        val items = (0 until 4).map { item("m$it", 700f, 600f + it * 6f) }
        val r = run(layout(), items)
        val boxes = items.map { r[it.id]!!.box }
        for (i in boxes.indices) for (j in i + 1 until boxes.size) assertFalse(boxes[i].intersects(boxes[j]))
        // ordered by the markers' heights
        assertTrue(boxes.zipWithNext().all { (a, b) -> a.top < b.top })
        // and centred on the group, not hanging below the first one
        val centre = (boxes.first().top + boxes.last().bottom) / 2
        assertEquals(609f, centre, 20f)
    }

    @Test fun aLabelStaysAtItsHeightWhenItsMarkerJitters() {
        val l = layout()
        var prevTop = -1f; var maxStep = 0f
        for (i in 0 until 100) {
            val j = if (i % 2 == 0) 0f else 2f
            val r = run(l, listOf(item("a", 300f, 500f + j), item("b", 300f, 560f - j)), 1000L + i * 16)
            val t = r["b"]!!.box.top
            if (prevTop >= 0) maxStep = maxOf(maxStep, Math.abs(t - prevTop))
            prevTop = t
            assertTrue(r["a"]!!.left && r["b"]!!.left)
        }
        assertTrue("moved $maxStep px between frames", maxStep <= 4.5f)
    }

    @Test fun aLabelChangesSideOnlyAfterItsMarkerHasCrossedTheMiddleByTheHysteresis() {
        val l = layout()
        assertTrue(run(l, listOf(item("a", 400f, 500f)))["a"]!!.left)
        assertTrue(run(l, listOf(item("a", 540f, 500f)))["a"]!!.left)      // 36 px past the middle: stays
        assertTrue(run(l, listOf(item("a", 600f, 500f)))["a"]!!.left)      // 96 px: stays
        assertFalse(run(l, listOf(item("a", 620f, 500f)))["a"]!!.left)     // 116 px: switches
        assertFalse(run(l, listOf(item("a", 480f, 500f)))["a"]!!.left)     // back across the middle but within the margin: stays right
        assertTrue(run(l, listOf(item("a", 380f, 500f)))["a"]!!.left)
    }

    @Test fun aLabelNeverCoversAMarkerOrAForbiddenRectangle() {
        // a marker in the left column's width, level with the label that wants to be there
        val marker = Box(150f, 480f, 180f, 520f)
        val r = run(layout(), listOf(item("a", 100f, 500f)), forb = listOf(marker))
        assertFalse(r["a"]!!.box.intersects(marker))
        // an edge arrow in the right column
        val arrow = Box(960f, 580f, 992f, 612f)
        val r2 = run(layout(), listOf(item("b", 900f, 600f)), forb = listOf(arrow))
        assertFalse(r2["b"]!!.box.intersects(arrow))
    }

    @Test fun optionalLabelsAreDroppedWhenTheColumnIsFullAndComeBackAfterADelay() {
        val l = layout()
        val full = (0 until 9).map { item("m$it", 200f, 150f + it * 100f) } + item("opt", 200f, 650f, prio = 2)   // 9 × 108 = 972 px of a 1000 px column
        val r = run(l, full)
        assertNull(r["opt"])
        assertEquals(9, r.size)
        // room appears: not shown at once, shown after 400 ms
        val few = (0 until 3).map { item("m$it", 200f, 200f + it * 100f) } + item("opt", 200f, 650f, prio = 2)
        assertNull(run(l, few, 2000)["opt"])
        assertNull(run(l, few, 2200)["opt"])
        assertNotNull(run(l, few, 2500)["opt"])
    }

    @Test fun mandatoryLabelsAreAlwaysKeptAndStayInsideTheArea() {
        val many = (0 until 9).map { item("m$it", 200f, 150f + it * 100f, h = 120f) }   // 9 × 128 = 1152 px in a 1000 px area
        val r = run(layout(), many)
        assertEquals(9, r.size)
        assertTrue(r.values.all { it.box.top >= top - 0.01f })
    }

    @Test fun theSelectedLabelWinsTheRoomOverOptionalOnes() {
        val items = (0 until 8).map { item("m$it", 200f, 200f + it * 100f, prio = 2) } + item("sel", 200f, 650f, prio = 0)
        assertNotNull(run(layout(), items)["sel"])
    }

    // ---- F30 / N07: the final placement respects obstacles and keeps mandatory labels apart

    private fun List<GutterLayout.Result>.noneOverlap() { for (i in indices) for (j in i + 1 until size) assertFalse("$i/$j", this[i].box.intersects(this[j].box)) }

    @Test fun anUpwardShiftIsMadeAroundAnObstacleNotIntoIt() {
        // F30: a 100 px label wanting top 1000 (centre 1050) in a column ending at 1100, an obstacle at 1030–1070 and a gap of 8.
        // Forwards it clears the obstacle at 1078 and overflows; the old shift-up put it back at 1000, on the obstacle. The latest top that fits and clears
        // the obstacle is 1030 - 8 - 100 = 922.
        val obstacle = Box(0f, 1030f, 400f, 1070f)
        val r = run(layout(), listOf(item("a", 200f, 1050f)), forb = listOf(obstacle))["a"]!!
        assertEquals(922f, r.box.top, 0.01f)
        assertFalse(r.box.inflate(8f - 0.01f).intersects(obstacle))
        assertTrue(r.box.bottom <= bottom)
    }

    @Test fun anObstacleOutsideTheColumnsWidthIsIgnored() {
        val farRight = Box(700f, 1030f, 900f, 1070f)
        assertEquals(1000f, run(layout(), listOf(item("a", 200f, 1050f)), forb = listOf(farRight))["a"]!!.box.top, 0.01f)
    }

    @Test fun severalObstaclesAreAllClearedAfterTheShift() {
        val obstacles = listOf(Box(0f, 1030f, 400f, 1070f), Box(0f, 900f, 400f, 940f), Box(0f, 760f, 400f, 800f))
        val b = run(layout(), listOf(item("a", 200f, 1050f)), forb = obstacles)["a"]!!.box
        for (o in obstacles) assertFalse("$o", b.inflate(8f - 0.01f).intersects(o))
        assertTrue(b.bottom <= bottom && b.top >= top)
        // the latest free slot: just above the obstacle at 900–940 would be 792, which hits the 760–800 one, so it ends above that too
        assertEquals(760f - 8f - 100f, b.top, 0.01f)
    }

    @Test fun moreThanTwelveObstaclesInTheWayAreStillAllCleared() {
        // the old sweep gave up after 12 passes; a column of markers can be longer than that
        val obstacles = (0 until 20).map { Box(0f, 300f + it * 40f, 400f, 320f + it * 40f) }   // 20 px bars every 40 px: no 100 px gap anywhere
        val b = run(layout(), listOf(item("a", 200f, 330f)), forb = obstacles)["a"]!!.box
        for (o in obstacles) assertFalse(b.inflate(8f - 0.01f).intersects(o))
    }

    @Test fun obstaclesNearTheTopAndTheBottomBothSqueezeTheLabelIntoTheFreeBand() {
        val obstacles = listOf(Box(0f, 100f, 400f, 300f), Box(0f, 900f, 400f, 1100f))   // free band 300…900 plus the gaps
        val b = run(layout(), listOf(item("a", 200f, 1000f)), forb = obstacles)["a"]!!.box
        assertTrue(b.top >= 300f + 8f - 0.01f && b.bottom <= 900f - 8f + 0.01f)
        val b2 = run(layout(), listOf(item("a", 200f, 120f)), forb = obstacles)["a"]!!.box
        assertTrue(b2.top >= 300f + 8f - 0.01f && b2.bottom <= 900f - 8f + 0.01f)
    }

    @Test fun mandatoryLabelsThatFitAreNeverOnTopOfEachOtherEvenWhenTheColumnOverflows() {
        // N07: 9 labels of 100 px with gaps need 9*100+8*8 = 964 of 1000 px. All want the lowest part of the column.
        val items = (0 until 9).map { item("m$it", 200f, 1000f + it) }
        val r = run(layout(), items)
        val boxes = items.map { r[it.id]!! }
        boxes.noneOverlap()
        assertTrue(boxes.all { it.box.top >= top - 0.01f && it.box.bottom <= bottom + 0.01f })
        assertTrue(boxes.zipWithNext().all { (a, b) -> a.box.top < b.box.top })   // order by marker height kept
    }

    @Test fun whenTheGapsDoNotFitButTheLabelsDoTheyTouchInsteadOfOverlapping() {
        // 10 labels of 100 px = exactly 1000 px: no room for gaps, but a valid arrangement without overlap exists
        val items = (0 until 10).map { item("m$it", 200f, 500f + it) }
        val boxes = run(layout(), items).let { r -> items.map { r[it.id]!! } }
        boxes.noneOverlap()
        assertEquals(100f, boxes.first().box.top, 0.01f)
        assertEquals(1100f, boxes.last().box.bottom, 0.01f)
    }

    @Test fun exactFitUsesTheWholeColumn() {
        val h = (1000f - 8 * 8f) / 9f     // nine labels plus eight gaps fill the column exactly
        val sized = (0 until 9).map { item("m$it", 200f, 600f, h = h) }
        val r = run(layout(), sized)
        val boxes = sized.map { r[it.id]!!.box }
        assertEquals(100f, boxes.first().top, 0.05f)
        assertEquals(1100f, boxes.last().bottom, 0.05f)
        for ((a, b) in boxes.zipWithNext()) assertEquals(8f, b.top - a.bottom, 0.05f)
    }

    @Test fun whenThereIsPhysicallyNoRoomTheLabelsFanOutInOrderInsideTheColumn() {
        // 12 labels of 100 px in 1000 px: overlap is unavoidable. They are spread evenly, in marker order, all inside the area
        val items = (0 until 12).map { item("m$it", 200f, 300f + it * 10f) }
        val r = run(layout(), items)
        val boxes = items.map { r[it.id]!!.box }
        assertEquals(top, boxes.first().top, 0.01f)
        assertEquals(bottom, boxes.last().bottom, 0.01f)
        val steps = boxes.zipWithNext().map { (a, b) -> b.top - a.top }
        assertTrue(steps.all { it > 0f })
        assertTrue("uneven fan: $steps", steps.max() - steps.min() < 0.01f)
        assertTrue(boxes.all { it.top >= top - 0.01f && it.bottom <= bottom + 0.01f })
    }

    @Test fun theFanIsTheSameOnEveryFrame() {
        val items = (0 until 12).map { item("m$it", 200f, 300f + it * 10f) }
        val l = layout()
        val first = run(l, items, 1000).mapValues { it.value.box.top }
        for (i in 1..30) assertEquals(first, run(l, items, 1000L + i * 16).mapValues { it.value.box.top })
    }

    @Test fun theSelectedLabelIsKeptAndPlacedWhenTheColumnIsOverfull() {
        val items = (0 until 12).map { item("m$it", 200f, 300f + it * 10f) } + item("sel", 200f, 360f, prio = 0)
        val r = run(layout(), items)
        assertNotNull(r["sel"])
        assertEquals(13, r.size)
        assertTrue(r["sel"]!!.box.top >= top - 0.01f && r["sel"]!!.box.bottom <= bottom + 0.01f)
    }

    @Test fun optionalLabelsStillYieldToMandatoryOnesNearObstacles() {
        val obstacle = Box(0f, 480f, 400f, 520f)
        val items = (0 until 7).map { item("m$it", 200f, 200f + it * 120f) } + item("opt", 200f, 500f, prio = 2)
        val r = run(layout(), items, forb = listOf(obstacle))
        assertEquals(7, r.keys.count { it.startsWith("m") })
        for ((_, v) in r) assertFalse(v.box.inflate(8f - 0.01f).intersects(obstacle))
    }

    @Test fun bothColumnsAreSolvedIndependently() {
        val left = Box(0f, 1030f, 300f, 1070f); val right = Box(700f, 1030f, 1000f, 1070f)
        val items = listOf(item("l", 200f, 1050f), item("r", 800f, 1050f))
        val r = run(layout(), items, forb = listOf(left, right))
        assertEquals(922f, r["l"]!!.box.top, 0.01f)
        assertEquals(922f, r["r"]!!.box.top, 0.01f)
        assertTrue(r["l"]!!.left && !r["r"]!!.left)
        // an obstacle in only one column leaves the other where it wants to be
        val r2 = run(layout(), items, forb = listOf(left))
        assertEquals(922f, r2["l"]!!.box.top, 0.01f)
        assertEquals(1000f, r2["r"]!!.box.top, 0.01f)
    }

    @Test fun anOptionalLabelThatNeedsAShiftIsStillHeldBackByTheDelay() {
        // the 400 ms delay is unchanged by the new overflow handling
        val l = layout()
        val full = (0 until 9).map { item("m$it", 200f, 150f + it * 100f) } + item("opt", 200f, 650f, prio = 2)
        assertNull(run(l, full, 1000)["opt"])
        val few = (0 until 3).map { item("m$it", 200f, 200f + it * 100f) } + item("opt", 200f, 650f, prio = 2)
        assertNull(run(l, few, 1100)["opt"])
        assertNull(run(l, few, 1499)["opt"])
        assertNotNull(run(l, few, 1500)["opt"])
    }

    // ---- SP01: the next time the layout has to be redone although nothing has changed

    @Test fun aHiddenLabelThatHasFoundRoomComesBackWhenItsDelayRunsOutEvenIfNothingElseChanges() {
        val l = layout()
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
        // 1: a column that is full until an optional label has to go
        val full = (0 until 9).map { item("m$it", 200f, 150f + it * 100f) } + item("opt", 200f, 650f, prio = 2)
        assertNull(run(l, full, 1000)["opt"])
        assertEquals("no room: nothing to wait for", Long.MAX_VALUE, l.nextDeadlineMs())
        // 2: room appears (a real layout runs because the queue changed); the label has to fit for 400 ms first
        val few = (0 until 3).map { item("m$it", 200f, 200f + it * 100f) } + item("opt", 200f, 650f, prio = 2)
        assertNull(run(l, few, 2000)["opt"])
        assertEquals(2400L, l.nextDeadlineMs())
        // 3: the camera is held still: the caller lays out again with the same input, at the deadline
        assertNull(run(l, few, 2399)["opt"])
        assertEquals(2400L, l.nextDeadlineMs())
        assertNotNull(run(l, few, 2400)["opt"])
        // 4: back to nothing waiting, so the view may return to its idle interval
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
    }

    @Test fun theDeadlineGoesWhenRoomIsLostAgainAndTheDelayStartsOver() {
        val l = layout()
        val full = (0 until 9).map { item("m$it", 200f, 150f + it * 100f) } + item("a", 200f, 300f, prio = 2)
        run(l, full, 1000)
        val some = (0 until 2).map { item("m$it", 200f, 150f + it * 100f) } + item("a", 200f, 300f, prio = 2)
        run(l, some, 2000)
        assertEquals(2400L, l.nextDeadlineMs())
        run(l, full, 2100)                                              // the room is gone again before the delay ran out
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
        assertNull(run(l, some, 2200)["a"])                             // and the delay starts over
        assertEquals(2600L, l.nextDeadlineMs())
        assertNull(run(l, some, 2599)["a"])
        assertNotNull(run(l, some, 2600)["a"])
    }

    // ---- R01: a label that is chosen or becomes mandatory while it waits for its delay leaves no waiting state behind

    private val fullColumn get() = (0 until 9).map { item("m$it", 200f, 150f + it * 100f) }
    private val roomyColumn get() = (0 until 3).map { item("m$it", 200f, 200f + it * 100f) }

    @Test fun aWaitingLabelThatBecomesSelectedLeavesNoDeadlineBehind() {
        val l = layout()
        assertNull(run(l, fullColumn + item("opt", 200f, 650f, prio = 2), 1000)["opt"])
        assertNull(run(l, roomyColumn + item("opt", 200f, 650f, prio = 2), 2000)["opt"])
        assertEquals(2400L, l.nextDeadlineMs())
        // the user selects it while it waits: it is shown at once, and there is nothing left to wait for
        assertNotNull(run(l, roomyColumn + item("opt", 200f, 650f, prio = 0), 2200)["opt"])
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
        assertNotNull(run(l, roomyColumn + item("opt", 200f, 650f, prio = 0), 2400)["opt"])
        assertEquals("the old deadline must not come back", Long.MAX_VALUE, l.nextDeadlineMs())
        assertEquals(Long.MAX_VALUE, run(l, roomyColumn + item("opt", 200f, 650f, prio = 0), 8000).let { l.nextDeadlineMs() })
    }

    @Test fun aWaitingLabelThatBecomesMandatoryLeavesNoDeadlineBehind() {
        val l = layout()
        run(l, fullColumn + item("opt", 200f, 650f, prio = 2), 1000)
        run(l, roomyColumn + item("opt", 200f, 650f, prio = 2), 2000)
        assertEquals(2400L, l.nextDeadlineMs())
        assertNotNull(run(l, roomyColumn + item("opt", 200f, 650f, prio = 1), 2200)["opt"])
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
        run(l, roomyColumn + item("opt", 200f, 650f, prio = 1), 8000)
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
    }

    @Test fun aLabelThatWasHiddenForWantOfRoomAndIsSelectedThenDeselectedDoesNotWaitAgain() {
        val l = layout()
        assertNull(run(l, fullColumn + item("opt", 200f, 650f, prio = 2), 1000)["opt"])
        // selected in a full column: mandatory labels are never dropped, so it is shown (the column overflows)
        assertNotNull(run(l, fullColumn + item("opt", 200f, 650f, prio = 0), 1100)["opt"])
        // deselected where it fits: it has been on screen all along, so it stays; it must not vanish for 400 ms
        assertNotNull(run(l, roomyColumn + item("opt", 200f, 650f, prio = 2), 1200)["opt"])
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
    }

    @Test fun aLabelThatIsDroppedAgainAfterBeingMandatoryStartsItsDelayFromTheBeginning() {
        val l = layout()
        run(l, roomyColumn + item("opt", 200f, 650f, prio = 0), 1000)
        assertNull(run(l, fullColumn + item("opt", 200f, 650f, prio = 2), 1100)["opt"])
        assertEquals("no room: nothing to wait for", Long.MAX_VALUE, l.nextDeadlineMs())
        assertNull(run(l, roomyColumn + item("opt", 200f, 650f, prio = 2), 1200)["opt"])
        assertEquals(1600L, l.nextDeadlineMs())
        assertNotNull(run(l, roomyColumn + item("opt", 200f, 650f, prio = 2), 1600)["opt"])
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
    }
}
