package com.cosmicapex.ui.panels

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.widget.Button

/** The look of the panels' boxes and buttons: the rounded boxes (the info card, the message box), the pill button of the About page and the colours of the info card's [ActionRow]. */
class PanelStyle(private val context: Context) {
    private val dp = context.resources.displayMetrics.density
    private fun Int.dp() = (this * dp).toInt()

    fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply { setColor(color); cornerRadius = radiusDp * dp }

    /**
     * A button for the top bar: it looks as tall as the wordmark ([WORDMARK_DP]) but keeps a taller touch area
     * ([TOUCH_DP]); the pill is drawn inside transparent insets.
     */
    fun compactButton(label: String, onClick: () -> Unit) = Button(context).apply {
        text = label; isAllCaps = false; textSize = 12f
        minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
        includeFontPadding = false; gravity = Gravity.CENTER
        setPadding(12.dp(), 0, 12.dp(), 0)
        styleButton(this); setOnClickListener { onClick() }
    }

    /** Pill-shaped background with a press effect: a thin cyan outline. */
    private fun pillBg(radiusDp: Int): Drawable {
        val shape = GradientDrawable().apply { cornerRadius = radiusDp * dp; setColor(0x1A7EE0FF); setStroke(1.dp(), 0x667EE0FF) }
        val mask = GradientDrawable().apply { cornerRadius = radiusDp * dp; setColor(0xFFFFFFFF.toInt()) }
        return RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), shape, mask)
    }

    private fun styleButton(b: Button) {
        val pl = b.paddingLeft; val pt = b.paddingTop; val pr = b.paddingRight; val pb = b.paddingBottom  // setting a background resets them
        val inset = ((TOUCH_DP - WORDMARK_DP) / 2).dp()
        b.background = InsetDrawable(pillBg(WORDMARK_DP / 2), 0, inset, 0, inset)
        b.setPadding(pl, pt, pr, pb)
        b.stateListAnimator = null  // no default shadow
        b.elevation = 0f
        b.letterSpacing = 0.02f
        b.setTextColor(INK)
        b.typeface = Typeface.DEFAULT
    }

    companion object {
        /** Text colour of the cards. */
        const val INK = 0xFFE8ECFF.toInt()

        /** The info card's actions: "Close" (the turquoise of "Aim there" is the menus' active colour), the line above them and the one between. */
        const val CLOSE_INK = 0xFFC1D1F8.toInt()
        const val ROW_LINE = 0xFF607795.toInt()
        const val ROW_DIVIDER = 0xFF526686.toInt()

        /** The compact button looks as tall as the wordmark but keeps a taller touch area; the pill is drawn inside transparent insets. */
        const val WORDMARK_DP = 20
        const val TOUCH_DP = 32
    }
}
