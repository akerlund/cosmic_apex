package com.cosmicapex.ui.sky

import android.content.Context
import android.graphics.Canvas
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import com.cosmicapex.MainActivity
import com.cosmicapex.R
import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.DEG
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Motions
import com.cosmicapex.astro.Stars
import com.cosmicapex.astro.Vec3
import com.cosmicapex.sensors.OrientationProvider
import com.cosmicapex.ui.cmb.CmbChoice
import com.cosmicapex.ui.cmb.CmbLayer
import com.cosmicapex.ui.common.BodyIconAtlas
import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.common.TextCache
import com.cosmicapex.ui.common.ViewDescription
import com.cosmicapex.ui.labels.Box
import com.cosmicapex.ui.labels.GutterLayout
import com.cosmicapex.ui.labels.HitTargets
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The sky view. Gnomonic (rectilinear) projection around the viewing direction, like a camera.
 * Everything is drawn from ENU vectors; the camera is given either by the sensors or by azimuth/altitude when dragging.
 */
class SkyView(context: Context) : View(context) {

    // ---------- state set by MainActivity
    var latDeg = 59.33
    var lonDeg = 18.07
    var simMillis = System.currentTimeMillis()
        set(value) {
            if (value < field) labelTexts.clear()  // returning to now changes speeds and distances immediately
            field = value
        }
    var sensorPose: OrientationProvider.Pose? = null
        set(pose) {
            val old = field
            field = pose
            // a phone held still keeps sending poses that differ in the last digits: only a real turn counts as activity
            if (useSensors && pose != null && (old == null || (old.forward dot pose.forward) < POSE_STILL_COS || (old.up dot pose.up) < POSE_STILL_COS)) markActive()
        }
    var useSensors = false
        set(value) { field = value; if (value) aimTurn.cancel() }   // the sensors take over: an old turn must not resume when manual mode returns
    var enabled = Motions.all.map { it.id }.filter { it !in Motions.OFF_BY_DEFAULT }.toMutableSet()
    var selected: String? = null
        set(value) { field = value; markActive() }
    var onSelect: ((String) -> Unit)? = null

    /** A tap on the open sky with nothing else to do ([SkyTapRule] rule 8): MainActivity opens or closes the side menu. */
    var onEmptyTap: (() -> Unit)? = null

    /** A tap on the open sky while a card is open (rule 7): MainActivity closes the card. */
    var onCloseCard: (() -> Unit)? = null

    /** The screen reader's way to the side menu, which needs no place on the screen: open or close it, and whether it is open. */
    var onMenuAction: (() -> Unit)? = null
    var menuOpen: () -> Boolean = { false }

    /** Which layers are drawn (the side menu's switches, saved by MainActivity). */
    val layers = SkyLayers()
    var cmb: CmbLayer? = null                   // the map of the cosmic microwave background (shared with the Space view)
    var cmbChoice = CmbChoice.AUTO              // by default not drawn in the Sky view
    var showSunPath = true          // the Sun's and the Moon's paths across the sky for the day (one switch, saved)
    var showPlanetPaths = true      // the planets' paths across the sky for the day, and a light pulse along each planet's orbit (saved)

    /** The hours and the times of rise and set on every path that is drawn, not only on the chosen body's (the side menu's "Times on paths", saved). */
    var pathTimes = true
    var speedUnit = SpeedUnit.KM_S
        set(value) { field = value; labelTexts.clear() }

    /** The info box for the object in the crosshair can be switched off (a switch in the settings panel). */
    var showAimBox = true

    /** The stars in their colours by distance, with a key at the bottom (a switch in the side menu, saved); only while the stars are shown. */
    var starsByDistance = false
    private val distanceKeyShown get() = starsByDistance && layers[SkyLayer.STARS]

    /** The labels: shown or not, and where they may go (the settings panel's choices, saved). */
    var showLabels: Boolean
        get() = labels.shown
        set(v) { labels.shown = v }
    var labelPlacement: GutterLayout.Placement
        get() = labels.placement
        set(v) { labels.placement = v }

    /** MainActivity gives the lower edge of an open info card in this view's coordinates (null when none is open), so that the box keeps clear of it. */
    var cardBottom: () -> Float? = { null }

    /** The open card in this view's coordinates, or null: a tap there is not on the open sky. */
    var cardBox: () -> Box? = { null }

    /**
     * The side menu while it is open, in this view's coordinates (its columns and the note beside an icon), or null: no label is drawn under
     * it, and the info box keeps to the right of it. MainActivity sets it when the menu's size or place changes, not on every frame.
     */
    var sideMenuBox: Box? = null
        set(value) { field = value; invalidate() }

    /**
     * How far down the screen the crosshair is (the side menu's "Horizon", saved). A new choice glides there in about a quarter of a second
     * ([crosshairFraction]), in both modes: the crosshair is where the phone points, so the horizon comes to it when you point at it.
     */
    var horizonPlace = HorizonPlace.DEFAULT
        set(value) { field = value; markActive() }

    /** How the sky is laid onto the screen (the side menu's "Projection"); a lens with a lower widest zoom pulls the zoom in ([clampZoom]). */
    var lens = SkyLens.DEFAULT
        set(value) { field = value; markActive() }

    /** The crosshair's height as a fraction of the view's, on its way to [horizonPlace]'s. */
    private var crosshairFraction = Float.NaN

    /** Where the crosshair is drawn, in this view's coordinates: How to use's ring goes round it. */
    val crosshairX get() = width / 2f
    val crosshairY get() = height * (if (crosshairFraction.isNaN()) horizonPlace.fraction else crosshairFraction)

    /** Manual mode: viewing direction. */
    var camAz = 150.0
    var camAlt = 25.0

    /**
     * How many degrees the view spans across its shorter side. 60° by default: the projection keeps straight lines straight, and at 90° a tall
     * phone's long side spanned about 129°, stretching the top and bottom about five times; at 60° it is about 100° and 2.4 times. A pinch sets it
     * (15° to 140°, or less through a lens whose widest zoom is less, [maxFovDeg]), and [onZoomed] is told when a pinch ends, so that it can be saved.
     */
    var fovDeg = DEFAULT_FOV_DEG
    var onZoomed: (() -> Unit)? = null

    /** Areas at the top and bottom that MainActivity covers with the top bar and the list. Labels are placed outside them. */
    var safeTop = 0f
    var safeBottom = 0f

    /** The bottom of what the labels, the info box and the edge arrows may use: above the list, and above the key when it is shown. */
    private val contentBottom get() = safeBottom + if (distanceKeyShown) SkyBackdrop.KEY_DP * dp else 0f

    // ---------- camera for the current frame
    private val proj = SkyProjection()

    private val dp = resources.displayMetrics.density
    private val paints = SkyPaints(dp)
    /** What a tap can hit: the label pills as drawn and the markers and arrows, rebuilt every frame. */
    private val hits = HitTargets()
    /** The words of the labels change slowly (a speed, a distance, a phase), so they are made four times a second and not on every frame. */
    private val labelTexts = TextCache()
    private val labels = SkyLabels(dp, paints)
    private val aim = SkyAim(dp, paints)
    private val guide = SkyGuide(dp, paints, proj)

    /** Sensor mode: an arrow at the crosshair shows the way to turn the phone to [title], until it is in the crosshair ([SkyGuide]). */
    fun guideTo(title: String, color: Int, enu: (Ctx) -> Vec3?) { guide.start(title, color, enu); markActive(); invalidate() }
    fun stopGuide() { guide.stop(); invalidate() }
    val guiding get() = guide.active

    /** Where [id] was drawn in the last frame, its label or else its marker ([HitTargets.boundsOf]): How to use points at it. */
    fun targetBounds(id: String, out: FloatArray) = hits.boundsOf(id, out)

    /** The info box at the crosshair as last drawn, or null when none is shown: How to use keeps its own box clear of it. */
    fun aimBoxBounds() = aim.box()
    private val dayPaths = SkyDayPaths(proj, paints, dp)
    private val deepSky = SkyDeepSky(proj, paints, dp, labels, aim, hits)
    private val pulses = SkyPulses(proj, paints, dp)
    /** The pictures of the planets and of the deep-sky objects, drawn once into bitmaps. */
    private val icons = BodyIconAtlas(context, dp)
    private val planets = SkyPlanets(proj, paints, dp, aim, dayPaths, pulses, icons)
    private val landmarks = SkyLandmarks(proj, paints, dp, aim, labels, labelTexts, hits, icons)
    private val pictureSlots = PathTimeSlots(Landmarks.all.size + Stars.all.size)   // the giants' and landmarks' pictures, so they do not overlap
    private val vectors = SkyVectors(proj, paints, dp, labels, labelTexts, hits, aim)
    private val backdrop = SkyBackdrop(proj, paints, dp, aim, icons)

    private var animK = 1f
    private var lastNanos = 0L

    // Time in seconds, used by the animations
    private var tSec = 0.0

    private var frameMs = 0L

    // ---------- projection
    // Displayed camera. Follows the target (sensors or manual) directly, but glides smoothly for a short time after a mode switch
    // so that the view does not jump when switching between Sensors and Manual.
    private var dr = Vec3(1.0, 0.0, 0.0)
    private var du = Vec3(0.0, 0.0, 1.0)
    private var df = Vec3(0.0, 1.0, 0.0)
    private var camInit = false
    private var lastSensorsMode = false
    private var blendUntilNanos = 0L

    private fun setupCamera(now: Long, dt: Double) {
        val pose = sensorPose
        val sensorsNow = useSensors && pose != null
        val tr: Vec3; val tu: Vec3; val tf: Vec3
        if (useSensors && pose != null) {
            tr = pose.right; tu = pose.up; tf = pose.forward
        } else {
            // When we leave sensor mode the manual camera continues from where we were looking.
            if (camInit && lastSensorsMode) {
                val (az0, alt0) = Astro.toAltAz(df)
                camAz = az0; camAlt = CameraLimits.clampAlt(alt0)
            }
            val az = camAz * DEG
            val al = camAlt * DEG
            tf = Vec3(sin(az) * cos(al), cos(az) * cos(al), sin(al))
            tr = Vec3(cos(az), -sin(az), 0.0)
            tu = Vec3(-sin(az) * sin(al), -cos(az) * sin(al), cos(al))
        }
        if (!camInit) {
            dr = tr; du = tu; df = tf; camInit = true
        } else {
            if (sensorsNow != lastSensorsMode) blendUntilNanos = now + 700_000_000L
            if (now < blendUntilNanos) {
                val k = 1 - exp(-dt / 0.12)
                df = (df * (1 - k) + tf * k).normalized()
                du = (du * (1 - k) + tu * k).normalized()
                du = (du - df * (du dot df)).normalized()
                dr = (df cross du).normalized()
            } else {
                dr = tr; du = tu; df = tf
            }
        }
        lastSensorsMode = sensorsNow
        val target = horizonPlace.fraction
        crosshairFraction = when {
            crosshairFraction.isNaN() || abs(target - crosshairFraction) < 5e-4f -> target
            else -> { markActive(); crosshairFraction + (target - crosshairFraction) * (1 - exp(-dt / 0.06)).toFloat() }
        }
        clampZoom()
        proj.configure(dr, du, df, width, height, fovDeg, crosshairFraction, lens)
    }

    private val currentFraction get() = if (crosshairFraction.isNaN()) horizonPlace.fraction else crosshairFraction

    /**
     * The widest zoom [lens] allows on this view with the crosshair [fraction] of the way down ([SkyLens.maxFovDeg]): 140°, or less, so that
     * no corner of the screen is more than 140° from the crosshair.
     */
    fun maxFovDeg(fraction: Float = currentFraction): Double {
        if (width == 0 || height == 0) return SkyLens.MAX_FOV_DEG
        return lens.maxFovDeg(min(width, height), SkyProjection.cornerPx(width, height, width / 2f, height * fraction))
    }

    /**
     * Keeps [fovDeg] within what a pinch can reach through [lens] with the crosshair [fraction] of the way down (where it is, or where a new
     * [horizonPlace] takes it); true if it had to be pulled in, so that the caller can save it.
     */
    fun clampZoom(fraction: Float = currentFraction): Boolean {
        val v = fovDeg.coerceIn(SkyLens.MIN_FOV_DEG, maxOf(SkyLens.MIN_FOV_DEG, maxFovDeg(fraction)))
        if (v == fovDeg) return false
        fovDeg = v
        return true
    }

    private fun polyline(c: Canvas, pts: List<Vec3>) = proj.polyline(c, pts, paints.path, paints.line)

    // ---------- when to draw
    // The sky is drawn on every frame while something changes (a touch, a turn of the phone, a glide, a selection, a fast clock) and for
    // ACTIVE_MS after the last change. After that only the light pulses move, so 30 frames a second are enough while one is on the screen and
    // 4 a second otherwise (the stars move 0.004° a second). A pulse that comes into view is caught by the next of those frames. Every extension is a time limit, so nothing can keep the view at full rate for ever.
    private var activeUntilMs = 0L
    private var lastDrawMs = 0L
    private var ambientIntervalMs = AMBIENT_PULSE_MS
    private var redrawFromTick = false

    /** Something changed: draw every frame for the next [ACTIVE_MS]. */
    fun markActive() { activeUntilMs = SystemClock.uptimeMillis() + ACTIVE_MS }

    override fun invalidate() {
        if (!redrawFromTick) markActive()
        super.invalidate()
    }

    /** What a screen reader says for this view: where it looks and what the aim box shows (see [ViewDescription]). */
    fun describe(): String {
        val (az, alt) = Astro.toAltAz(proj.forward)
        return ViewDescription.sky(az, alt, useSensors, aimed = aim.aimInfo?.title, pinned = aim.pinInfo?.title)
    }

    /** Called on every frame by the activity: draws when the policy above says it is time. */
    fun redrawIfDue() {
        val now = SystemClock.uptimeMillis()
        if (now >= activeUntilMs && now - lastDrawMs < ambientIntervalMs) return
        redrawFromTick = true
        invalidate()
        redrawFromTick = false
    }

    // ---------- drawing
    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        frameMs = now / 1_000_000L
        val dt = if (lastNanos == 0L) 0.0 else ((now - lastNanos) / 1e9).coerceIn(0.0, 0.05)
        lastNanos = now
        animK = (1 - exp(-dt / 0.09)).toFloat()  // time constant 90 ms
        tSec = now / 1e9
        setupCamera(now, dt)    // first: on the first manual frame after the sensors it takes the camera from where the view points
        if (aimTurn.step(camAz, camAlt, dt)) { camAz = aimTurn.camAz; camAlt = aimTurn.camAlt; markActive() }
        if (now < blendUntilNanos) markActive()
        val ctx = Ctx(simMillis, latDeg, lonDeg)
        val frame = ctx.frame
        c.drawColor(0xFF050816.toInt())
        aim.beginFrame()
        hits.clear()        // before the first layer: the Andromeda Galaxy and the galactic centre add what they cover

        val milkyWay = layers[SkyLayer.MILKY_WAY]
        deepSky.drawCmb(c, frame, cmb, cmbChoice)
        if (layers[SkyLayer.GROUND]) backdrop.drawGround(c)
        if (milkyWay) deepSky.drawMilkyWay(c, ctx)
        deepSky.clearM31Label()
        if (layers[SkyLayer.DEEP_SKY]) deepSky.drawAndromeda(c, frame)
        backdrop.drawGuides(c, ctx, layers[SkyLayer.GRID], milkyWay, deepSky.galacticEnu)

        // the pulse runs along the ecliptic, so it goes with the grid's line
        var pulseSeen = layers[SkyLayer.GRID] && pulses.drawSun(c, frame, ctx.sunLonDeg, tSec)
        if (showSunPath) {
            dayPaths.drawSun(c, ctx, aim.shown)
            // the Moon cannot be pinned by a tap as the Sun can: its card (selected) counts as the tap
            dayPaths.drawMoon(c, ctx, aim.shown === AimFacts.MOON || selected == AimFacts.MOON)
        }
        if (layers[SkyLayer.CONSTELLATIONS]) backdrop.drawConstellations(c, frame)
        if (layers[SkyLayer.STARS]) backdrop.drawStars(c, frame, fovDeg, starsByDistance, aim.shown, selected)

        val planetsShown = layers[SkyLayer.PLANETS]
        if (planetsShown && planets.draw(c, ctx, SkyBackdrop.zoomOf(fovDeg), showPlanetPaths, tSec)) pulseSeen = true
        // the times on the paths, once every path is drawn: the chosen body's first, then (with pathTimes) the others' where there is room
        dayPaths.drawTimes(c, ctx, aim.shown, selected == AimFacts.MOON, pathTimes, showSunPath, planetsShown && showPlanetPaths, sideMenuBox)
        if (layers[SkyLayer.COMPASS]) backdrop.drawCompass(c)
        backdrop.drawSun(c, ctx)

        drawVectors(c, ctx, now / 1_000_000L)

        aim.drawReticle(c, proj.cx, proj.cy, showAimBox, useSensors)
        if (!useSensors) guide.stop() else if (guide.draw(c, ctx, tSec)) markActive()
        aim.drawPinRing(c)
        aim.drawAimBox(c)
        if (distanceKeyShown) backdrop.drawDistanceKey(c, height - safeBottom)
        lastDrawMs = SystemClock.uptimeMillis()
        ambientIntervalMs = if (pulseSeen) AMBIENT_PULSE_MS else AMBIENT_IDLE_MS
    }

    /**
     * Everything that is drawn in the vector phase: the markers, then the landmarks (their labels share the queue), then the arrows and the
     * labels. Between the two, every object the crosshair can pick has been drawn, so the info box of this frame is decided there, and the labels
     * end before it from its first frame on.
     */
    private fun drawVectors(c: Canvas, ctx: Ctx, nowMs: Long) {
        labels.clearQueue()
        val offscreen = vectors.drawMarkers(c, ctx, enabled, selected, speedUnit, tSec, frameMs)
        pictureSlots.reset(null)
        if (layers[SkyLayer.STARS]) backdrop.blockGiants(pictureSlots)
        landmarks.draw(c, ctx, selected, aim.shown, frameMs, layers, SkyBackdrop.zoomOf(fovDeg), fovDeg, pictureSlots)
        if (layers[SkyLayer.MILKY_WAY]) deepSky.drawGalacticCentre(c, ctx, selected)
        deepSky.queueM31Label("m31" in enabled)
        if (showAimBox) aim.resolveAim(ctx, nowMs) else aim.clearAim()
        aim.releaseDismissed()
        aim.resolvePin(ctx, nowMs)
        val menu = sideMenuBox
        aim.layoutAimBox(width, height, proj.cy, safeTop, contentBottom, cardBottom(), menu?.right ?: 0f)
        labels.keepOut = aim.box()
        labels.blocked = menu
        vectors.drawEdgeArrows(c, offscreen, selected, safeTop, contentBottom, animK)
    }

    // ---------- touch handling
    private val drag = DragTracker()
    private val scaler = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            fovDeg = (fovDeg / d.scaleFactor).coerceIn(SkyLens.MIN_FOV_DEG, maxOf(SkyLens.MIN_FOV_DEG, maxFovDeg())); invalidate(); return true
        }

        override fun onScaleEnd(d: ScaleGestureDetector) { onZoomed?.invoke() }
    })

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaler.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { drag.start(e.getPointerId(0), e.x, e.y); aimTurn.cancel() }
            MotionEvent.ACTION_POINTER_DOWN -> drag.secondFinger()
            // The finger that stays carries on from where it is, not from where it was before the pinch: otherwise its first move would be a jump.
            MotionEvent.ACTION_POINTER_UP -> {
                val left = (0 until e.pointerCount).firstOrNull { it != e.actionIndex }
                if (left != null) drag.rebase(e.getPointerId(left), e.getX(left), e.getY(left)) else drag.cancel()
            }
            MotionEvent.ACTION_CANCEL -> drag.cancel()
            MotionEvent.ACTION_MOVE -> if (!scaler.isInProgress && e.pointerCount == 1) {
                if (drag.drag(e.getPointerId(0), e.x, e.y) && !useSensors) {
                    val k = fovDeg / min(width, height)
                    camAz = (camAz - drag.dx * k + 360) % 360
                    camAlt = CameraLimits.clampAlt(camAlt + drag.dy * k)
                    invalidate()
                }
            } else drag.secondFinger()
            MotionEvent.ACTION_UP -> if (drag.isTap(8 * dp) && tap(e.x, e.y)) performClick()
        }
        return true
    }

    /** A tap at ([x], [y]), as [SkyTapRule] decides; false if it did nothing. */
    private fun tap(x: Float, y: Float): Boolean {
        val hit = hits.pick(x, y, 34 * dp)
        val card = cardBox()
        val inOpenSky = y >= safeTop && y <= height - safeBottom && (card == null || x < card.left || x > card.right || y < card.top || y > card.bottom)
        val out = SkyTapRule.decide(
            onBox = aim.boxContains(x, y), onTarget = hit != null, onPickable = aim.canPin(x, y), onOccupied = hits.occupied(x, y, 30 * dp),
            inOpenSky = inOpenSky, pinShown = aim.pinShown(), pinHidden = aim.hasPin() && !aim.pinShown(), cardOpen = card != null,
        )
        if (out.releasePin) aim.clearPin()
        when (out.action) {
            SkyTapRule.Action.DISMISS_BOX -> aim.dismissBox()
            SkyTapRule.Action.SELECT -> { aim.clearPin(); hit?.let { onSelect?.invoke(it) } }
            SkyTapRule.Action.PIN -> aim.pinAt(x, y)
            SkyTapRule.Action.NOTHING -> return false
            SkyTapRule.Action.CLOSE_PIN -> aim.clearPin()
            SkyTapRule.Action.CLOSE_CARD -> onCloseCard?.invoke()
            SkyTapRule.Action.TOGGLE_MENU -> onEmptyTap?.invoke()
        }
        invalidate()
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    /** The layer [l] was switched off: what the box and the crosshair had of it goes now, and the sky is drawn again even if it stands still. */
    fun layerOff(l: SkyLayer) { aim.dropLayer(l); invalidate() }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        if (onMenuAction == null) return
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_side_menu, if (menuOpen()) "Hide what is drawn" else "Show what is drawn"))
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        if (action == R.id.action_side_menu) { onMenuAction?.invoke() ?: return false; return true }
        return super.performAccessibilityAction(action, arguments)
    }

    private val aimTurn = AimTurn()

    /**
     * Smoothly turns the manual camera towards an ENU direction, within the same limits as dragging. Cancelled if you touch the screen
     * or switch to the sensors.
     */
    fun aimAt(enu: Vec3) {
        if (useSensors) return
        val (az, alt) = Astro.toAltAz(enu)
        aimTurn.start(az, alt); invalidate()
    }

    internal companion object {
        const val DEFAULT_FOV_DEG = 60.0
        const val ACTIVE_MS = 700L                  // the longest animation after a change is the selection's lock-on ring, 0.6 s
        const val AMBIENT_PULSE_MS = 33L
        const val AMBIENT_IDLE_MS = 250L
        const val POSE_STILL_COS = 0.99999986       // cos(0.03°)
        const val SUN_PULSE_PERIOD_S = 6.0
        const val SUN_PULSE_ACTIVE_S = 3.6
    }
}
