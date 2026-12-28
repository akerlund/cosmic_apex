package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.NumberText
import com.cosmicapex.astro.StarFacts
import com.cosmicapex.astro.Stars
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.EnuCache
import kotlin.math.max

/**
 * What is behind the markers of the Sky view: the ground below the horizon, the guide lines (altitude circles, horizon, ecliptic), the
 * constellation lines, the stars, the compass points and the Sun. All but the horizon and the Sun are layers of the side menu ([SkyLayer]),
 * which the Sky view leaves out when they are off. The lines that do not depend on the time or the place are built once.
 */
class SkyBackdrop(
    private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float, private val aim: SkyAim,
) {
    private val eclipticEnu = EnuCache((0..360 step 3).map { Astro.fromEcliptic(it.toDouble()) })

    // Fixed in the local frame (they do not depend on the time or the place), so they are built once and not on every frame
    private val altitudeRings = listOf(30.0, 60.0).map { al -> (0..360 step 4).map { Astro.fromAltAz(it.toDouble(), al) } }
    private val horizonPts = (0..360 step 2).map { Astro.fromAltAz(it.toDouble(), 0.0) }
    private val compassPoints = listOf("N" to 0, "NE" to 45, "E" to 90, "SE" to 135, "S" to 180, "SW" to 225, "W" to 270, "NW" to 315)
        .map { (name, az) -> name to Astro.fromAltAz(az.toDouble(), 0.0) }
    private val zenithDir = Vec3(0.0, 0.0, 1.0)

    private val ground = GroundFill()
    private val lensGround = LensGround()
    private val groundPath = Path()
    private val groundAt = FloatArray(2)

    // Each star's colour by distance (StarDistanceColour), from its Hipparcos parallax; white for a star without one (none of today's list).
    private val distanceColours = IntArray(Stars.all.size) { i ->
        StarFacts.parallax(Stars.all[i].name)?.let { StarDistanceColour.argb(it.distanceLy) } ?: 0xFFFFFFFF.toInt()
    }
    private val keyTicks = (0..3).map { k -> NumberText.format(StarDistanceColour.NEAR_LY * Math.pow(10.0, k.toDouble()), 0) + if (k == 3) " ly" else "" }

    private fun line(c: Canvas, pts: List<Vec3>) = proj.polyline(c, pts, paints.path, paints.line)

    /**
     * The horizon, always, and with the grid ([showGrid], the side menu's Grid) the altitude circles (30° and 60°), the ecliptic and, when the
     * Milky Way band is off, the galactic plane.
     */
    fun drawGuides(c: Canvas, ctx: Ctx, showGrid: Boolean, showMilkyWay: Boolean, galacticEnu: EnuCache) {
        paints.line.pathEffect = null
        if (showGrid) {
            // altitude circles 30° and 60°
            paints.line.strokeWidth = 1 * dp; paints.line.color = 0x1F7890DC
            for (ring in altitudeRings) line(c, ring)
        }
        // horizon
        paints.line.color = 0xB378DCA0.toInt(); paints.line.strokeWidth = 1.5f * dp
        line(c, horizonPts)
        if (!showGrid) return
        // ecliptic and galactic plane
        paints.line.pathEffect = paints.dash; paints.line.strokeWidth = 1.2f * dp
        paints.line.color = 0x73FFCC4D; line(c, eclipticEnu.get(ctx))
        if (!showMilkyWay) { paints.line.color = 0x66B98CFF; line(c, galacticEnu.get(ctx)) }
        paints.line.pathEffect = null
    }

    fun drawConstellations(c: Canvas, frame: LocalFrame) {
        paints.line.color = 0x4796AAFF; paints.line.strokeWidth = 1 * dp
        if (proj.lens == SkyLens.RECTILINEAR) {
            for ((a, b) in Stars.lines) proj.line(c, frame.toEnu(a.dir), frame.toEnu(b.dir), paints.line)
            return
        }
        // through the other lenses the lines are curves of a few pieces each: one path, one call
        val path = paints.path; path.reset()
        for ((a, b) in Stars.lines) proj.lineInto(path, frame.toEnu(a.dir), frame.toEnu(b.dir))
        c.drawPath(path, paints.line)

    }

    /** The stars, white or, [byDistance], in their colour by distance (see [drawDistanceKey]); a star below the horizon is dimmed. */
    fun drawStars(c: Canvas, frame: LocalFrame, fovDeg: Double, byDistance: Boolean) {
        val zoom = zoomOf(fovDeg)
        paints.text.textSize = 11 * dp; paints.text.textAlign = Paint.Align.LEFT
        for ((i, s) in Stars.all.withIndex()) {
            val e = frame.toEnu(s.dir)
            val p = proj.projectOnScreen(e, -5f) ?: continue
            aim.considerAim(s, p, proj.cx, proj.cy); aim.addPick(s, p)
            val r = max(0.8, 3.2 - s.mag * 0.55).toFloat() * zoom * dp * 0.9f
            paints.fill.shader = null
            paints.fill.color = when {
                !byDistance -> if (e.z < 0) 0x59C8D2FF else 0xFFFFFFFF.toInt()
                e.z < 0 -> (distanceColours[i] and 0xFFFFFF) or 0x59000000
                else -> distanceColours[i]
            }
            c.drawCircle(p[0], p[1], r, paints.fill)
            if (s.mag < 1.3 || fovDeg < 50) {
                paints.text.color = 0x8CC8D2FF.toInt()
                c.drawText(s.name, p[0] + r + 3 * dp, p[1] + 4 * dp, paints.text)
            }
        }
    }

    /**
     * The key to the stars' colours by distance, in a strip of [KEY_DP] at the bottom of the view, ending at [bottom]: a caption, the bar from
     * near to far drawn in short steps, and its distances, one per decade.
     */
    fun drawDistanceKey(c: Canvas, bottom: Float) {
        val left = 12 * dp
        val w = minOf(180 * dp, proj.width - 24 * dp)
        if (w < 60 * dp) return                                           // a window too narrow for a readable key has none
        val barTop = bottom - 6 * dp - 11 * dp - 3 * dp - 5 * dp
        // the info box's backdrop, so that a star or its name under the key does not run into its text
        paints.fill.shader = null; paints.fill.color = 0xEB0A1026.toInt()
        c.drawRoundRect(left - 8 * dp, bottom - (KEY_DP - 1) * dp, left + w + 8 * dp, bottom - 2 * dp, 10 * dp, 10 * dp, paints.fill)
        paints.text.textSize = 11 * dp; paints.text.textAlign = Paint.Align.LEFT; paints.text.isFakeBoldText = false
        paints.text.color = 0xCCC8D2FF.toInt()
        c.drawText("Stars by distance", left, barTop - 5 * dp, paints.text)
        val n = 48
        for (k in 0 until n) {
            paints.fill.color = StarDistanceColour.atFraction((k + 0.5) / n)
            c.drawRect(left + w * k / n, barTop, left + w * (k + 1) / n + 0.5f, barTop + 5 * dp, paints.fill)
        }
        paints.text.color = 0x99C8D2FF.toInt(); paints.text.textSize = 10 * dp
        for ((k, label) in keyTicks.withIndex()) {
            paints.text.textAlign = when (k) { 0 -> Paint.Align.LEFT; keyTicks.size - 1 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
            c.drawText(label, left + w * k / (keyTicks.size - 1), barTop + 5 * dp + 3 * dp + 10 * dp, paints.text)
        }
        paints.text.textAlign = Paint.Align.LEFT
    }

    fun drawCompass(c: Canvas) {
        paints.text.textAlign = Paint.Align.CENTER; paints.text.isFakeBoldText = true; paints.text.textSize = 15 * dp
        for ((name, dir) in compassPoints) {
            proj.project(dir)?.let {
                paints.text.color = if (name.length > 1) 0x9978DCA0.toInt() else 0xFF7DDCA0.toInt()
                c.drawText(name, it[0], it[1] + 18 * dp, paints.text)
            }
        }
        paints.text.isFakeBoldText = false; paints.text.textSize = 11 * dp
        proj.project(zenithDir)?.let { paints.text.color = 0x80C8D2FF.toInt(); c.drawText("Zenith", it[0], it[1] - 6 * dp, paints.text) }

    }

    fun drawSun(c: Canvas, ctx: Ctx) {
        proj.project(ctx.frame.toEnu(Astro.fromEcliptic(ctx.sunLonDeg)))?.let {
            aim.considerAim(AimFacts.SUN, it, proj.cx, proj.cy); aim.addPick(AimFacts.SUN, it)
            paints.fill.color = 0xFFFFE27A.toInt(); c.drawCircle(it[0], it[1], 9 * dp, paints.fill)
            // its own text style: what the compass leaves behind is not there when the compass is switched off
            paints.text.textAlign = Paint.Align.CENTER; paints.text.isFakeBoldText = false
            paints.text.color = 0xFFFFE27A.toInt(); paints.text.textSize = 12 * dp; c.drawText("Sun", it[0], it[1] - 14 * dp, paints.text)
        }

    }

    /**
     * The ground below the horizon: through the rectilinear lens one translucent rectangle, turned so that its edge lies on the horizon line
     * ([GroundFill]); through the other lenses, where the horizon is a curve, the outline of the ground that [LensGround] finds.
     */
    fun drawGround(c: Canvas) {
        if (proj.lens != SkyLens.RECTILINEAR) { drawLensGround(c); return }
        ground.update(proj.right.z, proj.up.z, proj.forward.z, proj.focal, proj.cx.toDouble(), proj.cy.toDouble(), proj.width, proj.height)
        paints.fill.shader = null; paints.fill.color = 0x8C12281E.toInt()
        when (ground.kind) {
            GroundFill.ALL -> c.drawRect(0f, 0f, proj.width.toFloat(), proj.height.toFloat(), paints.fill)
            GroundFill.PART -> {
                c.save()
                c.translate(ground.x, ground.y)
                c.rotate(ground.angleDeg)
                c.drawRect(ground.left, 0f, ground.right, ground.bottom, paints.fill)
                c.restore()
            }
        }
    }

    private fun drawLensGround(c: Canvas) {
        lensGround.update(proj.right, proj.up, proj.forward, proj.zNear)
        paints.fill.shader = null; paints.fill.color = 0x8C12281E.toInt()
        when (lensGround.kind) {
            LensGround.ALL -> c.drawRect(0f, 0f, proj.width.toFloat(), proj.height.toFloat(), paints.fill)
            LensGround.LOOP, LensGround.RING -> {
                val path = groundPath; path.reset()
                path.fillType = if (lensGround.kind == LensGround.RING) Path.FillType.EVEN_ODD else Path.FillType.WINDING
                val pts = lensGround.points
                for (i in 0 until lensGround.size) {
                    proj.projectInto(pts[3 * i], pts[3 * i + 1], pts[3 * i + 2], groundAt)
                    if (i == 0 || i == lensGround.secondStart) {
                        if (i > 0) path.close()
                        path.moveTo(groundAt[0], groundAt[1])
                    } else path.lineTo(groundAt[0], groundAt[1])
                }
                path.close()
                c.drawPath(path, paints.fill)
            }
        }
    }

    companion object {
        /**
         * How much larger the stars, and the planets with them, are drawn when the view is zoomed in past 60°: computed on its own, so that the
         * planets keep their size with the stars switched off.
         */
        fun zoomOf(fovDeg: Double): Float = max(1.0, 60.0 / fovDeg).let { Math.pow(it, 0.35) }.toFloat()

        /** The height of the key to the stars' colours by distance, in dp: the labels and the info box keep above it. */
        const val KEY_DP = 44f
    }
}
