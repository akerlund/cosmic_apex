package com.cosmicapex.ui.labels

import com.cosmicapex.ui.labels.GutterLayout.Edge
import com.cosmicapex.ui.labels.GutterLayout.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** The top and bottom rows of [GutterLayout]: [Placement.SIDES_FIRST] and [Placement.NEAREST_EDGE]. The columns alone are in [GutterLayoutTest]. */
class GutterLayoutEdgesTest {
    private val W = 1008f
    private val top = 100f
    private val bottom = 1100f
    private val margin = 20f
    private fun layout() = GutterLayout(gap = 8f, margin = margin, hysteresis = 100f)
    private fun item(id: String, x: Float, y: Float, prio: Int = 1, w: Float = 300f, h: Float = 100f) = GutterLayout.Item(id, x, y, 14f, w, h, prio)
    private fun run(l: GutterLayout, items: List<GutterLayout.Item>, p: Placement, t: Long = 1000, forb: List<Box> = emptyList()) =
        l.layout(items, W, top, bottom, forb, t, p)

    private val fullColumn get() = (0 until 9).map { item("m$it", 200f, 150f + it * 100f) }   // 9 × 108 = 972 px of a 1000 px column
    private val roomyColumn get() = (0 until 3).map { item("m$it", 200f, 200f + it * 100f) }

    private fun Map<String, GutterLayout.Result>.noneOverlap() {
        val all = entries.toList()
        for (i in all.indices) for (j in i + 1 until all.size) assertFalse("${all[i].key}/${all[j].key}", all[i].value.box.intersects(all[j].value.box))
    }

    /** Every label against its edge, and inside the area. */
    private fun Map<String, GutterLayout.Result>.atTheEdges() {
        for ((key, r) in this) {
            val b = r.box
            val id = "$key ${r.edge} (${b.left}, ${b.top}, ${b.right}, ${b.bottom})"
            when (r.edge) {
                Edge.LEFT -> assertEquals(id, margin, b.left, 0.01f)
                Edge.RIGHT -> assertEquals(id, W - margin, b.right, 0.01f)
                Edge.TOP -> assertEquals(id, top, b.top, 0.01f)
                Edge.BOTTOM -> assertEquals(id, bottom, b.bottom, 0.01f)
            }
            // an edge counts as full only when its labels run more than half a pixel past its end (GutterLayout.column), as it always has
            assertTrue(id, b.left >= margin - 0.5f && b.right <= W - margin + 0.5f && b.top >= top - 0.5f && b.bottom <= bottom + 0.5f)
        }
    }

    @Test fun sidesFirstIsTheSameAsSidesWhileEveryColumnHasRoom() {
        val rnd = Random(7)
        repeat(200) { scene ->
            // at most four labels a side, so no column is ever full
            val items = (0 until 1 + rnd.nextInt(8)).map { k ->
                val x = if (k % 2 == 0) 40f + rnd.nextFloat() * 400f else 568f + rnd.nextFloat() * 400f
                item("s$k", x, top + rnd.nextFloat() * (bottom - top), prio = 1 + rnd.nextInt(2), w = 120f + rnd.nextFloat() * 180f, h = 40f + rnd.nextFloat() * 60f)
            }
            val a = layout(); val b = layout()
            for (t in listOf(1000L, 1016L, 1032L)) {
                val sides = run(a, items, Placement.SIDES, t)
                val first = run(b, items, Placement.SIDES_FIRST, t)
                assertEquals("scene $scene", sides.keys, first.keys)
                for ((id, r) in sides) {
                    val o = first.getValue(id)
                    assertEquals("scene $scene $id", r.edge, o.edge)
                    assertEquals("scene $scene $id", r.box.top, o.box.top, 1e-4f)
                    assertEquals("scene $scene $id", r.box.left, o.box.left, 1e-4f)
                }
            }
        }
    }

    @Test fun aLabelThatFindsNoRoomInItsColumnGoesToTheNearerRowInsteadOfBeingDropped() {
        val items = fullColumn + item("opt", 200f, 1000f, prio = 2)
        assertNull(run(layout(), items, Placement.SIDES)["opt"])                     // the columns alone drop it
        val r = run(layout(), items, Placement.SIDES_FIRST)
        assertNotNull(r["opt"])
        val opt = r.getValue("opt")
        assertEquals(Edge.BOTTOM, opt.edge)
        r.noneOverlap()
        r.atTheEdges()
        // the column's labels keep their places; the row's label moves along, past the one in the corner
        val sides = run(layout(), fullColumn, Placement.SIDES)
        for ((id, s) in sides) assertEquals(id, s.box.top, r.getValue(id).box.top, 1e-4f)
        assertTrue(opt.box.left >= 20f + 300f + 8f - 0.01f)
    }

    @Test fun aMarkerNearTheTopGetsItsLabelInTheTopRow() {
        val r = run(layout(), listOf(item("a", 504f, 1000f), item("b", 504f, 180f)), Placement.SIDES_FIRST)
        // the columns have room, so with sides first both are in their columns
        assertTrue(r.getValue("a").edge == Edge.LEFT || r.getValue("a").edge == Edge.RIGHT)
        val n = run(layout(), listOf(item("top", 504f, 130f), item("bottom", 504f, 1070f), item("left", 60f, 600f), item("right", 950f, 600f)), Placement.NEAREST_EDGE)
        assertEquals(Edge.TOP, n.getValue("top").edge)
        assertEquals(Edge.BOTTOM, n.getValue("bottom").edge)
        assertEquals(Edge.LEFT, n.getValue("left").edge)
        assertEquals(Edge.RIGHT, n.getValue("right").edge)
        n.atTheEdges()
        // over its marker: centred on its x
        val t = n.getValue("top").box
        assertEquals(504f, (t.left + t.right) / 2, 0.01f)
    }

    @Test fun aRowLabelIsPushedPastAMarkerAlongTheRow() {
        val marker = Box(490f, 116f, 518f, 144f)
        val r = run(layout(), listOf(item("top", 504f, 130f)), Placement.NEAREST_EDGE, forb = listOf(marker)).getValue("top")
        assertEquals(Edge.TOP, r.edge)
        assertFalse(r.box.inflate(8f - 0.01f).intersects(marker))
        assertEquals(518f + 8f, r.box.left, 0.01f)     // the first place to the right of it, as a column pushes a label down past one
    }

    @Test fun whenTheFirstEdgeIsFullTheNextNearestIsUsed() {
        // four wide labels whose markers are all nearest the top: the row takes three, the fourth goes to the column on its side (lower
        // down, so that its label is not in the row's corner, where the column would push the row's labels off)
        val items = (0 until 3).map { item("t$it", 300f + it * 140f, 150f, prio = 2) } + item("t3", 720f, 300f, prio = 2)
        val r = run(layout(), items, Placement.NEAREST_EDGE)
        assertEquals(4, r.size)
        assertEquals(3, r.values.count { it.edge == Edge.TOP })
        r.noneOverlap()
        r.atTheEdges()
    }

    @Test fun everyLabelIsAgainstAnEdgeAndNoneIsInTheMiddle() {
        val rnd = Random(11)
        for (p in Placement.entries) repeat(150) { scene ->
            val items = (0 until 1 + rnd.nextInt(24)).map { k ->
                item("e$k", rnd.nextFloat() * W, top + rnd.nextFloat() * (bottom - top), prio = rnd.nextInt(3), w = 100f + rnd.nextFloat() * 200f, h = 40f + rnd.nextFloat() * 60f)
            }
            val r = run(layout(), items, p)
            try { r.atTheEdges() } catch (e: AssertionError) { throw AssertionError("$p scene $scene: ${e.message}") }
            // the selected and mandatory labels are always shown
            for (it in items) if (it.priority <= 1) assertNotNull("$p scene $scene ${it.id}", r[it.id])
        }
    }

    @Test fun labelsOnDifferentEdgesNeverMeetWhenThereIsRoom() {
        val rnd = Random(3)
        for (p in listOf(Placement.SIDES_FIRST, Placement.NEAREST_EDGE)) repeat(300) { scene ->
            val items = (0 until 1 + rnd.nextInt(12)).map { k ->
                item("n$k", rnd.nextFloat() * W, top + rnd.nextFloat() * (bottom - top), prio = 1 + rnd.nextInt(2), w = 120f + rnd.nextFloat() * 60f, h = 50f)
            }
            val r = run(layout(), items, p)
            try { r.noneOverlap() } catch (e: AssertionError) { throw AssertionError("$p scene $scene: ${e.message}") }
        }
    }

    @Test fun aLabelGoesBackFromItsSecondChoiceOnlyAfterItHasFittedThereForTheDelay() {
        val l = layout()
        assertEquals(Edge.BOTTOM, run(l, fullColumn + item("opt", 200f, 1000f, prio = 2), Placement.SIDES_FIRST, 1000).getValue("opt").edge)
        val roomy = roomyColumn + item("opt", 200f, 1000f, prio = 2)
        assertEquals(Edge.BOTTOM, run(l, roomy, Placement.SIDES_FIRST, 2000).getValue("opt").edge)   // it fits in its column now, but waits
        assertEquals(2400L, l.nextDeadlineMs())                                                       // and says when it will move
        assertEquals(Edge.BOTTOM, run(l, roomy, Placement.SIDES_FIRST, 2399).getValue("opt").edge)
        assertEquals(Edge.LEFT, run(l, roomy, Placement.SIDES_FIRST, 2400).getValue("opt").edge)
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
    }

    // A short area, as with the settings panel open: edge arrows halfway up both sides leave 92 px above and below them, too little for a
    // 100 px label, so neither column takes one; the rows are clear of them and take three 300 px labels each.
    private val shortTop = 100f
    private val shortBottom = 500f
    private val edgeArrows = listOf(Box(0f, 200f, 40f, 400f), Box(W - 40f, 200f, W, 400f))
    private val lowMarkers get() = (0 until 5).map { item("m$it", 300f + it * 100f, 490f) }
    private fun runShort(l: GutterLayout, items: List<GutterLayout.Item>, p: Placement, t: Long = 1000) =
        l.layout(items, W, shortTop, shortBottom, edgeArrows, t, p)

    @Test fun aMandatoryLabelTriesTheEdgesLeftBeforeItOverlapsAnother() {
        for (p in listOf(Placement.SIDES_FIRST, Placement.NEAREST_EDGE)) {
            val r = runShort(layout(), lowMarkers, p)
            assertEquals("$p", 5, r.size)
            assertEquals("$p", 3, r.values.count { it.edge == Edge.BOTTOM })   // the nearest row is full after three
            assertEquals("$p", 2, r.values.count { it.edge == Edge.TOP })      // and the other two go to the row across, not over them
            try { r.noneOverlap() } catch (e: AssertionError) { throw AssertionError("$p: ${e.message}") }
            for ((id, b) in r) {
                assertFalse("$p $id", edgeArrows.any { a -> a.intersects(b.box) })
                assertTrue("$p $id", b.box.top >= shortTop - 0.5f && b.box.bottom <= shortBottom + 0.5f)
            }
        }
        // the columns alone have nowhere else to put them
        assertTrue(runShort(layout(), lowMarkers, Placement.SIDES).values.all { !it.edge.isRow })
    }

    @Test fun aMandatoryLabelGoesPastAnEdgeArrowInItsColumnRatherThanIntoAFullRow() {
        // the bottom row is full with three; the fourth's next nearest edge is the left column, where an edge arrow is just where its label
        // wants to be (it is pushed off the bottom), but above the arrow there is room
        val arrow = Box(0f, 380f, 40f, 440f)
        val items = listOf(item("a", 200f, 490f), item("b", 500f, 490f), item("c", 800f, 490f), item("d", 150f, 480f))
        val r = l(items, listOf(arrow))
        assertEquals(Edge.LEFT, r.getValue("d").edge)
        assertTrue(r.getValue("d").box.bottom <= arrow.top - 8f + 0.01f)
        r.noneOverlap()
        assertFalse(r.values.any { it.box.intersects(arrow) })
    }

    @Test fun anOptionalLabelNeverLandsOnARowThatAMandatoryLabelWasForcedInto() {
        // 100 px labels fit neither column (the edge arrows leave 92 px), so seven mandatory ones fill both rows and the seventh is forced into
        // the bottom row, which then overlaps itself. A 60 px optional label fits the left column under its arrow, but only in the corner,
        // on the forced row's first label: it must wait instead.
        val forced = (0 until 7).map { item("m$it", 150f + it * 120f, 490f) }
        val o = item("o", 60f, 470f, prio = 2, h = 60f)
        val r = runShort(layout(), forced + o, Placement.NEAREST_EDGE)
        for (it in forced) assertNotNull(it.id, r[it.id])
        r["o"]?.let { mine -> for ((id, b) in r) if (id != "o") assertFalse(id, b.box.intersects(mine.box)) }
    }

    @Test fun aColumnLabelDoesNotSpoilARowThatHadToMoveAlong() {
        // three in the bottom row, the last moved left past a marker at the right end (the row is arranged, but not where its labels want to
        // be); a 60 px optional label would fit the left column's corner, but the row would then have 639 px for 916 px of labels
        val marker = Box(975f, 420f, 985f, 470f)
        val items = listOf(item("a", 300f, 490f), item("b", 600f, 490f), item("c", 900f, 490f), item("o", 60f, 470f, prio = 2, h = 60f))
        val r = layout().layout(items, W, shortTop, shortBottom, listOf(marker), 1000, Placement.NEAREST_EDGE)
        assertTrue(listOf("a", "b", "c").all { r.getValue(it).edge == Edge.BOTTOM })
        r.noneOverlap()
        assertFalse(r.values.any { it.box.intersects(marker) })
    }

    private fun l(items: List<GutterLayout.Item>, forb: List<Box>) = layout().layout(items, W, shortTop, shortBottom, forb, 1000, Placement.NEAREST_EDGE)

    @Test fun theSkyWithTheSettingsPanelOpenHasNoLabelOverAnother() {
        // Two frames of the Sky view in the emulator (1080 px wide, 2.625 px/dp), aimed by hand with the settings panel open, so the labels have
        // only the band above it and most markers are under the panel. Before, in the first a mandatory label was forced into a bottom row it
        // did not fit (an edge arrow was in its column) and an optional one then went into the right column's corner, on that row's last
        // label; in the second all six mandatory labels had the bottom row nearest, filled it and took the columns' corners, and no order of
        // them fitted.
        val dp = 2.625f
        val scenes = listOf(
            listOf(
                GutterLayout.Item("rot", 196f, 1388.81f, 21.74f, 283.47f, 100.88f, 1),
                GutterLayout.Item("orb", 745.42f, 1120.17f, 25.06f, 314.34f, 138.88f, 1),
                GutterLayout.Item("cmb", 923.62f, 1116.86f, 27.59f, 304.88f, 138.88f, 1),
                GutterLayout.Item("vir", 624.55f, 1041.19f, 26.89f, 275.73f, 100.88f, 1),
                GutterLayout.Item("lss", 1031.42f, 1788.62f, 27.81f, 295.58f, 134.88f, 1),
                GutterLayout.Item("virgo", 624.96f, 1041.61f, 13.12f, 351.7f, 100.88f, 2),
                GutterLayout.Item("shapley", 720.34f, 1537.77f, 13.12f, 351.7f, 172.88f, 2),
                GutterLayout.Item("m87bh", 624.65f, 1041.2f, 21f, 351.7f, 138.88f, 2),
                GutterLayout.Item("3c273", 675.69f, 1127.52f, 15.75f, 349.7f, 100.88f, 2),
                GutterLayout.Item("ngp", 513.57f, 933.92f, 21f, 340.66f, 134.88f, 2),
            ) to listOf(
                Box(163.76f, 1356.56f, 228.24f, 1421.05f), Box(709.87f, 1084.62f, 780.98f, 1155.73f), Box(885.52f, 1078.76f, 961.71f, 1154.95f),
                Box(587.16f, 1003.8f, 661.93f, 1078.57f), Box(993.11f, 1750.31f, 1069.73f, 1826.92f), Box(601.34f, 1017.98f, 648.59f, 1065.23f),
                Box(696.72f, 1514.14f, 743.97f, 1561.39f), Box(593.15f, 1009.7f, 656.15f, 1072.7f), Box(649.44f, 1101.27f, 701.94f, 1153.77f),
                Box(482.07f, 902.42f, 545.07f, 965.42f), Box(26.25f, 597.17f, 110.25f, 681.17f), Box(26.25f, 345.01f, 110.25f, 429.01f),
                Box(969.75f, 656.12f, 1053.75f, 740.12f), Box(969.75f, 709.79f, 1053.75f, 793.79f), Box(969.75f, 292.11f, 1053.75f, 376.11f),
                Box(237.58f, 201.25f, 321.58f, 285.25f), Box(218.27f, 918.75f, 302.27f, 1002.75f),
            ),
            listOf(
                GutterLayout.Item("rot", 196f, 1388.81f, 21.74f, 283.47f, 100.88f, 1),
                GutterLayout.Item("orb", 763.95f, 1111.04f, 25.06f, 314.34f, 138.88f, 1),
                GutterLayout.Item("cmb", 948.38f, 1106.58f, 27.59f, 304.88f, 138.88f, 1),
                GutterLayout.Item("vir", 640.83f, 1032.02f, 26.89f, 275.73f, 100.88f, 1),
                GutterLayout.Item("lss", 1055.26f, 1784.84f, 27.81f, 295.58f, 134.88f, 1),
                GutterLayout.Item("nose", 19.48f, 1823.07f, 24.88f, 320.58f, 134.88f, 1),
                GutterLayout.Item("virgo", 641.25f, 1032.45f, 13.12f, 351.7f, 100.88f, 2),
                GutterLayout.Item("shapley", 738.01f, 1528.79f, 13.12f, 351.7f, 172.88f, 2),
                GutterLayout.Item("m87bh", 640.94f, 1032.04f, 21f, 351.7f, 138.88f, 2),
                GutterLayout.Item("3c273", 692.83f, 1118.8f, 15.75f, 349.7f, 100.88f, 2),
                GutterLayout.Item("ngp", 528.56f, 925.08f, 21f, 340.66f, 134.88f, 2),
            ) to listOf(
                Box(163.76f, 1356.56f, 228.24f, 1421.05f), Box(728.39f, 1075.48f, 799.5f, 1146.59f), Box(910.29f, 1068.48f, 986.48f, 1144.67f),
                Box(603.45f, 994.64f, 678.22f, 1069.41f), Box(1016.95f, 1746.53f, 1093.57f, 1823.14f), Box(-15.9f, 1787.68f, 54.86f, 1858.45f),
                Box(617.63f, 1008.82f, 664.88f, 1056.07f), Box(714.38f, 1505.16f, 761.63f, 1552.41f), Box(609.44f, 1000.54f, 672.44f, 1063.54f),
                Box(666.58f, 1092.55f, 719.08f, 1145.05f), Box(497.06f, 893.58f, 560.06f, 956.58f), Box(26.25f, 596.5f, 110.25f, 680.5f),
                Box(26.25f, 349.81f, 110.25f, 433.81f), Box(969.75f, 646.53f, 1053.75f, 730.53f), Box(953.57f, 753.15f, 1037.57f, 837.15f),
                Box(969.75f, 289.11f, 1053.75f, 373.11f), Box(219.69f, 201.25f, 303.69f, 285.25f),
            ),
        )
        scenes.forEachIndexed { k, (items, arrowsAndMarkers) ->
            for (p in listOf(Placement.SIDES_FIRST, Placement.NEAREST_EDGE)) {
                val gutter = GutterLayout(gap = 4 * dp, margin = 8 * dp, hysteresis = 40 * dp)
                val r = gutter.layout(items, 1080f, 185.5f, 1018.5f, arrowsAndMarkers, 0L, p)
                val id = "scene ${k + 1} $p"
                for (it in items) if (it.priority <= 1) assertNotNull("$id ${it.id}", r[it.id])
                try { r.noneOverlap() } catch (e: AssertionError) { throw AssertionError("$id: ${e.message}") }
                for ((key, b) in r) assertFalse("$id $key covers a marker or an arrow", arrowsAndMarkers.any { a -> a.intersects(b.box) })
            }
        }
    }

    @Test fun aMarkerUnderThePanelHasItsLabelAtItsSideFirst() {
        // with the nearest edge, a marker inside the area near the bottom gets the bottom row; one below the area (under an open panel) its
        // side's column, as with sides first, and only once it is past the area's edge by the hysteresis (100 px); it counts as inside again
        // as soon as it is back in the area
        val l = layout()
        fun at(y: Float) = run(l, listOf(item("a", 300f, y, w = 120f, h = 50f)), Placement.NEAREST_EDGE).getValue("a").edge
        assertEquals(Edge.BOTTOM, at(1050f))
        assertEquals(Edge.BOTTOM, at(1150f))     // 50 px below the area: still inside
        assertEquals(Edge.LEFT, at(1250f))       // 150 px below: under the panel
        assertEquals(Edge.LEFT, at(1150f))       // and stays so on the way back
        assertEquals(Edge.BOTTOM, at(1090f))     // until it is in the area again
        // a fresh layout decides from where the marker is
        assertEquals(Edge.LEFT, run(layout(), listOf(item("a", 300f, 1150f, w = 120f, h = 50f)), Placement.NEAREST_EDGE).getValue("a").edge)
    }

    @Test fun aLabelGoesBackFromAnyFallbackOnlyAfterItHasFittedAtABetterChoiceForTheDelay() {
        val l = layout()
        val full = runShort(l, lowMarkers, Placement.NEAREST_EDGE, 1000)
        val across = full.filterValues { it.edge == Edge.TOP }.keys
        assertEquals(setOf("m3", "m4"), across)                                    // the last two, at their third choice
        val fewer = lowMarkers.drop(2)                                              // room in the bottom row again
        for (t in listOf(2000L, 2399L)) {
            val r = runShort(l, fewer, Placement.NEAREST_EDGE, t)
            for (id in across) assertEquals("$id at $t", Edge.TOP, r.getValue(id).edge)
        }
        assertEquals(2400L, l.nextDeadlineMs())
        val r = runShort(l, fewer, Placement.NEAREST_EDGE, 2400)
        assertTrue(r.values.all { it.edge == Edge.BOTTOM })
        assertEquals(Long.MAX_VALUE, l.nextDeadlineMs())
    }

    @Test fun theNearestEdgeChangesOnlyOnceTheMarkerIsPastTheBoundaryByTheHysteresis() {
        val l = layout()
        fun at(x: Float, y: Float) = run(l, listOf(item("a", x, y, w = 120f, h = 50f)), Placement.NEAREST_EDGE).getValue("a").edge
        assertEquals(Edge.TOP, at(300f, 150f))      // 300 from the left, 50 from the top
        assertEquals(Edge.TOP, at(230f, 330f))      // as near the left as the top: stays
        assertEquals(Edge.TOP, at(180f, 330f))      // 50 nearer the left: stays
        assertEquals(Edge.LEFT, at(120f, 330f))     // 110 nearer: changes
        assertEquals(Edge.LEFT, at(230f, 330f))     // and stays there on the way back
    }

    @Test fun theSameSceneGivesTheSameLayoutOnEveryFrame() {
        val rnd = Random(5)
        val items = (0 until 20).map { k -> item("r$k", rnd.nextFloat() * W, top + rnd.nextFloat() * (bottom - top), prio = 1 + rnd.nextInt(2)) }
        for (p in Placement.entries) {
            val l = layout()
            val first = run(l, items, p, 1000).mapValues { Triple(it.value.edge, it.value.box.left, it.value.box.top) }
            for (t in 1016L..1200L step 16) assertEquals("$p at $t", first, run(l, items, p, t).mapValues { Triple(it.value.edge, it.value.box.left, it.value.box.top) })
        }
    }

    @Test fun twoLabelsAsWideAsAllowedFitSideBySideInANarrowWindow() {
        // N12: the pills' text had a floor of 60 dp, so at 140 dp wide (368 px at 2.625 px/dp) both columns' labels were 228 px and overlapped
        val dp = 2.625f
        val l = GutterLayout(gap = 4 * dp, margin = 8 * dp, hysteresis = 40 * dp)
        for (wDp in listOf(140, 152, 200, 320, 360, 412, 600)) {
            val w = wDp * dp
            val widest = l.maxLabelWidth(w, maxOf(w * 0.33f, (60 + 27) * dp))
            assertTrue("$wDp dp", 2 * widest + 3 * 8 * dp <= w + 1e-3f)
            val r = l.layout(listOf(GutterLayout.Item("a", w * 0.25f, 500f, 10f, widest, 90f, 1), GutterLayout.Item("b", w * 0.75f, 500f, 10f, widest, 90f, 1)), w, 0f, 2000f, emptyList(), 0L)
            assertFalse("$wDp dp", r.getValue("a").box.intersects(r.getValue("b").box))
        }
        // on a phone nothing changes: a third of 412 dp is well under half of what is left after the margins
        assertEquals(412 * dp * 0.33f, l.maxLabelWidth(412 * dp, 412 * dp * 0.33f), 1e-3f)
    }

    /**
     * In a short area (a phone on its side, with a panel open) a label against the top and one against the bottom share part of their height:
     * the bottom row keeps clear of the top row's labels, as both rows keep clear of the columns'.
     */
    @Test fun theTwoRowsOfAShortAreaDoNotOverlap() {
        val shortTop = 100f; val shortBottom = 250f          // 150 px for labels 100 px tall: the two rows share 50 px
        val nearest = listOf(item("a", 500f, 120f, w = 200f), item("b", 520f, 230f, w = 200f))
        // with sides first, the left column has room for one label, so the next two go to the rows
        val sidesFirst = listOf(item("m", 200f, 175f), item("a", 300f, 120f, w = 200f), item("b", 320f, 230f, w = 200f))
        for ((p, items) in listOf(Placement.NEAREST_EDGE to nearest, Placement.SIDES_FIRST to sidesFirst)) {
            val r = layout().layout(items, W, shortTop, shortBottom, emptyList(), 1000, p)
            assertEquals("$p", Edge.TOP, r.getValue("a").edge)
            assertEquals("$p", Edge.BOTTOM, r.getValue("b").edge)
            r.noneOverlap()
        }
    }
}
