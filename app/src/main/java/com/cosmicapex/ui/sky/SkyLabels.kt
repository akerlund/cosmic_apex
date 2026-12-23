package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.cosmicapex.ui.common.Colors
import com.cosmicapex.ui.labels.Box
import com.cosmicapex.ui.labels.HitTargets
import com.cosmicapex.ui.labels.GutterLayout
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * The labels of the Sky view: pills (a colour dot, a name and a second line) along the screen edges, each with a leader line to its marker. The layers [queue] their labels while they draw the markers, and [flush] places and draws them all at the end of the frame,
 * so that a label can be pushed past every marker and edge arrow. The placement itself is [GutterLayout] (pure maths, unit tested); this class
 * measures the text once per label, glides the pills to their places and draws them.
 */
class SkyLabels(private val dp: Float, private val paints: SkyPaints) {

    // Labels are collected while drawing and placed afterwards (see [flush]).
    private class LabelReq(
        val id: String, val p: FloatArray, val r: Float, val name: String, val line2: String,
        val color: Int, val sel: Boolean, val tappable: Boolean, val optional: Boolean,
    )
    private val labelQueue = ArrayList<LabelReq>()
    private val seenLabels = HashSet<String>()
    private val labelAlpha = HashMap<String, Float>()

    // Edge labels (see GutterLayout): pill text is measured once per label and cached, positions glide in both directions
    private val gutter = GutterLayout(gap = 4 * dp, margin = 8 * dp, hysteresis = 40 * dp)
    private val PILL_PAD_X = 8 * dp
    private val PILL_PAD_Y = 5 * dp
    private val PILL_DOT = 11 * dp
    private val PILL_MAX_FRACTION = 0.33f
    private class PillText(
        val name: String, val line2: String, val maxInner: Int, val nameL: StaticLayout, val subL: StaticLayout, val w: Float, val h: Float,
    )
    private val pillCache = HashMap<String, PillText>()
    private val labelTop = HashMap<String, Float>()
    private val labelLeft = HashMap<String, Float>()
    private val tpPillName = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL); isFakeBoldText = true }
    private val tpPillSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL) }

    /** Where the labels may go (the settings panel's choice). */
    var placement = GutterLayout.Placement.SIDES_FIRST

    /** False: no labels at all (the settings panel's switch); the markers can still be touched. */
    var shown = true

    /**
     * The info box for the object in the crosshair as it was drawn last, or null: it covers the full width at the top or the bottom, so the
     * labels end before it rather than slide under it. It is drawn after the labels, so this is the last frame's box.
     */
    var keepOut: Box? = null

    fun clearQueue() = labelQueue.clear()

    /**
     * Label as a pill (rounded box with a colour dot, the name and a second line) with a thin leader line to the marker.
     * Labels never overlap each other, but the leader lines may cross. They are queued while the markers are drawn and placed in [flush].
     * Optional labels (landmarks) are hidden rather than stacked far from their marker when there is no room.
     */
    fun queue(
        p: FloatArray, r: Float, id: String, name: String, line2: String, color: Int, sel: Boolean, tappable: Boolean, optional: Boolean = false,
    ) {
        labelQueue += LabelReq(id, p, r, name, line2, color, sel, tappable, optional)
    }

    /** The pill's text, measured once and kept until the text or the allowed width changes. */
    private fun pillText(q: LabelReq, maxInner: Int): PillText {
        pillCache[q.id]?.takeIf { it.name == q.name && it.line2 == q.line2 && it.maxInner == maxInner }?.let { return it }
        tpPillName.textSize = 12.5f * dp; tpPillSub.textSize = 11f * dp
        fun build(text: String, paint: TextPaint) = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxInner)
            .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
        val nl = build(q.name, tpPillName)
        val sl = build(q.line2, tpPillSub)
        fun widest(l: StaticLayout): Float { var m = 0f; for (i in 0 until l.lineCount) m = max(m, l.getLineWidth(i)); return m }
        val w = 2 * PILL_PAD_X + PILL_DOT + max(widest(nl), widest(sl))
        val h = 2 * PILL_PAD_Y + nl.height + sl.height + 1 * dp
        return PillText(q.name, q.line2, maxInner, nl, sl, w, h).also { pillCache[q.id] = it }
    }

    /**
     * Labels along the screen edges, never in the middle. [GutterLayout] decides the edge, the order and the position along it, as [placement]
     * says; the markers and the edge arrows are obstacles that a pill is pushed past. A leader line joins each pill to its marker.
     */
    fun flush(
        c: Canvas, width: Int, height: Int, safeTop: Float, safeBottom: Float, obstacles: List<Box>, animK: Float,
        hits: HitTargets,
    ) {
        if (!shown) {
            // nothing is drawn, and a label that comes back when they are turned on again is simply there, as on its first appearance
            labelQueue.clear(); labelAlpha.clear(); labelTop.clear(); labelLeft.clear()
            return
        }
        val nowMs = System.nanoTime() / 1_000_000L
        seenLabels.clear()
        val chrome = 2 * PILL_PAD_X + PILL_DOT
        val maxInner = (gutter.maxLabelWidth(width.toFloat(), max(width * PILL_MAX_FRACTION, 60 * dp + chrome)) - chrome).toInt().coerceAtLeast((24 * dp).toInt())
        val reqs = HashMap<String, LabelReq>()
        val texts = HashMap<String, PillText>()
        val items = ArrayList<GutterLayout.Item>(labelQueue.size)
        val forbidden = ArrayList<Box>(labelQueue.size + obstacles.size)
        for (q in labelQueue) {
            val t = pillText(q, maxInner)
            reqs[q.id] = q; texts[q.id] = t
            items += GutterLayout.Item(q.id, q.p[0], q.p[1], q.r, t.w, t.h, if (q.sel) 0 else if (q.optional) 2 else 1)
            val k = q.r + 4 * dp
            forbidden += Box(q.p[0] - k, q.p[1] - k, q.p[0] + k, q.p[1] + k)
        }
        forbidden += obstacles
        var areaTop = safeTop + 4 * dp
        var areaBottom = height - safeBottom - 4 * dp
        keepOut?.let { b -> if (b.top + b.bottom > areaTop + areaBottom) areaBottom = minOf(areaBottom, b.top - 4 * dp) else areaTop = maxOf(areaTop, b.bottom + 4 * dp) }
        val placed = gutter.layout(items, width.toFloat(), areaTop, areaBottom, forbidden, nowMs, placement)

        // the selected label is drawn last, so that nothing covers it
        for (q in labelQueue.sortedBy { if (it.sel) 1 else 0 }) {
            val res = placed[q.id] ?: continue
            drawPill(c, q, texts.getValue(q.id), res, animK, hits)
        }
        labelAlpha.keys.retainAll(seenLabels)
        labelTop.keys.retainAll(seenLabels); labelLeft.keys.retainAll(seenLabels); pillCache.keys.retainAll(reqs.keys)
        labelQueue.clear()
    }

    private fun drawPill(c: Canvas, q: LabelReq, t: PillText, res: GutterLayout.Result, animK: Float, hits: HitTargets) {
        val id = q.id; val p = q.p
        seenLabels += id
        // glide to the target (the first time it appears it is simply there); crossing the screen when the side changes is a glide too
        val tt = res.box.top; val tl = res.box.left
        val pt = labelTop[id]; val pl = labelLeft[id]
        val ct = if (pt == null) tt else pt + (tt - pt) * animK
        val cl = if (pl == null) tl else pl + (tl - pl) * animK
        labelTop[id] = if (abs(tt - ct) < 0.3f) tt else ct
        labelLeft[id] = if (abs(tl - cl) < 0.3f) tl else cl
        val cRight = cl + t.w; val cb = ct + t.h
        val alpha = (labelAlpha[id] ?: 0f).let { it + (1f - it) * max(animK, 0.15f) }.also { labelAlpha[id] = it }
        val col = q.color or 0xFF000000.toInt()

        // leader: from inside the pill (which covers its start) to the edge of the orb
        val ax = p[0].coerceIn(cl + 10 * dp, cRight - 10 * dp)
        val ay = p[1].coerceIn(ct + 10 * dp, cb - 10 * dp)
        val dx = p[0] - ax; val dy = p[1] - ay
        val len = hypot(dx, dy)
        if (len > q.r + 3 * dp) {
            val k = (len - q.r - 2 * dp) / len
            paints.line.pathEffect = null; paints.line.strokeWidth = (if (q.sel) 1.8f else 1.2f) * dp
            paints.line.color = Colors.withAlpha(col, alpha * 0.6f)
            c.drawLine(ax, ay, ax + dx * k, ay + dy * k, paints.line)
        }

        paints.fill.shader = null; paints.fill.color = Colors.withAlpha(0xD60A1026.toInt(), alpha)
        c.drawRoundRect(cl, ct, cRight, cb, 11 * dp, 11 * dp, paints.fill)
        paints.line.color = Colors.withAlpha(col, alpha * (if (q.sel) 0.9f else 0.37f)); paints.line.strokeWidth = (if (q.sel) 1.8f else 1.3f) * dp
        c.drawRoundRect(cl, ct, cRight, cb, 11 * dp, 11 * dp, paints.line)

        val tx = cl + PILL_PAD_X + PILL_DOT
        val ty = ct + PILL_PAD_Y
        paints.fill.color = Colors.withAlpha(col, alpha)
        c.drawCircle(cl + PILL_PAD_X + 3.5f * dp, ty + t.nameL.getLineBaseline(0) - 4.5f * dp, 3.5f * dp, paints.fill)
        tpPillName.color = Colors.withAlpha(0xFFF0F4FF.toInt(), alpha)
        c.save(); c.translate(tx, ty); t.nameL.draw(c); c.restore()
        tpPillSub.color = Colors.withAlpha(col, alpha)
        c.save(); c.translate(tx, ty + t.nameL.height + 1 * dp); t.subL.draw(c); c.restore()

        if (q.tappable) hits.addRect(cl, ct, cRight, cb, id)   // the pill as drawn this frame, wherever it is gliding to
    }
}
