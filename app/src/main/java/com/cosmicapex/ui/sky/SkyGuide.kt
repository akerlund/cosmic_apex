package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.Format
import kotlin.math.hypot

/**
 * Sensor mode: the way to turn the phone to what was searched for or aimed at, so that it is found in the real sky rather than in the view.
 * An arrow at the crosshair points the shortest way ([GuideArrow]), with the name and the degrees left on the other side of the crosshair,
 * and a ring marks the target while it is on the screen. When the target is inside the crosshair's ring, one ring spreads from it and the
 * guide ends. The direction is worked out again every frame, so a planet or the Moon is followed as the clock runs.
 */
class SkyGuide(private val dp: Float, private val paints: SkyPaints, private val proj: SkyProjection) {
    private var title = ""
    private var color = 0
    private var enu: ((Ctx) -> Vec3?)? = null
    private var foundAtSec = Double.NaN
    private val way = FloatArray(2)
    private val at = FloatArray(2)
    private var shownDeg = -1
    private var shownText = ""

    val active get() = enu != null

    fun start(title: String, color: Int, enu: (Ctx) -> Vec3?) {
        this.title = title; this.color = color or 0xFF000000.toInt(); this.enu = enu
        foundAtSec = Double.NaN; shownDeg = -1
    }

    fun stop() { enu = null }

    /** Draws the guide for this frame; returns true while it moves (the found ring), so that the view keeps drawing. */
    fun draw(c: Canvas, ctx: Ctx, tSec: Double): Boolean {
        val f = enu ?: return false
        val cx = proj.cx; val cy = proj.cy
        if (!foundAtSec.isNaN()) {
            val k = ((tSec - foundAtSec) / FOUND_S).toFloat()
            if (k >= 1f) { stop(); return false }
            paints.line.pathEffect = null; paints.line.strokeWidth = 2 * dp
            paints.line.color = (color and 0xFFFFFF) or ((1f - k) * 230).toInt().shl(24)
            c.drawCircle(cx, cy, RING_DP * dp + 34 * dp * k, paints.line)
            return true
        }
        val target = f(ctx) ?: return false
        val onScreen = target dot proj.forward > 0.02 &&
            run { proj.projectInto(target, at); at[0] in 0f..proj.width.toFloat() && at[1] in 0f..proj.height.toFloat() }
        val off = if (onScreen) hypot(at[0] - cx, at[1] - cy) else Float.MAX_VALUE
        if (off <= RING_DP * dp) { foundAtSec = tSec; return true }
        paints.line.pathEffect = null; paints.line.color = color
        if (onScreen) { paints.line.strokeWidth = 1.8f * dp; c.drawCircle(at[0], at[1], 13 * dp, paints.line) }
        GuideArrow.screenDir(proj.right, proj.up, target, way)
        val ux = way[0]; val uy = way[1]
        // the arrow, from just outside the crosshair's ring; shorter when the target is drawn closer than its tip
        val from = (RING_DP + 8) * dp
        val to = minOf(54 * dp, off - 16 * dp)
        if (to > from + 6 * dp) {
            paints.line.strokeWidth = 2.5f * dp; paints.line.strokeCap = Paint.Cap.ROUND
            val tx = cx + ux * to; val ty = cy + uy * to
            c.drawLine(cx + ux * from, cy + uy * from, tx, ty, paints.line)
            val h = 9 * dp
            // the head's two strokes, 28° either side of the shaft (cos 28° = 0.883, sin 28° = 0.469)
            c.drawLine(tx, ty, tx - h * (ux * 0.883f - uy * 0.469f), ty - h * (uy * 0.883f + ux * 0.469f), paints.line)
            c.drawLine(tx, ty, tx - h * (ux * 0.883f + uy * 0.469f), ty - h * (uy * 0.883f - ux * 0.469f), paints.line)
            paints.line.strokeCap = Paint.Cap.BUTT
        }
        val deg = Math.round(GuideArrow.angleDeg(proj.forward, target)).toInt()
        if (deg != shownDeg) { shownDeg = deg; shownText = "$title ${Format.num(deg.toDouble(), 0)}°" }
        // the name and the degrees on the other side of the crosshair, so that the arrow never runs through them
        paints.text.textSize = 13 * dp; paints.text.textAlign = Paint.Align.CENTER; paints.text.isFakeBoldText = true
        val lx = cx - ux * 40 * dp
        val ly = cy - uy * 40 * dp + 4.5f * dp
        val half = paints.text.measureText(shownText) / 2 + 8 * dp
        paints.fill.shader = null; paints.fill.color = 0xD90A1026.toInt()
        c.drawRoundRect(lx - half, ly - 15 * dp, lx + half, ly + 6 * dp, 10 * dp, 10 * dp, paints.fill)
        paints.text.color = 0xFFEAF0FF.toInt()
        c.drawText(shownText, lx, ly, paints.text)
        paints.text.isFakeBoldText = false; paints.text.textAlign = Paint.Align.LEFT
        return false
    }

    private companion object {
        const val RING_DP = 14f       // the crosshair's ring (SkyAim.drawReticle)
        const val FOUND_S = 0.6
    }
}
