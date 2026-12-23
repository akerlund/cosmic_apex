package com.cosmicapex.ui.panels

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The row of actions at the bottom of the info card ("Aim there", "Close"). It shares the card's surface: no fill, gradient or edge of its own,
 * only a thin line above it, indented like the text, and a short line between the actions. Each action takes an equal part of the row from edge to
 * edge, and the whole part is the button. A pressed part gets a faint tone of its own text colour, which goes when the finger lifts or the press
 * is cancelled. One action takes the whole row and has no line beside it. When a label does not fit in its part (a large font on a narrow
 * screen), the actions are stacked at full width with a line between them.
 *
 * [lineInset] is how far the lines are indented from the row's edges: the card's text padding. With [endAligned] the actions keep their own
 * width and sit at the end of the row, and they are never stacked: the About page's single Close, at the bottom right.
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class ActionRow(context: Context, private val lineInset: Int, private val endAligned: Boolean = false) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val topLine = Paint().apply { color = PanelStyle.ROW_LINE }
    private val divider = Paint().apply { color = PanelStyle.ROW_DIVIDER }
    private val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
    private var widths = IntArray(0)

    /** True while the actions are stacked at full width, one under the other. */
    private var stacked = false

    init {
        orientation = HORIZONTAL
        if (endAligned) gravity = Gravity.END
        setWillNotDraw(false)
    }

    /**
     * Adds an action and gives back its view. [icon] is a drawable (null for a label alone), [iconDp] its square size and [color] the text
     * colour, which also tones the part while it is pressed.
     */
    fun add(label: String, icon: Int?, iconDp: Int, color: Int, typeface: Typeface, onClick: () -> Unit): View {
        val params = if (endAligned) LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT) else LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        return Action(context, label, icon, iconDp, color, typeface).apply { setOnClickListener { onClick() } }.also { addView(it, params) }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (widths.size != childCount) widths = IntArray(childCount)
        for (i in 0 until childCount) { getChildAt(i).measure(unspecified, unspecified); widths[i] = getChildAt(i).measuredWidth }
        val stack = !endAligned && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED && actionsStack(widths, MeasureSpec.getSize(widthMeasureSpec))
        if (stack != stacked) {
            stacked = stack
            orientation = if (stack) VERTICAL else HORIZONTAL
            // The parameters are changed in place: setting new ones would ask for another layout in the middle of this one.
            for (i in 0 until childCount) (getChildAt(i).layoutParams as LayoutParams).apply {
                width = if (stack) LayoutParams.MATCH_PARENT else 0; weight = if (stack) 0f else 1f
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /** The lines are drawn over the actions, so that a pressed part does not cover them. */
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val left = lineInset.toFloat(); val right = (width - lineInset).toFloat()
        canvas.drawRect(left, 0f, right, LINE_DP * dp, topLine)
        for (i in 1 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            if (stacked) canvas.drawRect(left, c.top.toFloat(), right, c.top + DIVIDER_DP * dp, divider)
            else {
                val x = c.left.toFloat(); val half = DIVIDER_HEIGHT_DP * dp / 2; val cy = height / 2f
                canvas.drawRect(x - DIVIDER_DP * dp / 2, cy - half, x + DIVIDER_DP * dp / 2, cy + half, divider)
            }
        }
    }

    /**
     * One action: icon and label centred together in its part, 8 dp apart. A screen reader sees one button named by the label; the icon
     * and the text inside are not read on their own. The press tone is a state of the background, so it follows the platform's pressed
     * state exactly; keyboard focus keeps the platform's own highlight, because the background has no focused state.
     */
    @SuppressLint("ViewConstructor")
    private class Action(context: Context, label: String, icon: Int?, iconDp: Int, color: Int, face: Typeface) : LinearLayout(context) {
        init {
            val dp = resources.displayMetrics.density
            orientation = HORIZONTAL; gravity = Gravity.CENTER
            minimumHeight = (ROW_DP * dp).toInt()
            setPadding((12 * dp).toInt(), (8 * dp).toInt(), (12 * dp).toInt(), (8 * dp).toInt())
            isClickable = true; isFocusable = true; contentDescription = label
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(color and 0x00FFFFFF or PRESS_ALPHA))
            }
            if (icon != null) addView(ImageView(context).apply {
                setImageResource(icon); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LayoutParams((iconDp * dp).toInt(), (iconDp * dp).toInt()))
            addView(TextView(context).apply {
                text = label; setTextColor(color); typeface = face; setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP); includeFontPadding = false
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO        // the button itself carries the label
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { if (icon != null) marginStart = (GAP_DP * dp).toInt() })
        }

        override fun getAccessibilityClassName(): CharSequence = Button::class.java.name
    }

    companion object {
        /** Height of the row at the normal text size; it grows with the font. */
        const val ROW_DP = 60
        const val TEXT_SP = 15.5f
        private const val GAP_DP = 8
        private const val LINE_DP = 0.75f
        private const val DIVIDER_DP = 0.7f
        private const val DIVIDER_HEIGHT_DP = 24

        /** About 9.4 % opacity: the tone of a pressed part. */
        private const val PRESS_ALPHA = 0x18 shl 24
    }
}

/** Whether actions of the natural [widths] must be stacked: each gets an equal part of [available], and one that needs more does not fit. */
internal fun actionsStack(widths: IntArray, available: Int): Boolean = widths.size > 1 && widths.any { it * widths.size > available }
