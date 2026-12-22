package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface

/**
 * The few Paint objects and the Path that the sky's layers share. They are made once, because making them in `onDraw` would allocate on every
 * frame, and every layer sets the colour and width it needs before it draws (so none of them can rely on what another layer left behind).
 */
class SkyPaints(private val dp: Float) {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * For radial gradients only: the soft glows of the pulses' heads, the regions, the black hole and the Moon. A paint's alpha multiplies
     * its shader's, so this paint's alpha is never set and stays 255: each gradient is drawn with exactly the alpha written in its colours.
     * With [fill] the glows took on whatever alpha the layer before had left, such as the ground's 140.
     */
    val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    val path = Path()

    /**
     * A galaxy: a top-heavy profile (bright core, extended disc) as a unit circle, so it is scaled, rotated and tinted per stamp.
     * Used by the Andromeda Galaxy and by the landmark galaxies.
     */
    val galaxy = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0xFFFFFFFF.toInt(), 0xA6FFFFFF.toInt(), 0x59FFFFFF, 0x29FFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 0.12f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP,
        )
    }

    private val tints = HashMap<Int, PorterDuffColorFilter>()

    /** A colour filter that tints a white unit gradient to [color]. One per colour, made when first asked for. */
    fun tint(color: Int): PorterDuffColorFilter = tints.getOrPut(color) { PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) }

    companion object {
        /** The planets' orbits are dots: this wide (the diameter of a round dot), one every [ORBIT_DOT_PERIOD_DP]. See [DotLine]. */
        const val ORBIT_DOT_DP = 2.2f
        const val ORBIT_DOT_PERIOD_DP = 6.5
    }

    /** Long dashes: the lines of the Sun's and the planets' paths. */
    val dash = DashPathEffect(floatArrayOf(6 * dp, 6 * dp), 0f)


    /** Text with a dark outline, so that it stays readable over the dotted orbit lines and the Milky Way. */
    fun haloText(c: Canvas, s: String, x: Float, y: Float, color: Int, dim: Float = 1f) {
        text.style = Paint.Style.STROKE; text.strokeWidth = 3.6f * dp; text.strokeJoin = Paint.Join.ROUND
        text.color = ((0xE6 * dim).toInt() shl 24) or 0x050816
        c.drawText(s, x, y, text)
        text.style = Paint.Style.FILL; text.strokeWidth = 0f
        text.color = color
        c.drawText(s, x, y, text)
    }
}
