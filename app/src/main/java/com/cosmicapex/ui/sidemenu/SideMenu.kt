package com.cosmicapex.ui.sidemenu

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.cosmicapex.R
import com.cosmicapex.ui.labels.Box
import com.cosmicapex.ui.menu.CappedScrollView
import com.cosmicapex.ui.menu.ChoiceMark
import com.cosmicapex.ui.menu.MenuStyle
import com.cosmicapex.ui.menu.MenuSwitch
import com.cosmicapex.ui.menu.setChecked
import kotlin.math.max
import kotlin.math.min

/** How long the note beside an icon of the first column stays, after a tap switched something there. */
private const val NOTE_MS = 1_500L

/** How long the menu takes to slide in or out; the system's animation setting scales it (off: at once). */
private const val SLIDE_MS = 150L

/**
 * The side menu of the Sky view: a column of icons along the left edge (each 48 dp tall), opened and closed by a tap on the open sky. An icon
 * switches something on or off, or opens a second column beside it with switches or choices ([SideMenuItem]). A switch in the first column shows
 * its name and new state for a moment in a note beside it. Lit icons are turquoise with a dot under them, so the state is not told by colour
 * alone; an icon with a second column has a small arrow.
 *
 * The view covers the whole screen but takes no touch outside its columns and the note, so the sky behind gets the rest. The columns and the
 * note take every touch on them, gaps included. They keep to a band that MainActivity gives ([setBand]): under the top bar and above the bottom
 * sheet (and the distance key). Both columns scroll when the band is too short for them, so a row can always be reached.
 *
 * [onBounds] gets what the menu covers, in this view's coordinates, whenever that changes (null when closed); the Sky view keeps its labels
 * and its info box out of it. While the menu slides out, the box is kept until it is gone, so no label is drawn under it as it goes.
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class SideMenu(context: Context, private val items: List<SideMenuItem>, val state: SideMenuState) : FrameLayout(context) {
    private val dp = resources.displayMetrics.density
    private fun Float.px() = (this * dp).toInt()

    /** What the menu covers now (see the class), and who wants to know. */
    var onBounds: ((Box?) -> Unit)? = null
    var bounds: Box? = null
        private set

    /** The menu was opened or closed, or a second column opened or closed, by a tap in it. */
    var onChanged: (() -> Unit)? = null

    private val col1Box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 4f.px(), 0, 4f.px()) }
    private val col1 = CappedScrollView(context, Int.MAX_VALUE).apply { addView(col1Box); background = surface(); isClickable = true; visibility = GONE }
    private val col2Box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 4f.px(), 0, 6f.px()) }
    private val col2 = CappedScrollView(context, Int.MAX_VALUE).apply { addView(col2Box); background = surface(); isClickable = true; visibility = GONE }
    private val note = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setTextColor(MenuStyle.BODY); setTypeface(MenuStyle.medium()); maxLines = 2
        setPadding(10f.px(), 7f.px(), 10f.px(), 7f.px())
        background = surface(); isClickable = true; visibility = GONE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO        // the icon itself says its new state
    }
    private val icons = LinkedHashMap<String, IconRow>()
    private val col2Sync = ArrayList<() -> Unit>()                        // brings the rows of the second column up to date
    private var builtColumn: String? = null
    private var noteFor: String? = null
    private var closing = false
    private var bandTop = 0
    private var bandBottom = 0
    private val hideNote = Runnable { noteFor = null; note.visibility = GONE; requestLayout() }

    init {
        for (item in items) IconRow(item).also { icons[item.id] = it; col1Box.addView(it, LinearLayout.LayoutParams(56f.px(), 48f.px())) }
        addView(col1); addView(col2); addView(note)
        col1.setOnScrollChangeListener { _, _, _, _, _ -> if (col2.visibility == VISIBLE || note.visibility == VISIBLE) requestLayout() }
    }

    /** The band the columns keep to, in this view's coordinates: from [top] to [bottom]. */
    fun setBand(top: Int, bottom: Int) {
        if (top == bandTop && bottom == bandBottom) return
        bandTop = top; bandBottom = bottom
        requestLayout()
    }

    /** The icon of [id] in the first column, while the menu is shown: How to use points at it. */
    fun iconView(id: String): View? = icons[id]?.takeIf { col1.visibility == VISIBLE }

    /**
     * Shows what [state] says: open or closed, and which second column is open. [animate] false opens or closes it at once (How to use, the
     * activity made anew, the switch to Space).
     */
    fun sync(animate: Boolean = true) {
        if (state.open) {
            if (col1.visibility != VISIBLE || closing) slideIn(animate)
            if (state.column != builtColumn) buildColumn(state.column)
        } else if (col1.visibility == VISIBLE && !closing) {
            removeCallbacks(hideNote); hideNote.run()
            buildColumn(null)
            slideOut(animate)
        }
        refresh()
        requestLayout()
    }

    /** Reads every switch and choice again, after a change made somewhere else (a search that showed a layer, the choice in Settings). */
    fun refresh() {
        for (row in icons.values) row.update()
        for (s in col2Sync) s()
    }

    private fun slideIn(animate: Boolean) {
        closing = false
        animate().cancel()
        col1.visibility = VISIBLE
        val from = if (translationX < 0f) translationX else -slideDistance()
        if (!animate) { translationX = 0f; return }
        translationX = from
        animate().translationX(0f).setDuration(SLIDE_MS).start()
    }

    private fun slideOut(animate: Boolean) {
        animate().cancel()
        val gone = { closing = false; col1.visibility = GONE; translationX = 0f; requestLayout() }
        if (!animate) { gone(); return }
        closing = true
        animate().translationX(-slideDistance()).setDuration(SLIDE_MS).withEndAction(gone).start()
    }

    private fun slideDistance() = (col1.right + 8f.px()).coerceAtLeast(72f.px()).toFloat()

    // ---------------------------------------------------------------- the first column
    private fun tapIcon(item: SideMenuItem) {
        when (item) {
            is SideMenuItem.Toggle -> {
                if (state.closeColumn()) { sync(); onChanged?.invoke() }
                item.set(!item.isOn())
                refresh()
                showNote(item.id, "${item.title} \u00b7 ${if (item.isOn()) "on" else "off"}")
            }
            else -> { state.tapColumn(item.id); sync(); onChanged?.invoke() }
        }
    }

    private fun showNote(id: String, text: String) {
        note.text = text
        noteFor = id
        note.visibility = VISIBLE
        removeCallbacks(hideNote)
        postDelayed(hideNote, NOTE_MS)
        requestLayout()
    }

    /** One icon of the first column: the whole 56 × 48 dp row is the touch target. */
    @SuppressLint("ViewConstructor")
    private inner class IconRow(val item: SideMenuItem) : FrameLayout(context) {
        private val icon = ImageView(context).apply { setImageResource(item.icon); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        private val dot = View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(MenuStyle.ACTIVE) }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        private val chevron = ImageView(context).apply {
            setImageResource(R.drawable.ic_menu_chevron); rotation = 90f; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        private val fill = GradientDrawable().apply { cornerRadius = 10 * dp; setColor(Color.TRANSPARENT) }
        private var lit = false
        private var expanded = false

        init {
            isClickable = true; isFocusable = true
            contentDescription = item.title
            background = RippleDrawable(ColorStateList.valueOf(0x2281F8FA), fill, ColorDrawable(Color.WHITE))
            addView(icon, LayoutParams(24f.px(), 24f.px(), Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = 9f.px() })
            addView(dot, LayoutParams(4f.px(), 4f.px(), Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = 37f.px() })
            if (item.opensColumn) addView(chevron, LayoutParams(11f.px(), 11f.px(), Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = 2f.px() })
            setOnClickListener { tapIcon(item) }
            update()
        }

        fun update() {
            lit = item.isLit()
            expanded = item.opensColumn && state.column == item.id
            val colour = if (lit) MenuStyle.ACTIVE else MenuStyle.INACTIVE
            icon.setColorFilter(colour, PorterDuff.Mode.SRC_IN); icon.imageAlpha = if (lit) 255 else 130
            chevron.setColorFilter(colour, PorterDuff.Mode.SRC_IN); chevron.imageAlpha = if (lit) 255 else 130
            chevron.rotation = if (expanded) 270f else 90f                // to the right, and back to the left while its column is open
            dot.visibility = if (lit) VISIBLE else INVISIBLE
            fill.setColor(if (expanded) 0x2681F8FA else Color.TRANSPARENT)
            isSelected = expanded
            if (Build.VERSION.SDK_INT >= 30) stateDescription = if (lit) "on" else "off"
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            if (item.opensColumn) {
                info.className = "android.widget.Button"
                info.addAction(if (expanded) AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE else AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND)
            } else {
                info.className = "android.widget.Switch"
                info.isCheckable = true
                setChecked(info, lit)
            }
        }

        override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
            val wants = when (action) {
                AccessibilityNodeInfo.ACTION_EXPAND -> !expanded
                AccessibilityNodeInfo.ACTION_COLLAPSE -> expanded
                else -> return super.performAccessibilityAction(action, arguments)
            }
            if (item.opensColumn && wants) tapIcon(item)
            return item.opensColumn
        }
    }

    // ---------------------------------------------------------------- the second column
    private fun buildColumn(id: String?) {
        builtColumn = id
        col2Box.removeAllViews(); col2Sync.clear()
        val item = items.firstOrNull { it.id == id }
        if (item == null || !item.opensColumn) { builtColumn = null; col2.visibility = GONE; return }
        col2Box.addView(TextView(context).apply {
            text = item.title; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f); setTextColor(MenuStyle.HELP)
            setPadding(12f.px(), 6f.px(), 10f.px(), 4f.px())
        })
        when (item) {
            is SideMenuItem.Column -> for (child in item.children) col2Box.addView(SwitchRow(child))
            is SideMenuItem.Choice -> {
                val help = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setTextColor(MenuStyle.HELP); setPadding(12f.px(), 4f.px(), 10f.px(), 4f.px())
                }
                for (o in item.options) col2Box.addView(OptionRow(item, o))
                col2Box.addView(help)
                col2Sync += { help.text = item.options.firstOrNull { it.id == item.chosen() }?.help.orEmpty() }
            }
            is SideMenuItem.Toggle -> Unit
        }
        col2.scrollTo(0, 0)
        col2.visibility = VISIBLE
        for (s in col2Sync) s()
    }

    private fun rowBase(row: LinearLayout) = row.apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        minimumHeight = 48f.px(); setPadding(12f.px(), 4f.px(), 10f.px(), 4f.px())
        isClickable = true; isFocusable = true
        background = RippleDrawable(ColorStateList.valueOf(0x1F81F8FA), null, ColorDrawable(Color.WHITE))
    }

    private fun title(text: String) = TextView(context).apply {
        this.text = text; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setTextColor(MenuStyle.BODY); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** A switch of the second column: its icon, its name and the switch; a tap anywhere on the row flips it. */
    @SuppressLint("ViewConstructor")
    private inner class SwitchRow(val item: SideMenuItem.Toggle) : LinearLayout(context) {
        private val sw = MenuSwitch(context)

        init {
            rowBase(this)
            contentDescription = item.title
            addView(ImageView(context).apply {
                setImageResource(item.icon); setColorFilter(MenuStyle.INACTIVE, PorterDuff.Mode.SRC_IN); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LayoutParams(20f.px(), 20f.px()).apply { marginEnd = 9f.px() })
            addView(title(item.title), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(sw, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = 8f.px() })
            sw.setChecked(item.isOn(), animate = false)
            setOnClickListener { item.set(!item.isOn()); refresh() }
            col2Sync += { sw.setChecked(item.isOn()); if (Build.VERSION.SDK_INT >= 30) stateDescription = if (item.isOn()) "on" else "off" }
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = "android.widget.Switch"
            info.isCheckable = true
            setChecked(info, item.isOn())
        }
    }

    /** One of a choice's options: the round mark and the name. */
    @SuppressLint("ViewConstructor")
    private inner class OptionRow(val item: SideMenuItem.Choice, val option: SideMenuItem.Option) : LinearLayout(context) {
        private val mark = ChoiceMark(context, MenuStyle.ACTIVE)

        init {
            rowBase(this)
            contentDescription = "${option.title}. ${option.help}"
            addView(mark, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = 10f.px() })
            addView(title(option.title), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            setOnClickListener { item.pick(option.id); refresh() }
            col2Sync += { mark.setChecked(item.chosen() == option.id) }
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = "android.widget.RadioButton"
            info.isCheckable = true
            setChecked(info, item.chosen() == option.id)
        }
    }

    // ---------------------------------------------------------------- size and place
    private fun band() = if (bandBottom > bandTop) bandBottom - bandTop else height

    /** The second column is 170 dp wide, or as wide as its widest row needs (large text) up to 260 dp, so that a name is not broken in two.
     *  The header and the help text wrap instead. */
    private fun col2Width(): Int {
        var need = 170f.px()
        if (col2.visibility == GONE) return need
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (i in 0 until col2Box.childCount) {
            val v = col2Box.getChildAt(i)
            if (v is SwitchRow || v is OptionRow) { v.measure(free, free); need = max(need, v.measuredWidth) }
        }
        return min(need, 260f.px())
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec); val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val band = max(48f.px(), if (bandBottom > bandTop) bandBottom - bandTop else h)
        col1.measure(MeasureSpec.makeMeasureSpec(56f.px(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(band, MeasureSpec.AT_MOST))
        val rest = max(0, w - 8f.px() - 56f.px() - 14f.px())
        col2.measure(MeasureSpec.makeMeasureSpec(min(col2Width(), rest), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(band, MeasureSpec.AT_MOST))
        note.measure(MeasureSpec.makeMeasureSpec(min(220f.px(), rest), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(band, MeasureSpec.AT_MOST))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val top = if (bandBottom > bandTop) bandTop else 0
        val bottom = top + band()
        val x1 = 8f.px()
        val y1 = top + max(0, (bottom - top - col1.measuredHeight) / 2)          // in the middle of the band
        col1.layout(x1, y1, x1 + col1.measuredWidth, y1 + col1.measuredHeight)
        val x2 = col1.right + 6f.px()
        // the second column starts level with its icon, and the note is beside its icon, both kept inside the band
        fun beside(id: String?, h: Int, centred: Boolean): Int {
            val row = icons[id] ?: return y1
            val rowTop = y1 + col1Box.top + row.top - col1.scrollY
            val want = if (centred) rowTop + (row.height - h) / 2 else rowTop
            return want.coerceIn(top, max(top, bottom - h))
        }
        val y2 = beside(builtColumn, col2.measuredHeight, centred = false)
        col2.layout(x2, y2, x2 + col2.measuredWidth, y2 + col2.measuredHeight)
        val y3 = beside(noteFor, note.measuredHeight, centred = true)
        note.layout(x2, y3, x2 + note.measuredWidth, y3 + note.measuredHeight)
        report()
    }

    /** Tells [onBounds] what the menu covers: the columns and the note that are shown, as one box. */
    private fun report() {
        val b = if (col1.visibility != VISIBLE) null else {
            var right = col1.right.toFloat(); var top = col1.top.toFloat(); var bottom = col1.bottom.toFloat()
            for (v in listOf(col2, note)) if (v.visibility == VISIBLE) {
                right = max(right, v.right.toFloat()); top = min(top, v.top.toFloat()); bottom = max(bottom, v.bottom.toFloat())
            }
            Box(0f, top, right, bottom)
        }
        val old = bounds
        if (b == null && old == null) return
        if (b != null && old != null && b.left == old.left && b.top == old.top && b.right == old.right && b.bottom == old.bottom) return
        bounds = b
        onBounds?.invoke(b)
    }

    private fun surface() = GradientDrawable().apply {
        cornerRadius = 14 * dp
        setColor(MenuStyle.SURFACE_TOP)
        setStroke(max(1, (0.8f * dp).toInt()), MenuStyle.BORDER)
    }
}
