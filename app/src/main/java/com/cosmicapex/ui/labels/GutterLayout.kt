package com.cosmicapex.ui.labels

/**
 * Labels in two columns along the left and right edges of the screen, never in the middle.
 *
 * A label goes to the side its marker is on. Within a column the labels are ordered by the marker's height and each sits level with its marker; labels
 * that would overlap are spread apart as a group, centred on where they want to be (the classic cluster merge), so a bunch of markers in the same
 * direction becomes a tidy stack. A label never covers a marker or another forbidden rectangle (an edge arrow): it is pushed past it. When a
 * column is full, optional labels (landmarks) are dropped, lowest priority first, and come back only after they have fitted for [SHOW_AFTER_MS].
 * Mandatory labels are never dropped: if they do not fit where their markers are, they are moved to the nearest valid arrangement, with the gaps
 * closed if need be; only when they cannot fit at all (more label height than column) do they overlap, spread evenly from the top to the bottom.
 * A label changes side only when its marker has crossed the middle by [hysteresis], so it does not flap between the sides.
 *
 * Because the horizontal position is fixed and the order follows the markers' heights, nothing jumps between slots: a label only follows its marker up and
 * down. Pure Kotlin, unit tested.
 */
class GutterLayout(private val gap: Float, private val margin: Float, private val hysteresis: Float) {

    /** [priority]: 0 = selected, 1 = always shown, 2 = optional. [x], [y], [r] describe the marker, [w], [h] the label. */
    class Item(val id: String, val x: Float, val y: Float, val r: Float, val w: Float, val h: Float, val priority: Int)

    class Result(val box: Box, val left: Boolean)

    private class State {
        var left = true
        var hidden = false      // an optional label that did not fit last time
        var fitSince = 0L       // since when a hidden optional label has fitted
    }

    private val states = HashMap<String, State>()

    fun layout(items: List<Item>, screenW: Float, top: Float, bottom: Float, forbidden: List<Box>, nowMs: Long): Map<String, Result> {
        val mid = screenW / 2
        val ids = HashSet<String>()
        for (it in items) {
            ids += it.id
            val st = states.getOrPut(it.id) { State().also { s -> s.left = it.x < mid } }
            if (st.left && it.x > mid + hysteresis) st.left = false
            else if (!st.left && it.x < mid - hysteresis) st.left = true
        }
        states.keys.retainAll(ids)

        val out = HashMap<String, Result>()
        for (leftSide in listOf(true, false)) {
            val side = items.filter { states.getValue(it.id).left == leftSide }
            val included = ArrayList<Item>()
            for (it in side) if (it.priority <= 1) {
                // a selected or mandatory label is shown whatever the room: whatever it was waiting for as an optional label is over
                val st = states.getValue(it.id)
                st.hidden = false; st.fitSince = 0L
                included += it
            }
            for (it in side.filter { it.priority >= 2 }) {
                val st = states.getValue(it.id)
                val trial = (included + it).sortedBy { a -> a.y }
                if (column(trial, leftSide, screenW, top, bottom, forbidden).fits) {
                    if (st.hidden) {
                        if (st.fitSince == 0L) st.fitSince = nowMs
                        if (nowMs - st.fitSince < SHOW_AFTER_MS) continue
                    }
                    st.hidden = false; st.fitSince = 0L
                    included += it
                } else { st.hidden = true; st.fitSince = 0L }
            }
            val sorted = included.sortedBy { it.y }
            val col = column(sorted, leftSide, screenW, top, bottom, forbidden)
            sorted.forEachIndexed { i, it -> out[it.id] = Result(boxOf(it, leftSide, screenW, col.tops[i]), leftSide) }
        }
        return out
    }

    private class Column(val tops: FloatArray, val fits: Boolean)

    private fun boxOf(it: Item, leftSide: Boolean, screenW: Float, top: Float): Box {
        val x0 = if (leftSide) margin else screenW - margin - it.w
        return Box(x0, top, x0 + it.w, top + it.h)
    }

    /** Positions for labels already sorted by marker height: cluster merge, then a sweep past the forbidden rectangles. */
    private fun column(list: List<Item>, leftSide: Boolean, screenW: Float, top: Float, bottom: Float, forbidden: List<Box>): Column {
        val n = list.size
        if (n == 0) return Column(FloatArray(0), true)
        val want = FloatArray(n) { list[it].y - list[it].h / 2 }

        class Cl(val first: Int, val last: Int, var top: Float, val height: Float)
        fun clamp(c: Cl) { c.top = c.top.coerceIn(top, maxOf(top, bottom + gap - c.height)) }

        val stack = ArrayList<Cl>()
        for (i in 0 until n) {
            var c = Cl(i, i, want[i], list[i].h + gap); clamp(c)
            while (stack.isNotEmpty() && stack.last().top + stack.last().height > c.top + 1e-3f) {
                val p = stack.removeAt(stack.size - 1)
                var sum = 0f; var off = 0f
                for (k in p.first..c.last) { sum += want[k] - off; off += list[k].h + gap }
                c = Cl(p.first, c.last, sum / (c.last - p.first + 1), p.height + c.height); clamp(c)
            }
            stack += c
        }
        val tops = FloatArray(n)
        for (c in stack) { var off = 0f; for (k in c.first..c.last) { tops[k] = c.top + off; off += list[k].h + gap } }

        // forward sweep: nothing above the previous label, and past any forbidden rectangle in the label's way
        var prevBottom = top - gap
        for (i in 0 until n) {
            val t = clearBelow(list[i], leftSide, screenW, maxOf(tops[i], prevBottom + gap), forbidden, gap)
            tops[i] = t
            prevBottom = t + list[i].h
        }
        if (prevBottom - bottom <= 0.5f) return Column(tops, true)

        // The column does not fit where the labels want to be. Mandatory labels are kept anyway, so find the nearest arrangement that is still
        // valid: first with the normal gap, then with the labels touching, and only if even that is impossible, a fan that overlaps evenly.
        val wanted = tops.copyOf()
        if (settle(list, tops, wanted, leftSide, screenW, top, bottom, forbidden, gap)) return Column(tops, false)
        if (settle(list, tops, wanted, leftSide, screenW, top, bottom, forbidden, 0f)) return Column(tops, false)
        fan(list, tops, top, bottom)
        return Column(tops, false)
    }

    /** The first top at or below [from] where [it] clears every forbidden rectangle in its column by [clearance]. Each rectangle can push at most once. */
    private fun clearBelow(it: Item, leftSide: Boolean, screenW: Float, from: Float, forbidden: List<Box>, clearance: Float): Float {
        val x0 = if (leftSide) margin else screenW - margin - it.w
        val x1 = x0 + it.w
        var t = from
        for (pass in 0..forbidden.size) {
            var moved = false
            for (f in forbidden) {
                if (f.left < x1 && f.right > x0 && t < f.bottom + clearance && t + it.h > f.top - clearance) { t = f.bottom + clearance; moved = true }
            }
            if (!moved) break
        }
        return t
    }

    /** The last top at or above [from] where [it] clears every forbidden rectangle in its column by [clearance]. */
    private fun clearAbove(it: Item, leftSide: Boolean, screenW: Float, from: Float, forbidden: List<Box>, clearance: Float): Float {
        val x0 = if (leftSide) margin else screenW - margin - it.w
        val x1 = x0 + it.w
        var t = from
        for (pass in 0..forbidden.size) {
            var moved = false
            for (f in forbidden) {
                if (f.left < x1 && f.right > x0 && t < f.bottom + clearance && t + it.h > f.top - clearance) { t = f.top - clearance - it.h; moved = true }
            }
            if (!moved) break
        }
        return t
    }

    /**
     * Backward sweep from the bottom: each label goes as low as the [wanted] top, the label below it and the bottom allow, then up past any
     * rectangle in the way. This finds a valid arrangement whenever one exists, because the latest valid top of each label can never be above
     * the earliest one, which a sweep from the top would find. Returns false (and leaves a useless [tops]) if the first label would end up above [top].
     */
    private fun settle(
        list: List<Item>, tops: FloatArray, wanted: FloatArray, leftSide: Boolean, screenW: Float, top: Float, bottom: Float, forbidden: List<Box>, g: Float,
    ): Boolean {
        var limit = bottom
        for (i in list.indices.reversed()) {
            val it = list[i]
            val t = clearAbove(it, leftSide, screenW, minOf(wanted[i], limit - it.h), forbidden, g)
            tops[i] = t
            limit = t - g
        }
        return tops[0] >= top - 1e-3f
    }

    /** No valid arrangement exists: spread the labels evenly from the top to the bottom of the column, in marker order, so each is still readable at its top edge. */
    private fun fan(list: List<Item>, tops: FloatArray, top: Float, bottom: Float) {
        var tallest = 0f
        for (it in list) tallest = maxOf(tallest, it.h)
        val pitch = if (list.size > 1) maxOf(0f, (bottom - top - tallest) / (list.size - 1)) else 0f
        for (i in list.indices) tops[i] = top + i * pitch
    }

    /**
     * When the next label that is waiting to come back has fitted for [SHOW_AFTER_MS], in the clock of `nowMs`, or [Long.MAX_VALUE] if none is
     * waiting. Until then the layout would only repeat itself, so a caller that replays a cached picture must lay out again at this time.
     */
    fun nextDeadlineMs(): Long {
        var d = Long.MAX_VALUE
        for (st in states.values) if (st.hidden && st.fitSince != 0L) d = minOf(d, st.fitSince + SHOW_AFTER_MS)
        return d
    }

    companion object {
        const val SHOW_AFTER_MS = 400L
    }
}
