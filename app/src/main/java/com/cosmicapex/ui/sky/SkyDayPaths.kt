package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.SunTimes
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.NearClip
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The way the Sun, the Moon and the planets cross the sky during the local day: a line through their positions every 10 minutes, brighter ahead of the
 * body than behind it, with an arrowhead, and (for the selected one) the hours and the times of rise and set. The Sun's and the planets' samples
 * depend only on the date in the current time zone and the observing site; the Moon's follow its rises and sets ([DayPath.moonPass]).
 */
class SkyDayPaths(private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float) {

    private var cachedDay: DayPath.Window? = null
    private var dayPts: List<Vec3> = emptyList()      // ENU unit vectors of the Sun every 10 minutes of the local day (start and end of the day included)
    private var dayRise: Long? = null
    private var daySet: Long? = null
    private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    private fun sunEnu(ctx: Ctx, t: Long): Vec3 = LocalFrame(t, ctx.latDeg, ctx.lonDeg).toEnu(Astro.fromEcliptic(Astro.sunLongitudeDeg(t)))

    private fun updateSunDay(ctx: Ctx): DayPath.Window {
        val zone = ZoneId.systemDefault()
        cachedDay?.let { if (it.matches(ctx, zone)) return it }
        val day = DayPath.Window(ctx, zone)
        dayPts = List(day.sampleCount) { sunEnu(ctx, day.sampleTime(it)) }
        val d = SunTimes.forDay(ctx.epochMillis, ctx.latDeg, ctx.lonDeg, zone)
        dayRise = d.rise; daySet = d.set
        planetDayPts = emptyList() // Rebuild on demand, even if the previous planet paths were hidden.
        cachedDay = day
        return day
    }

    /**
     * The Sun's way across the sky for the whole local day, so that you see where it is heading. See [drawDayPath]. When the Sun is the object in the
     * crosshair or the one you tapped, the hours are marked and the moments of sunrise and sunset are shown on the horizon.
     * It is the real diurnal path for your place and date (from the same Sun position as the marker), not the yearly path along the ecliptic.
     */
    fun drawSun(c: Canvas, ctx: Ctx, shown: Any?) {
        val day = updateSunDay(ctx)
        drawDayPath(c, day, ctx.epochMillis, dayPts, 0xFFE27A, shown === AimFacts.SUN, false, { t -> sunEnu(ctx, t) }, dayRise, daySet)
    }

    // built again when it no longer holds (at the Moon's next rise or set; where it stays up or down, on the hour), when the time goes
    // back before it, or when the place or time zone changes
    private var moonPass: DayPath.MoonPass? = null
    private var moonLat = 0L
    private var moonLon = 0L

    /**
     * The Moon's current pass across the sky ([DayPath.moonPass]: from its last rise or set over about a day, so that the arc is not cut at
     * midnight), drawn like the Sun's ([drawDayPath]) in the Moon's colour. When [selected] (the Moon is in the crosshair, or its card is
     * the one chosen) the hours are marked and the moonrise and moonset in the pass are shown, by the upper limb.
     */
    fun drawMoon(c: Canvas, ctx: Ctx, selected: Boolean) {
        val zone = ZoneId.systemDefault()
        val lat = Math.round(ctx.latDeg * 10); val lon = Math.round(ctx.lonDeg * 10)
        var pass = moonPass
        if (pass == null || pass.span.zone != zone || lat != moonLat || lon != moonLon || !pass.holds(ctx.epochMillis)) {
            pass = DayPath.moonPass(ctx.epochMillis, ctx.latDeg, ctx.lonDeg, zone)
            moonPass = pass; moonLat = lat; moonLon = lon
        }
        drawDayPath(
            c, pass.span, ctx.epochMillis, pass.pts, MOON_RGB, selected, false,
            { t -> Moon.topocentricEnu(Ctx(t, ctx.latDeg, ctx.lonDeg)) }, pass.rise, pass.set,
        )
    }

    /**
     * One body's way across the sky over [day] (the local day, or the Moon's pass): bright from the body onwards (with an arrowhead that points the
     * way it goes), dimmer behind it, and faint below the horizon. [pts] are its east-north-up directions every 10 minutes of it, [enuAt] gives the direction at any moment.
     * [selected] marks hours and horizon crossings. Unselected planets use a fainter line and omit the arrowhead.
     */
    private fun drawDayPath(
        c: Canvas, day: DayPath.Span, epochMillis: Long, pts: List<Vec3>, rgb: Int, selected: Boolean, planet: Boolean,
        enuAt: (Long) -> Vec3, rise: Long?, set: Long?,
    ) {
        if (pts.size < 2) return
        val sel = selected
        val warm = rgb
        val nowF = day.position(epochMillis)
        val light = planet && !sel
        paints.line.pathEffect = null; paints.line.strokeCap = Paint.Cap.ROUND
        for (i in 0 until pts.size - 1) {
            val seg = NearClip.segment(pts[i], pts[i + 1], proj.forward, proj.zNear) ?: continue
            val p = proj.projectClipped(seg.first); val q = proj.projectClipped(seg.second)
            if (hypot(q[0] - p[0], q[1] - p[1]) > proj.width) continue
            val above = pts[i].z + pts[i + 1].z > 0
            val future = i + 1 > nowF
            val a = when {
                above && future -> if (sel) 0xE6 else if (light) 0x6E else 0x99
                above -> if (sel) 0x70 else if (light) 0x2C else 0x48
                future -> if (sel) 0x55 else if (light) 0x22 else 0x2E
                else -> if (sel) 0x33 else if (light) 0x12 else 0x1C
            }
            paints.line.color = (a shl 24) or warm
            paints.line.strokeWidth = (if (above && future) (if (light) 1.8f else 2.6f) else (if (light) 1.1f else 1.6f)) * dp
            c.drawLine(p[0], p[1], q[0], q[1], paints.line)
        }
        paints.line.strokeCap = Paint.Cap.BUTT

        // Arrowhead: a little ahead of the body on the screen (about 44 dp), pointing along the way it goes.
        val here = if (light) null else proj.project(enuAt(epochMillis))
        if (here != null) {
            var k = floor(nowF).toInt() + 1
            var tip: FloatArray? = null; var from: FloatArray? = null
            while (k in 1 until pts.size && k < nowF + 36) {
                val q = proj.project(pts[k])
                if (q == null) { k++; continue }
                if (hypot(q[0] - here[0], q[1] - here[1]) >= 44 * dp) { tip = q; from = proj.project(pts[k - 1]); break }
                k++
            }
            if (tip != null && from != null && proj.onScreen(tip, 6f)) {
                val ang = atan2((tip[1] - from[1]).toDouble(), (tip[0] - from[0]).toDouble())
                paints.line.color = (0xE6 shl 24) or warm; paints.line.strokeWidth = 2.4f * dp; paints.line.strokeCap = Paint.Cap.ROUND
                for (sgn in intArrayOf(-1, 1)) c.drawLine(tip[0], tip[1], tip[0] - 9 * dp * cos(ang + sgn * 0.5).toFloat(), tip[1] - 9 * dp * sin(ang + sgn * 0.5).toFloat(), paints.line)
                paints.line.strokeCap = Paint.Cap.BUTT
            }
        }
        if (!sel) return

        // Selected: the hours along the path above the horizon, and the horizon crossings with their times.
        paints.text.textSize = 11 * dp; paints.text.textAlign = Paint.Align.CENTER; paints.text.isFakeBoldText = false
        var last: FloatArray? = null
        for (idx in 0 until pts.size step 6) {
            val e = pts[idx]
            if (e.z <= 0) continue
            val p = proj.project(e) ?: continue
            if (!proj.onScreen(p, 8f)) continue
            paints.fill.color = (0xCC shl 24) or warm; c.drawCircle(p[0], p[1], 2.4f * dp, paints.fill)
            if (last == null || hypot(p[0] - last[0], p[1] - last[1]) > 36 * dp) {
                val hour = Instant.ofEpochMilli(day.sampleTime(idx)).atZone(day.zone).hour
                paints.haloText(c, "$hour", p[0], p[1] - 9 * dp, (0xEE shl 24) or warm)
                last = p
            }
        }
        fun horizon(t: Long?, mark: String) {
            val at = t ?: return
            val p = proj.project(enuAt(at)) ?: return
            if (!proj.onScreen(p, 8f)) return
            paints.line.color = (0xE6 shl 24) or warm; paints.line.strokeWidth = 2f * dp; c.drawCircle(p[0], p[1], 5 * dp, paints.line)
            paints.haloText(c, "$mark ${Instant.ofEpochMilli(at).atZone(day.zone).format(clock)}", p[0], p[1] + 20 * dp, (0xFF shl 24) or warm)
        }
        horizon(rise, "↑"); horizon(set, "↓")
        paints.text.textAlign = Paint.Align.LEFT
    }

    private var planetDayPts: List<List<Vec3>> = emptyList()   // per planet: ENU directions every 10 minutes of the local day, from the planet's own position at each moment
    private var planetRise: List<Long?> = emptyList()
    private var planetSet: List<Long?> = emptyList()

    private fun updatePlanetDays(ctx: Ctx, day: DayPath.Window) {
        if (planetDayPts.isNotEmpty()) return
        val n = day.sampleCount
        val frames = List(n) { LocalFrame(day.sampleTime(it), ctx.latDeg, ctx.lonDeg) }
        planetDayPts = Planets.all.map { pl -> List(n) { frames[it].toEnu(Planets.directionEquatorial(pl, day.sampleTime(it))) } }
        val crossings = planetDayPts.map { pts -> DayPath.crossings(DoubleArray(pts.size) { pts[it].z }, day.startMs, DayPath.STEP_MS) }
        planetRise = crossings.map { it.rise }
        planetSet = crossings.map { it.set }
    }

    /** Each planet's path across the sky today, in its own colour and fainter than the Sun's. The selected planet's is as bright as the Sun's, with hours and rise and set. */
    fun drawPlanets(c: Canvas, ctx: Ctx, shown: Any?) {
        val day = updateSunDay(ctx)
        if (!day.supportsPlanetPaths) return
        updatePlanetDays(ctx, day)
        Planets.all.forEachIndexed { i, pl ->
            drawDayPath(
                c, day, ctx.epochMillis, planetDayPts[i], pl.color and 0x00FFFFFF, shown === pl, true,
                { t -> LocalFrame(t, ctx.latDeg, ctx.lonDeg).toEnu(Planets.directionEquatorial(pl, t)) }, planetRise[i], planetSet[i],
            )
        }
    }

    private companion object {
        /** The Moon's colour in its card and label, pale blue-white beside the Sun's warm yellow. */
        const val MOON_RGB = 0xE8ECFF
    }
}
