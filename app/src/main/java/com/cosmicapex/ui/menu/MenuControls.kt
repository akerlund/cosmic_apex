package com.cosmicapex.ui.menu

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cosmicapex.R

/**
 * The small controls of the two menus. They draw themselves and take no touches: the row around a control is the touch target, so that one tap never
 * switches both a row and its control (and never falls through to the sky behind).
 */

/** The switch of a setting: a 40 × 22 dp track and a white thumb of 17.4 dp. On is turquoise with the thumb to the right, off is slate with it to the left. */
class MenuSwitch(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    var checked = false
        private set
    private var t = 0f                                                    // 0 = off ... 1 = on, while it glides
    private var anim: ValueAnimator? = null
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MenuStyle.THUMB }
    private val rect = RectF()

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun setChecked(on: Boolean, animate: Boolean = true) {
        if (on == checked && anim == null) return
        checked = on
        anim?.cancel()
        val to = if (on) 1f else 0f
        if (!animate) { t = to; anim = null; invalidate(); return }
        val from = t
        anim = ValueAnimator.ofFloat(0f, 1f).apply {                       // 140 ms, and instant when the system's animations are off
            duration = 140
            addUpdateListener { t = from + (to - from) * (it.animatedValue as Float); invalidate() }
            start()
        }
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((40 * dp).toInt(), (22 * dp).toInt())

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val sw = 0.85f * dp
        fill.color = MenuStyle.mix(MenuStyle.SWITCH_OFF, MenuStyle.SWITCH_ON, t)
        edge.color = MenuStyle.mix(MenuStyle.SWITCH_OFF_EDGE, MenuStyle.SWITCH_ON_EDGE, t); edge.strokeWidth = sw
        rect.set(sw / 2, sw / 2, w - sw / 2, h - sw / 2)
        c.drawRoundRect(rect, h / 2, h / 2, fill)
        c.drawRoundRect(rect, h / 2, h / 2, edge)
        c.drawCircle(h / 2 + (w - h) * t, h / 2, 8.7f * dp, thumb)
    }
}

/** The round mark of a vector row: filled with the vector's colour and holding a tick when chosen, a thin ring in the same colour when not. */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class ChoiceMark(context: Context, private val colour: Int) : View(context) {
    private val dp = resources.displayMetrics.density
    var checked = false
        private set
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f * dp }
    private val tick = requireNotNull(context.getDrawable(R.drawable.ic_menu_check)) { "ic_menu_check is missing" }.mutate()

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun setChecked(on: Boolean) { if (on != checked) { checked = on; invalidate() } }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((20 * dp).toInt(), (20 * dp).toInt())

    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        if (checked) {
            fill.color = colour
            c.drawCircle(cx, cy, 9.3f * dp, fill)
            val r = 8.5f * dp                                              // the tick is 17 dp square (24 × 0.708)
            tick.setBounds((cx - r).toInt(), (cy - r).toInt(), (cx + r).toInt(), (cy + r).toInt())
            tick.draw(c)
        } else {
            ring.color = colour
            c.drawCircle(cx, cy, 8.5f * dp, ring)
        }
    }
}

/**
 * The thin line under a vector row. It is the divider (#293955, 0.65 dp) and, in the vector's colour on top of it, the speed on a logarithmic scale:
 * 0.01 km/s is nothing and 1,000 km/s is the whole width, every tenfold step the same length (the old coloured bars, kept because their length
 * said something).
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class RuleView(context: Context, private val colour: Int?) : View(context) {
    private val dp = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fraction = 0f

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun setFraction(f: Float) { val g = f.coerceIn(0f, 1f); if (g != fraction) { fraction = g; invalidate() } }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (if (colour == null) 1f else 2f).times(dp).toInt().coerceAtLeast(1))

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        line.color = MenuStyle.DIVIDER
        c.drawRect(0f, h - maxOf(0.65f * dp, 1f), w, h, line)
        if (colour != null && fraction > 0f) {
            line.color = (colour and 0x00FFFFFF) or (0xB8 shl 24)
            c.drawRoundRect(0f, h - 1.6f * dp, w * fraction, h, 0.8f * dp, 0.8f * dp, line)
        }
    }
}

/** A scroll view that is at most [maxPx] tall: short content keeps its own height, long content scrolls. */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class CappedScrollView(context: Context, maxPx: Int) : ScrollView(context) {
    init { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }

    /** The most it is measured to. A change lays it out again, after the layout pass it may be set in. */
    var maxPx = maxPx
        set(v) { if (field != v) { field = v; post { requestLayout() } } }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val size = MeasureSpec.getSize(heightSpec)
        val capped = if (size > 0) minOf(size, maxPx) else maxPx
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST))
    }
}

/**
 * A choice between a few options (km/s or km/h, Auto, On or Off): a pill track with the chosen option as a turquoise pill. The segments are 48 dp
 * tall to touch, although the track you see is 30 dp. [label] is what a segment shows and [spoken] what a screen reader says for it.
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class SegmentedControl<T>(
    context: Context, private val options: List<T>, private val label: (T) -> String, private val spoken: (T) -> String, private val onPick: (T) -> Unit,
) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val segments: List<TextView>
    private var chosen: T = options.first()

    init {
        orientation = HORIZONTAL
        background = InsetDrawable(GradientDrawable().apply {
            cornerRadius = 15 * dp; setColor(MenuStyle.SEGMENT_TRACK); setStroke(maxOf(1, (0.85f * dp).toInt()), MenuStyle.SEGMENT_EDGE)
        }, 0, (9 * dp).toInt(), 0, (9 * dp).toInt())
        segments = options.map { u ->
            TextView(context).apply {
                text = label(u); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.3f); gravity = Gravity.CENTER; includeFontPadding = false
                minWidth = (59 * dp).toInt(); minHeight = (48 * dp).toInt()   // the side padding is set in style()
                isClickable = true; isFocusable = true
                contentDescription = spoken(u)
                setOnClickListener { pick(u) }
            }
        }
        for (s in segments) addView(s, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        style()
    }

    fun select(u: T) { chosen = u; style() }

    private fun pick(u: T) { if (u != chosen) { chosen = u; style(); onPick(u) } }

    /**
     * The options side by side when each fits on one line, else one under the other, the width of the widest: in a narrow window or with large
     * text a row would squeeze the last option to nothing. A change of the arrangement lays the panel out once more.
     */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        var stack = false
        if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
            val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            var wanted = 0
            for (s in segments) { s.measure(free, free); wanted += s.measuredWidth }
            stack = wanted > MeasureSpec.getSize(widthSpec)
        }
        if (stack != (orientation == VERTICAL)) {
            orientation = if (stack) VERTICAL else HORIZONTAL
            for (s in segments) (s.layoutParams as LayoutParams).width = if (stack) LayoutParams.MATCH_PARENT else LayoutParams.WRAP_CONTENT
        }
        super.onMeasure(widthSpec, heightSpec)
    }

    private fun style() {
        segments.forEachIndexed { k, tv ->
            val on = options[k] == chosen
            tv.background = if (on) InsetDrawable(GradientDrawable().apply { cornerRadius = 13 * dp; setColor(MenuStyle.SEGMENT_ON) },
                (2 * dp).toInt(), (11 * dp).toInt(), (2 * dp).toInt(), (11 * dp).toInt()) else null
            // A background with insets takes them over as the view's padding, which a label wider than minWidth then shows.
            tv.setPadding((8 * dp).toInt(), 0, (8 * dp).toInt(), 0)
            tv.setTextColor(if (on) MenuStyle.SEGMENT_ON_TEXT else MenuStyle.HELP)
            tv.setTypeface(if (on) MenuStyle.semiBold() else Typeface.DEFAULT)
            tv.isSelected = on
        }
    }
}
