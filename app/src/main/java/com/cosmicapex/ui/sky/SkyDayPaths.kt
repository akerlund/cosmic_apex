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
import com.cosmicapex.ui.labels.Box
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
 * body than behind it, with an arrowhead, and the hours and the times of rise and set ([drawTimes]): on every path that is drawn, or only on the
 * chosen body's. The Sun's and the planets' samples depend only on the date in the current time zone and the observing site; the Moon's follow its
 * rises and sets ([DayPath.moonPass]).
 */
class SkyDayPaths(private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float) {

    private var cachedDay: DayPath.Window? = null
    private var dayPts: List<Vec3> = emptyList()      // ENU unit vectors of the Sun every 10 minutes of the local day (start and end of the day included)
    private var sunRise: HorizonMark? = null
    private var sunSet: HorizonMark? = null
    private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    /**
     * A rise or set on a path: where on the horizon it is and what is written there ("↑ 07:42"). Both are worked out when the path is, so a frame
     * neither computes the body's position at that moment again nor makes a new string.
     */
    private class HorizonMark(val enu: Vec3, val text: String)

    private fun mark(t: Long?, sign: String, zone: ZoneId, enuAt: (Long) -> Vec3): HorizonMark? =
        t?.let { HorizonMark(enuAt(it), "$sign ${Instant.ofEpochMilli(it).atZone(zone).format(clock)}") }

    private fun sunEnu(ctx: Ctx, t: Long): Vec3 = LocalFrame(t, ctx.latDeg, ctx.lonDeg).toEnu(Astro.fromEcliptic(Astro.sunLongitudeDeg(t)))

    private fun updateSunDay(ctx: Ctx): DayPath.Window {
        val zone = ZoneId.systemDefault()
        cachedDay?.let { if (it.matches(ctx, zone)) return it }
        val day = DayPath.Window(ctx, zone)
        dayPts = List(day.sampleCount) { sunEnu(ctx, day.sampleTime(it)) }
        val d = SunTimes.forDay(ctx.epochMillis, ctx.latDeg, ctx.lonDeg, zone)
        sunRise = mark(d.rise, "\u2191", zone) { sunEnu(ctx, it) }
        sunSet = mark(d.set, "\u2193", zone) { sunEnu(ctx, it) }
        planetDayPts = emptyList() // Rebuild on demand, even if the previous planet paths were hidden.
        cachedDay = day
        return day
    }

    /**
     * The Sun's way across the sky for the whole local day, so that you see where it is heading. See [drawDayPath]. It is brighter when the Sun is the
     * object in the crosshair or the one you tapped. It is the real diurnal path for your place and date (from the same Sun position as the marker),
     * not the yearly path along the ecliptic.
     */
    fun drawSun(c: Canvas, ctx: Ctx, shown: Any?) {
        val day = updateSunDay(ctx)
        drawDayPath(c, day, ctx.epochMillis, dayPts, SUN_RGB, shown === AimFacts.SUN, false) { t -> sunEnu(ctx, t) }
    }

    private val moonPasses = MoonPassCache()
    private var moonMarksFor: DayPath.MoonPass? = null
    private var moonRise: HorizonMark? = null
    private var moonSet: HorizonMark? = null

    private fun moonPass(ctx: Ctx): DayPath.MoonPass {
        val pass = moonPasses.at(ctx.epochMillis, ctx.latDeg, ctx.lonDeg, ZoneId.systemDefault())
        if (pass !== moonMarksFor) {
            val enuAt = { t: Long -> Moon.topocentricEnu(Ctx(t, ctx.latDeg, ctx.lonDeg)) }
            moonRise = mark(pass.rise, "\u2191", pass.span.zone, enuAt)
            moonSet = mark(pass.set, "\u2193", pass.span.zone, enuAt)
            moonMarksFor = pass
        }
        return pass
    }

    /**
     * The Moon's current pass across the sky ([DayPath.moonPass]: from its last rise or set over about a day, so that the arc is not cut at
     * midnight), drawn like the Sun's ([drawDayPath]) in the Moon's colour, brighter when [selected] (the Moon is in the crosshair, or its card
     * is the one chosen). Its rise and set are by the upper limb.
     */
    fun drawMoon(c: Canvas, ctx: Ctx, selected: Boolean) {
        val pass = moonPass(ctx)
        drawDayPath(c, pass.span, ctx.epochMillis, pass.pts, MOON_RGB, selected, false) { t -> Moon.topocentricEnu(Ctx(t, ctx.latDeg, ctx.lonDeg)) }
    }

    /**
     * One body's way across the sky over [day] (the local day, or the Moon's pass): bright from the body onwards (with an arrowhead that points the
     * way it goes), dimmer behind it, and faint below the horizon. [pts] are its east-north-up directions every 10 minutes of it, [enuAt] gives the
     * direction at any moment. A [selected] path is brighter. Unselected planets use a fainter line and omit the arrowhead. The hours and the
     * rises and sets are written afterwards, for all paths together ([drawTimes]).
     */
    private fun drawDayPath(
        c: Canvas, day: DayPath.Span, epochMillis: Long, pts: List<Vec3>, rgb: Int, selected: Boolean, planet: Boolean,
        enuAt: (Long) -> Vec3,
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
    }

    private val slots = PathTimeSlots()
    private val at = FloatArray(2)

    /**
     * The hours along the paths and the times of rise and set, after all the paths are drawn. The chosen body's come first: the one [shown] in the
     * crosshair or tapped, or the Moon when its card is open ([moonCard]). With [all] (the side menu's "Times on paths") every other path that is
     * drawn has them as well, the Sun's, the Moon's and then the planets', a little dimmer; without it only the chosen body's are written. A time
     * that would overlap one already written, or lie under [blocked] (the side menu), is left out, and its dot or ring is drawn all the same.
     * [sun] and [planets] say which paths are drawn (the Moon's goes with the Sun's).
     */
    fun drawTimes(c: Canvas, ctx: Ctx, shown: Any?, moonCard: Boolean, all: Boolean, sun: Boolean, planets: Boolean, blocked: Box?) {
        slots.reset(blocked)
        paints.text.textSize = 11 * dp; paints.text.textAlign = Paint.Align.CENTER; paints.text.isFakeBoldText = false
        val moonChosen = shown === AimFacts.MOON || moonCard
        val day = if (sun || planets) updateSunDay(ctx) else null
        val planetsDrawn = planets && day != null && day.supportsPlanetPaths
        if (planetsDrawn) updatePlanetDays(ctx, checkNotNull(day))
        val chosenPlanet = if (planetsDrawn) Planets.all.indexOfFirst { it === shown } else -1
        for (strong in booleanArrayOf(true, false)) {
            if (!strong && !all) break
            if (sun && day != null && (shown === AimFacts.SUN) == strong) times(c, day, dayPts, SUN_RGB, strong, sunRise, sunSet)
            if (sun && moonChosen == strong) { val pass = moonPass(ctx); times(c, pass.span, pass.pts, MOON_RGB, strong, moonRise, moonSet) }
            if (planetsDrawn) Planets.all.forEachIndexed { i, pl ->
                if ((i == chosenPlanet) == strong) times(c, checkNotNull(day), planetDayPts[i], pl.color and 0x00FFFFFF, strong, planetRise[i], planetSet[i])
            }
        }
        paints.text.textAlign = Paint.Align.LEFT
    }

    /**
     * One path's hours, on the samples above the horizon where the clocks show a whole hour, and its rise and set. A [strong] path (the chosen
     * body's) is written brighter than the others.
     */
    private fun times(c: Canvas, day: DayPath.Span, pts: List<Vec3>, rgb: Int, strong: Boolean, rise: HorizonMark?, set: HorizonMark?) {
        val dim = if (strong) 1f else 0.7f
        val textH = 11 * dp
        var lastX = Float.NaN; var lastY = Float.NaN
        for (mark in day.hourMarks) {
            val e = pts.getOrNull(mark.index) ?: continue
            if (e.z <= 0 || !proj.inFront(e)) continue
            proj.projectInto(e, at)
            if (!proj.onScreen(at, 8f)) continue
            paints.fill.color = ((if (strong) 0xCC else 0x88) shl 24) or rgb; c.drawCircle(at[0], at[1], 2.4f * dp, paints.fill)
            if (!lastX.isNaN() && hypot(at[0] - lastX, at[1] - lastY) <= 36 * dp) continue
            val half = paints.text.measureText(mark.label) / 2 + 2 * dp
            val base = at[1] - 9 * dp
            if (!slots.take(at[0] - half, base - textH, at[0] + half, base + 3 * dp)) continue
            paints.haloText(c, mark.label, at[0], base, ((if (strong) 0xEE else 0xB0) shl 24) or rgb, dim)
            lastX = at[0]; lastY = at[1]
        }
        for (m in arrayOf(rise, set)) {
            if (m == null || !proj.inFront(m.enu)) continue
            proj.projectInto(m.enu, at)
            if (!proj.onScreen(at, 8f)) continue
            paints.line.color = ((if (strong) 0xE6 else 0x99) shl 24) or rgb; paints.line.strokeWidth = 2f * dp
            c.drawCircle(at[0], at[1], 5 * dp, paints.line)
            val half = paints.text.measureText(m.text) / 2 + 2 * dp
            val base = at[1] + 20 * dp
            if (!slots.take(at[0] - half, base - textH, at[0] + half, base + 3 * dp)) continue
            paints.haloText(c, m.text, at[0], base, ((if (strong) 0xFF else 0xC0) shl 24) or rgb, dim)
        }
    }

    private var planetDayPts: List<List<Vec3>> = emptyList()   // per planet: ENU directions every 10 minutes of the local day, from the planet's own position at each moment
    private var planetRise: List<HorizonMark?> = emptyList()
    private var planetSet: List<HorizonMark?> = emptyList()

    private fun updatePlanetDays(ctx: Ctx, day: DayPath.Window) {
        if (planetDayPts.isNotEmpty()) return
        val n = day.sampleCount
        val frames = List(n) { LocalFrame(day.sampleTime(it), ctx.latDeg, ctx.lonDeg) }
        planetDayPts = Planets.all.map { pl -> List(n) { frames[it].toEnu(Planets.directionEquatorial(pl, day.sampleTime(it))) } }
        val crossings = planetDayPts.map { pts -> DayPath.crossings(DoubleArray(pts.size) { pts[it].z }, day.startMs, DayPath.STEP_MS) }
        val enuAt = Planets.all.map { pl -> { t: Long -> LocalFrame(t, ctx.latDeg, ctx.lonDeg).toEnu(Planets.directionEquatorial(pl, t)) } }
        planetRise = crossings.mapIndexed { i, it -> mark(it.rise, "\u2191", day.zone, enuAt[i]) }
        planetSet = crossings.mapIndexed { i, it -> mark(it.set, "\u2193", day.zone, enuAt[i]) }
    }

    /** Each planet's path across the sky today, in its own colour and fainter than the Sun's. The selected planet's is as bright as the Sun's. */
    fun drawPlanets(c: Canvas, ctx: Ctx, shown: Any?) {
        val day = updateSunDay(ctx)
        if (!day.supportsPlanetPaths) return
        updatePlanetDays(ctx, day)
        Planets.all.forEachIndexed { i, pl ->
            drawDayPath(c, day, ctx.epochMillis, planetDayPts[i], pl.color and 0x00FFFFFF, shown === pl, true) { t ->
                LocalFrame(t, ctx.latDeg, ctx.lonDeg).toEnu(Planets.directionEquatorial(pl, t))
            }
        }
    }

    private companion object {
        /** The Sun's colour along its path, warm yellow. */
        const val SUN_RGB = 0xFFE27A

        /** The Moon's colour in its card and label, pale blue-white beside the Sun's warm yellow. */
        const val MOON_RGB = 0xE8ECFF
    }
}
