package com.cosmicapex.ui.space

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.cosmicapex.astro.Galaxy
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Stars
import kotlin.math.abs
import kotlin.math.max

/**
 * The zoom row of the Space view (Earth, Planets, Stars, Galaxy, Group, Virgo, Cosmos), as in assets/brand/reference/zoom-row.svg: seven equal
 * columns with an icon on top, a dot on the thin line they share in the middle, and the name under it. A star marker on the line shows where the
 * camera is.
 *
 * - **Buttons.** Each column is one accessible element (a button with its name, and "selected" for the current level); its icon is decorative
 *   and hidden from screen readers. A tap calls [onStop] with the stop's index, and the caller does what the old stop button did. The columns are
 *   focusable, so the platform's usual focus and keyboard handling applies.
 * - **Marker.** It is a layer of its own in front of the line and takes no touches (they go through to the columns). [setZoom] puts it where the
 *   camera's zoom coordinate is, by [ZoomScale.position]: on a stop's dot at the stop, in between when the camera is between two stops. The
 *   row keeps no copy of the selected level besides what that coordinate says, so it cannot get out of step with the camera. The row has no
 *   animation of its own: the marker moves exactly as the camera does (a pinch, or the camera's own flight), so there is nothing to switch off for
 *   reduced motion.
 * - **Geometry.** The columns are equal, and the middle of column i is at x = W × (i + 0.5) / 7 in the row's own coordinates, W being the width the
 *   columns cover (the row's width less the side margin, rounded down to whole pixels per column). The icons, the names, the dots, the line and the
 *   marker all use those positions.
 *
 * @param stops the levels, left to right (their names and zoom coordinates)
 * @param icons the drawable of each level's icon
 *
 * The row is only ever built in code, never inflated from a layout file, so it has no constructor taking attributes (ViewConstructor).
 */
@SuppressLint("ViewConstructor")
class ZoomRow(context: Context, private val stops: List<SpaceStops.Stop>, icons: IntArray, private val onStop: (Int) -> Unit) : ViewGroup(context) {
    private val dp = context.resources.displayMetrics.density
    private val n = stops.size
    private val stopValues = DoubleArray(n) { stops[it].logDist }
    private val columns = List(n) { i -> Column(context, stops[i].label, icons[i]).also { c -> c.setOnClickListener { onStop(i) } } }
    private val marker = ImageView(context).apply {
        setImageResource(com.cosmicapex.R.drawable.ic_zoom_marker)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO       // decorative, and no touches: they pass through to the columns
        isClickable = false; isFocusable = false
    }

    private val sidePad = (10 * dp).toInt()
    private val topPad = (4 * dp).toInt()
    private val bottomPad = (5 * dp).toInt()
    private val gapAbove = (8 * dp).toInt()             // icon to the zone of the line
    private val zone = (17 * dp).toInt()                // the zone of the line, as tall as the marker
    private val gapBelow = (2 * dp).toInt()

    /** Where the marker is, in columns (0 to n − 1), and the selected column: the one it is nearest to. */
    var position = 0.0; private set
    var selected = 0; private set

    // geometry from the last layout
    private var span = 0f           // W: the width the columns cover
    private var spanLeft = 0f       // where that begins
    private var lineY = 0f
    private var iconCentreY = 0f
    private var tintR = 0f                              // the glow behind the selected icon, from the icon's size (60 / 88 in the design)
    private var haloR = 0f                              // the halo of a dot, from the dot's size (13 / 4.25 in the design)
    private var colW = 0f

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LINE; style = Paint.Style.STROKE; strokeWidth = 1f * dp }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DOT; style = Paint.Style.FILL }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bumpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f * dp }
    private var haloShader: RadialGradient? = null      // built at the origin and moved with the canvas
    private var tintShader: RadialGradient? = null
    private var bumpShader: LinearGradient? = null

    init {
        setWillNotDraw(false)
        columns.forEach { addView(it) }
        addView(marker)                                  // last: in front of the columns and the line
        styleColumns()
    }

    companion object {
        const val ICON = 0xFFBACEFF.toInt()
        const val ICON_ACTIVE = 0xFF8AFAFF.toInt()
        const val TEXT = 0xFFC3D2F7.toInt()
        const val TEXT_ACTIVE = 0xFFE0FFFF.toInt()
        const val LINE = 0xFF5887AC.toInt()
        const val DOT = 0xFFF4F7FF.toInt()
        private const val HALO = 0xFFA4BDFF.toInt()
        private const val TINT = 0xFF02DDF3.toInt()
        private const val BUMP = 0xFF83F5FF.toInt()

        /** The icon's square: 0.61 of a column (the reference), between 30 and 38 dp. */
        fun iconDp(columnDp: Float) = (columnDp * 0.61f).coerceIn(30f, 38f)
    }

    /** The camera's zoom coordinate ([SpaceCamera.logDist]) has changed (or may have): puts the marker where it says. Cheap; call it every frame. */
    fun setZoom(z: Double) {
        val p = ZoomScale.position(z, stopValues)
        if (abs(p - position) < 1e-5) return
        position = p
        val sel = ZoomScale.nearest(p, n)
        if (sel != selected) { selected = sel; styleColumns() }
        placeMarker()
        invalidate()
    }

    private fun styleColumns() { columns.forEachIndexed { i, c -> c.setActive(i == selected) } }

    private fun placeMarker() {
        if (span <= 0f) return
        marker.translationX = spanLeft + ZoomScale.markerX(position, n, span) - (marker.left + marker.measuredWidth / 2f)
    }

    // ------------------------------------------------------------------------------------------------------ layout
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        val cw = max(1, (w - 2 * sidePad) / n)                                  // whole pixels per column
        val iconPx = (iconDp(cw / dp) * dp).toInt()
        var colH = 0
        for (c in columns) {
            c.setSizes(iconPx, gapAbove + zone + gapBelow)
            c.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            colH = max(colH, c.measuredHeight)
        }
        val m = (17 * dp).toInt()
        marker.measure(MeasureSpec.makeMeasureSpec(m, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(m, MeasureSpec.EXACTLY))
        setMeasuredDimension(w, topPad + colH + bottomPad)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val cw = max(1, (w - 2 * sidePad) / n)
        colW = cw.toFloat()
        span = (cw * n).toFloat()
        spanLeft = (w - span) / 2f                                              // the columns are centred in the row
        for ((i, c) in columns.withIndex()) {
            val left = (spanLeft + i * cw).toInt()
            c.layout(left, topPad, left + cw, topPad + c.measuredHeight)
        }
        val c0 = columns[0]
        iconCentreY = topPad + c0.iconSize / 2f
        lineY = topPad + c0.iconSize + gapAbove + zone / 2f
        marker.layout(0, (lineY - marker.measuredHeight / 2f).toInt(), marker.measuredWidth, (lineY + marker.measuredHeight / 2f).toInt())
        marker.translationX = 0f
        placeMarker()                                                            // laid out at the left edge, then moved by its translation
        // These follow the icon and the dot, not the column: on a wide screen a glow as wide as a column would be taller than the room
        // above the icon and would be cut off by the edge of this view.
        tintR = 0.68f * c0.iconSize; haloR = 5.2f * dp
        haloShader = RadialGradient(0f, 0f, haloR, intArrayOf(withAlpha(HALO, 0.46f), withAlpha(HALO, 0f)), null, Shader.TileMode.CLAMP)
        tintShader = RadialGradient(0f, 0f, tintR, intArrayOf(withAlpha(TINT, 0.17f), withAlpha(TINT, 0f)), null, Shader.TileMode.CLAMP)
        val bump = 0.45f * colW
        bumpShader = LinearGradient(-bump, 0f, bump, 0f, intArrayOf(withAlpha(BUMP, 0f), withAlpha(BUMP, 0.9f), withAlpha(BUMP, 0f)), null, Shader.TileMode.CLAMP)
    }

    private fun withAlpha(c: Int, a: Float) = Color.argb((a * 255f).toInt().coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))

    /** The x of the middle of column [i] in this row's coordinates (the rule of [ZoomScale.columnCentre] over the width the columns cover). */
    fun columnCentreX(i: Int): Float = spanLeft + ZoomScale.columnCentre(i, n, span)

    /** The x of the marker's centre now (for tests on a device: it should be under the selected icon when the camera is at a stop). */
    fun markerCentreX(): Float = spanLeft + ZoomScale.markerX(position, n, span)

    // ------------------------------------------------------------------------------------------------------ drawing
    override fun dispatchDraw(canvas: Canvas) {
        if (span > 0f) {
            // the soft turquoise glow behind the selected icon
            tintShader?.let { s ->
                tintPaint.shader = s
                canvas.save(); canvas.translate(columnCentreX(selected), iconCentreY)
                canvas.drawCircle(0f, 0f, tintR, tintPaint); canvas.restore()
            }
            // the line from the middle of the first column to the middle of the last, a little brighter near the marker
            canvas.drawLine(columnCentreX(0), lineY, columnCentreX(n - 1), lineY, line)
            bumpShader?.let { s ->
                bumpPaint.shader = s
                canvas.save(); canvas.translate(markerCentreX(), lineY)
                canvas.clipRect(columnCentreX(0) - markerCentreX(), -2 * dp, columnCentreX(n - 1) - markerCentreX(), 2 * dp)
                canvas.drawLine(-0.45f * colW, 0f, 0.45f * colW, 0f, bumpPaint); canvas.restore()
            }
            // a dot with a soft halo at every stop
            for (i in 0 until n) {
                canvas.save(); canvas.translate(columnCentreX(i), lineY)
                haloPaint.shader = haloShader; canvas.drawCircle(0f, 0f, haloR, haloPaint)
                canvas.drawCircle(0f, 0f, 1.7f * dp, dotPaint)
                canvas.restore()
            }
        }
        super.dispatchDraw(canvas)                                                // the columns, then the marker on top
    }

    // ------------------------------------------------------------------------------------------------------ one column
    /** One level: icon on top, an empty zone for the line and the dot, the name under it. One accessible button with its name and state. */
    private class Column(context: Context, private val name: String, iconRes: Int) : LinearLayout(context) {
        private val dp = context.resources.displayMetrics.density
        private val icon = ImageView(context).apply {
            setImageResource(iconRes); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; scaleType = ImageView.ScaleType.FIT_CENTER
        }
        private val zone = View(context).apply { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        private val label = TextView(context).apply {
            text = name; gravity = Gravity.CENTER; maxLines = 1; includeFontPadding = false; isAllCaps = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            setTextColor(TEXT); setTypeface(Typeface.DEFAULT, Typeface.NORMAL)
            setAutoSizeTextTypeUniformWithConfiguration(8, 11, 1, TypedValue.COMPLEX_UNIT_SP)       // shrinks only if the name does not fit
        }
        private var active = false
        var iconSize = 0; private set

        init {
            orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true; isFocusable = true
            contentDescription = name
            val mask = GradientDrawable().apply { cornerRadius = 10 * dp; setColor(Color.WHITE) }
            background = RippleDrawable(ColorStateList.valueOf(0x338AFAFF), null, mask)
            addView(icon, LayoutParams(0, 0))
            addView(zone, LayoutParams(1, 0))
            addView(label, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }

        fun setSizes(iconPx: Int, zonePx: Int) {
            iconSize = iconPx
            (icon.layoutParams as LayoutParams).apply { width = iconPx; height = iconPx }
            (zone.layoutParams as LayoutParams).height = zonePx
        }

        fun setActive(on: Boolean) {
            active = on
            icon.setColorFilter(if (on) ICON_ACTIVE else ICON, PorterDuff.Mode.SRC_IN)
            label.setTextColor(if (on) TEXT_ACTIVE else TEXT)
            label.setTypeface(Typeface.DEFAULT, if (on) Typeface.BOLD else Typeface.NORMAL)
            isSelected = on
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = "Button"
            info.isSelected = active
        }
    }
}
