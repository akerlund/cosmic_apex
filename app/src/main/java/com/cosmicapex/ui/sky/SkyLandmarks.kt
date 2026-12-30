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
import com.cosmicapex.astro.Landmark
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.BodyIcon
import com.cosmicapex.ui.common.BodyIconAtlas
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
 * Galaxies, nebulae, clusters, regions, black holes and the quasar and X-ray binary are drawn as their pictures ([BodyIcon]); an object larger
 * on the sky than its picture also gets a soft blob and a dashed ring at its true angular size. The poles, Barnard's Star and the Moon keep
 * their drawn marks. Their labels go through
 * [SkyLabels] with the lowest priority, so a vector's label wins when there is no room for both. Which are drawn, and which give way where
 * their pictures would overlap, is [LandmarkPlacing]'s rule.
 */
class SkyLandmarks(
    private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float,
    private val aim: SkyAim, private val labels: SkyLabels, private val labelTexts: TextCache,
    private val hits: HitTargets, private val icons: BodyIconAtlas,
) {
    private val moonRect = RectF()

    /** The landmarks in the order in which their pictures are placed ([LandmarkPlacing.order]). */
    private val order = LandmarkPlacing.order(Landmarks.all)

    /**
     * Draws the landmarks, as their pictures where they have one ([BodyIcon.forLandmark]), growing a little with [zoom]
     * (`SkyBackdrop.zoomOf`). Extended objects (galaxies, nebulae, clusters) larger on the sky than their picture also get a soft blob
     * and a dashed ring at their true angular size, and large-scale regions a muted glow. The labels go through the
     * same system as the vectors', so they never overlap. Drawn after the vectors, so they get lower priority. A landmark whose layer is off
     * ([SkyLayer.of]) is left out before anything is projected, so it has no marker, label or tap target either. [slots] holds what is
     * already placed this frame (the giant stars' pictures): a star cluster or nebula whose picture would overlap something placed before it
     * is left out, and one fainter than the zoom allows is too ([LandmarkPlacing]); [selected] (the open card) and [aimed] (what the box
     * shows) are drawn whatever they overlap, and so are the landmarks without a magnitude, as before.
     */
    fun draw(
        c: Canvas, ctx: Ctx, selected: String?, aimed: Any?, frameMs: Long, layers: SkyLayers, zoom: Float, fovDeg: Double,
        slots: PathTimeSlots,
    ) {
        val all = Landmarks.all
        for (pass in 0..1) for (k in order) {
            val lm = all[k]
            if (!lm.marker) continue
            val sel = selected == lm.id
            val chosen = sel || lm === aimed
            val placedFirst = chosen || !LandmarkPlacing.yields(lm)
            if (placedFirst != (pass == 0)) continue
            if (!LandmarkPlacing.shown(lm.vmag, fovDeg, chosen)) continue
            val layer = SkyLayer.of(lm)
            if (layer != null && !layers[layer]) continue
            if (!lm.available(ctx)) continue
            val e = lm.enuOf(ctx)
            val p = proj.project(e) ?: continue
            val rPx = if (lm.sizeDeg > 0) (proj.pxPerRad(e) * tan(lm.sizeDeg / 2 * DEG)).toFloat() else 0f
            val reach = max(rPx, 12 * dp) + 40 * dp
            if (p[0] < -reach || p[0] > proj.width + reach || p[1] < -reach || p[1] > proj.height + reach) continue
            val icon = BodyIcon.forLandmark(lm.id, lm.kind)
            if (!placedFirst) {
                val half = if (icon != null) BodyIcon.skyDeepDp(DEEP_DP, DEEP_MAX_DP, zoom) * dp / 2 else 4 * dp
                if (!slots.take(p[0] - half, p[1] - half, p[0] + half, p[1] + half)) continue
            }
            val markerR = drawOne(c, ctx, lm, e, p, rPx, icon, zoom)
            if (placedFirst) slots.block(p[0] - markerR, p[1] - markerR, p[0] + markerR, p[1] + markerR)
            if (sel) {
                paints.line.color = lm.color; paints.line.strokeWidth = 2 * dp
                c.drawCircle(p[0], p[1], markerR + 7 * dp, paints.line)
            }
            if (proj.onScreen(p)) {
                aim.considerAim(if (lm.kind == Kind.MOON) AimFacts.MOON else lm, p, proj.cx, proj.cy)
                val big = labelTexts.get(lm.id, frameMs) { Format.shortUnits(lm.big(ctx)) }
                labels.queue(p, markerR, lm.id, lm.name, big, lm.color, sel, true, optional = true)
                hits.addPoint(p[0], p[1], lm.id)
            }
        }
    }

    /** Draws the mark of [lm] at [p] ([e] on the sky, [rPx] its true radius on the screen) and returns the radius of the marker. */
    private fun drawOne(c: Canvas, ctx: Ctx, lm: Landmark, e: Vec3, p: FloatArray, rPx: Float, icon: BodyIcon?, zoom: Float): Float {
        val dim = if (e.z < 0) 0.45f else 1f
        var markerR = 5 * dp
        val col = lm.color
        fun ink(a: Float) = (col and 0x00FFFFFF) or ((255 * a * dim).toInt().coerceIn(0, 255) shl 24)
        /** Draws the picture [base] dp wide (growing with the zoom to [most] dp) and makes it the marker. */
        fun picture(icon: BodyIcon, base: Float, most: Float) {
            val size = BodyIcon.skyDeepDp(base, most, zoom) * dp
            icons.draw(c, icon, p[0], p[1], size, dim)
            markerR = size / 2
        }
        when (lm.kind) {
            Kind.GALAXY, Kind.NEBULA, Kind.CLUSTER, Kind.GLOBULAR -> {
                val half = if (icon != null) BodyIcon.skyDeepDp(DEEP_DP, DEEP_MAX_DP, zoom) * dp / 2 else 0f
                val rr = max(rPx, 6 * dp)
                fun stamp(radius: Float, alpha: Int) {
                    paints.galaxy.alpha = (alpha * dim).toInt().coerceIn(0, 255)
                    paints.galaxy.colorFilter = paints.tint(col)
                    c.save(); c.translate(p[0], p[1]); c.scale(radius, radius)
                    c.drawCircle(0f, 0f, 1f, paints.galaxy)
                    c.restore()
                }
                // the true extent as a soft blob, where it is larger than the picture
                if (icon == null || rPx > half) { stamp(rr * 1.1f, 150); stamp(rr * 0.6f, 170) }
                if (icon == null) stamp(max(2 * dp, rr * 0.18f), 255)
                if (rPx > max(14 * dp, half)) {  // true extent as a thin dashed ring
                    paints.line.color = ink(0.45f); paints.line.strokeWidth = 1 * dp; paints.line.pathEffect = paints.dash
                    c.drawCircle(p[0], p[1], rPx, paints.line); paints.line.pathEffect = null
                }
                markerR = 4 * dp
                if (icon != null) picture(icon, DEEP_DP, DEEP_MAX_DP)
            }
            Kind.REGION -> {
                paints.glow.shader = RadialGradient(p[0], p[1], 26 * dp, ink(0.45f), col and 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawCircle(p[0], p[1], 26 * dp, paints.glow); paints.glow.shader = null
                if (rPx > 14 * dp) {
                    paints.line.color = ink(0.6f); paints.line.strokeWidth = 1.5f * dp; paints.line.pathEffect = paints.dash
                    c.drawCircle(p[0], p[1], rPx, paints.line); paints.line.pathEffect = null
                }
                if (icon != null) picture(icon, REGION_DP, REGION_MAX_DP) else drawDiamond(c, p[0], p[1], 5 * dp, ink(1f))
            }
            Kind.OBJECT -> {
                if (icon != null) picture(icon, DEEP_DP, DEEP_MAX_DP)
                else {
                    drawDiamond(c, p[0], p[1], 4.5f * dp, ink(1f))
                    paints.fill.color = ink(1f); c.drawCircle(p[0], p[1], 1.6f * dp, paints.fill)
                    markerR = 6 * dp
                }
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
            Kind.BLACK_HOLE -> if (icon != null) picture(icon, BLACK_HOLE_DP, BLACK_HOLE_MAX_DP) else {
                // a glowing ring round a dark centre: the look of the Event Horizon Telescope's pictures
                paints.glow.shader = RadialGradient(p[0], p[1], 16 * dp, ink(0.5f), col and 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawCircle(p[0], p[1], 16 * dp, paints.glow); paints.glow.shader = null
                paints.fill.color = 0xFF050816.toInt(); c.drawCircle(p[0], p[1], 3.4f * dp, paints.fill)
                paints.line.color = ink(1f); paints.line.strokeWidth = 2.2f * dp; paints.line.pathEffect = null
                c.drawCircle(p[0], p[1], 5 * dp, paints.line)
                markerR = 8 * dp
            }
        }
        return markerR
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
        val rTrue = (proj.pxPerRad(e) * tan(Moon.angularDiameterDeg(dist) / 2 * DEG)).toFloat()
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

    companion object {
        /** The width of a deep-sky picture at 60° and wider, and at the closest zoom, in dp. */
        const val DEEP_DP = 18f
        const val DEEP_MAX_DP = 28f

        /** The same for a region (a cluster of galaxies), drawn a little larger, in the middle of its glow. */
        const val REGION_DP = 22f
        const val REGION_MAX_DP = 32f

        /** The same for a black hole, drawn smaller: M87* is at the centre of the Virgo Cluster, whose galaxies then show round it. */
        const val BLACK_HOLE_DP = 14f
        const val BLACK_HOLE_MAX_DP = 22f
    }
}
