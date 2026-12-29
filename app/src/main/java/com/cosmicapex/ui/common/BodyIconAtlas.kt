package com.cosmicapex.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.ceil

/**
 * Draws the [BodyIcon] pictures. Each drawable is drawn once into a bitmap at the largest size it is ever shown ([BodyIcon.LARGEST_DP]),
 * with mipmaps, and then drawn scaled: a vector drawable drawn at a new size every frame would be redrawn into its cache each time the
 * zoom changes. A frame allocates nothing; the first frame that shows a picture makes its bitmap.
 */
class BodyIconAtlas(private val context: Context, private val dp: Float) {
    private val bitmaps = arrayOfNulls<Bitmap>(BodyIcon.entries.size)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    private fun bitmap(icon: BodyIcon): Bitmap? {
        bitmaps[icon.ordinal]?.let { return it }
        val drawable = context.getDrawable(icon.res) ?: return null
        val side = ceil(BodyIcon.LARGEST_DP * dp).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, side, side)
        drawable.draw(Canvas(b))
        b.setHasMipMap(true)
        bitmaps[icon.ordinal] = b
        return b
    }

    /** Draws [icon] centred on ([x], [y]), [size] px wide and high, at opacity [alpha] (0 to 1). */
    fun draw(c: Canvas, icon: BodyIcon, x: Float, y: Float, size: Float, alpha: Float) {
        if (alpha < 0.01f || size < 1f) return
        val b = bitmap(icon) ?: return
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        val h = size / 2
        dst.set(x - h, y - h, x + h, y + h)
        c.drawBitmap(b, null, dst, paint)
    }
}
