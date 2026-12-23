package com.cosmicapex.ui.labels

/**
 * Labels along the edges of the screen, never in the middle: in two columns along the left and right edges and, if the [Placement] allows,
 * in rows along the top and bottom edges.
 *
 * In a column the labels are ordered by the marker's height and each sits level with its marker; labels that would overlap are spread apart as a
 * group, centred on where they want to be (the classic cluster merge), so a bunch of markers in the same direction becomes a tidy stack. A row is
 * the same along the other axis: ordered by the markers' x, each label over (or under) its marker. The columns keep the whole height; a row
 * label is pushed past the column labels in its way, so in a corner the column's label stays and the row's moves along, and a label of the
 * bottom row past those of the top row where the area is too short for both. A label never covers a marker or another forbidden rectangle (an
 * edge arrow): it is pushed past it.
 *
 * Which edge a label goes to is the [Placement]: the column on its marker's side ([Placement.SIDES]); that column first and the row nearer the
 * marker when the column is full ([Placement.SIDES_FIRST]); or the edge nearest the marker first and the next nearest when that one is full
 * ([Placement.NEAREST_EDGE]), except for a marker above or below the area (under an open panel), whose label is placed as with sides first. A label that has had to take a later choice goes back to a better one only after it has fitted there for
 * [SHOW_AFTER_MS], so it does not flap between the two.
 *
 * When there is no room, optional labels (landmarks) are dropped, lowest priority first, and come back only after they have fitted for
 * [SHOW_AFTER_MS]. Mandatory labels are never dropped. With rows allowed, they take an edge also where it means moving away from their markers
 * (past an edge arrow, say), and try the two edges left before overlapping anything; if they fit nowhere, they stay at their first choice and are moved to the nearest valid arrangement there, with the gaps closed if need be; only when
 * they cannot fit at all (more label than edge) do they overlap, spread evenly along it. A label changes side, row or nearest edge only when its marker has moved past the boundary by [hysteresis], so it does not flap.
 *
 * Because each edge is fixed and the order follows the markers, nothing jumps between slots: a label only follows its marker along its edge.
 * Pure Kotlin, unit tested.
 */
class GutterLayout(private val gap: Float, private val margin: Float, private val hysteresis: Float) {

    /** Where the labels may go: the choice in the settings panel. */
    enum class Placement { SIDES, SIDES_FIRST, NEAREST_EDGE }

    enum class Edge { LEFT, RIGHT, TOP, BOTTOM; val isRow get() = this == TOP || this == BOTTOM }

    /** [priority]: 0 = selected, 1 = always shown, 2 = optional. [x], [y], [r] describe the marker, [w], [h] the label. */
    class Item(val id: String, val x: Float, val y: Float, val r: Float, val w: Float, val h: Float, val priority: Int)

    class Result(val box: Box, val edge: Edge) {
        /** In the left column. */
        val left: Boolean get() = edge == Edge.LEFT
    }

    private class State {
        var left = true                 // the column on the marker's side, with hysteresis
        var top = true                  // the row nearer the marker, with hysteresis
        var nearest = Edge.LEFT         // the edge nearest the marker, with hysteresis
        var outside = false             // the marker is above or below the area (under an open panel, say), with hysteresis
        var edge: Edge? = null          // where the label was placed last time; null if it was not shown
        var fallback = false            // it was there because its first choice had no room
        var hidden = false              // an optional label that did not fit last time
        var fitSince = 0L               // since when a hidden optional label has fitted
        var backSince = 0L              // at its second choice: since when it has fitted at its first
    }

    private val states = HashMap<String, State>()

    fun layout(
        items: List<Item>, screenW: Float, top: Float, bottom: Float, forbidden: List<Box>, nowMs: Long, placement: Placement = Placement.SIDES,
    ): Map<String, Result> {
        val mid = screenW / 2
        val midY = (top + bottom) / 2
        val ids = HashSet<String>()
        for (it in items) {
            ids += it.id
            val st = states.getOrPut(it.id) {
                State().also { s ->
                    s.left = it.x < mid; s.top = it.y < midY; s.nearest = byDistance(it, screenW, top, bottom)[0]; s.outside = it.y < top || it.y > bottom
                }
            }
            if (!st.outside && (it.y < top - hysteresis || it.y > bottom + hysteresis)) st.outside = true
            else if (st.outside && it.y >= top && it.y <= bottom) st.outside = false
            if (st.left && it.x > mid + hysteresis) st.left = false
            else if (!st.left && it.x < mid - hysteresis) st.left = true
            if (st.top && it.y > midY + hysteresis) st.top = false
            else if (!st.top && it.y < midY - hysteresis) st.top = true
            val n = byDistance(it, screenW, top, bottom)[0]
            if (n != st.nearest && distance(it, n, screenW, top, bottom) < distance(it, st.nearest, screenW, top, bottom) - hysteresis) st.nearest = n
        }
        states.keys.retainAll(ids)

        val lines = Lines(screenW, top, bottom, forbidden)
        // the selected and mandatory labels claim their room first, then the optional ones in the order they came
        for (pass in 0..1) for (it in items) {
            if ((it.priority <= 1) != (pass == 0)) continue
            val st = states.getValue(it.id)
            if (it.priority <= 1) {
                // a selected or mandatory label is shown whatever the room: whatever it was waiting for as an optional label is over
                st.hidden = false; st.fitSince = 0L
            }
            val order = choices(it, st, placement, screenW, top, bottom)
            val first = order[0]
            var at = if (order.size == 1 && it.priority <= 1) first   // nowhere else to go: no need to ask
                else order.firstOrNull { e -> lines.fits(it, e, strict = it.priority > 1) }
            // back from a fallback to a better choice only after fitting there for a while, as long as it still fits where it is
            var waiting = false
            val was = st.edge?.let { order.indexOf(it) } ?: -1
            if (at != null && st.fallback && was > 0 && order.indexOf(at) < was) {
                if (st.backSince == 0L) st.backSince = nowMs
                if (nowMs - st.backSince < SHOW_AFTER_MS && lines.fits(it, order[was], strict = it.priority > 1)) { at = order[was]; waiting = true }
            }
            if (!waiting) st.backSince = 0L
            if (at == null) {
                if (it.priority <= 1) at = first   // kept at its first choice however full; the edge is then arranged as well as it can be
                else { st.hidden = true; st.fitSince = 0L; st.edge = null; continue }
            }
            if (st.hidden) {
                if (st.fitSince == 0L) st.fitSince = nowMs
                if (nowMs - st.fitSince < SHOW_AFTER_MS) { st.edge = null; continue }
            }
            st.hidden = false; st.fitSince = 0L
            lines.add(it, at); st.edge = at; st.fallback = at != first
        }
        return lines.results()
    }

    /**
     * The edges [it] may go to, best first. [Placement.SIDES]: the column on its marker's side only. The others: their first and second choice,
     * then, for a selected or mandatory label, the two edges left, nearest first, so that it overlaps others only when every edge is full.
     */
    private fun choices(it: Item, st: State, placement: Placement, screenW: Float, top: Float, bottom: Float): List<Edge> {
        val side = if (st.left) Edge.LEFT else Edge.RIGHT
        if (placement == Placement.SIDES) return listOf(side)
        val near = byDistance(it, screenW, top, bottom)
        // A marker above or below the area has the row on that side nearest, all of them do, and that row would fill up and take the
        // columns' corners: so its label goes to its side first, as with sides first.
        val sidesFirst = placement == Placement.SIDES_FIRST || st.outside
        val first = if (sidesFirst) side else st.nearest
        val second = if (sidesFirst) (if (st.top) Edge.TOP else Edge.BOTTOM) else near.first { e -> e != first }
        if (it.priority > 1) return listOf(first, second)
        val out = ArrayList<Edge>(4)
        out += first; out += second
        for (e in near) if (e != first && e != second) out += e
        return out
    }

    /** The four edges, nearest first, for the marker of [it] in the area from [top] to [bottom]. */
    private fun byDistance(it: Item, screenW: Float, top: Float, bottom: Float): List<Edge> =
        Edge.entries.sortedBy { e -> distance(it, e, screenW, top, bottom) }

    private fun distance(it: Item, e: Edge, screenW: Float, top: Float, bottom: Float): Float = when (e) {
        Edge.LEFT -> it.x
        Edge.RIGHT -> screenW - it.x
        Edge.TOP -> it.y - top
        Edge.BOTTOM -> bottom - it.y
    }

    /**
     * The labels placed so far on each edge, and their arrangement. A row is solved as a column with x and y swapped, so the same cluster merge,
     * obstacle sweeps and fallbacks serve both. The edges are laid out in the order of [Edge]: the columns depend only on the markers and the
     * obstacles; the top row also steers clear of the columns' labels, and the bottom row of those and the top row's, so nothing on one edge can
     * be pushed into another, also where the area is too short for a label against its top and one against its bottom (a phone on its side).
     */
    private inner class Lines(private val screenW: Float, private val top: Float, private val bottom: Float, private val forbidden: List<Box>) {
        private val members = HashMap<Edge, ArrayList<Item>>()

        fun add(it: Item, e: Edge) { members.getOrPut(e) { ArrayList() } += it }
        private fun removeLast(e: Edge) { members.getValue(e).let { it.removeAt(it.size - 1) } }

        /**
         * Whether [it] can go on [e] with the labels already there. [strict] (an optional label): only where they all want to be, as a column
         * has always asked; otherwise (a mandatory one) wherever they can be without overlapping, also if that is away from their markers. It
         * must also leave the edges laid out after [e] as they were: one that fitted must still fit, one that could be arranged must still be,
         * and the new label must not land on the labels of one that could not (a mandatory label forced there).
         */
        fun fits(it: Item, e: Edge, strict: Boolean): Boolean {
            val last = Edge.entries.lastOrNull { l -> l.ordinal > e.ordinal && l.isRow && members[l]?.isNotEmpty() == true }
            val before = last?.let { l -> arrange(l) }
            add(it, e)
            val now = arrange(last ?: e)
            val (sorted, col) = now[e.ordinal]!!
            var ok = if (strict) col.fits else col.valid
            if (ok && last != null) {
                val i = sorted.indexOfFirst { s -> s.id == it.id }
                val mine = screenBox(sorted[i], e, col.tops[i])
                for (l in Edge.entries) {
                    if (l.ordinal <= e.ordinal || l.ordinal > last.ordinal || !l.isRow) continue
                    val was = before!![l.ordinal]!!.second
                    val (lSorted, after) = now[l.ordinal]!!
                    if (lSorted.isEmpty()) continue
                    if (was.fits && !after.fits || was.valid && !after.valid) ok = false
                    else if (!was.valid) lSorted.forEachIndexed { j, s -> if (screenBox(s, l, after.tops[j]).intersects(mine)) ok = false }
                }
            }
            removeLast(e)
            return ok
        }

        /**
         * The labels of each edge up to [last], in the order of [Edge], and where they go: each row clears the labels of the edges before it.
         * The columns are solved only if a row needs them or [last] is one.
         */
        private fun arrange(last: Edge): Array<Pair<List<Item>, Column>?> {
            val out = arrayOfNulls<Pair<List<Item>, Column>>(Edge.entries.size)
            val earlier = ArrayList<Box>()
            for (e in Edge.entries) {
                if (e.ordinal > last.ordinal) break
                if (!last.isRow && e != last) continue                    // a column depends on nothing else
                val r = solve(e, earlier)
                out[e.ordinal] = r
                if (e != last) r.first.forEachIndexed { i, s -> earlier += screenBox(s, e, r.second.tops[i]) }
            }
            return out
        }

        /** A label of [e] ([s] as [solve] sorts it, with x and y swapped on a row) at [t] along the edge, on the screen. */
        private fun screenBox(s: Item, e: Edge, t: Float): Box = boxOf(s, e == Edge.LEFT || e == Edge.TOP, edgeAt(e), t).let { if (e.isRow) it.swapped() else it }

        private fun edgeAt(e: Edge) = when (e) { Edge.LEFT -> margin; Edge.RIGHT -> screenW - margin; Edge.TOP -> top; Edge.BOTTOM -> bottom }

        /** The labels of [e] in the order along it (a row's with x and y swapped), and where they go; a row also clears [earlier], on the screen. */
        private fun solve(e: Edge, earlier: List<Box>): Pair<List<Item>, Column> {
            val list = members[e]
            if (list.isNullOrEmpty()) return emptyList<Item>() to Column(FloatArray(0), true)
            return if (e.isRow) {
                val sorted = list.map { Item(it.id, it.y, it.x, it.r, it.h, it.w, it.priority) }.sortedBy { it.y }
                val obstacles = ArrayList<Box>(forbidden.size + earlier.size)
                for (f in forbidden) obstacles += f.swapped()
                for (b in earlier) obstacles += b.swapped()
                sorted to column(sorted, e == Edge.TOP, edgeAt(e), margin, screenW - margin, obstacles)
            } else {
                val sorted = list.sortedBy { it.y }
                sorted to column(sorted, e == Edge.LEFT, edgeAt(e), top, bottom, forbidden)
            }
        }

        fun results(): Map<String, Result> {
            val out = HashMap<String, Result>()
            val all = arrange(Edge.BOTTOM)
            for (e in Edge.entries) {
                val (sorted, col) = all[e.ordinal]!!
                sorted.forEachIndexed { i, it -> out[it.id] = Result(screenBox(it, e, col.tops[i]), e) }
            }
            return out
        }
    }

    private fun Box.swapped() = Box(top, left, bottom, right)

    /** [fits]: every label where it wants to be. [valid]: if not, moved along the edge to an arrangement with the normal gaps that covers nothing. */
    private class Column(val tops: FloatArray, val fits: Boolean, val valid: Boolean = fits)

    /** The column's label at [top]: against the edge at [edgeAt], on its far side if not [start] (the right column, or the bottom row). */
    private fun boxOf(it: Item, start: Boolean, edgeAt: Float, top: Float): Box {
        val x0 = if (start) edgeAt else edgeAt - it.w
        return Box(x0, top, x0 + it.w, top + it.h)
    }

    /**
     * Positions for labels already sorted by marker height, between [top] and [bottom] against the edge at [edgeAt] ([start] as in [boxOf]):
     * cluster merge, then a sweep past the forbidden rectangles.
     */
    private fun column(list: List<Item>, start: Boolean, edgeAt: Float, top: Float, bottom: Float, forbidden: List<Box>): Column {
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
            val t = clearBelow(list[i], start, edgeAt, maxOf(tops[i], prevBottom + gap), forbidden, gap)
            tops[i] = t
            prevBottom = t + list[i].h
        }
        if (prevBottom - bottom <= 0.5f) return Column(tops, true)

        // The column does not fit where the labels want to be. Mandatory labels are kept anyway, so find the nearest arrangement that is still
        // valid: first with the normal gap, then with the labels touching, and only if even that is impossible, a fan that overlaps evenly.
        val wanted = tops.copyOf()
        if (settle(list, tops, wanted, start, edgeAt, top, bottom, forbidden, gap)) return Column(tops, fits = false, valid = true)
        if (settle(list, tops, wanted, start, edgeAt, top, bottom, forbidden, 0f)) return Column(tops, false)
        fan(list, tops, top, bottom)
        return Column(tops, false)
    }

    /** The first top at or below [from] where [it] clears every forbidden rectangle in its column by [clearance]. Each rectangle can push at most once. */
    private fun clearBelow(it: Item, start: Boolean, edgeAt: Float, from: Float, forbidden: List<Box>, clearance: Float): Float {
        val x0 = if (start) edgeAt else edgeAt - it.w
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
    private fun clearAbove(it: Item, start: Boolean, edgeAt: Float, from: Float, forbidden: List<Box>, clearance: Float): Float {
        val x0 = if (start) edgeAt else edgeAt - it.w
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
        list: List<Item>, tops: FloatArray, wanted: FloatArray, start: Boolean, edgeAt: Float, top: Float, bottom: Float, forbidden: List<Box>, g: Float,
    ): Boolean {
        var limit = bottom
        for (i in list.indices.reversed()) {
            val it = list[i]
            val t = clearAbove(it, start, edgeAt, minOf(wanted[i], limit - it.h), forbidden, g)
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
     * When the next label that is waiting (to come back, or to go back to its first choice) has fitted for [SHOW_AFTER_MS], in the clock of
     * `nowMs`, or [Long.MAX_VALUE] if none is waiting. Until then the layout would only repeat itself, so a caller that replays a cached picture
     * must lay out again at this time.
     */
    fun nextDeadlineMs(): Long {
        var d = Long.MAX_VALUE
        for (st in states.values) {
            if (st.hidden && st.fitSince != 0L) d = minOf(d, st.fitSince + SHOW_AFTER_MS)
            if (st.backSince != 0L) d = minOf(d, st.backSince + SHOW_AFTER_MS)
        }
        return d
    }

    /**
     * The widest a label may be on a screen [screenW] wide, if [wanted] would be its width otherwise: never so wide that a label in each column
     * and the three margins do not fit side by side (N12: in a very narrow window the two columns were drawn over each other).
     */
    fun maxLabelWidth(screenW: Float, wanted: Float): Float = minOf(wanted, (screenW - 3 * margin) / 2)

    companion object {
        const val SHOW_AFTER_MS = 400L
    }
}
