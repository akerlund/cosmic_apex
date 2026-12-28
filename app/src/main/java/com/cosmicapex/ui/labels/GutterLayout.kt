package com.cosmicapex.ui.labels

/**
 * Labels along the edges of the screen, never in the middle: in two columns along the left and right edges and, if the [Placement] allows,
 * in rows along the top and bottom edges.
 *
 * In a column the labels are ordered by the marker's height and each sits level with its marker; labels that would overlap are spread apart as a
 * group, centred on where they want to be (the classic cluster merge), so a bunch of markers in the same direction becomes a tidy stack. A row is
 * the same along the other axis: ordered by the markers' x, each label over (or under) its marker. The edges are laid out in the order of
 * [Edge]: the columns keep the whole height; a row label is pushed past the column labels in its way, so in a corner the column's label stays and
 * the row's moves along, and a label of the bottom row past those of the top row where the area is too short for both. A label never covers a
 * marker or another forbidden rectangle (an edge arrow): it is pushed past it.
 *
 * Each edge is arranged as well as it can be, in four grades, best first: where a sweep along the edge puts the labels ([FITS]); moved back from
 * the far end with the normal gaps ([MOVED]); with the gaps closed ([TOUCHING]); and only when there is more label than edge, spread evenly and
 * overlapping ([OVERLAP]). A label goes to an edge only if no other edge gets a worse grade for it, so an optional label can never squeeze the
 * others together, nor can a mandatory one that has a choice.
 *
 * Which edge a label goes to is the [Placement]: the column on its marker's side ([Placement.SIDES]); that column first and the row nearer the
 * marker when the column is full ([Placement.SIDES_FIRST]); or the edge nearest the marker first and the next nearest when that one is full
 * ([Placement.NEAREST_EDGE]), except for a marker above or below the area (under an open panel), whose label is placed as with sides first. A
 * label changes side, row or the order of the nearest edges only when its marker has moved past the boundary by [hysteresis], so it does not
 * flap. A label that is shown goes to another edge for room only after that same edge has been its place for [SHOW_AFTER_MS], unless it
 * cannot stay where it is (a mandatory label would overlap something there; an optional one would need the gaps closed and still not fit,
 * or move another edge's labels): so it neither flaps back to a better choice nor away from one when its marker shakes.
 *
 * The selected label is placed first, then the other mandatory ones, then the optional ones (landmarks), each group in the order they came.
 * When there is no room, optional labels are dropped and come back only after they have fitted for [SHOW_AFTER_MS]. Mandatory labels are
 * never dropped: with rows allowed, they try every edge with the normal gaps, then every edge with the gaps closed, then every edge where only
 * the other edges' labels are moved along, and only then stay where they were (at their first choice, if new), overlapping there.
 *
 * Because each edge is fixed and the order follows the markers, nothing jumps between slots: a label only follows its marker along its edge.
 *
 * A [blocked] rectangle (the Sky view's side menu, along the left edge) is above all of that: while there is one, the left column is no
 * choice, [Placement.SIDES] uses the right column instead (and still no rows), the other placements keep the rows clear of it, and a label
 * that would still overlap it in the end (where an edge was too full and spread its labels) is left out of the results, selected or not, until
 * it has room again. So no label is ever drawn, or can be tapped, under the menu.
 * Pure Kotlin, unit tested. A layout allocates only the results and, for a label seen for the first time, its state.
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
        var left = true                         // the column on the marker's side, with hysteresis
        var top = true                          // the row nearer the marker, with hysteresis
        var outside = false                     // the marker is above or below the area (under an open panel, say), with hysteresis
        val rank = Edge.entries.toTypedArray()  // the four edges, nearest the marker first, with hysteresis (see [rerank])
        var edge: Edge? = null                  // where the label was placed last time; null if it was not shown
        var hidden = false                      // an optional label that did not fit last time
        var fitSince = 0L                       // since when a hidden optional label has fitted
        var moveTo: Edge? = null                // a shown label: the other edge it has been due to go to since [moveSince]
        var moveSince = 0L
        var choices = -1                        // its choices last time, as a number (see [place])
        var frame = 0                           // the last layout that had this label
    }

    private val states = HashMap<String, State>()
    private var frame = 0
    private val dist = FloatArray(4)            // the marker's distance to each edge, by ordinal
    private val order = arrayOfNulls<Edge>(4)   // a label's choices, best first (see [choices])
    private val lines = Lines()
    private var blocked: Box? = null            // see [layout]

    /** Forgets every label's history, so the next layout is that of labels seen for the first time (when the labels are switched off). */
    fun reset() = states.clear()

    fun layout(
        items: List<Item>, screenW: Float, top: Float, bottom: Float, forbidden: List<Box>, nowMs: Long, placement: Placement = Placement.SIDES,
        blocked: Box? = null,
    ): Map<String, Result> {
        this.blocked = blocked
        val mid = screenW / 2
        val midY = (top + bottom) / 2
        frame++
        for (i in items.indices) {
            val it = items[i]
            distances(it, screenW, top, bottom)
            val st = states[it.id] ?: State().also { s ->
                s.left = it.x < mid; s.top = it.y < midY; s.outside = it.y < top || it.y > bottom
                s.rank.sortBy { e -> dist[e.ordinal] }
                states[it.id] = s
            }
            st.frame = frame
            if (!st.outside && (it.y < top - hysteresis || it.y > bottom + hysteresis)) st.outside = true
            else if (st.outside && it.y >= top && it.y <= bottom) st.outside = false
            if (st.left && it.x > mid + hysteresis) st.left = false
            else if (!st.left && it.x < mid - hysteresis) st.left = true
            if (st.top && it.y > midY + hysteresis) st.top = false
            else if (!st.top && it.y < midY - hysteresis) st.top = true
            rerank(st.rank)
        }
        val old = states.values.iterator()
        while (old.hasNext()) if (old.next().frame != frame) old.remove()

        lines.begin(screenW, top, bottom, forbidden, blocked)
        // the selected label claims its room first, then the other mandatory ones, then the optional ones, each in the order they came
        for (pass in 0..2) for (i in items.indices) {
            val it = items[i]
            if (it.priority.coerceIn(0, 2) == pass) place(it, states.getValue(it.id), placement, nowMs)
        }
        return lines.results()
    }

    private fun place(it: Item, st: State, placement: Placement, nowMs: Long) {
        val mandatory = it.priority <= 1
        // a selected or mandatory label is shown whatever the room: whatever it was waiting for as an optional label is over
        if (mandatory) { st.hidden = false; st.fitSince = 0L }
        val n = choices(it, st, placement)
        val was = indexOf(st.edge, n)
        var choiceKey = n
        for (i in 0 until n) choiceKey = 4 * choiceKey + order[i]!!.ordinal
        val sameChoices = choiceKey == st.choices   // as last time: a move now would be for room, not because the marker has moved on
        st.choices = choiceKey
        // the first choice at the best grade; a mandatory label with nowhere else to go needs no asking
        var k = 0
        var grade = CLEAN
        if (n > 1 || !mandatory) {
            grade = FORCED + 1
            for (i in 0 until n) {
                val g = lines.grade(it, order[i]!!, mandatory)
                if (g < grade) { grade = g; k = i; if (g == CLEAN) break }
            }
            if (!mandatory && grade != CLEAN) k = -1   // an optional label goes only where it fits as it is
            // it fits nowhere: where it was (or at its first choice, if it is new), arranged there as well as it can be, rather than flap
            // between edges that are all too full
            else if (grade == FORCED) k = maxOf(was, 0)
        }
        // A label that is shown goes to another edge for room only after that edge has been its place for a while, as long as it can stay
        // where it is: a mandatory one without overlapping anything, an optional one without moving the labels of the other edges. So a marker
        // that shakes by a pixel at the end of a full edge does not make its label flap between two edges. (A change of side, row or nearest
        // edge has had its hysteresis already.)
        var waiting = false
        if (k >= 0 && was >= 0 && was != k && grade < FORCED && sameChoices) {
            if (st.moveTo != order[k]) { st.moveTo = order[k]; st.moveSince = nowMs }
            if (nowMs - st.moveSince < SHOW_AFTER_MS && lines.grade(it, order[was]!!, true) <= (if (mandatory) SQUEEZED else CLOSED)) {
                k = was; waiting = true
            }
        }
        if (!waiting) { st.moveTo = null; st.moveSince = 0L }
        if (k < 0) { st.hidden = true; st.fitSince = 0L; st.edge = null; return }
        if (st.hidden) {
            if (st.fitSince == 0L) st.fitSince = nowMs
            if (nowMs - st.fitSince < SHOW_AFTER_MS) { st.edge = null; return }
        }
        st.hidden = false; st.fitSince = 0L
        val at = order[k]!!
        lines.add(it, at); st.edge = at
    }

    private fun indexOf(e: Edge?, n: Int): Int {
        for (i in 0 until n) if (order[i] == e) return i
        return -1
    }

    /**
     * Fills [order] with the edges [it] may go to, best first, and returns how many. [Placement.SIDES]: the column on its marker's side only.
     * The others: their first and second choice, then, for a selected or mandatory label, the two edges left, nearest first.
     */
    private fun choices(it: Item, st: State, placement: Placement): Int {
        val n = choicesIgnoringBlock(it, st, placement)
        if (blocked == null) return n
        if (placement == Placement.SIDES) { order[0] = Edge.RIGHT; return 1 }    // the menu is in the left column: the other side, still no rows
        var k = 0
        for (i in 0 until n) if (order[i] != Edge.LEFT) order[k++] = order[i]
        return k
    }

    private fun choicesIgnoringBlock(it: Item, st: State, placement: Placement): Int {
        val side = if (st.left) Edge.LEFT else Edge.RIGHT
        if (placement == Placement.SIDES) { order[0] = side; return 1 }
        // A marker above or below the area has the row on that side nearest, all of them do, and that row would fill up and take the
        // columns' corners: so its label goes to its side first, as with sides first.
        val sidesFirst = placement == Placement.SIDES_FIRST || st.outside
        val first = if (sidesFirst) side else st.rank[0]
        val second = if (sidesFirst) (if (st.top) Edge.TOP else Edge.BOTTOM) else st.rank[1]
        order[0] = first; order[1] = second
        if (it.priority > 1) return 2
        var n = 2
        for (e in st.rank) if (e != first && e != second) order[n++] = e
        return n
    }

    private fun distances(it: Item, screenW: Float, top: Float, bottom: Float) {
        dist[Edge.LEFT.ordinal] = it.x
        dist[Edge.RIGHT.ordinal] = screenW - it.x
        dist[Edge.TOP.ordinal] = it.y - top
        dist[Edge.BOTTOM.ordinal] = bottom - it.y
    }

    /**
     * Keeps [rank] in the order of [dist] within [hysteresis]: from the first place on, the nearest of the edges after a place takes it only when
     * it is nearer than the edge there by more than that. So the nearest edge is kept as long as no other is clearly nearer, and so is the second:
     * with the first one full, a marker halfway between the side columns keeps its label on one side.
     */
    private fun rerank(rank: Array<Edge>) {
        for (i in 0 until rank.size - 1) {
            var best = i
            for (j in i + 1 until rank.size) if (dist[rank[j].ordinal] < dist[rank[best].ordinal]) best = j
            if (best != i && dist[rank[best].ordinal] < dist[rank[i].ordinal] - hysteresis) {
                val e = rank[best]
                for (k in best downTo i + 1) rank[k] = rank[k - 1]
                rank[i] = e
            }
        }
    }

    /**
     * The labels placed so far on each edge and their arrangement, kept from one label to the next: a label is tried on an edge ([grade]) by
     * arranging that edge and the rows after it again with the label added, and kept there ([add]) by taking over that trial.
     */
    private inner class Lines {
        private var screenW = 0f
        private var top = 0f
        private var bottom = 0f
        private val members = Array(4) { ArrayList<Item>() }   // each edge's labels, in the order along it
        private val fit = IntArray(4)                           // each edge's grade, and its labels' positions along it
        private val tops = Array(4) { FloatArray(16) }
        private val trialFit = IntArray(4)                      // the same for the last trial, for the edges it changed
        private val trialTops = Array(4) { FloatArray(16) }
        private val tried = BooleanArray(4)
        private var trialItem: Item? = null
        private var trialEdge: Edge? = null
        private var trialAt = 0
        private val columnObstacles = Obstacles()               // the forbidden rectangles, and for a row, with x and y swapped
        private val rowObstacles = Obstacles()                  // and followed by the labels of the edges before it
        private var forbiddenCount = 0
        private val mine = FloatArray(4)
        private val other = FloatArray(4)

        fun begin(screenW: Float, top: Float, bottom: Float, forbidden: List<Box>, blocked: Box?) {
            this.screenW = screenW; this.top = top; this.bottom = bottom
            for (m in members) m.clear()
            fit.fill(FITS)
            columnObstacles.clear(); rowObstacles.clear()
            for (i in forbidden.indices) {
                val f = forbidden[i]
                columnObstacles.add(f.left, f.top, f.right, f.bottom)
                rowObstacles.add(f.top, f.left, f.bottom, f.right)
            }
            if (blocked != null) {
                columnObstacles.add(blocked.left, blocked.top, blocked.right, blocked.bottom)
                rowObstacles.add(blocked.top, blocked.left, blocked.bottom, blocked.right)
            }
            forbiddenCount = rowObstacles.n
            trialItem = null
        }

        /**
         * How well [it] would go on [e], one of [CLEAN] … [FORCED]: its own edge at most [MOVED] (an optional label: [FITS]) and no other edge
         * worse; at most [TOUCHING] and no other edge worse; at most [TOUCHING] and no other edge made to overlap; or none of these. In every
         * grade but the last, the label must also not land on the labels of a row that overlaps already (a mandatory label forced there).
         */
        fun grade(it: Item, e: Edge, mandatory: Boolean): Int {
            trial(it, e)
            val q = trialFit[e.ordinal]
            var worse = false
            var overlapped = false
            var lands = false
            for (l in 0 until 4) {
                if (!tried[l] || l == e.ordinal) continue
                if (trialFit[l] > fit[l]) { worse = true; if (trialFit[l] == OVERLAP) overlapped = true }
                else if (trialFit[l] == OVERLAP && covers(l, it, e)) lands = true
            }
            if (!mandatory) return if (q == FITS && !worse && !lands) CLEAN else FORCED
            return when {
                lands -> FORCED
                q <= MOVED && !worse -> CLEAN
                q <= TOUCHING && !worse -> CLOSED
                q <= TOUCHING && !overlapped -> SQUEEZED
                else -> FORCED
            }
        }

        /** Keeps [it] on [e]: the trial of it there, made again if another came since. */
        fun add(it: Item, e: Edge) {
            if (trialItem !== it || trialEdge != e) trial(it, e)
            members[e.ordinal].add(trialAt, it)
            for (l in 0 until 4) if (tried[l]) {
                fit[l] = trialFit[l]
                val t = tops[l]; tops[l] = trialTops[l]; trialTops[l] = t
            }
            trialItem = null
        }

        fun results(): Map<String, Result> {
            val out = HashMap<String, Result>()
            val b = blocked
            for (l in 0 until 4) {
                val e = EDGES[l]
                val m = members[l]
                for (i in m.indices) {
                    box(m[i], e, tops[l][i], mine)
                    if (b != null && mine[0] < b.right && b.left < mine[2] && mine[1] < b.bottom && b.top < mine[3]) continue   // under the menu
                    out[m[i].id] = Result(Box(mine[0], mine[1], mine[2], mine[3]), e)
                }
            }
            return out
        }

        /** Arranges [e] with [it] added, and the rows after it that have labels, into the trial; the edges themselves stay as they were. */
        private fun trial(it: Item, e: Edge) {
            val m = members[e.ordinal]
            val swap = e.isRow
            val a = along(it, swap)
            var at = m.size
            while (at > 0 && along(m[at - 1], swap) > a) at--   // after those level with it: in the order they came
            m.add(at, it)
            tried.fill(false)
            solve(e); tried[e.ordinal] = true
            for (l in e.ordinal + 1 until 4) if (EDGES[l].isRow && members[l].isNotEmpty()) { solve(EDGES[l]); tried[l] = true }
            m.removeAt(at)
            trialItem = it; trialEdge = e; trialAt = at
        }

        /** Arranges [e] into the trial; a row clears the labels of the edges before it, as the trial has them where it changed them. */
        private fun solve(e: Edge) {
            val l = e.ordinal
            val m = members[l]
            if (trialTops[l].size < m.size) trialTops[l] = FloatArray(2 * m.size)
            val obstacles = if (e.isRow) rowObstacles else columnObstacles
            if (e.isRow) {
                rowObstacles.n = forbiddenCount
                for (j in 0 until l) {
                    val ts = if (tried[j]) trialTops[j] else tops[j]
                    val mj = members[j]
                    for (i in mj.indices) {
                        box(mj[i], EDGES[j], ts[i], other)
                        rowObstacles.add(other[1], other[0], other[3], other[2])
                    }
                }
            }
            val lo = if (e.isRow) margin else top
            val hi = if (e.isRow) screenW - margin else bottom
            trialFit[l] = column(m, e.isRow, e == Edge.LEFT || e == Edge.TOP, edgeAt(e), lo, hi, obstacles, trialTops[l])
        }

        /** Whether a label of the trial's edge [l] covers [it] where the trial put it on [e]. */
        private fun covers(l: Int, it: Item, e: Edge): Boolean {
            box(it, e, trialTops[e.ordinal][trialAt], mine)
            val m = members[l]
            for (i in m.indices) {
                box(m[i], EDGES[l], trialTops[l][i], other)
                if (mine[0] < other[2] && other[0] < mine[2] && mine[1] < other[3] && other[1] < mine[3]) return true
            }
            return false
        }

        private fun edgeAt(e: Edge) = when (e) { Edge.LEFT -> margin; Edge.RIGHT -> screenW - margin; Edge.TOP -> top; Edge.BOTTOM -> bottom }

        /** The label [it] on [e] at [t] along it, on the screen, as left, top, right, bottom into [out]. */
        private fun box(it: Item, e: Edge, t: Float, out: FloatArray) {
            when (e) {
                Edge.LEFT -> { out[0] = margin; out[1] = t; out[2] = margin + it.w; out[3] = t + it.h }
                Edge.RIGHT -> { out[0] = screenW - margin - it.w; out[1] = t; out[2] = screenW - margin; out[3] = t + it.h }
                Edge.TOP -> { out[0] = t; out[1] = top; out[2] = t + it.w; out[3] = top + it.h }
                Edge.BOTTOM -> { out[0] = t; out[1] = bottom - it.h; out[2] = t + it.w; out[3] = bottom }
            }
        }
    }

    /** Rectangles as left, top, right and bottom in one array that grows as needed, so that a layout allocates nothing for them. */
    private class Obstacles {
        var a = FloatArray(64)
        var n = 0
        fun clear() { n = 0 }
        fun add(left: Float, top: Float, right: Float, bottom: Float) {
            if (4 * n + 4 > a.size) a = a.copyOf(2 * a.size)
            val o = 4 * n
            a[o] = left; a[o + 1] = top; a[o + 2] = right; a[o + 3] = bottom
            n++
        }
    }

    // A row is arranged as a column with x and y swapped: along the edge is the marker's x and the label's width.
    private fun along(it: Item, swap: Boolean) = if (swap) it.x else it.y
    private fun length(it: Item, swap: Boolean) = if (swap) it.w else it.h
    private fun depth(it: Item, swap: Boolean) = if (swap) it.h else it.w

    // scratch for [column]: the clusters of the merge, and the tops after the first sweep
    private var clusterFirst = IntArray(16)
    private var clusterTop = FloatArray(16)
    private var clusterLength = FloatArray(16)
    private var wanted = FloatArray(16)

    /**
     * Positions along the edge into [tops] for labels sorted by their markers, between [top] and [bottom] against the edge at [edgeAt] (on its
     * far side if not [start]: the right column, or the bottom row): cluster merge, then a sweep past the [obstacles]. Returns the grade, [FITS]
     * … [OVERLAP].
     */
    private fun column(
        list: List<Item>, swap: Boolean, start: Boolean, edgeAt: Float, top: Float, bottom: Float, obstacles: Obstacles, tops: FloatArray,
    ): Int {
        val n = list.size
        if (n == 0) return FITS
        if (clusterFirst.size < n) {
            clusterFirst = IntArray(2 * n); clusterTop = FloatArray(2 * n); clusterLength = FloatArray(2 * n); wanted = FloatArray(2 * n)
        }
        var m = 0   // clusters on the stack: the first label of each, its top and its length with the gaps
        for (i in 0 until n) {
            var first = i
            var len = length(list[i], swap) + gap
            var t = clampTop(want(list[i], swap), len, top, bottom)
            while (m > 0 && clusterTop[m - 1] + clusterLength[m - 1] > t + 1e-3f) {
                m--
                first = clusterFirst[m]
                len += clusterLength[m]
                var sum = 0f; var off = 0f
                for (k in first..i) { sum += want(list[k], swap) - off; off += length(list[k], swap) + gap }
                t = clampTop(sum / (i - first + 1), len, top, bottom)
            }
            clusterFirst[m] = first; clusterTop[m] = t; clusterLength[m] = len; m++
        }
        for (c in 0 until m) {
            val last = if (c + 1 < m) clusterFirst[c + 1] - 1 else n - 1
            var off = 0f
            for (k in clusterFirst[c]..last) { tops[k] = clusterTop[c] + off; off += length(list[k], swap) + gap }
        }

        // forward sweep: nothing above the previous label, and past any obstacle in the label's way
        var prevBottom = top - gap
        for (i in 0 until n) {
            val t = clearBelow(list[i], swap, start, edgeAt, maxOf(tops[i], prevBottom + gap), obstacles, gap)
            tops[i] = t
            prevBottom = t + length(list[i], swap)
        }
        if (prevBottom - bottom <= 0.5f) return FITS

        // The edge does not fit where the labels want to be. Find the nearest arrangement that is still valid: first with the normal gap, then
        // with the labels touching, and only if even that is impossible, a fan that overlaps evenly.
        for (i in 0 until n) wanted[i] = tops[i]
        if (settle(list, swap, tops, start, edgeAt, top, bottom, obstacles, gap)) return MOVED
        if (settle(list, swap, tops, start, edgeAt, top, bottom, obstacles, 0f)) return TOUCHING
        fan(list, swap, tops, top, bottom)
        return OVERLAP
    }

    private fun want(it: Item, swap: Boolean) = along(it, swap) - length(it, swap) / 2
    private fun clampTop(t: Float, length: Float, top: Float, bottom: Float) = t.coerceIn(top, maxOf(top, bottom + gap - length))

    /** The first top at or below [from] where [it] clears every obstacle in its column by [clearance]. Each obstacle can push at most once. */
    private fun clearBelow(it: Item, swap: Boolean, start: Boolean, edgeAt: Float, from: Float, obstacles: Obstacles, clearance: Float): Float {
        val d = depth(it, swap)
        val h = length(it, swap)
        val x0 = if (start) edgeAt else edgeAt - d
        val x1 = x0 + d
        val a = obstacles.a
        var t = from
        for (pass in 0..obstacles.n) {
            var moved = false
            for (k in 0 until obstacles.n) {
                val o = 4 * k
                if (a[o] < x1 && a[o + 2] > x0 && t < a[o + 3] + clearance && t + h > a[o + 1] - clearance) { t = a[o + 3] + clearance; moved = true }
            }
            if (!moved) break
        }
        return t
    }

    /** The last top at or above [from] where [it] clears every obstacle in its column by [clearance]. */
    private fun clearAbove(it: Item, swap: Boolean, start: Boolean, edgeAt: Float, from: Float, obstacles: Obstacles, clearance: Float): Float {
        val d = depth(it, swap)
        val h = length(it, swap)
        val x0 = if (start) edgeAt else edgeAt - d
        val x1 = x0 + d
        val a = obstacles.a
        var t = from
        for (pass in 0..obstacles.n) {
            var moved = false
            for (k in 0 until obstacles.n) {
                val o = 4 * k
                if (a[o] < x1 && a[o + 2] > x0 && t < a[o + 3] + clearance && t + h > a[o + 1] - clearance) { t = a[o + 1] - clearance - h; moved = true }
            }
            if (!moved) break
        }
        return t
    }

    /**
     * Backward sweep from the bottom: each label goes as low as its top after the first sweep ([wanted]), the label below it and the bottom
     * allow, then up past any obstacle in the way, keeping [g] from its neighbour and the obstacles. This finds a valid arrangement whenever one
     * exists, because the latest valid top of each label can never be above the earliest one, which the first sweep found. Returns false (and
     * leaves useless [tops]) if the first label would end up above [top].
     */
    private fun settle(
        list: List<Item>, swap: Boolean, tops: FloatArray, start: Boolean, edgeAt: Float, top: Float, bottom: Float, obstacles: Obstacles, g: Float,
    ): Boolean {
        var limit = bottom
        for (i in list.size - 1 downTo 0) {
            val it = list[i]
            val t = clearAbove(it, swap, start, edgeAt, minOf(wanted[i], limit - length(it, swap)), obstacles, g)
            tops[i] = t
            limit = t - g
        }
        return tops[0] >= top - 1e-3f
    }

    /** No valid arrangement exists: spread the labels evenly from the top to the bottom of the edge, in marker order, so each is still readable at its top edge. */
    private fun fan(list: List<Item>, swap: Boolean, tops: FloatArray, top: Float, bottom: Float) {
        var longest = 0f
        for (i in list.indices) longest = maxOf(longest, length(list[i], swap))
        val pitch = if (list.size > 1) maxOf(0f, (bottom - top - longest) / (list.size - 1)) else 0f
        for (i in list.indices) tops[i] = top + i * pitch
    }

    /**
     * When the next label that is waiting (to come back, or to go to another edge) has waited for [SHOW_AFTER_MS], in the clock of
     * `nowMs`, or [Long.MAX_VALUE] if none is waiting. Until then the layout would only repeat itself, so a caller that replays a cached picture
     * must lay out again at this time.
     */
    fun nextDeadlineMs(): Long {
        var d = Long.MAX_VALUE
        for (st in states.values) {
            if (st.hidden && st.fitSince != 0L) d = minOf(d, st.fitSince + SHOW_AFTER_MS)
            if (st.moveSince != 0L) d = minOf(d, st.moveSince + SHOW_AFTER_MS)
        }
        return d
    }

    /**
     * The widest a label may be on a screen [screenW] wide, if [wanted] would be its width otherwise: never so wide that a label in each column
     * and the three margins do not fit side by side (N12: in a very narrow window the two columns were drawn over each other).
     */
    fun maxLabelWidth(screenW: Float, wanted: Float): Float = minOf(wanted, (screenW - 3 * margin) / 2)

    /**
     * The widest the text of a label may be on a screen [screenW] wide, if [wanted] would be the label's width otherwise and [chrome] is the
     * rest of it (padding, dot): what [maxLabelWidth] leaves, or null if that is less than [minText]. A window that narrow (about 126 dp for
     * the views' pills) has no room for two readable columns side by side and shows no labels: the text used to keep a floor there, and the
     * columns were drawn over each other again.
     */
    fun textWidth(screenW: Float, wanted: Float, chrome: Float, minText: Float): Float? = (maxLabelWidth(screenW, wanted) - chrome).takeIf { it >= minText }

    companion object {
        const val SHOW_AFTER_MS = 400L

        private val EDGES = Edge.entries.toTypedArray()

        // The grades of an edge's arrangement, best first (see [column]).
        private const val FITS = 0
        private const val MOVED = 1
        private const val TOUCHING = 2
        private const val OVERLAP = 3

        // The grades of a label on an edge, best first (see [Lines.grade]).
        private const val CLEAN = 0
        private const val CLOSED = 1
        private const val SQUEEZED = 2
        private const val FORCED = 3
    }
}
