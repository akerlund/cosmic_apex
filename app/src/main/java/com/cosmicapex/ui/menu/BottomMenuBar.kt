package com.cosmicapex.ui.menu

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.cosmicapex.R

/**
 * The row of buttons at the top of the bottom sheet: Vectors and Settings, equal parts on the same dark surface, and between them the search
 * button, only a magnifying glass, [SEARCH_DP] wide; short thin lines part them. Each part is one button (Vectors and Settings: an icon, the
 * name and an arrow, centred in it); a tap calls [onTap] with its panel. The open one is turquoise (with a semi-bold name and the arrow turned
 * down), and a thin turquoise line with a small white star sits under it. The star glides to another button in 180 ms when you switch, and the
 * line and the star are gone when the panels are closed. The glide is a [ValueAnimator], so it follows the system setting "remove animations"
 * (the duration scale 0 makes it instant). The layout of the two halves is `assets/brand/reference/bottom-menus-layout.svg`.
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class MenuBar(context: Context, private val onTap: (Panel) -> Unit) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val halves: Map<Panel, Half>
    private var open: Panel? = null
    private val middle = SEARCH_DP * dp

    private var markerX = 0f
    private var markerW = 0f
    private var markerAlpha = 0f
    private var animator: ValueAnimator? = null
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MenuStyle.BAR_DIVIDER }
    private val star = requireNotNull(context.getDrawable(R.drawable.ic_menu_star)) { "ic_menu_star is missing" }.mutate()
    private val lineRect = RectF()

    init {
        orientation = HORIZONTAL
        setWillNotDraw(false)
        setPadding(0, 0, 0, (4 * dp).toInt())                            // room under the halves for the line
        halves = mapOf(
            Panel.VECTORS to Half(context, Panel.VECTORS, R.drawable.ic_menu_vectors, named = true) { onTap(Panel.VECTORS) },
            Panel.SEARCH to Half(context, Panel.SEARCH, R.drawable.ic_menu_search, named = false) { onTap(Panel.SEARCH) },
            Panel.SETTINGS to Half(context, Panel.SETTINGS, R.drawable.ic_menu_settings, named = true) { onTap(Panel.SETTINGS) },
        )
        addView(halves.getValue(Panel.VECTORS), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(halves.getValue(Panel.SEARCH), LayoutParams(middle.toInt(), LayoutParams.WRAP_CONTENT))
        addView(halves.getValue(Panel.SETTINGS), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        setOpen(null, animate = false)
    }

    /** Shows which panel is open (or none). */
    fun setOpen(p: Panel?, animate: Boolean = true) {
        open = p
        for ((panel, h) in halves) h.setActive(panel == p)
        animator?.cancel()
        val w = width.toFloat()
        val toA = if (p == null) 0f else 1f
        val toX = if (p == null || w <= 0f) markerX else MenuBarGeometry.halfCentre(p, w, middle)
        val toW = if (p == null || w <= 0f) markerW else MenuBarGeometry.lineWidth(w, middle, p)
        if (!animate || w <= 0f) {                                       // before the first layout, or told not to: no glide
            markerX = toX; markerW = toW; markerAlpha = toA; invalidate(); return
        }
        val fromX = markerX
        val fromW = markerW
        val fromA = markerAlpha
        val slide = p != null && fromA > 0f                              // from one button to another; otherwise it just appears in place
        if (p != null && !slide) { markerX = toX; markerW = toW }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 180
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                if (slide) { markerX = fromX + (toX - fromX) * f; markerW = fromW + (toW - fromW) * f }
                markerAlpha = fromA + (toA - fromA) * f
                invalidate()
            }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        open?.let { markerX = MenuBarGeometry.halfCentre(it, w.toFloat(), middle); markerW = MenuBarGeometry.lineWidth(w.toFloat(), middle, it) }
    }

    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        val w = width.toFloat()
        val halfH = (height - paddingBottom).toFloat()
        // the short thin lines between the buttons
        val dw = maxOf(0.7f * dp, 1f)
        for (x in floatArrayOf((w - middle) / 2f, (w + middle) / 2f)) {
            c.drawRoundRect(x - dw / 2f, halfH / 2f - 10 * dp, x + dw / 2f, halfH / 2f + 10 * dp, dw / 2f, dw / 2f, dividerPaint)
        }

        if (markerAlpha <= 0.001f || markerX <= 0f) return
        val y = height - 5 * dp
        val lw = markerW
        val x0 = markerX - lw / 2f
        // the line: turquoise, fading out at both ends
        linePaint.shader = LinearGradient(
            x0, 0f, x0 + lw, 0f,
            intArrayOf(0x0074E5F4, 0xFF75F6F9.toInt(), 0xFFC8FFFF.toInt(), 0xFF75F6F9.toInt(), 0x0074E5F4),
            floatArrayOf(0f, 0.14f, 0.5f, 0.86f, 1f), Shader.TileMode.CLAMP,
        )
        linePaint.alpha = (255 * markerAlpha).toInt()
        lineRect.set(x0, y - 0.7f * dp, x0 + lw, y + 0.7f * dp)
        c.drawRoundRect(lineRect, 0.7f * dp, 0.7f * dp, linePaint)
        // a discreet glow behind the star, and the star
        bloomPaint.shader = RadialGradient(
            markerX, y, 12 * dp, intArrayOf(0x75ADFCFF, 0x367BF2FF, 0x0071EBFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        bloomPaint.alpha = (255 * markerAlpha).toInt()
        c.drawCircle(markerX, y, 12 * dp, bloomPaint)
        val r = 7 * dp
        star.setBounds((markerX - r).toInt(), (y - r).toInt(), (markerX + r).toInt(), (y + r).toInt())
        star.alpha = (255 * markerAlpha).toInt()
        star.draw(c)
    }

    /**
     * One button: the icon and, if [named], the name and the arrow, in a group in the middle of its part. The part is the whole touch area; the
     * search button has only its icon, and its name is what a screen reader says.
     */
    private class Half(context: Context, val panel: Panel, iconRes: Int, named: Boolean, onClick: () -> Unit) : LinearLayout(context) {
        private val dp = resources.displayMetrics.density
        private val icon = ImageView(context).apply { setImageResource(iconRes); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        private val label = TextView(context).apply {
            text = panel.title; setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f); maxLines = 1; includeFontPadding = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        private val chevron = ImageView(context).apply { setImageResource(R.drawable.ic_menu_chevron); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        private var active = false

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = (50 * dp).toInt()                              // grows with the text; 50 dp is above the 48 dp minimum for a touch target
            setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
            isClickable = true; isFocusable = true
            contentDescription = panel.title                               // the name stays the same; the state is said after it
            setOnClickListener { onClick() }
            // no background of its own and no outline: only the faint ripple under a finger
            background = RippleDrawable(ColorStateList.valueOf(0x2281F8FA), null, ColorDrawable(Color.WHITE))
            addView(icon, LayoutParams((23 * dp).toInt(), (23 * dp).toInt()))
            if (named) {
                addView(label, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = (10 * dp).toInt(); marginEnd = (10 * dp).toInt() })
                addView(chevron, LayoutParams((15 * dp).toInt(), (15 * dp).toInt()))
            }
            setActive(false)
        }

        fun setActive(on: Boolean) {
            active = on
            val colour = if (on) MenuStyle.ACTIVE else MenuStyle.INACTIVE
            icon.setColorFilter(colour, PorterDuff.Mode.SRC_IN)
            chevron.setColorFilter(colour, PorterDuff.Mode.SRC_IN)
            label.setTextColor(colour)
            label.setTypeface(if (on) MenuStyle.semiBold() else Typeface.DEFAULT)
            chevron.animate().rotation(if (on) 180f else 0f).setDuration(150).start()      // up when closed, down when open
            isSelected = on
            if (Build.VERSION.SDK_INT >= 30) stateDescription = if (on) "open" else "closed"
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = "Button"
            info.isSelected = active
            info.addAction(if (active) AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE else AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND)
        }
    }

    companion object {
        /** The width of the search button in the middle, in dp: its icon with room for a thumb. */
        const val SEARCH_DP = 64f
    }
}
