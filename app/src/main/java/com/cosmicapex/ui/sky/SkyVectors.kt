package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Motions
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.Colors
import com.cosmicapex.ui.common.Format
import com.cosmicapex.ui.common.NearClip
import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.common.TextCache
import com.cosmicapex.ui.labels.Box
import com.cosmicapex.ui.labels.HitTargets
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max

/** A vector that is switched on but points outside the view: its id, its colour and its local direction. */
data class OffscreenVector(val id: String, val color: Int, val enu: Vec3)

/**
 * The vectors of the Sky view: a glowing orb at each direction, with its label queued, and for the selected one the arc "from where we come to where
 * we go", the hollow orb on the opposite side and the lock-on rings. Vectors outside the view get a small orb with a chevron at the screen edge.
 */
class SkyVectors(
    private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float,
    private val labels: SkyLabels, private val labelTexts: TextCache,
    private val hits: HitTargets, private val aim: SkyAim,
) {
    private class EdgeArrow(val id: String, val color: Int, val px: Float, val py: Float, val dx: Float, val dy: Float)

    // vector markers are glowing orbs: one unit gradient (tinted per colour) that is scaled, so nothing is allocated per frame
    private val orbShader = RadialGradient(
        0f, 0f, 1f, intArrayOf(0xD0FFFFFF.toInt(), 0x66FFFFFF, 0x24FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.25f, 0.6f, 1f), Shader.TileMode.CLAMP,
    )
    private val pOrb = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = orbShader }
    private var selPrev: String? = null   // for the short "lock-on" animation when a vector is selected
    private var selSince = 0.0

    /** A glowing orb: soft glow in the colour, a solid core and a white-hot centre. [core] is the radius of the solid part. */
    private fun drawOrb(c: Canvas, x: Float, y: Float, core: Float, color: Int, strength: Float = 1f, glow: Float = 4.2f) {
        pOrb.colorFilter = paints.tint(color or 0xFF000000.toInt())
        pOrb.alpha = (255 * strength).toInt().coerceIn(0, 255)
        c.save(); c.translate(x, y); c.scale(core * glow, core * glow)
        c.drawCircle(0f, 0f, 1f, pOrb)
        c.restore()
        paints.fill.shader = null
        paints.fill.color = Colors.withAlpha(color or 0xFF000000.toInt(), strength); c.drawCircle(x, y, core, paints.fill)
        paints.fill.color = Colors.withAlpha(0xFFFFFFFF.toInt(), strength); c.drawCircle(x, y, core * 0.45f, paints.fill)
    }

    /** Radius of the solid part of a vector's orb: 3.2 dp plus 0.9 dp per tenfold of speed, so that 0.25 and 620 km/s both read. */
    private fun orbCore(speedKmS: Double): Float = (3.2 + 0.9 * log10(speedKmS + 1)).toFloat() * dp

    /**
     * The arc for the selected vector from "where we come from" (a hollow orb) to the marker, brighter towards the marker. It lies on the half circle
     * through the part of the sky in view (see [TravelArc]), so it is a symbol for the direction of travel and not a path anything follows.
     */
    private fun drawTravelArc(c: Canvas, e: Vec3, color: Int) {
        val pts = TravelArc.points(e, proj.forward, proj.up, 72)
        paints.line.pathEffect = null; paints.line.strokeCap = Paint.Cap.ROUND; paints.line.strokeWidth = 2 * dp
        for (i in 0 until pts.size - 1) {
            val seg = NearClip.segment(pts[i], pts[i + 1], proj.forward, proj.zNear) ?: continue
            val t = (i + 1).toFloat() / (pts.size - 1)
            paints.line.color = Colors.withAlpha(color or 0xFF000000.toInt(), 0.10f + 0.80f * t * t)
            val a = proj.projectClipped(seg.first); val b = proj.projectClipped(seg.second)
            c.drawLine(a[0], a[1], b[0], b[1], paints.line)
        }
        paints.line.strokeCap = Paint.Cap.BUTT
    }

    /**
     * Draws the vectors that are in view as glowing orbs with their labels queued, the arrow to where we come from and the lock-on rings of the
     * selected one. Returns the vectors that are outside the view: [drawEdgeArrows] points to them.
     */
    fun drawMarkers(
        c: Canvas, ctx: Ctx, enabled: Set<String>, selected: String?, speedUnit: SpeedUnit, tSec: Double, frameMs: Long,
    ): List<OffscreenVector> {
        if (selected != selPrev) { selPrev = selected; selSince = tSec }
        val sinceSel = tSec - selSince
        val offscreen = ArrayList<OffscreenVector>()
        for (v in Motions.all) {
            if (v.id !in enabled) continue
            val e = ctx.frame.toEnu(v.direction(ctx))
            val speed = v.speedKmS(ctx)
            val p = proj.project(e)
            val core = orbCore(speed)
            val sel = selected == v.id

            if (sel) {
                drawTravelArc(c, e, v.color)
                proj.project(-e)?.let { ap ->
                    // where we come from: a hollow, dimmer orb
                    drawOrb(c, ap[0], ap[1], 3 * dp, v.color, 0.45f, 3.5f)
                    paints.fill.color = 0xFF050816.toInt(); c.drawCircle(ap[0], ap[1], 2.6f * dp, paints.fill)
                    paints.line.color = Colors.withAlpha(v.color or 0xFF000000.toInt(), 0.75f); paints.line.strokeWidth = 1.4f * dp; paints.line.pathEffect = null
                    c.drawCircle(ap[0], ap[1], 5 * dp, paints.line)
                    paints.text.color = Colors.withAlpha(v.color or 0xFF000000.toInt(), 0.85f); paints.text.textAlign = Paint.Align.LEFT; paints.text.textSize = 11 * dp
                    paints.text.isFakeBoldText = false
                    c.drawText("where we come from", ap[0] + 11 * dp, ap[1] + 4 * dp, paints.text)
                }
            }

            if (p != null && proj.onScreen(p)) {
                drawOrb(c, p[0], p[1], core, v.color)
                // a candidate for the info box at the crosshair. Andromeda's vector sits on the galaxy, so its box is the galaxy's, which gives
                // the approach too
                aim.considerAim(if (v.id == "m31") AimFacts.ANDROMEDA else v, p, proj.cx, proj.cy)
                if (sel) {
                    // a thin ring that locks on (shrinks into place in 0.25 s), and one ring that fades outwards, once
                    val lock = (1f - (sinceSel / 0.25).toFloat()).coerceIn(0f, 1f)
                    paints.line.pathEffect = null; paints.line.color = v.color or 0xFF000000.toInt(); paints.line.strokeWidth = 1.4f * dp
                    c.drawCircle(p[0], p[1], core + 7 * dp + lock * 14 * dp, paints.line)
                    if (sinceSel < 0.6) {
                        val u = (sinceSel / 0.6).toFloat()
                        paints.line.color = Colors.withAlpha(v.color or 0xFF000000.toInt(), (1f - u) * 0.8f)
                        c.drawCircle(p[0], p[1], core + 7 * dp + u * 30 * dp, paints.line)
                    }
                }

                val speedText = labelTexts.get(v.id, frameMs) { Format.speed(speed, speedUnit) + " " + speedUnit.label }
                labels.queue(p, core + 5 * dp, v.id, v.name, speedText, v.color, sel, true)
                hits.addPoint(p[0], p[1], v.id)
            } else offscreen += OffscreenVector(v.id, v.color, e)
        }
        return offscreen
    }

    /**
     * Places the arrows at the screen edge towards the vectors outside the view, then the queued labels (which steer clear of the arrows), and draws
     * the arrows on top. The arrows are kept inside the visible area: below the top bar and above the list, never under them.
     */
    fun drawEdgeArrows(
        c: Canvas, offscreen: List<OffscreenVector>, selected: String?, safeTop: Float, safeBottom: Float, animK: Float,
    ) {
        val edge = 26 * dp
        val aLeft = edge; val aRight = proj.width - edge
        val aTop = safeTop + edge; val aBottom = max(proj.height - safeBottom - edge, aTop + 1f)
        val placed = mutableListOf<FloatArray>()
        val arrows = ArrayList<EdgeArrow>()
        for ((id, color, e) in offscreen) {
            var x = e dot proj.right
            var y = -(e dot proj.up)
            val m = hypot(x, y).takeIf { it > 1e-9 } ?: 1.0
            x /= m; y /= m
            val pos = ArrowLayout.place(x, y, aLeft, aTop, aRight, aBottom, placed, 20 * dp, 22 * dp, proj.cx, proj.cy)
            placed += floatArrayOf(pos[0], pos[1])
            arrows += EdgeArrow(id, color, pos[0], pos[1], x.toFloat(), y.toFloat())
        }

        // labels first (they steer clear of the arrows), then the arrows on top
        labels.flush(c, proj.width, proj.height, safeTop, safeBottom, arrows.map { Box(it.px - 16 * dp, it.py - 16 * dp, it.px + 16 * dp, it.py + 16 * dp) }, animK, hits)

        for (a in arrows) {
            // a small orb with a chevron pointing the way: the same language as the markers
            val strength = if (selected == a.id) 1f else 0.8f
            drawOrb(c, a.px, a.py, 3.6f * dp, a.color, strength, 3.6f)
            c.save(); c.translate(a.px, a.py); c.rotate(Math.toDegrees(atan2(a.dy.toDouble(), a.dx.toDouble())).toFloat())
            paints.line.pathEffect = null; paints.line.strokeCap = Paint.Cap.ROUND; paints.line.strokeJoin = Paint.Join.ROUND
            paints.line.color = Colors.withAlpha(a.color or 0xFF000000.toInt(), strength); paints.line.strokeWidth = 2 * dp
            paints.path.reset(); paints.path.moveTo(8.5f * dp, -5 * dp); paints.path.lineTo(14 * dp, 0f); paints.path.lineTo(8.5f * dp, 5 * dp)
            c.drawPath(paints.path, paints.line); c.restore()
            paints.line.strokeCap = Paint.Cap.BUTT; paints.line.strokeJoin = Paint.Join.MITER
            hits.addPoint(a.px, a.py, a.id)
        }
    }
}
