package com.cosmicapex.ui.space

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Draws one velocity vector as a light trail (style 02, see [LightTrail] for the geometry and the rules): a thin glowing line whose light
 * grows from the origin, small points of light that run along it, and a double open arrowhead with its tip exactly at B.
 *
 * Everything is worked out in logical pixels (dp) and the canvas is scaled by the screen's density exactly once, so the line widths, the
 * heads and the glow look the same on every screen. A frame with the camera still allocates nothing: the glow's layers are worked out once,
 * the gradients are built once per colour (the two along the line again only when its length changes), and the arrowheads are paths that
 * never change, because the rotation and the scale are in the canvas.
 */
class LightTrailPainter(private val dp: Float) {

    /**
     * The shaders of one colour. The two that run along the line are built for the line's length, and a new pair is made when the length
     * changes: a shader that has been used in a drawing is never changed afterwards (on Android 8 and 9 that would change the arrows that were
     * drawn earlier in the same frame). With the camera still the length is the same every frame, so nothing is allocated. The round ones
     * have the radius 1 and the canvas gives them their size.
     */
    private class Palette(color: Int) {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)

        private fun toward(white: Double, alpha: Double): Int =
            Color.argb((alpha * 255).roundToInt().coerceIn(0, 255), lift(r, white), lift(g, white), lift(b, white))

        private fun lift(n: Int, white: Double) = (n + (255 - n) * white).roundToInt().coerceIn(0, 255)

        private fun ramp(white: Double, length: Float) = LinearGradient(
            0f, 0f, length, 0f,
            IntArray(4) { toward(white, LightTrail.LINE_OPACITY[it]) },
            FloatArray(4) { LightTrail.LINE_STOPS[it].toFloat() },
            Shader.TileMode.CLAMP,
        )

        private var rampLength = -1f

        /** The line's colour, brighter along it, and its near-white core, for a line of [length]. */
        var tint: LinearGradient = ramp(0.0, 1f); private set
        var core: LinearGradient = ramp(0.84, 1f); private set

        fun fit(length: Float) {
            if (kotlin.math.abs(length - rampLength) < 0.01f) return
            tint = ramp(0.0, length); core = ramp(0.84, length); rampLength = length
        }

        /** The point of light's halo: nearly white in the middle, then the colour, then nothing (radius 1 = [LightTrail.PULSE_HALO_RADIUS]). */
        val halo = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(toward(0.72, 0.97), toward(0.16, 0.9), toward(0.0, 0.32), toward(0.0, 0.068), toward(0.0, 0.0)),
            floatArrayOf(0f, 0.18f, 0.42f, 0.74f, 1f),
            Shader.TileMode.CLAMP,
        )

        /** The soft bloom behind the head (radius 1 = [LightTrail.HEAD_HALO]). */
        val bloom = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(
                toward(0.0, LightTrail.HEAD_HALO_OPACITY), toward(0.0, LightTrail.HEAD_HALO_OPACITY * 0.57),
                toward(0.0, LightTrail.HEAD_HALO_OPACITY * 0.08), toward(0.0, 0.0),
            ),
            floatArrayOf(0f, 0.44f, 0.8f, 1f),
            Shader.TileMode.CLAMP,
        )

        val headFill = toward(0.93, 1.0)
        val diamond = toward(0.82, 1.0)
        val solid = Color.rgb(r, g, b)
    }

    private val palettes = HashMap<Int, Palette>()
    private val pulseBuf = DoubleArray(2 * LightTrail.PULSE_LIMIT)

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    // the glow: widths and strengths of the layers, widest first
    private class Layers(g: LightTrail.Glow) {
        val width = FloatArray(g.layers) { (2 * LightTrail.glowRadius(g, g.layers - it)).toFloat() }
        val alpha = FloatArray(g.layers) { LightTrail.glowAlpha(g, g.layers - it).toFloat() }
    }

    private val lineLayers = Layers(LightTrail.LINE_GLOW)
    private val headLayers = Layers(LightTrail.HEAD_GLOW)

    // the heads in their own coordinates: the tip of the front head at (0, 0), the arrow comes from the left
    private val outline = arrayOfNulls<Path>(3)
    private val body = arrayOfNulls<Path>(3)
    private val diamondPath = Path().apply { moveTo(-3.5f, 0f); lineTo(0f, -0.56f); lineTo(2f, 0f); lineTo(0f, 0.56f); close() }

    init {
        val back = LightTrail.HEAD_DEPTH.toFloat()
        val side = LightTrail.HEAD_HALF_WIDTH.toFloat()
        val inset = LightTrail.HEAD_INSET.toFloat()
        val gap = LightTrail.HEAD_GAP.toFloat()
        for (count in 1..2) {
            outline[count] = Path().apply { for (i in 0 until count) { val x = -i * gap; moveTo(x - back, -side); lineTo(x, 0f); lineTo(x - back, side) } }
            // the filled head has a notch: an inset vee, so that the background shows between the two strokes
            body[count] = Path().apply {
                for (i in 0 until count) { val x = -i * gap; moveTo(x, 0f); lineTo(x - back, side); lineTo(x - inset, 0f); lineTo(x - back, -side); close() }
            }
        }
    }

    private fun a8(a: Float) = (a * 255f + 0.5f).toInt().coerceIn(0, 255)

    /**
     * Draws the trail from A ([ax], [ay]) to B ([bx], [by]), in screen pixels, in [color]. [timeSec] is the shared monotonic time,
     * [phase] a number between 0 and 1 that belongs to the vector ([LightTrail.phaseOf]), [reduced] stops the points, [endClipped] says that
     * B was cut off at the edge of the screen (so no head is drawn there) and [opacity] weakens the whole trail. Returns true if points of
     * light are moving, so that the caller knows that it has to keep drawing frames.
     */
    fun draw(
        c: Canvas, ax: Float, ay: Float, bx: Float, by: Float, color: Int,
        timeSec: Double, phase: Double, reduced: Boolean, endClipped: Boolean, opacity: Float,
    ): Boolean {
        val d = dp.toDouble()
        val g = LightTrail.geometry(ax / d, ay / d, bx / d, by / d, endClipped) ?: return false
        val base = opacity.coerceIn(0f, 1f)
        if (base <= 0f) return false
        val pal = palettes.getOrPut(color and 0xFFFFFF) { Palette(color) }
        val n = LightTrail.pulses(g, timeSec, phase, reduced, pulseBuf)

        c.save()
        try {
            c.translate(ax, ay)
            c.rotate(Math.toDegrees(g.angle).toFloat())
            c.scale(dp, dp)                                  // from here on everything is in logical pixels
            val shaft = g.shaft.toFloat()

            // the line: a soft glow, the colour, and a near-white core
            pal.fit(shaft)
            line.strokeCap = Paint.Cap.BUTT
            line.shader = pal.tint
            val strength = min(1.0, g.length / 24.0).toFloat()
            for (i in lineLayers.width.indices) {
                val a = a8(base * strength * lineLayers.alpha[i])
                if (a == 0) continue
                line.alpha = a; line.strokeWidth = lineLayers.width[i]
                c.drawLine(0f, 0f, shaft, 0f, line)
            }
            line.alpha = a8(base); line.strokeWidth = min(LightTrail.LINE_COLOR_WIDTH, 0.6 + g.length * 0.05).toFloat()
            c.drawLine(0f, 0f, shaft, 0f, line)
            line.shader = pal.core
            line.alpha = a8(base * 0.93f); line.strokeWidth = LightTrail.LINE_CORE_WIDTH.toFloat()
            c.drawLine(0f, 0f, shaft, 0f, line)
            line.shader = null

            for (i in 0 until n) pulse(c, pal, pulseBuf[2 * i].toFloat(), (base * pulseBuf[2 * i + 1]).toFloat())
            if (g.count > 0) head(c, pal, g.length.toFloat(), g.scale.toFloat(), g.count, base)
        } finally {
            c.restore()
        }
        return n > 0 && !reduced
    }

    /** A point of light: a halo, a thin bright streak and a white centre. */
    private fun pulse(c: Canvas, pal: Palette, x: Float, a: Float) {
        if (a <= 0.004f) return
        c.save()
        c.translate(x, 0f)
        c.save(); c.scale(LightTrail.PULSE_HALO_RADIUS.toFloat(), LightTrail.PULSE_HALO_RADIUS.toFloat())
        fill.shader = pal.halo; fill.alpha = a8(a)
        c.drawCircle(0f, 0f, 1f, fill)
        c.restore()
        fill.shader = null
        fill.color = (pal.diamond and 0x00FFFFFF) or (a8(a * 0.9f) shl 24)
        c.drawPath(diamondPath, fill)
        fill.color = (0xFFFFFF) or (a8(a) shl 24)
        c.drawCircle(0f, 0f, LightTrail.PULSE_RADIUS.toFloat(), fill)
        c.restore()
    }

    /** The head: a bloom, a glow of the colour round the strokes, and the near-white notched vee, with its tip at B. */
    private fun head(c: Canvas, pal: Palette, length: Float, scale: Float, count: Int, base: Float) {
        c.save()
        c.translate(length, 0f)
        c.scale(scale, scale)
        // the bloom sits in the middle of the heads
        val cx = -(LightTrail.HEAD_DEPTH + (count - 1) * LightTrail.HEAD_GAP).toFloat() / 2f
        c.save(); c.translate(cx, 0f); c.scale(LightTrail.HEAD_HALO.toFloat(), LightTrail.HEAD_HALO.toFloat())
        fill.shader = pal.bloom; fill.alpha = a8(base)
        c.drawCircle(0f, 0f, 1f, fill)
        c.restore()
        fill.shader = null
        // the glow: wide faint strokes of the colour along the two sides of each vee
        line.shader = null
        line.strokeCap = Paint.Cap.ROUND; line.strokeJoin = Paint.Join.ROUND
        val path = checkNotNull(outline[count]) { "no head outline for $count arrowheads" }
        for (i in headLayers.width.indices) {
            val a = a8(base * headLayers.alpha[i])
            if (a == 0) continue
            line.color = (pal.solid and 0x00FFFFFF) or (a shl 24)
            line.strokeWidth = headLayers.width[i]
            c.drawPath(path, line)
        }
        line.strokeCap = Paint.Cap.BUTT; line.strokeJoin = Paint.Join.MITER
        fill.color = (pal.headFill and 0x00FFFFFF) or (a8(base) shl 24)
        c.drawPath(checkNotNull(body[count]) { "no head body for $count arrowheads" }, fill)
        c.restore()
    }
}
