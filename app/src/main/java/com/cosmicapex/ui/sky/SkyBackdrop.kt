package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.Stars
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.EnuCache
import com.cosmicapex.ui.common.NearClip
import kotlin.math.max

/**
 * What is always there behind the markers of the Sky view: the ground below the horizon, the guide lines (altitude circles, horizon, ecliptic),
 * the constellation lines, the stars, the compass points and the Sun. The lines that do not depend on the time or the place are built once.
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

    private fun line(c: Canvas, pts: List<Vec3>) = proj.polyline(c, pts, paints.path, paints.line)

    /** The altitude circles (30° and 60°), the horizon, the ecliptic and, when the Milky Way band is off, the galactic plane. */
    fun drawGuides(c: Canvas, ctx: Ctx, showMilkyWay: Boolean, galacticEnu: EnuCache) {
        // altitude circles 30° and 60°
        paints.line.strokeWidth = 1 * dp; paints.line.color = 0x1F7890DC; paints.line.pathEffect = null
        for (ring in altitudeRings) line(c, ring)
        // horizon
        paints.line.color = 0xB378DCA0.toInt(); paints.line.strokeWidth = 1.5f * dp
        line(c, horizonPts)
        // ecliptic and galactic plane
        paints.line.pathEffect = paints.dash; paints.line.strokeWidth = 1.2f * dp
        paints.line.color = 0x73FFCC4D; line(c, eclipticEnu.get(ctx))
        if (!showMilkyWay) { paints.line.color = 0x66B98CFF; line(c, galacticEnu.get(ctx)) }
        paints.line.pathEffect = null
    }

    fun drawConstellations(c: Canvas, frame: LocalFrame) {
        paints.line.color = 0x4796AAFF; paints.line.strokeWidth = 1 * dp
        for ((a, b) in Stars.lines) {
            val seg = NearClip.segment(frame.toEnu(a.dir), frame.toEnu(b.dir), proj.forward, proj.zNear) ?: continue
            val p = proj.projectClipped(seg.first); val q = proj.projectClipped(seg.second)
            c.drawLine(p[0], p[1], q[0], q[1], paints.line)
        }

    }

    /** The stars; returns the zoom factor of the star size, which the planets use too. */
    fun drawStars(c: Canvas, frame: LocalFrame, fovDeg: Double): Float {
        val zoom = max(1.0, 60.0 / fovDeg).let { Math.pow(it, 0.35) }.toFloat()
        paints.text.textSize = 11 * dp; paints.text.textAlign = Paint.Align.LEFT
        for (s in Stars.all) {
            val e = frame.toEnu(s.dir)
            val p = proj.projectOnScreen(e, -5f) ?: continue
            aim.considerAim(s, p, proj.cx, proj.cy); aim.addPick(s, p)
            val r = max(0.8, 3.2 - s.mag * 0.55).toFloat() * zoom * dp * 0.9f
            paints.fill.shader = null
            paints.fill.color = if (e.z < 0) 0x59C8D2FF else 0xFFFFFFFF.toInt()
            c.drawCircle(p[0], p[1], r, paints.fill)
            if (s.mag < 1.3 || fovDeg < 50) {
                paints.text.color = 0x8CC8D2FF.toInt()
                c.drawText(s.name, p[0] + r + 3 * dp, p[1] + 4 * dp, paints.text)
            }
        }
        return zoom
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
            paints.text.color = 0xFFFFE27A.toInt(); paints.text.textSize = 12 * dp; c.drawText("Sun", it[0], it[1] - 14 * dp, paints.text)
        }

    }

    /** The ground below the horizon: one translucent rectangle, turned so that its edge lies on the horizon line (see [GroundFill]). */
    fun drawGround(c: Canvas) {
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
}
