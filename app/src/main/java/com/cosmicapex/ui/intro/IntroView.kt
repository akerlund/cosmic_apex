package com.cosmicapex.ui.intro

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.provider.Settings
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.cosmicapex.R
import com.cosmicapex.ui.menu.MenuStyle
import kotlin.math.min

/**
 * The intro after a start ([IntroTimeline]): the icon from the splash screen, the wordmark and "Where are we heading now?", over the sky that
 * is already running under it. It is laid over the whole window ([showOver]), the system bars too, so that the icon is in the same place as in
 * the splash screen, and it takes itself away when it is done. A tap skips it. The system's animation speed is followed, and with the
 * animations off the picture stands still and goes after a moment.
 */
@SuppressLint("ViewConstructor")   // built in code only
class IntroView private constructor(context: Context, private val onGone: () -> Unit) : View(context) {
    private val dp = resources.displayMetrics.density
    private val icon = requireNotNull(context.getDrawable(R.drawable.ic_launcher_foreground))
    private val wordmark = requireNotNull(context.getDrawable(R.drawable.wordmark))
    private val iconBox = resources.getDimension(R.dimen.splash_icon)
    private val backdrop = Paint().apply { color = context.getColor(R.color.sky) }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = TAGLINE_INK; typeface = MenuStyle.medium(); textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, resources.displayMetrics)
    }
    private var tagline: StaticLayout? = null
    private val frame = IntroTimeline.Frame()

    private val speed = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    private val still = speed == 0f
    private var startMs = -1L                         // the first frame: Android's splash screen is over the window until then
    private var skipAt: Long? = null
    private var leaving = false
    private val leave = Runnable { remove() }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS   // a picture of a moment; the sky under it is the content
        icon.setBounds((-iconBox / 2).toInt(), (-iconBox / 2).toInt(), (iconBox / 2).toInt(), (iconBox / 2).toInt())
    }

    private fun elapsed(): Long {
        val now = SystemClock.uptimeMillis()
        if (startMs < 0) startMs = now
        return ((now - startMs) / speed).toLong()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (still) postDelayed(leave, IntroTimeline.EXIT_FROM_MS)
    }

    override fun onDetachedFromWindow() { removeCallbacks(leave); super.onDetachedFromWindow() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val width = min(w - (48 * dp).toInt(), (320 * dp).toInt()).coerceAtLeast(1)
        tagline = StaticLayout.Builder.obtain(QUESTION, 0, QUESTION.length, textPaint, width).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
    }

    @SuppressLint("ClickableViewAccessibility")   // a tap only skips a picture that goes by itself; there is nothing to click
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (still) remove() else if (skipAt == null) { skipAt = elapsed(); invalidate() }
        }
        return true                                   // the sky under it gets no touch until the intro has gone
    }

    override fun onDraw(canvas: Canvas) {
        if (leaving) return
        val f = if (still) IntroTimeline.composed(frame) else IntroTimeline.at(elapsed(), skipAt, frame)
        if (f.done) { remove(); return }
        val cx = width / 2f; val cy = height / 2f
        backdrop.alpha = (255 * f.backdrop).toInt()
        canvas.drawPaint(backdrop)

        // The composition: the icon, and under it the wordmark and the question, centred together on the middle.
        val markW = min(width - 64 * dp, 240 * dp)
        val k = markW / WORDMARK_W
        val lettersH = LETTERS_H * k
        val text = tagline
        val textH = text?.height?.toFloat() ?: 0f
        val wordsH = lettersH + WORDS_GAP_DP * dp + textH
        val iconD = iconBox * ICON_SHARE * IntroTimeline.SMALL
        val iconY = cy + IntroTimeline.iconLift(ICON_GAP_DP * dp, wordsH) * f.lift
        val rise = RISE_DP * dp

        canvas.save()
        canvas.translate(cx, iconY)
        canvas.rotate(f.turnDeg)
        canvas.scale(f.scale, f.scale)
        icon.alpha = (255 * f.content).toInt()
        icon.draw(canvas)
        canvas.restore()

        val lettersTop = cy + IntroTimeline.iconLift(ICON_GAP_DP * dp, wordsH) + iconD / 2 + ICON_GAP_DP * dp
        val markTop = lettersTop - LETTERS_TOP * k + f.wordmarkRise * rise
        wordmark.setBounds((cx - markW / 2).toInt(), markTop.toInt(), (cx + markW / 2).toInt(), (markTop + WORDMARK_H * k).toInt())
        wordmark.alpha = (255 * f.content * f.wordmark).toInt()
        wordmark.draw(canvas)

        if (text != null) {
            canvas.save()
            canvas.translate(cx - text.width / 2f, lettersTop + lettersH + WORDS_GAP_DP * dp + f.taglineRise * rise)
            textPaint.alpha = (255 * f.content * f.tagline).toInt()
            text.draw(canvas)
            canvas.restore()
        }
        if (!still) postInvalidateOnAnimation()
    }

    private fun remove() {
        if (leaving) return
        leaving = true
        post { (parent as? ViewGroup)?.removeView(this); onGone() }   // not from within a draw
    }

    companion object {
        private const val QUESTION = "Where are we heading now?"
        private val TAGLINE_INK = 0xFFC3D2F7.toInt()      // the brand's label colour (assets/brand/README.md)

        /** The share of the icon's drawing that its picture takes: the arms reach 300 of the 512 units from its centre. */
        private const val ICON_SHARE = 600f / 1024f
        /** The wordmark's drawing (res/drawable/wordmark.xml): its size and where its letters lie in it, in its own units. */
        private const val WORDMARK_W = 1321f
        private const val WORDMARK_H = 169f
        private const val LETTERS_TOP = 18f
        private const val LETTERS_H = 100f
        private const val ICON_GAP_DP = 22f
        private const val WORDS_GAP_DP = 14f
        /** How far the words rise into their places as they come up. */
        private const val RISE_DP = 10f

        /** Lays the intro over the whole [window] (the activity's decor view), on top of everything that is in it. [onGone] is told when it has gone. */
        fun showOver(window: ViewGroup, onGone: () -> Unit) {
            window.addView(IntroView(window.context, onGone), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }
}
