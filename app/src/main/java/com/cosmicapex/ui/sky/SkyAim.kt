package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.AimInfo
import com.cosmicapex.astro.Ctx
import com.cosmicapex.ui.labels.Box
import kotlin.math.hypot
import kotlin.math.max

/**
 * The object in the crosshair and the info box for it. Stars, planets, the Sun, the Moon, the landmarks, the vectors' markers, the Andromeda
 * Galaxy and the galactic centre are candidates: each frame the layers call [considerAim] (nearest to the centre wins) and [addPick] (can be
 * tapped); once they all have, [resolveAim] picks the object and [layoutAimBox] places the box for it, before the labels, which end before it;
 * [drawAimBox] then shows its facts above the list. A tap on one without a card of its own (a star, a planet, the Sun) pins its box ([pinAt]); a
 * tap on the box closes it ([dismissBox]).
 */
class SkyAim(private val dp: Float, private val paints: SkyPaints) {

    // Objects that can be tapped for the info box (stars, planets, the Sun; landmarks and vectors open their cards instead), rebuilt every frame
    private val pickRef = arrayOfNulls<Any>(MAX_PICKS)
    private val pickX = FloatArray(MAX_PICKS)
    private val pickY = FloatArray(MAX_PICKS)
    private var pickN = 0
    var pinRef: Any? = null                // the object whose info box was opened by a tap
        private set
    private val pinCache = FactsCache(AimFacts::build)
    val pinInfo: AimInfo? get() = pinCache.info
    private var dismissedRef: Any? = null      // dismissed by tapping the box: not shown again by the crosshair until it has left it
    private var dismissedD = Float.MAX_VALUE
    private val boxRect = floatArrayOf(0f, 0f, 0f, 0f)
    private var boxShown = false
    private var boxLabelW = 0                   // the width of the rows' labels in the box of this frame

    // ---- the object in the crosshair (the dot in the middle of the screen), with an info box at the bottom
    private var aimBestD = Float.MAX_VALUE      // nearest candidate this frame
    private var aimBestRef: Any? = null
    private var aimCurD = Float.MAX_VALUE       // where the shown object is this frame
    var aimRef: Any? = null                 // the object being shown (Star, Planet, Landmark, MotionVector, or AimFacts.SUN / MOON / ANDROMEDA)
        private set
    private var aimLostAtMs = 0L
    private val aimCache = FactsCache(AimFacts::build)
    val aimInfo: AimInfo? get() = aimCache.info
    private var aimLayoutsFor: AimInfo? = null
    private var aimLayoutInner = -1           // the width the layouts were made for: the box is laid out again when it changes, as in split screen
    private var aimTitle: StaticLayout? = null
    private var aimSub: StaticLayout? = null
    private var aimRows: List<Pair<StaticLayout, StaticLayout>> = emptyList()
    private var aimSrc: StaticLayout? = null
    private val tpTitle = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL); isFakeBoldText = true }
    private val tpSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL); color = 0xFFB8C2E8.toInt() }
    private val tpLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL); isFakeBoldText = true; color = 0xFF8FA0D8.toInt() }
    private val tpValue = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL); color = 0xFFEAF0FF.toInt() }
    private val tpSrc = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL); color = 0xFF7F8AB5.toInt() }

    fun addPick(ref: Any, p: FloatArray) {
        if (pickN < pickRef.size) { pickRef[pickN] = ref; pickX[pickN] = p[0]; pickY[pickN] = p[1]; pickN++ }
    }

    /** Whether a tap at ([x], [y]) is near an object that [pinAt] would pin. */
    fun canPin(x: Float, y: Float) = TapPick.nearest(pickX, pickY, pickN, x, y, 30 * dp) >= 0

    /** Tap on an object that has no card of its own: open its info box (it stays until you tap the box). Returns false if nothing is near. */
    fun pinAt(x: Float, y: Float): Boolean {
        val best = TapPick.nearest(pickX, pickY, pickN, x, y, 30 * dp)
        if (best < 0) return false
        pinRef = pickRef[best]; pinCache.clear(); dismissedRef = null
        return true
    }

    /** Tap on the info box: it goes away, and the crosshair does not bring it back until the object has left the crosshair. */
    fun dismissBox() {
        val shown = pinRef ?: aimRef
        pinRef = null; pinCache.clear()
        aimRef = null; aimCache.clear(); aimLostAtMs = 0L
        if (shown != null) dismissedRef = shown
    }

    fun resolvePin(ctx: Ctx, nowMs: Long) {
        pinCache.get(pinRef ?: return, ctx, nowMs)
    }

    /** A thin ring round the object whose box was opened by a tap, so that you can see which one it is. */
    fun drawPinRing(c: Canvas) {
        val r = pinRef ?: return
        val info = pinInfo ?: return
        for (i in 0 until pickN) if (pickRef[i] == r) {
            paints.line.pathEffect = null; paints.line.color = info.color or 0xFF000000.toInt(); paints.line.strokeWidth = 1.5f * dp
            c.drawCircle(pickX[i], pickY[i], 13 * dp, paints.line)
            return
        }
    }

    fun considerAim(ref: Any, p: FloatArray?, cx: Float, cy: Float) {
        if (p == null) return
        val d = hypot(p[0] - cx, p[1] - cy)
        if (dismissedRef != null && ref == dismissedRef) { dismissedD = d; return }
        if (d < aimBestD) { aimBestD = d; aimBestRef = ref }
        if (ref == aimRef) aimCurD = d
    }

    /**
     * Decides which object the crosshair is on. A new object is taken when it is within 22 dp of the centre. The one being shown is kept until it is
     * more than 34 dp away, or another is clearly nearer, and it stays for 0.4 s after it has gone, so that the box does not flicker when the phone shakes.
     */
    fun resolveAim(ctx: Ctx, nowMs: Long) {
        val snap = 22 * dp
        val hold = 34 * dp
        val cur = aimRef
        var next: Any? = cur
        if (cur == null || aimCurD > hold) next = if (aimBestD < snap) aimBestRef else null
        else if (aimBestRef != cur && aimBestD + 8 * dp < aimCurD && aimBestD < snap) next = aimBestRef
        if (next == null && cur != null) {
            if (aimLostAtMs == 0L) aimLostAtMs = nowMs
            if (nowMs - aimLostAtMs < 400) next = cur else aimLostAtMs = 0L
        } else aimLostAtMs = 0L
        aimRef = next
        aimCache.get(next, ctx, nowMs)
    }

    fun drawReticle(c: Canvas, cx: Float, cy: Float, showAimBox: Boolean, useSensors: Boolean) {
        if (!showAimBox && !useSensors) return   // as before: the ring is a sensor-mode aid unless it also picks objects
        val info = aimInfo
        paints.line.pathEffect = null
        if (info != null) {
            paints.line.color = (info.color and 0x00FFFFFF) or 0xE6000000.toInt(); paints.line.strokeWidth = 1.8f * dp
        } else {
            paints.line.color = 0x59FFFFFF; paints.line.strokeWidth = 1 * dp
        }
        c.drawCircle(cx, cy, 14 * dp, paints.line)
    }

    private fun layoutOf(text: String, paint: TextPaint, widthPx: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx).build()

    /**
     * Decides the info box of this frame (name, distance and mass for stars, and where the numbers come from) and where it goes: above the list,
     * unless that covers the crosshair, then under the top bar (see [AimBoxLayout]). Called before the labels are placed, so that they end
     * before this frame's box, not the last one's; [drawAimBox] draws it.
     */
    fun layoutAimBox(width: Int, height: Int, cy: Float, safeTop: Float, safeBottom: Float, cardBottom: Float?, leftInset: Float = 0f) {
        boxShown = false
        val info = pinInfo ?: aimInfo ?: return
        // right of the side menu when it is open ([leftInset]); a window too narrow for the box there has none
        val panelW = AimBoxLayout.panelWidth(width - leftInset, dp) ?: return
        val pad = 12 * dp
        val inner = (panelW - 2 * pad).toInt().coerceAtLeast(1)
        val labelW = AimBoxLayout.labelWidth(inner, dp)
        if (aimLayoutsFor !== info || aimLayoutInner != inner) {
            tpTitle.textSize = 17 * dp; tpTitle.color = info.color or 0xFF000000.toInt()
            tpSub.textSize = 12 * dp; tpLabel.textSize = 12 * dp; tpValue.textSize = 13 * dp; tpSrc.textSize = 10 * dp
            aimTitle = layoutOf(info.title, tpTitle, inner)
            aimSub = layoutOf(info.subtitle, tpSub, inner)
            aimRows = info.rows.map { (l, v) -> layoutOf(l, tpLabel, labelW) to layoutOf(v, tpValue, inner - labelW) }
            aimSrc = if (info.source.isEmpty()) null else layoutOf(info.source, tpSrc, inner)
            aimLayoutsFor = info; aimLayoutInner = inner
        }
        val gap = 4 * dp
        val title = checkNotNull(aimTitle) { "layouts are made above" }
        val sub = checkNotNull(aimSub) { "layouts are made above" }
        var h = 2 * pad + title.height + sub.height + gap
        for ((l, v) in aimRows) h += max(l.height, v.height) + gap
        aimSrc?.let { h += it.height + gap }
        val left = AimBoxLayout.left(width.toFloat(), leftInset, panelW)
        val top = AimBoxLayout.top(height.toFloat(), safeTop, safeBottom, h, cy, 24 * dp, 10 * dp, cardBottom) ?: return
        boxShown = true; boxLabelW = labelW
        boxRect[0] = left; boxRect[1] = top; boxRect[2] = left + panelW; boxRect[3] = top + h
    }

    /** Draws the info box where [layoutAimBox] put it this frame, if there is one. */
    fun drawAimBox(c: Canvas) {
        if (!boxShown) return
        val info = aimLayoutsFor ?: return
        val title = checkNotNull(aimTitle) { "laid out in layoutAimBox" }
        val sub = checkNotNull(aimSub) { "laid out in layoutAimBox" }
        val left = boxRect[0]; val top = boxRect[1]; val right = boxRect[2]; val bottom = boxRect[3]
        val pad = 12 * dp
        val gap = 4 * dp
        val labelW = boxLabelW
        paints.fill.shader = null; paints.fill.color = 0xEB0A1026.toInt()
        c.drawRoundRect(left, top, right, bottom, 14 * dp, 14 * dp, paints.fill)
        paints.line.color = (info.color and 0x00FFFFFF) or 0x99000000.toInt(); paints.line.strokeWidth = 1.2f * dp; paints.line.pathEffect = null
        c.drawRoundRect(left, top, right, bottom, 14 * dp, 14 * dp, paints.line)

        c.save(); c.translate(left + pad, top + pad)
        title.draw(c); c.translate(0f, title.height.toFloat())
        sub.draw(c); c.translate(0f, sub.height + gap)
        for ((l, v) in aimRows) {
            l.draw(c)
            c.save(); c.translate(labelW.toFloat(), 0f); v.draw(c); c.restore()
            c.translate(0f, max(l.height, v.height) + gap)
        }
        aimSrc?.draw(c)
        c.restore()
    }

    /** What the box is about: the pinned object, or else the one in the crosshair. */
    val shown: Any? get() = pinRef ?: aimRef

    /** Start of a frame: forget last frame's candidates. */
    fun beginFrame() {
        aimBestD = Float.MAX_VALUE; aimBestRef = null; aimCurD = Float.MAX_VALUE; dismissedD = Float.MAX_VALUE; pickN = 0
    }

    /** The crosshair is not looking for an object (the box is switched off in the settings): nothing is shown unless pinned. */
    fun clearAim() { aimRef = null; aimCache.clear() }

    /** After the layers have run: an object that was dismissed may come back once it has left the crosshair. */
    fun releaseDismissed() { if (dismissedRef != null && dismissedD > 34 * dp) dismissedRef = null }

    fun hasPin() = pinRef != null

    /** A pinned box that was drawn in the last frame; a pin whose box had no room is not shown ([SkyTapRule] lets go of it). */
    fun pinShown() = pinRef != null && boxShown

    /**
     * The layer [l] is switched off: its pinned box and what the crosshair had of it go at once, and so does a dismissal. What is in another
     * layer stays. Should another layer still draw the same thing (the Andromeda Galaxy is also the marker of the motion `m31`), the crosshair
     * takes it again in the next frame.
     */
    fun dropLayer(l: SkyLayer) {
        if (SkyLayer.ofRef(pinRef) == l) clearPin()
        if (SkyLayer.ofRef(aimRef) == l) { aimRef = null; aimCache.clear(); aimLostAtMs = 0L }
        if (SkyLayer.ofRef(dismissedRef) == l) dismissedRef = null
    }

    fun clearPin() { pinRef = null; pinCache.clear() }

    fun boxContains(x: Float, y: Float) = boxShown && TapPick.inside(boxRect, x, y)

    /** The info box of this frame, as [layoutAimBox] placed it, or null if there is none. */
    fun box(): Box? = if (boxShown) Box(boxRect[0], boxRect[1], boxRect[2], boxRect[3]) else null

    companion object {
        /** Tappable objects per frame: the stars, the planets and the Sun. More are dropped without a sound, so a test keeps the catalogue under it. */
        const val MAX_PICKS = 600
    }
}
