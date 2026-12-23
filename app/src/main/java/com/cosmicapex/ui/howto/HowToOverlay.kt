package com.cosmicapex.ui.howto

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cosmicapex.ui.labels.Box
import com.cosmicapex.ui.menu.MenuStyle
import com.cosmicapex.ui.panels.ActionRow
import com.cosmicapex.ui.panels.PanelStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * How to use on the screen: a box with the offer or a step of the tour and its buttons, and round what the step is about a ring, joined to
 * the box by a thin line. On the steps about the buttons and the card the rest of the screen is dimmed a little, with the ring's inside left
 * clear. The ring glides from one step's target to the next and gives one pulse when a step starts; nothing loops, and the animations follow
 * the system's speed (off: everything is at once where it ends).
 *
 * While it is shown it takes every touch outside its box, and what lies under it is hidden from screen readers, as under a dialog; they read
 * the box's words as they come. [locate] is asked where the ring and the bars are before every layout, and again by [track] for a ring that
 * moves. It draws nothing between steps and asks the views under it for nothing: the sky keeps its own pace.
 */
@SuppressLint("ViewConstructor")   // built in code only
class HowToOverlay(context: Context) : FrameLayout(context) {
    private val dp = resources.displayMetrics.density
    private fun Float.px() = this * dp
    private fun Int.px() = (this * dp).toInt()

    /** Fills in where the step's target is, where the bars end and what the box must not cover, in this view's coordinates. */
    var locate: ((HowToFrame) -> Unit)? = null

    val isOpen get() = visibility == View.VISIBLE

    private val frame = HowToFrame()
    private val box = LinearLayout(context)
    private val header = text(12.5f, MenuStyle.HELP).apply { typeface = MenuStyle.medium() }
    private val title = text(17f, PanelStyle.INK).apply { typeface = MenuStyle.semiBold() }
    private val body = text(14f, PanelStyle.INK).apply { setPadding(0, 6.px(), 0, 0); setLineSpacing(0f, 1.08f) }
    private val actions = ActionRow(context, lineInset = PAD_DP.px())

    private val boxPos = FloatArray(2)
    private var placedClear = false           // the box found a place clear of the ring: it may have a leader line
    private var dim = false
    private var backEdge = false

    // the ring as drawn: it glides from where it was ([from]) to where its target is now
    private val target = RectF()
    private val from = RectF()
    private val drawn = RectF()
    private var hadFrom = false
    private var round = false
    private var dimFrom = 0f
    private var dimNow = 0f
    private var t = 1f                         // 0 to 1 over the animation of a step's start

    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = STEP_MS
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DIM }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = MenuStyle.ACTIVE; strokeWidth = 2f.px() }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = MenuStyle.ACTIVE }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MenuStyle.ACTIVE and 0x00FFFFFF or 0xB0000000.toInt(); strokeWidth = 1f.px() }
    private val chevron = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = MenuStyle.ACTIVE; strokeWidth = 2.5f.px(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val leader = FloatArray(4)
    private val hidden = ArrayList<Pair<View, Int>>()

    init {
        visibility = View.GONE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO      // only its box is read
        setWillNotDraw(false)
        box.orientation = LinearLayout.VERTICAL
        box.background = GradientDrawable().apply {
            setColor(SURFACE); cornerRadius = RADIUS_DP.px(); setStroke(0.75f.px().toInt().coerceAtLeast(1), MenuStyle.BORDER)
        }
        box.clipToOutline = true
        val words = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(PAD_DP.px(), 12.px(), PAD_DP.px(), 12.px()) }
        words.addView(header); words.addView(title); words.addView(body)
        // a screen reader reads the box when it comes and each time a step changes its words, without moving the reader's focus
        words.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        // the words scroll if a large font makes the box taller than the screen; the buttons stay in reach
        box.addView(ScrollView(context).apply { overScrollMode = View.OVER_SCROLL_NEVER; addView(words) },
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 1f))
        box.addView(actions, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(box, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    private fun text(sp: Float, color: Int) = TextView(context).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color) }

    /** The offer, after the intro on a first start: [onYes] starts the tour, [onNo] puts it away. */
    fun showOffer(onYes: () -> Unit, onNo: () -> Unit) = show(null, HowToOffer.TITLE, HowToOffer.BODY, dim = false, backEdge = false, animate = true) {
        add("Show me how", null, 0, MenuStyle.ACTIVE, MenuStyle.semiBold()) { onYes() }
        add("Not now", null, 0, PanelStyle.CLOSE_INK, MenuStyle.medium()) { onNo() }
    }

    /** A step of the tour: Next (Finish on the [last]) goes on, End stops. [animate] is false when the tour is taken up again after a turn. */
    fun showStep(tour: HowToTour, text: String, animate: Boolean, onNext: () -> Unit, onEnd: () -> Unit) {
        val s = tour.step
        show(tour.header, s.title, text, s.dim, s.target == HowToStep.Target.BACK_EDGE, animate) {
            add(if (tour.isLast) "Finish" else "Next", null, 0, MenuStyle.ACTIVE, MenuStyle.semiBold()) { onNext() }
            if (!tour.isLast) add("End", null, 0, PanelStyle.CLOSE_INK, MenuStyle.medium()) { onEnd() }
        }
    }

    fun hide() {
        if (!isOpen) return
        anim.cancel(); box.animate().cancel()
        visibility = View.GONE
        for ((v, mode) in hidden) v.importantForAccessibility = mode
        hidden.clear()
    }

    /** Looks again where the ring's target is (a label in the Sky view moves with the phone), and draws it there if it moved. */
    fun track() {
        if (!isOpen) return
        val l = frame.ring[0]; val tp = frame.ring[1]; val r = frame.ring[2]; val b = frame.ring[3]; val had = frame.hasRing
        frame.clear(); locate?.invoke(frame)
        if (had != frame.hasRing || abs(l - frame.ring[0]) >= 1 || abs(tp - frame.ring[1]) >= 1 || abs(r - frame.ring[2]) >= 1 || abs(b - frame.ring[3]) >= 1) {
            ringTarget(); invalidate()
        }
    }

    private fun show(head: String?, titleText: String, bodyText: String, dim: Boolean, backEdge: Boolean, animate: Boolean, buttons: ActionRow.() -> Unit) {
        val wasOpen = isOpen
        // where the ring is now drawn, so that it glides from there to the new target
        hadFrom = wasOpen && frame.hasRing; from.set(drawn)
        dimFrom = if (wasOpen) dimNow else 0f
        header.text = head; header.visibility = if (head == null) View.GONE else View.VISIBLE
        title.text = titleText; body.text = bodyText
        actions.removeAllViews(); actions.buttons()
        this.dim = dim; this.backEdge = backEdge
        if (!wasOpen) {
            hideWhatIsUnder()
            visibility = View.VISIBLE
        }
        requestLayout()
        anim.cancel()
        if (animate) {
            t = 0f; anim.start()
            box.alpha = 0f; box.translationY = SLIDE_DP.px()
            box.animate().alpha(1f).translationY(0f).setDuration(BOX_MS).setInterpolator(DecelerateInterpolator()).start()
        } else { t = 1f; box.alpha = 1f; box.translationY = 0f }
    }

    /** Hides the views under this one from screen readers while it is shown, as a dialog does; [hide] gives them back their own setting. */
    private fun hideWhatIsUnder() {
        val p = parent as? ViewGroup ?: return
        for (i in 0 until p.indexOfChild(this)) {
            val v = p.getChildAt(i)
            hidden += v to v.importantForAccessibility
            v.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // as wide as the screen less a margin on each side, and never wider than reads well; changed in place, inside this measure
        val w = min(MeasureSpec.getSize(widthMeasureSpec) - 2 * MARGIN_DP.px(), MAX_WIDTH_DP.px()).coerceAtLeast(1)
        (box.layoutParams as LayoutParams).let { if (it.width != w) it.width = w }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        frame.clear(); locate?.invoke(frame)
        ringTarget()
        val m = MARGIN_DP.px().toFloat()
        val bounds = Box(m, m, width - m, height - m)
        val a = frame.area
        val area = Box(max(bounds.left, a.left + m), max(bounds.top, a.top + m), min(bounds.right, a.right - m), min(bounds.bottom, a.bottom - m))
        val ring = if (frame.hasRing) Box(target.left, target.top, target.right, target.bottom) else null
        placedClear = HowToLayout.place(bounds, area, ring, box.measuredWidth.toFloat(), box.measuredHeight.toFloat(), GAP_DP.px(), frame.keepOut, boxPos)
        val x = boxPos[0].toInt(); val y = boxPos[1].toInt()
        box.layout(x, y, x + box.measuredWidth, y + box.measuredHeight)
    }

    /** The ring round the located target: a rectangle a little larger than it, or the circle as given. */
    private fun ringTarget() {
        round = frame.round
        val r = frame.ring
        val pad = if (round) 0f else RING_PAD_DP.px()
        target.set(r[0] - pad, r[1] - pad, r[2] + pad, r[3] + pad)
    }

    @SuppressLint("ClickableViewAccessibility")   // nothing to click: it only keeps touches from what lies under it
    override fun onTouchEvent(event: MotionEvent): Boolean = isOpen

    override fun dispatchDraw(canvas: Canvas) {
        if (!isOpen) return
        val glide = ease(min(1f, t * STEP_MS / GLIDE_MS))
        if (frame.hasRing) {
            if (hadFrom) drawn.set(lerp(from.left, target.left, glide), lerp(from.top, target.top, glide), lerp(from.right, target.right, glide), lerp(from.bottom, target.bottom, glide))
            else drawn.set(target)
        }
        dimNow = lerp(dimFrom, if (dim) 1f else 0f, glide)
        if (dimNow > 0.01f) {
            path.rewind()
            path.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
            if (frame.hasRing) {
                if (round) path.addOval(drawn, Path.Direction.CW) else path.addRoundRect(drawn, HOLE_RADIUS_DP.px(), HOLE_RADIUS_DP.px(), Path.Direction.CW)
            }
            shade.alpha = (DIM_ALPHA * dimNow).toInt()
            canvas.drawPath(path, shade)
        }
        if (frame.hasRing) {
            // a faint wide edge, one pulse that grows and fades as the step starts, and the ring itself
            glow.strokeWidth = 6f.px(); glow.alpha = 0x30
            ring(canvas, drawn, 0f, glow)
            if (t < 1f) { glow.strokeWidth = 3f.px(); glow.alpha = (0x90 * (1 - t)).toInt(); ring(canvas, drawn, PULSE_DP.px() * t, glow) }
            ring(canvas, drawn, 0f, ringPaint)
            if (placedClear && HowToLayout.leader(box.x, box.y, box.x + box.width, box.y + box.height, drawn.left, drawn.top, drawn.right, drawn.bottom, RADIUS_DP.px() + 4f.px(), leader)) {
                line.alpha = (0xB0 * box.alpha).toInt()
                canvas.drawLine(leader[0], leader[1], leader[2], leader[3], line)
            }
        }
        if (backEdge) {
            // where the back gesture starts: a chevron slides in from the left edge, once
            val x = lerp(-EDGE_DP.px(), EDGE_DP.px(), ease(min(1f, t * 2))); val cy = height / 2f; val h = 12f.px()
            path.rewind(); path.moveTo(x + 9f.px(), cy - h); path.lineTo(x, cy); path.lineTo(x + 9f.px(), cy + h)
            canvas.drawPath(path, chevron)
        }
        super.dispatchDraw(canvas)
    }

    private fun ring(c: Canvas, r: RectF, grow: Float, p: Paint) {
        if (round) c.drawOval(r.left - grow, r.top - grow, r.right + grow, r.bottom + grow, p)
        else c.drawRoundRect(r.left - grow, r.top - grow, r.right + grow, r.bottom + grow, HOLE_RADIUS_DP.px() + grow, HOLE_RADIUS_DP.px() + grow, p)
    }

    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k
    private fun ease(k: Float) = 1 - (1 - k) * (1 - k)

    companion object {
        private const val STEP_MS = 900L           // the pulse; the ring glides in the first GLIDE_MS of it
        private const val GLIDE_MS = 320f
        private const val BOX_MS = 220L
        private const val SLIDE_DP = 12f
        private const val MARGIN_DP = 12
        private const val MAX_WIDTH_DP = 360
        private const val PAD_DP = 14
        private const val RADIUS_DP = 14f
        private const val GAP_DP = 12f
        private const val RING_PAD_DP = 6f
        private const val HOLE_RADIUS_DP = 12f
        private const val PULSE_DP = 10f
        private const val EDGE_DP = 14f
        private val SURFACE = 0xF00A1026.toInt()   // the info card's surface
        private val DIM = 0xFF050816.toInt()       // the sky's colour, at DIM_ALPHA
        private const val DIM_ALPHA = 0x73           // 45 %
    }
}
