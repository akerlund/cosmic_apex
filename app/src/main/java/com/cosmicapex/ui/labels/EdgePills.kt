package com.cosmicapex.ui.labels

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.cosmicapex.ui.common.Colors
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

/**
 * Labels as pills (a colour dot, a name and a second line) along the screen edges, with a thin leader line to the marker: the same look and
 * the same placement ([GutterLayout]) as in the Sky view, for the views that do not have their own copy of
 * that code. Used by the Space view. Collect the labels of a frame with [add], then call [flush] once.
 *
 * Text is measured once per label and cached, and positions glide with the time constant of [flush]'s `animK`, so nothing jumps.
 */
class EdgePills(private val dp: Float) {
    private class Req(
        val id: String, val x: Float, val y: Float, val r: Float, val name: String, val line2: String, val color: Int,
        val selected: Boolean, val optional: Boolean, val tappable: Boolean,
    ) {
        fun same(o: Req) = id == o.id && x == o.x && y == o.y && r == o.r && name == o.name && line2 == o.line2 && color == o.color &&
            selected == o.selected && optional == o.optional && tappable == o.tappable
    }

    private class PillText(val name: String, val line2: String, val maxInner: Int, val nameL: StaticLayout, val subL: StaticLayout, val w: Float, val h: Float)

    private val queue = ArrayList<Req>()

    // The last real flush, as a picture. If the next frame asks for the same pills in the same places and none is gliding or fading, the picture is
    // replayed: no layout, no text, nothing to work out.
    private val pic = Picture()
    private var recorded = false
    private var lastW = 0; private var lastH = 0; private var lastTop = 0f; private var lastBottom = 0f
    private var lastPlacement: GutterLayout.Placement? = null
    private val lastQueue = ArrayList<Req>()
    private val rects = HitTargets()                // where the pills of the recorded picture are, kept with it
    private var deadlineMs = Long.MAX_VALUE         // when a hidden label has fitted long enough to come back: the picture is not valid after that

    private fun sameAsLast(): Boolean {
        if (queue.size != lastQueue.size) return false
        for (i in queue.indices) if (!queue[i].same(lastQueue[i])) return false
        return true
    }
    private val gutter = GutterLayout(gap = 4 * dp, margin = 8 * dp, hysteresis = 40 * dp)
    private val cache = HashMap<String, PillText>()
    private val top = HashMap<String, Float>()
    private val left = HashMap<String, Float>()
    private val alpha = HashMap<String, Float>()
    private val seen = HashSet<String>()

    /**
     * When the pills must be laid out again although nothing has changed (a hidden label's delay runs out), in the clock of [System.nanoTime] / 1,000,000;
     * [Long.MAX_VALUE] if there is no such time. A view that has gone idle asks for a frame then.
     */
    val nextDeadlineMs: Long get() = deadlineMs

    /** Where the labels may go (the settings panel's choice). */
    var placement = GutterLayout.Placement.SIDES_FIRST

    /** False: no labels at all (the settings panel's switch); the markers can still be touched. */
    var shown = true

    /** True while a pill is still gliding or fading in: the view should ask for another frame. */
    var animating = false
        private set

    private val padX = 8 * dp
    private val padY = 5 * dp
    private val dot = 11 * dp
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tpName = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL); isFakeBoldText = true }
    private val tpSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL) }

    /**
     * Queues a label for the marker at ([x], [y]) with radius [r]. [selected] labels win every conflict and are drawn on top; [optional] labels are
     * dropped when their column is full; a [tappable] label reports the rectangle it is drawn in, in [flush]'s hit targets, under [id].
     */
    fun add(id: String, x: Float, y: Float, r: Float, name: String, line2: String, color: Int, selected: Boolean = false, optional: Boolean = true, tappable: Boolean = false) {
        queue += Req(id, x, y, r, name, line2, color, selected, optional, tappable)
    }

    /** True if nothing has been queued this frame. */

    /**
     * Places and draws the queued labels between [areaTop] and [areaBottom]. The markers themselves are kept clear automatically. [hits] receives the rectangle of each tappable pill (see [HitTargets]).
     */
    fun flush(c: Canvas, width: Int, height: Int, areaTop: Float, areaBottom: Float, animK: Float, hits: HitTargets) {
        if (!shown) {
            // nothing is drawn, nothing waits, and a label that comes back when they are turned on again is simply there
            queue.clear(); recorded = false; animating = false; deadlineMs = Long.MAX_VALUE
            top.clear(); left.clear(); alpha.clear()
            return
        }
        val nowMs = System.nanoTime() / 1_000_000L
        val same = width == lastW && height == lastH && areaTop == lastTop && areaBottom == lastBottom && placement == lastPlacement && sameAsLast()
        if (PillCache.canReplay(recorded, animating, nowMs, deadlineMs, same)) {
            c.drawPicture(pic); hits.addAll(rects); queue.clear()
            return
        }
        seen.clear()
        animating = false
        val chrome = 2 * padX + dot
        val maxInner = (gutter.maxLabelWidth(width.toFloat(), max(width * MAX_FRACTION, 60 * dp + chrome)) - chrome).toInt().coerceAtLeast((24 * dp).toInt())
        val texts = HashMap<String, PillText>()
        val items = ArrayList<GutterLayout.Item>(queue.size)
        val forbidden = ArrayList<Box>(queue.size)
        for (q in queue) {
            val t = measure(q, maxInner)
            texts[q.id] = t
            items += GutterLayout.Item(q.id, q.x, q.y, q.r, t.w, t.h, if (q.selected) 0 else if (q.optional) 2 else 1)
            val k = q.r + 4 * dp
            forbidden += Box(q.x - k, q.y - k, q.x + k, q.y + k)
        }
        val placed = gutter.layout(items, width.toFloat(), areaTop, areaBottom, forbidden, nowMs, placement)
        // the selected label is drawn last, so that nothing covers it
        rects.clear()
        val rc = pic.beginRecording(width, height)
        for (q in queue.sortedBy { if (it.selected) 1 else 0 }) {
            val res = placed[q.id] ?: continue
            draw(rc, q, texts.getValue(q.id), res, animK)
        }
        pic.endRecording()
        c.drawPicture(pic)
        hits.addAll(rects)
        deadlineMs = gutter.nextDeadlineMs()
        lastW = width; lastH = height; lastTop = areaTop; lastBottom = areaBottom; lastPlacement = placement
        lastQueue.clear(); lastQueue.addAll(queue)
        recorded = true
        top.keys.retainAll(seen); left.keys.retainAll(seen); alpha.keys.retainAll(seen)
        cache.keys.retainAll(texts.keys)
        queue.clear()
    }

    private fun measure(q: Req, maxInner: Int): PillText {
        cache[q.id]?.takeIf { it.name == q.name && it.line2 == q.line2 && it.maxInner == maxInner }?.let { return it }
        tpName.textSize = 12.5f * dp; tpSub.textSize = 11f * dp
        fun build(text: String, paint: TextPaint) = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxInner)
            .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
        val nl = build(q.name, tpName)
        val sl = build(q.line2, tpSub)
        fun widest(l: StaticLayout): Float { var m = 0f; for (i in 0 until l.lineCount) m = max(m, l.getLineWidth(i)); return m }
        val w = 2 * padX + dot + max(widest(nl), widest(sl))
        val h = 2 * padY + nl.height + sl.height + 1 * dp
        return PillText(q.name, q.line2, maxInner, nl, sl, w, h).also { cache[q.id] = it }
    }

    private fun draw(c: Canvas, q: Req, t: PillText, res: GutterLayout.Result, animK: Float) {
        val id = q.id
        seen += id
        // glide to the target; the first time a pill appears it is simply there, and a change of side is a glide across the screen
        val tt = res.box.top; val tl = res.box.left
        val pt = top[id]; val pl = left[id]
        val ct = if (pt == null) tt else pt + (tt - pt) * animK
        val cl = if (pl == null) tl else pl + (tl - pl) * animK
        top[id] = if (abs(tt - ct) < 0.3f) tt else ct
        left[id] = if (abs(tl - cl) < 0.3f) tl else cl
        if (abs(tt - ct) >= 0.3f || abs(tl - cl) >= 0.3f) animating = true
        val cr = cl + t.w; val cb = ct + t.h
        val a = (alpha[id] ?: 0f).let { it + (1f - it) * max(animK, 0.15f) }.also { alpha[id] = it }
        if (a < 0.98f) animating = true
        val col = q.color or 0xFF000000.toInt()

        // the leader runs from inside the pill (which covers its start) to the edge of the marker
        val ax = q.x.coerceIn(cl + 10 * dp, cr - 10 * dp)
        val ay = q.y.coerceIn(ct + 10 * dp, cb - 10 * dp)
        val dx = q.x - ax; val dy = q.y - ay
        val len = hypot(dx, dy)
        if (len > q.r + 3 * dp) {
            val k = (len - q.r - 2 * dp) / len
            pLine.pathEffect = null; pLine.strokeWidth = (if (q.selected) 1.8f else 1.2f) * dp
            pLine.color = Colors.withAlpha(col, a * 0.6f)
            c.drawLine(ax, ay, ax + dx * k, ay + dy * k, pLine)
        }

        pFill.shader = null; pFill.colorFilter = null; pFill.color = Colors.withAlpha(0xD60A1026.toInt(), a)
        c.drawRoundRect(cl, ct, cr, cb, 11 * dp, 11 * dp, pFill)
        pLine.color = Colors.withAlpha(col, a * (if (q.selected) 0.9f else 0.37f)); pLine.strokeWidth = (if (q.selected) 1.8f else 1.3f) * dp
        c.drawRoundRect(cl, ct, cr, cb, 11 * dp, 11 * dp, pLine)

        val tx = cl + padX + dot
        val ty = ct + padY
        pFill.color = Colors.withAlpha(col, a)
        c.drawCircle(cl + padX + 3.5f * dp, ty + t.nameL.getLineBaseline(0) - 4.5f * dp, 3.5f * dp, pFill)
        tpName.color = Colors.withAlpha(0xFFF0F4FF.toInt(), a)
        c.save(); c.translate(tx, ty); t.nameL.draw(c); c.restore()
        tpSub.color = Colors.withAlpha(col, a)
        c.save(); c.translate(tx, ty + t.nameL.height + 1 * dp); t.subL.draw(c); c.restore()

        if (q.tappable) rects.addRect(cl, ct, cr, cb, id)   // the pill as drawn in this picture
    }

    companion object {
        /** A pill is at most this fraction of the screen's width. */
        const val MAX_FRACTION = 0.33f

        /** The time constant of the glide, 90 ms, as an `animK` for a frame of [dtSeconds]. */
        fun animK(dtSeconds: Double): Float = (1 - exp(-dtSeconds / 0.09)).toFloat()
    }
}
