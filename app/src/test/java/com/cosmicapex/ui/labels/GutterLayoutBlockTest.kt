package com.cosmicapex.ui.labels

import com.cosmicapex.ui.labels.GutterLayout.Edge
import com.cosmicapex.ui.labels.GutterLayout.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * [GutterLayout] with the side menu as a blocked rectangle: no label is ever placed under it, selected and mandatory ones included. The review's
 * example: a 400 px wide view with the label area from 100 to 500, the menu along the left edge 48 px wide, labels 100 × 45.
 */
class GutterLayoutBlockTest {
    private val W = 400f
    private val top = 100f
    private val bottom = 500f
    private val menu = Box(0f, 100f, 48f, 500f)
    private fun layout() = GutterLayout(gap = 8f, margin = 8f, hysteresis = 40f)
    private fun item(id: String, x: Float, y: Float, prio: Int = 1, w: Float = 100f, h: Float = 45f) = GutterLayout.Item(id, x, y, 14f, w, h, prio)

    private fun Map<String, GutterLayout.Result>.clearOf(b: Box, what: String) {
        for ((id, r) in this) assertFalse("$what: $id at ${r.edge} (${r.box.left}, ${r.box.top}, ${r.box.right}, ${r.box.bottom})", r.box.intersects(b))
    }

    @Test fun withoutTheMenuAMandatoryLabelOnTheLeftIsInTheLeftColumn() {
        val r = layout().layout(listOf(item("a", 60f, 300f)), W, top, bottom, emptyList(), 1000L, Placement.SIDES)
        assertEquals(Edge.LEFT, r.getValue("a").edge)
        assertTrue(r.getValue("a").box.intersects(menu))                // where the menu would be: the case this is all about
    }

    @Test fun withTheMenuTheSameLabelGoesElsewhereInEveryPlacement() {
        for (p in Placement.entries) {
            val r = layout().layout(listOf(item("a", 60f, 300f)), W, top, bottom, emptyList(), 1000L, p, menu)
            val a = r["a"]
            assertNotNull(p.name, a)
            assertTrue(p.name, a!!.edge != Edge.LEFT)
            r.clearOf(menu, p.name)
        }
        // in Sides the right column takes it, and still no row
        assertEquals(Edge.RIGHT, layout().layout(listOf(item("a", 60f, 300f)), W, top, bottom, emptyList(), 1000L, Placement.SIDES, menu).getValue("a").edge)
    }

    @Test fun theRowsKeepClearOfAMenuThatReachesThem() {
        // a menu as tall as the area: a label in the top row at the left is moved along to the right of it
        val r = layout().layout(listOf(item("t", 30f, 110f), item("b", 30f, 490f)), W, top, bottom, emptyList(), 1000L, Placement.NEAREST_EDGE, menu)
        r.clearOf(menu, "rows")
        for ((_, x) in r) assertTrue(x.edge.isRow || x.edge == Edge.RIGHT)
    }

    @Test fun inACrowdNoLabelIsEverUnderTheMenuAndOneThatFindsNoRoomIsLeftOut() {
        val rnd = Random(11)
        for (p in Placement.entries) repeat(150) { scene ->
            val g = layout()
            val items = (0 until 2 + rnd.nextInt(14)).map { k ->
                item("s$k", rnd.nextFloat() * W, top - 40f + rnd.nextFloat() * (bottom - top + 80f), prio = if (k == 0) 0 else 1 + rnd.nextInt(2),
                    w = 60f + rnd.nextFloat() * 120f, h = 30f + rnd.nextFloat() * 40f)
            }
            // a few frames with the markers drifting, as when the view is turned
            for (f in 0 until 4) {
                val moved = items.map { item(it.id, it.x + f * 25f, it.y + f * 10f, it.priority, it.w, it.h) }
                val r = g.layout(moved, W, top, bottom, emptyList(), 1000L + f * 16, p, menu)
                r.clearOf(menu, "${p.name} scene $scene frame $f")
            }
        }
    }

    @Test fun aLabelLeftOutForTheMenuComesBackWhenItCloses() {
        val g = layout()
        // a full right column in Sides: the last mandatory label has no room and is left out while the menu is open
        val items = (0 until 9).map { item("r$it", 350f, 110f + it * 45f) } + item("left", 60f, 300f)
        val open = g.layout(items, W, top, bottom, emptyList(), 1000L, Placement.SIDES, menu)
        open.clearOf(menu, "open")
        val closed = g.layout(items, W, top, bottom, emptyList(), 1016L, Placement.SIDES, null)
        assertEquals(Edge.LEFT, closed.getValue("left").edge)
    }
}
