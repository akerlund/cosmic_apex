package com.cosmicapex.ui.menu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A button of the top bar as drawn in assets/brand/header.html: an icon with its label under it, no frame. The label shows the current
 * state (Sky or Space, Sensors or Manual, Real time or the time-lapse rate), like the buttons did before.
 *
 * It lights up (cyan label, icon 14 % brighter, the `:active` and `aria-pressed` look of that file) while a finger is on it and while
 * [highlighted] is set. Disabled, it is dimmed and does nothing.
 *
 * @param iconDp the icon's width and height, [textSp] the label's size: both follow the width of the screen, as in the mock-up.
 *
 * The button is only ever built in code, never inflated from a layout file, so it has no constructor taking attributes (ViewConstructor).
 */
@SuppressLint("ViewConstructor")
class TopBarButton(context: Context, iconRes: Int, label: String, private val iconDp: Float, private val textSp: Float) : LinearLayout(context) {
    companion object {
        const val LABEL_COLOR = 0xFFF6F8FF.toInt()
        const val LIT_COLOR = 0xFF8EFAFF.toInt()
        private val BRIGHTER = ColorMatrixColorFilter(ColorMatrix().apply { setScale(1.14f, 1.14f, 1.14f, 1f) })

        /** The icon's size for a screen [widthDp] wide: 9.5 % of it, between 31 and 76 dp (header.html: `clamp(31px, 9.5cqw, 76px)`). */
        fun iconSizeDp(widthDp: Float) = (widthDp * 0.095f).coerceIn(31f, 76f)

        /** The label's size: 2.65 % of the width, between 11 and 20 sp (header.html: `clamp(11px, 2.65cqw, 20px)`). */
        fun textSizeSp(widthDp: Float) = (widthDp * 0.0265f).coerceIn(11f, 20f)
    }

    private val dp = context.resources.displayMetrics.density
    private val icon = ImageView(context).apply { setImageResource(iconRes); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    private val text = TextView(context).apply {
        this.text = label; textSize = textSp; isAllCaps = false; maxLines = 1; includeFontPadding = false
        gravity = Gravity.CENTER; setTextColor(LABEL_COLOR)
    }

    /** The "pressed" look held on, for a state worth marking (time-lapse). */
    var highlighted = false
        set(value) { field = value; refresh() }

    var label: String
        get() = text.text.toString()
        set(value) { text.text = value; contentDescription = value }

    fun setIconResource(res: Int) = icon.setImageResource(res)

    init {
        orientation = VERTICAL; gravity = Gravity.CENTER
        isClickable = true; isFocusable = true
        minimumHeight = (44 * dp).toInt(); minimumWidth = (44 * dp).toInt()
        contentDescription = label
        // header.html pulls the label up under the icon by 2 dp: the icon's drawing has a little room at the bottom
        addView(icon, LayoutParams((iconDp * dp).toInt(), (iconDp * dp).toInt()).apply { bottomMargin = (-2 * dp).toInt() })
        addView(text, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    override fun setPressed(pressed: Boolean) { super.setPressed(pressed); refresh() }

    override fun setEnabled(enabled: Boolean) { super.setEnabled(enabled); alpha = if (enabled) 1f else 0.35f }

    private fun refresh() {
        val lit = isPressed || highlighted
        text.setTextColor(if (lit) LIT_COLOR else LABEL_COLOR)
        icon.colorFilter = if (lit) BRIGHTER else null
    }
}
