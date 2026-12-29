package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Planets
import com.cosmicapex.ui.common.BodyIcon
import com.cosmicapex.ui.common.BodyIconAtlas
import com.cosmicapex.ui.common.EnuCache
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/**
 * The planets of the Sky view: each as its picture ([BodyIcon]) with its name, and its real orbit round the Sun as seen from Earth now (a dotted closed
 * curve with two arrowheads for the direction of travel). The orbits are recomputed every 15 simulated minutes.
 */
class SkyPlanets(
    private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float,
    private val aim: SkyAim, private val dayPaths: SkyDayPaths, private val pulses: SkyPulses,
    private val icons: BodyIconAtlas,
) {

    /** The dots of the orbits: one every 6.5 dp, the first of them 0.75 dp along (the middle of what was a 1.5 dp dash with round ends). */
    private val orbitDots = DotLine(SkyPaints.ORBIT_DOT_PERIOD_DP * dp.toDouble(), 0.75 * dp)

    private var orbitStamp = Long.MIN_VALUE
    private var planetOrbits: List<EnuCache> = emptyList()

    /** The orbits are recomputed every 15 simulated minutes (Earth moves 0.01° in that time). Per frame only the ENU conversion and projection remain. */
    private fun updatePlanetOrbits(epochMillis: Long) {
        val stamp = epochMillis.floorDiv(900_000L)
        if (stamp == orbitStamp) return
        orbitStamp = stamp
        planetOrbits = Planets.all.map { EnuCache(Planets.orbitSeenFromEarth(it, epochMillis)) }
    }

    /**
     * The planets' orbits around the Sun, drawn as dotted closed curves as seen from Earth now. They are real orbits, not the
     * paths the planets trace among the stars: Venus and Mercury circle the Sun's direction, the outer planets form wide rings
     * close to the ecliptic. Small arrowheads show the direction of motion. The planet sits on its own curve. Returns true if a light pulse
     * along an orbit may have shown.
     */
    private fun drawOrbits(c: Canvas, ctx: Ctx, showPaths: Boolean, tSec: Double): Boolean {
        updatePlanetOrbits(ctx.epochMillis)
        paints.line.pathEffect = null; paints.line.strokeCap = Paint.Cap.ROUND; paints.line.strokeWidth = SkyPaints.ORBIT_DOT_DP * dp
        val enus = planetOrbits.map { it.get(ctx) }
        Planets.all.forEachIndexed { i, pl ->
            paints.line.color = (pl.color and 0x00FFFFFF) or (0x8C shl 24)
            proj.dottedPolyline(c, enus[i], orbitDots, paints.line, 60 * dp)
        }
        paints.line.pathEffect = null; paints.line.strokeCap = Paint.Cap.BUTT
        Planets.all.forEachIndexed { i, pl ->
            val orbit = enus[i]
            for (k in intArrayOf(orbit.size / 3, 2 * orbit.size / 3)) {
                val a = proj.project(orbit[k - 1]); val b = proj.project(orbit[k])
                if (a == null || b == null || !proj.onScreen(b, 4 * dp)) continue
                val len = hypot(b[0] - a[0], b[1] - a[1])
                if (len < 0.3f || len > proj.width) continue
                c.save(); c.translate(b[0], b[1]); c.rotate(Math.toDegrees(atan2(b[1] - a[1], b[0] - a[0]).toDouble()).toFloat())
                paints.path.reset(); paints.path.moveTo(5 * dp, 0f); paints.path.lineTo(-3 * dp, -3 * dp); paints.path.lineTo(-3 * dp, 3 * dp); paints.path.close()
                paints.fill.shader = null; paints.fill.color = (pl.color and 0x00FFFFFF) or (0xC8 shl 24)
                c.drawPath(paints.path, paints.fill); c.restore()
            }
        }
        return showPaths && pulses.drawOrbits(c, enus, tSec)
    }

    /**
     * The planets as pictures with names ([BodyIcon], about 14 dp, growing with the zoom: [BodyIcon.skyPlanetDp]). A bright planet is drawn a
     * little larger than a faint one, from a typical magnitude, with no phase or exact brightness. A planet without a picture stays a coloured
     * point. Returns true if a light pulse along an orbit may have shown.
     */
    fun draw(c: Canvas, ctx: Ctx, zoom: Float, showPaths: Boolean, tSec: Double): Boolean {
        if (showPaths) dayPaths.drawPlanets(c, ctx, aim.shown)
        val pulseSeen = drawOrbits(c, ctx, showPaths, tSec)
        paints.text.textSize = 12 * dp; paints.text.textAlign = Paint.Align.LEFT; paints.text.isFakeBoldText = false
        for (pl in Planets.all) {
            val e = ctx.frame.toEnu(Planets.directionEquatorial(pl, ctx.epochMillis))
            val p = proj.projectOnScreen(e, -5f) ?: continue
            aim.considerAim(pl, p, proj.cx, proj.cy); aim.addPick(pl, p)
            val dim = if (e.z < 0) 0.45f else 1f
            val icon = BodyIcon.forPlanet(pl.id)
            val r: Float
            if (icon != null) {
                val size = BodyIcon.skyPlanetDp(pl.typicalMag, zoom) * icon.scale * dp
                icons.draw(c, icon, p[0], p[1], size, dim)
                r = size / 2
            } else {
                r = max(2.4f * dp, ((3.2 - pl.typicalMag * 0.55).toFloat() * zoom * dp).coerceAtMost(8 * dp))
                paints.fill.shader = null
                paints.fill.color = (pl.color and 0x00FFFFFF) or ((255 * dim).toInt() shl 24)
                c.drawCircle(p[0], p[1], r, paints.fill)
            }
            paints.haloText(c, pl.name, p[0] + r + 4 * dp, p[1] + 4 * dp, (pl.color and 0x00FFFFFF) or ((235 * dim).toInt() shl 24), dim)
        }
        return pulseSeen
    }
}
