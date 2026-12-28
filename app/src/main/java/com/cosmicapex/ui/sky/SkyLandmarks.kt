package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.DEG
import com.cosmicapex.astro.Kind
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.Format
import com.cosmicapex.ui.common.TextCache
import com.cosmicapex.ui.labels.HitTargets
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.tan

/**
 * The landmarks of the Sky view: large-scale structure, galaxies, nebulae, single objects, the poles and the Moon with its phase.
 * Extended objects are soft blobs at their true angular size, regions are a muted ring, point-like objects are small marks. Their labels go through
 * [SkyLabels] with the lowest priority, so a vector's label wins when there is no room for both.
 */
class SkyLandmarks(
    private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float,
    private val aim: SkyAim, private val labels: SkyLabels, private val labelTexts: TextCache,
    private val hits: HitTargets,
) {
    private val moonRect = RectF()

    /**
     * Draws the landmarks. Extended objects (galaxies, nebulae, clusters) are drawn as soft blobs at their true
     * angular size, large-scale regions as a muted ring, point-like objects as small marks. The labels go through the
     * same system as the vectors', so they never overlap. Drawn after the vectors, so they get lower priority. A landmark whose layer is off
     * ([SkyLayer.of]) is left out before anything is projected, so it has no marker, label or tap target either.
     */
    fun draw(c: Canvas, ctx: Ctx, selected: String?, frameMs: Long, layers: SkyLayers) {
        for (lm in Landmarks.all) {
            if (!lm.marker) continue
            val layer = SkyLayer.of(lm)
            if (layer != null && !layers[layer]) continue
            if (!lm.available(ctx)) continue
            val e = lm.enuOf(ctx)
            val p = proj.project(e) ?: continue
            val dim = if (e.z < 0) 0.45f else 1f
            val sel = selected == lm.id
            val rPx = if (lm.sizeDeg > 0) (proj.focal * tan(lm.sizeDeg / 2 * DEG) / (e dot proj.forward)).toFloat() else 0f
            val reach = max(rPx, 12 * dp) + 40 * dp
            if (p[0] < -reach || p[0] > proj.width + reach || p[1] < -reach || p[1] > proj.height + reach) continue

            var markerR = 5 * dp
            val col = lm.color
            fun ink(a: Float) = (col and 0x00FFFFFF) or ((255 * a * dim).toInt().coerceIn(0, 255) shl 24)
            when (lm.kind) {
                Kind.GALAXY, Kind.NEBULA, Kind.CLUSTER -> {
                    val rr = max(rPx, 6 * dp)
                    fun stamp(radius: Float, alpha: Int) {
                        paints.galaxy.alpha = (alpha * dim).toInt().coerceIn(0, 255)
                        paints.galaxy.colorFilter = paints.tint(col)
                        c.save(); c.translate(p[0], p[1]); c.scale(radius, radius)
                        c.drawCircle(0f, 0f, 1f, paints.galaxy)
                        c.restore()
                    }
                    stamp(rr * 1.1f, 150); stamp(rr * 0.6f, 170); stamp(max(2 * dp, rr * 0.18f), 255)
                    if (rPx > 14 * dp) {  // true extent as a thin dashed ring
                        paints.line.color = ink(0.45f); paints.line.strokeWidth = 1 * dp; paints.line.pathEffect = paints.dash
                        c.drawCircle(p[0], p[1], rPx, paints.line); paints.line.pathEffect = null
                    }
                    markerR = 4 * dp
                }
                Kind.REGION -> {
                    paints.glow.shader = RadialGradient(p[0], p[1], 26 * dp, ink(0.45f), col and 0x00FFFFFF, Shader.TileMode.CLAMP)
                    c.drawCircle(p[0], p[1], 26 * dp, paints.glow); paints.glow.shader = null
                    if (rPx > 14 * dp) {
                        paints.line.color = ink(0.6f); paints.line.strokeWidth = 1.5f * dp; paints.line.pathEffect = paints.dash
                        c.drawCircle(p[0], p[1], rPx, paints.line); paints.line.pathEffect = null
                    }
                    drawDiamond(c, p[0], p[1], 5 * dp, ink(1f))
                }
                Kind.OBJECT -> {
                    drawDiamond(c, p[0], p[1], 4.5f * dp, ink(1f))
                    paints.fill.color = ink(1f); c.drawCircle(p[0], p[1], 1.6f * dp, paints.fill)
                    markerR = 6 * dp
                }
                Kind.POLE -> {
                    paints.line.color = ink(0.9f); paints.line.strokeWidth = 1.5f * dp
                    c.drawCircle(p[0], p[1], 6 * dp, paints.line)
                    c.drawLine(p[0] - 10 * dp, p[1], p[0] + 10 * dp, p[1], paints.line)
                    c.drawLine(p[0], p[1] - 10 * dp, p[0], p[1] + 10 * dp, paints.line)
                    markerR = 8 * dp
                }
                Kind.STAR -> {
                    paints.fill.color = ink(1f); c.drawCircle(p[0], p[1], 3 * dp, paints.fill)
                    paints.line.color = ink(0.8f); paints.line.strokeWidth = 1.2f * dp
                    c.drawCircle(p[0], p[1], 7 * dp, paints.line)
                    lm.futureDirection?.let { drawFutureTrail(c, ctx, it, col, dim) }
                    markerR = 7 * dp
                }
                Kind.MOON -> markerR = drawMoon(c, ctx, p, e, dim)
                Kind.BLACK_HOLE -> {
                    // a glowing ring round a dark centre: the look of the Event Horizon Telescope's pictures
                    paints.glow.shader = RadialGradient(p[0], p[1], 16 * dp, ink(0.5f), col and 0x00FFFFFF, Shader.TileMode.CLAMP)
                    c.drawCircle(p[0], p[1], 16 * dp, paints.glow); paints.glow.shader = null
                    paints.fill.color = 0xFF050816.toInt(); c.drawCircle(p[0], p[1], 3.4f * dp, paints.fill)
                    paints.line.color = ink(1f); paints.line.strokeWidth = 2.2f * dp; paints.line.pathEffect = null
                    c.drawCircle(p[0], p[1], 5 * dp, paints.line)
                    markerR = 8 * dp
                }
            }
            if (sel) {
                paints.line.color = col; paints.line.strokeWidth = 2 * dp
                c.drawCircle(p[0], p[1], markerR + 7 * dp, paints.line)
            }
            if (proj.onScreen(p)) {
                aim.considerAim(if (lm.kind == Kind.MOON) AimFacts.MOON else lm, p, proj.cx, proj.cy)
                val big = labelTexts.get(lm.id, frameMs) { Format.shortUnits(lm.big(ctx)) }
                labels.queue(p, markerR, lm.id, lm.name, big, col, sel, true, optional = true)
                hits.addPoint(p[0], p[1], lm.id)
            }
        }
    }

    private fun drawDiamond(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        paints.path.reset(); paints.path.moveTo(x, y - r); paints.path.lineTo(x + r, y); paints.path.lineTo(x, y + r); paints.path.lineTo(x - r, y); paints.path.close()
        paints.line.color = color; paints.line.strokeWidth = 1.5f * dp
        c.drawPath(paints.path, paints.line)
    }

    /** Dashed line for a star's position over the next 1,000 years, with an arrowhead and a year label at the end. */
    private fun drawFutureTrail(c: Canvas, ctx: Ctx, at: (Ctx, Double) -> Vec3, color: Int, dim: Float) {
        val years = 1000.0
        val pts = (0..8).map { ctx.frame.toEnu(at(ctx, years * it / 8)) }
        paints.line.color = (color and 0x00FFFFFF) or ((200 * dim).toInt() shl 24); paints.line.strokeWidth = 1.5f * dp; paints.line.pathEffect = paints.dash
        proj.polyline(c, pts, paints.path, paints.line)
        paints.line.pathEffect = null
        val a = proj.project(pts[7]); val b = proj.project(pts[8])
        if (a != null && b != null && hypot(b[0] - a[0], b[1] - a[1]) in 0.5f..proj.width.toFloat()) {
            val ang = atan2(b[1] - a[1], b[0] - a[0])
            c.save(); c.translate(b[0], b[1]); c.rotate(Math.toDegrees(ang.toDouble()).toFloat())
            paints.path.reset(); paints.path.moveTo(7 * dp, 0f); paints.path.lineTo(-3 * dp, -4.5f * dp); paints.path.lineTo(-3 * dp, 4.5f * dp); paints.path.close()
            paints.fill.shader = null; paints.fill.color = (color and 0x00FFFFFF) or ((230 * dim).toInt() shl 24)
            c.drawPath(paints.path, paints.fill); c.restore()
            if (proj.onScreen(b)) {
                paints.text.textAlign = Paint.Align.LEFT; paints.text.textSize = 10 * dp; paints.text.isFakeBoldText = false
                paints.text.color = (color and 0x00FFFFFF) or ((200 * dim).toInt() shl 24)
                c.drawText("in 1,000 years", b[0] + 10 * dp, b[1] + 4 * dp, paints.text)
            }
        }
    }

    /**
     * The Moon with phase. The disc is drawn at least 9 dp across (at its true size, 0.5°, it is only a few pixels when the whole
     * sky is visible). The lit part faces the Sun in the image: a half-circle segment on the Sun side and a half-ellipse
     * for the terminator, whose semi-axis is |cos(elongation)|·radius. Returns the radius of the disc.
     */
    private fun drawMoon(c: Canvas, ctx: Ctx, p: FloatArray, e: Vec3, dim: Float): Float {
        val dist = Moon.topocentricDistanceKm(ctx)
        val rTrue = (proj.focal * tan(Moon.angularDiameterDeg(dist) / 2 * DEG) / (e dot proj.forward)).toFloat()
        val r = max(rTrue, 9 * dp)
        val sun = ctx.frame.toEnu(Astro.fromEcliptic(ctx.sunLonDeg))
        val toSun = (sun - e * (sun dot e)).normalized()
        val q = proj.project((e + toSun * 0.02).normalized())
        val ang = if (q != null) atan2(q[1] - p[1], q[0] - p[0]) else 0f
        val cosE = cos(Moon.elongationDeg(ctx.epochMillis) * DEG).toFloat()
        val a255 = (255 * dim).toInt().coerceIn(0, 255) shl 24

        paints.glow.shader = RadialGradient(p[0], p[1], r * 2.6f, (((90 * dim).toInt().coerceIn(0, 255)) shl 24) or 0xE8ECFF, 0x00E8ECFF, Shader.TileMode.CLAMP)
        c.drawCircle(p[0], p[1], r * 2.6f, paints.glow); paints.glow.shader = null
        paints.fill.color = a255 or 0x262C48; c.drawCircle(p[0], p[1], r, paints.fill)   // dark side

        c.save(); c.translate(p[0], p[1]); c.rotate(Math.toDegrees(ang.toDouble()).toFloat())
        paints.path.reset()
        moonRect.set(-r, -r, r, r)
        paints.path.arcTo(moonRect, -90f, 180f, true)                               // lit half-circle towards the Sun (+x)
        val a = max(abs(cosE) * r, 0.01f)
        moonRect.set(-a, -r, a, r)
        paints.path.arcTo(moonRect, 90f, if (cosE > 0) -180f else 180f, false)      // the terminator
        paints.path.close()
        paints.fill.color = a255 or 0xF4F1E6; c.drawPath(paints.path, paints.fill)
        c.restore()
        paints.line.color = (((160 * dim).toInt().coerceIn(0, 255)) shl 24) or 0xE8ECFF; paints.line.strokeWidth = 1 * dp
        c.drawCircle(p[0], p[1], r, paints.line)
        return r
    }
}
