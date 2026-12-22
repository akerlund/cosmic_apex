package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.Colors
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The two light pulses of the Sky view: one runs along the ecliptic the way the Sun moves, and one along each planet's orbit the way the planet
 * travels. Both are a streak with a glowing ball at its head. They only move while a pulse is running and on the screen, which is what lets the
 * view rest between them: each draw returns whether any part of a pulse may have shown (see [SkyProjection.segmentMayShow]).
 */
class SkyPulses(private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float) {

    /**
     * Pulse along the ecliptic: a streak of light with a glowing ball at its tip leaves the Sun and travels in the direction the Sun moves, i.e. increasing
     * ecliptic longitude (eastwards, about 1° per day), so that you see which way the "path of the Sun" goes. 3.6 s of motion, then a pause,
     * with a period of 6 s. Uses the same longitude and frame as the Sun marker and the ecliptic line. Returns true if any part of it may have shown.
     */
    fun drawSun(c: Canvas, frame: LocalFrame, sunLon: Double, tSec: Double): Boolean {
        val period = SkyView.SUN_PULSE_PERIOD_S
        val active = SkyView.SUN_PULSE_ACTIVE_S
        val ph = tSec % period
        if (ph > active) return false
        var seen = false
        val u = ph / active
        val head = u * 110.0                      // degrees from the Sun
        val tail = 16.0
        val env = sin(PI * u)                // fades in and out
        val steps = 24
        paints.line.pathEffect = null
        paints.line.strokeCap = Paint.Cap.ROUND
        var prev: FloatArray? = null
        for (i in 0..steps) {
            val s = head - tail + tail * i / steps   // from tail (i = 0) to head (i = steps)
            if (s < 0) { prev = null; continue }     // the streak grows out of the Sun
            val p = proj.project(frame.toEnu(Astro.fromEcliptic(sunLon + s)))
            if (p != null && prev != null && hypot(p[0] - prev[0], p[1] - prev[1]) < proj.width) {
                val f = i.toFloat() / steps
                paints.line.color = (0x00FFCC4D) or ((f * f * 235 * env).toInt().coerceIn(0, 255) shl 24)
                paints.line.strokeWidth = (1.5f + 3f * f) * dp
                c.drawLine(prev[0], prev[1], p[0], p[1], paints.line)
                if (!seen) seen = proj.segmentMayShow(prev[0], prev[1], p[0], p[1], paints.line.strokeWidth)
            }
            prev = p
        }
        paints.line.strokeCap = Paint.Cap.BUTT

        // Ball at the head: soft glow with a bright core, so that the streak looks like a comet travelling the way the Sun moves.
        val tip = proj.project(frame.toEnu(Astro.fromEcliptic(sunLon + head)))
        if (tip != null && proj.onScreen(tip)) {
            val a = env.toFloat().coerceIn(0f, 1f)
            paints.glow.shader = RadialGradient(
                tip[0], tip[1], 15 * dp, ((220 * a).toInt() shl 24) or 0x00FFCC4D, 0x00FFCC4D, Shader.TileMode.CLAMP,
            )
            c.drawCircle(tip[0], tip[1], 15 * dp, paints.glow)
            paints.glow.shader = null
            paints.fill.color = ((255 * a).toInt() shl 24) or 0x00FFF3C4
            c.drawCircle(tip[0], tip[1], 4.5f * dp, paints.fill)
            seen = true
        }
        return seen
    }

    /**
     * A light pulse along each planet's orbit: a streak with a glowing ball at its head leaves the planet and runs a quarter of a lap the way the planet
     * travels round the Sun (the orbit's samples run in that direction), as the pulse along the ecliptic leaves the Sun. The planets take turns
     * (see [OrbitPulse]), so there are never more than two at once. It follows the dotted orbit, which is the real orbit seen from Earth now.
     * Returns true if any part of a pulse may have shown.
     */
    fun drawOrbits(c: Canvas, enus: List<List<Vec3>>, tSec: Double): Boolean {
        val count = Planets.all.size
        var seen = false
        paints.line.pathEffect = null; paints.line.strokeCap = Paint.Cap.ROUND
        Planets.all.forEachIndexed { i, pl ->
            val u = OrbitPulse.progress(tSec, i, count)
            if (u < 0.0) return@forEachIndexed
            val orbit = enus[i]
            val lap = (orbit.size - 1).toDouble()
            val head = u * OrbitPulse.REACH * lap
            val tail = OrbitPulse.TAIL * lap
            val env = sin(PI * u)
            val rgb = pl.color and 0x00FFFFFF
            val steps = 16
            var prev: FloatArray? = null
            for (k in 0..steps) {
                val at = head - tail + tail * k / steps
                if (at < 0.0) { prev = null; continue }          // the streak grows out of the planet
                val q = proj.project(OrbitPulse.pointAt(orbit, at))
                if (q != null && prev != null && hypot(q[0] - prev[0], q[1] - prev[1]) < proj.width) {
                    val f = k.toFloat() / steps
                    paints.line.color = rgb or ((f * f * 230 * env).toInt().coerceIn(0, 255) shl 24)
                    paints.line.strokeWidth = (1.2f + 2.4f * f) * dp
                    c.drawLine(prev[0], prev[1], q[0], q[1], paints.line)
                    if (!seen) seen = proj.segmentMayShow(prev[0], prev[1], q[0], q[1], paints.line.strokeWidth)
                }
                prev = q
            }
            val tip = proj.project(OrbitPulse.pointAt(orbit, head))
            if (tip != null && proj.onScreen(tip)) {
                val a = env.toFloat().coerceIn(0f, 1f)
                paints.glow.shader = RadialGradient(tip[0], tip[1], 11 * dp, ((210 * a).toInt() shl 24) or rgb, rgb, Shader.TileMode.CLAMP)
                c.drawCircle(tip[0], tip[1], 11 * dp, paints.glow)
                paints.glow.shader = null
                paints.fill.color = ((255 * a).toInt() shl 24) or Colors.lighten(rgb)
                c.drawCircle(tip[0], tip[1], 3.2f * dp, paints.fill)
                seen = true
            }
        }
        paints.line.strokeCap = Paint.Cap.BUTT
        return seen
    }
}
