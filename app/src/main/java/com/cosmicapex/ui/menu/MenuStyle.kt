package com.cosmicapex.ui.menu

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build

/** The colours and type of the two bottom menus (Vectors and Settings), from the design in `assets/brand/reference/bottom-menus-layout.svg`. */
object MenuStyle {
    val INACTIVE = 0xFFBACEFF.toInt()               // icon, text and arrow of a menu button that is not open
    val ACTIVE = 0xFF81F8FA.toInt()                 // the open one
    val BODY = 0xFFEEF4FF.toInt()                   // text of the rows
    val HELP = 0xFFA9BADF.toInt()                   // explanations
    val DIVIDER = 0xFF293955.toInt()                // thin lines between rows
    val BAR_DIVIDER = 0xFF324669.toInt()            // the short line between the two buttons
    val SURFACE_TOP = 0xF50D1A31.toInt()            // the surface: nearly opaque dark blue, so that it reads over the brightest part of the CMB map
    val SURFACE_BOTTOM = 0xF5070F21.toInt()
    val BORDER = 0xFF273A58.toInt()
    val SWITCH_ON = 0xFF69E4E6.toInt()
    val SWITCH_ON_EDGE = 0xFF76EFF1.toInt()
    val SWITCH_OFF = 0xFF334462.toInt()
    val SWITCH_OFF_EDGE = 0xFF53647F.toInt()
    val THUMB = 0xFFFCFFFF.toInt()
    val SEGMENT_TRACK = 0xFF14223D.toInt()
    val SEGMENT_EDGE = 0xFF435374.toInt()
    val SEGMENT_ON = 0xFF6DDDE4.toInt()
    val SEGMENT_ON_TEXT = 0xFF071828.toInt()

    /** Semi-bold (weight 600) where the system has weights (Android 9 and later), otherwise the medium cut. */
    fun semiBold(): Typeface =
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, 600, false) else Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun medium(): Typeface =
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, 500, false) else Typeface.create("sans-serif-medium", Typeface.NORMAL)

    /** Linear blend of two colours, [t] from 0 (a) to 1 (b). */
    fun mix(a: Int, b: Int, t: Float): Int = Color.argb(
        (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).toInt(),
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )
}

/**
 * The background of the bottom sheet: a nearly opaque dark gradient with soft round corners at the top and a thin border along the top and the sides
 * (the bottom runs off the screen, so it has none). [dp] is the screen density.
 */
class SheetBackground(private val dp: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = MenuStyle.BORDER; strokeWidth = 0.75f * dp }
    private val path = Path()
    private val outline = Path()

    override fun onBoundsChange(bounds: Rect) {
        val r = 21f * dp
        val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
        fill.shader = LinearGradient(0f, 0f, 0f, h, MenuStyle.SURFACE_TOP, MenuStyle.SURFACE_BOTTOM, Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(0f, h); path.lineTo(0f, r)
        path.arcTo(RectF(0f, 0f, 2 * r, 2 * r), 180f, 90f)
        path.lineTo(w - r, 0f)
        path.arcTo(RectF(w - 2 * r, 0f, w, 2 * r), 270f, 90f)
        path.lineTo(w, h); path.close()
        val half = stroke.strokeWidth / 2f                       // the border is an open line, so that nothing is drawn along the bottom edge
        outline.reset()
        outline.moveTo(half, h); outline.lineTo(half, r)
        outline.arcTo(RectF(half, half, 2 * r - half, 2 * r), 180f, 90f)
        outline.lineTo(w - r, half)
        outline.arcTo(RectF(w - 2 * r + half, half, w - half, 2 * r), 270f, 90f)
        outline.lineTo(w - half, h)
    }

    override fun draw(canvas: Canvas) { canvas.drawPath(path, fill); canvas.drawPath(outline, stroke) }
    override fun setAlpha(alpha: Int) { fill.alpha = alpha; stroke.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { fill.colorFilter = colorFilter; stroke.colorFilter = colorFilter }
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
