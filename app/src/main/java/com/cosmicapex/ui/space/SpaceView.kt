package com.cosmicapex.ui.space

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.cosmicapex.DebugLog
import com.cosmicapex.R
import com.cosmicapex.astro.Anchor
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.BodyVector
import com.cosmicapex.astro.BodyVectors
import com.cosmicapex.astro.CmbMap
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Galaxy
import com.cosmicapex.astro.Moons
import com.cosmicapex.astro.Motions
import com.cosmicapex.astro.Planet
import com.cosmicapex.astro.PlanetSpin
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.SolarOscillation
import com.cosmicapex.astro.SpaceBody
import com.cosmicapex.astro.SpaceCatalog
import com.cosmicapex.astro.SpaceKind
import com.cosmicapex.astro.SpaceScene
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.StarFacts
import com.cosmicapex.astro.Stars
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.cmb.CmbChoice
import com.cosmicapex.ui.cmb.CmbLayer
import com.cosmicapex.ui.cmb.CmbVisibility
import com.cosmicapex.ui.common.BodyIcon
import com.cosmicapex.ui.common.BodyIconAtlas
import com.cosmicapex.ui.common.Format
import com.cosmicapex.ui.common.NearClip
import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.common.TextWrap
import com.cosmicapex.ui.common.ViewDescription
import com.cosmicapex.ui.labels.EdgePills
import com.cosmicapex.ui.labels.GutterLayout
import com.cosmicapex.ui.labels.HitTargets
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The Space view: the solar system, the Milky Way, the Local Group and the nearby universe seen from outside, with a logarithmic zoom
 * from 0.3 AU to six billion light-years, and nearer while it follows a planet or a moon (down to 25,000 km, see [SpaceCamera]): then the
 * planets are discs of their real size, lit from the Sun, with their major moons ([MoonLayer]). The vectors are drawn as arrows that start at the bodies that move; an arrow is the body's velocity
 * times a time window T (see [ArrowTime]), so lengths are in the scale of the world and proportional to speed.
 * Everything that is not a measurement is labelled as schematic. The world model is in [SpaceScene] and [SpaceCatalog].
 */
class SpaceView(context: Context) : View(context) {
    val camera = SpaceCamera()
    var simMillis = System.currentTimeMillis()
    /** Seconds of sky time a second (1 in real time): an arrow that turns fast at this rate has its label at its start ([ArrowLabelAnchor]). */
    var skySecondsPerSecond = 1.0
    var latDeg = 59.33
    var lonDeg = 18.07
    var speedUnit: SpeedUnit = SpeedUnit.KM_S
    var safeTop = 0f
    var safeBottom = 0f
    /** Whether the row of levels is shown above the view: not on a phone on its side, and then the gesture hint does not point to it. */
    var levelsAbove = true
    var enabledIds: () -> Set<String> = { emptySet() }
    var selectedId: () -> String? = { null }
    var onSelect: ((String) -> Unit)? = null

    private val dp = resources.displayMetrics.density
    // The galaxy field is read once for the whole process, on a background thread, and published together with its screen buffers (see
    // [GalaxyLayer]); until then, and for good if the resource is missing or damaged, the view simply has no field. It is not read again after a
    // failure, nor when the phone is turned and a new view takes over.
    private val galaxy: GalaxyLayer? get() = GalaxyLayer.shared.result

    private val bg = 0xFF050816.toInt()
    var cmb: CmbLayer? = null
    var cmbChoice = CmbChoice.AUTO              // by default only drawn when zoomed far out
    private var cmbAlpha = 0f
    private val cmbRot = DoubleArray(9)
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG)
    /** The pictures of the planets and of the named deep-sky bodies ([BodyIcon]), drawn once into bitmaps. */
    private val icons = BodyIconAtlas(context, dp)
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    private val pPts = Paint().apply { strokeCap = Paint.Cap.SQUARE }
    private val path = Path()
    private val tmp = FloatArray(2)
    private val tmp2 = FloatArray(2)
    private val tmp3 = FloatArray(2)

    private val orbShader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFFFFF.toInt(), 0x66FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP)
    private val filters = HashMap<Int, PorterDuffColorFilter>()
    private fun filterFor(color: Int) = filters.getOrPut(color and 0x00FFFFFF) { PorterDuffColorFilter(color or 0xFF000000.toInt(), PorterDuff.Mode.SRC_IN) }

    // ---------------------------------------------------------------- state
    private var lastNanos = 0L
    private val arrowWindow = ArrowWindow()           // the arrows' time window T: a ladder step at rest, following the zoom in a flight
    private val hint = HintTimer(7_000_000_000L)      // starts when the view is first drawn, not when it is made

    /** Takes the gesture hint away for good: How to use shows the same where the hint would be, under the row of levels. */
    fun endGestureHint() { hint.end(); invalidate() }

    private val picks = HitTargets()
    private val pills = EdgePills(dp)

    /** The labels: shown or not, and where they may go (the settings panel's choices, saved). */
    var showLabels: Boolean
        get() = pills.shown
        set(v) { pills.shown = v; invalidate() }
    var labelPlacement: GutterLayout.Placement
        get() = pills.placement
        set(v) { pills.placement = v; invalidate() }
    private val trails = LightTrailPainter(dp)

    // the points of light on the arrows run on one clock that never goes back: seconds since the view was made
    private val clockStart = System.nanoTime()
    private var tSec = 0.0
    private var planetArrowDrawn = false           // a planet's arrow is on the screen in this frame (it uses the arrows' scale)
    private var pulsing = false                     // a point of light is moving in this frame
    private var reducedMotion = false               // the system's "remove animations": the points stand still

    /**
     * How often the view wants a new picture, in milliseconds. Four a second when nothing moves; a frame (every other frame on the heavy scales,
     * where the galaxy field and the microwave background are drawn) while points of light run or a label glides. The activity's frame loop
     * reads this, so nothing runs when no arrow with light on it is in view, and the loop itself stops when the app is in the background.
     */
    var frameIntervalMs = 250L
        private set

    /** Asks for the next picture soon, from a touch: the activity's frame loop draws it, at most [MOVING_FRAME_MS] after the last one. */
    private fun requestFrame() { frameIntervalMs = min(frameIntervalMs, MOVING_FRAME_MS) }
    private val AXIS_CLEARANCE_DP = 20f            // the labels end this far above the scale axis, clear of the screen's width written above it
    private val HUD_MIN_LABEL_ROOM_DP = 48f        // the readout at the bottom is drawn only if it leaves at least this for a row of labels
    private var animK = 1f

    // rings that never change: computed once (they were rebuilt every frame)
    private fun ringPts(centre: Vec3, u: Vec3, v: Vec3, r: Double, n: Int) =
        (0 until n).map { k -> val t = 2 * PI * k / n; centre + (u * cos(t) + v * sin(t)) * r }
    private val mwEx = SpaceScene.discX
    private val mwEy = SpaceScene.discY
    private val mwDiscRadiusLy = 15.0 * SpaceUnits.LY_PER_KPC
    private val mwDisc = ringPts(SpaceScene.galacticCentre, mwEx, mwEy, mwDiscRadiusLy, 72)
    private val sunOrbitRing = ringPts(SpaceScene.galacticCentre, mwEx, mwEy, Galaxy.centreDistanceLy, 96)
    // The Sun's up and down through the disc for one cycle ahead, with thin lines down to the circle of the orbit that show the height in
    // perspective (seen from above, the curve alone is just a wobbly ring). It comes in pieces that share their ends and fade one by one: the
    // further ahead, the less sure the phase. Each piece has the lines of its own steps. The label sits on the top, 21 million years ahead.
    private val sunWavePieces: List<List<Vec3>> = SolarOscillation.path(SolarOscillation.PERIOD_MYR * 1e6, SUN_WAVE_PIECES * SUN_WAVE_STEPS)
        .let { pts -> (0 until SUN_WAVE_PIECES).map { i -> pts.subList(i * SUN_WAVE_STEPS, (i + 1) * SUN_WAVE_STEPS + 1) } }
    private val sunWaveDrops: List<List<List<Vec3>>> = (0 until SUN_WAVE_PIECES).map { i ->
        (0 until SUN_WAVE_STEPS step 2).map { j ->
            val years = SolarOscillation.PERIOD_MYR * 1e6 * (i * SUN_WAVE_STEPS + j) / (SUN_WAVE_PIECES * SUN_WAVE_STEPS)
            listOf(SolarOscillation.circleAt(years), SolarOscillation.pointAt(years))
        }
    }
    private val sunWaveLabelAt = SolarOscillation.pointAt(SolarOscillation.highestInYears)
    private val sunWaveSubtitle = "up and down · drawn ${SolarOscillation.DRAWN_TALLER.toInt()}× taller"
    private val lgRings: List<List<Vec3>> = run {
        val e3 = Astro.fromEcliptic(0.0, 90.0); val e1 = Vec3(1.0, 0.0, 0.0); val e2 = e3 cross e1
        listOf(e1 to e2, e2 to e3, e3 to e1).map { (u, v) -> ringPts(SpaceScene.localGroupBarycentre, u, v, SpaceScene.LOCAL_GROUP_RADIUS_LY, 72) }
    }

    /** The disc's brightness: exp(−r / Rd) with the scale length Rd = 2.6 kpc (Bland-Hawthorn & Gerhard 2016), out to 15 kpc, as a radial gradient. */
    private val discShader: RadialGradient = run {
        val stops = floatArrayOf(0f, 0.03f, 0.07f, 0.12f, 0.2f, 0.3f, 0.45f, 0.65f, 0.85f, 1f)
        val k = (15.0 / 2.6).toFloat()
        val colors = IntArray(stops.size) { i ->
            val a = if (i == stops.size - 1) 0f else 0.66f * exp(-stops[i] * k)
            ((a * 255).toInt() shl 24) or 0x9FB6FF
        }
        RadialGradient(0f, 0f, 1f, colors, stops, Shader.TileMode.CLAMP)
    }
    private val discMatrix = Matrix()

    // cached per-frame geometry
    private var orbitsEpoch = Long.MIN_VALUE
    private var orbits: List<Pair<Planet, List<Vec3>>> = emptyList()

    // ---------------------------------------------------------------- near a planet
    private val moons = MoonLayer(dp)
    private val allPlanets = Planets.all + Planets.earth
    /** Bodies drawn where they were until they have moved 0.25 px ([Quantised]), by id ("planet:jupiter", "moon:io", "moon"). */
    private val drawnAt = HashMap<String, Quantised>()
    private val drawnFrame = HashMap<String, Long>()     // the frame each was last worked out in
    private var frameNo = 0L
    private var drawnMoves = 0                           // counts their moves, for the keys of the pictures kept between frames
    /** The planets seen from near in this frame: they and their moons are worked out in every frame ([updateNear]). */
    private val nearIds = HashSet<String>()
    private var earthStart: Vec3? = null                 // where the Earth is drawn when it is near: its arrows start there
    private val order = ArrayList<BodyState>()
    private val bodyPt = FloatArray(2)
    private val moonPt = FloatArray(2)
    // the moons of the planet being drawn (eight at most): where on the screen, how deep, how large their orbits are on the screen (dp)
    private val mX = FloatArray(8); private val mY = FloatArray(8); private val mZ = DoubleArray(8)
    private val mOrbitDp = FloatArray(8); private val mGap = FloatArray(8); private val mWorld = arrayOfNulls<Vec3>(8)
    private val moonLines = HashMap<String, String>()    // a moon's second label line, "421,800 km from Jupiter"
    private var followFastId: String? = null             // the moon followed, and whether it was too fast to show in the last frame
    private var followFast = false

    private fun planetById(id: String): Planet? = allPlanets.firstOrNull { it.id == id }

    /** The planet a body ("planet:jupiter", "moon:io", "moon") belongs to, by id. */
    private fun planetOfBody(id: String): String? = when {
        id.startsWith("planet:") -> id.removePrefix("planet:")
        else -> MoonLayer.entry(id)?.planetId
    }

    /** The radius of a body that can be followed, km, or null if it cannot be. */
    private fun radiusOfBody(id: String): Double? = when {
        id.startsWith("planet:") -> planetById(id.removePrefix("planet:"))?.let { PlanetSpin.radiusKm(it) }
        else -> MoonLayer.entry(id)?.radiusKm
    }

    /** What a followed body is called in the readout: "Jupiter", "Io", "the Moon". */
    private fun nameOfBody(id: String): String? = when {
        id == "moon" -> "the Moon"
        id.startsWith("planet:") -> planetById(id.removePrefix("planet:"))?.name
        else -> MoonLayer.entry(id)?.name
    }

    /** Where a body is now, light-years: worked out, not as drawn. */
    private fun trueWorld(id: String): Vec3? {
        if (id.startsWith("planet:")) return planetById(id.removePrefix("planet:"))?.let { SpaceScene.planet(it, simMillis) }
        val e = MoonLayer.entry(id) ?: return null
        if (e.elements == null) return SpaceScene.moon(simMillis)
        val pl = planetById(e.planetId) ?: return null
        moons.offsetKm(e, simMillis, moonKm)
        return SpaceScene.planet(pl, simMillis) + Vec3(moonKm[0], moonKm[1], moonKm[2]) * SpaceUnits.LY_PER_KM
    }
    private val moonKm = DoubleArray(3)

    /** Where a body is drawn in this frame: worked out once a frame, and moved only when it has moved 0.25 px ([Quantised]). */
    private fun drawn(id: String): Vec3? {
        val q = drawnAt.getOrPut(id) { Quantised() }
        if (drawnFrame[id] != frameNo) {
            drawnFrame[id] = frameNo
            val p = trueWorld(id) ?: return null
            val v = q.version
            q.update(p, camera.pxPerLy)
            if (q.version != v) drawnMoves++
        }
        return q.pos
    }

    /** Where a planet is drawn: worked out in this frame when it is near, else as of the last refresh. */
    private fun planetWorld(st: BodyState): Vec3 = if (st.planet.id in nearIds) drawn("planet:" + st.planet.id) ?: st.world else st.world

    /**
     * The point the camera keeps at its focus when it follows [id]: the body as drawn, or, for a moon that goes round too fast to show
     * ([MoonRules.fast]), its planet, so that the picture does not spin round it.
     */
    private fun followPoint(id: String): Vec3 {
        val e = MoonLayer.entry(id)
        if (e != null && MoonRules.fast(e.periodDays, skySecondsPerSecond)) return drawn("planet:" + e.planetId) ?: camera.focus
        return drawn(id) ?: camera.focus
    }

    private fun followOf(id: String): SpaceCamera.Follow? {
        val r = radiusOfBody(id) ?: return null
        return SpaceCamera.Follow(id, SpaceCamera.floorLogFor(r)) { followPoint(id) }
    }

    /** The largest moon orbit of [pl] on the screen with the planet at [world], dp; 0 with no moons, or behind the camera. */
    private fun systemDp(pl: Planet, world: Vec3): Float {
        val list = MoonLayer.systems[pl.id] ?: return 0f
        val z = camera.project(world, bodyPt)
        if (z <= 0) return 0f
        var a = 0.0
        for (e in list) a = max(a, e.aKm)
        return (a * SpaceUnits.LY_PER_KM * camera.focal / z / dp).toFloat()
    }

    /**
     * At the start of a frame: which planets are seen from near (the one whose body is followed, and any whose moons' orbits are large enough
     * on the screen to be drawn), so that they and their moons are worked out in every frame and not only at the refresh.
     */
    private fun updateNear() {
        nearIds.clear()
        camera.followTarget?.let { f -> planetOfBody(f.id)?.let { nearIds += it } }
        for (st in bodyStates) if (systemDp(st.planet, st.world) >= MoonRules.ORBIT_DP) nearIds += st.planet.id
        earthStart = if ("earth" in nearIds) drawn("planet:earth") else null
    }

    /**
     * A followed moon that becomes too fast to show, or slow enough again, as the clock's rate changes: the camera glides over to its planet,
     * no nearer than the planet's floor, or back to the moon (at once with reduced motion), and goes on following.
     */
    private fun checkFollowedMoon() {
        val f = camera.followTarget ?: run { followFastId = null; return }
        val e = MoonLayer.entry(f.id) ?: run { followFastId = null; return }
        val fast = MoonRules.fast(e.periodDays, skySecondsPerSecond)
        if (followFastId != f.id) { followFastId = f.id; followFast = fast; return }
        if (fast == followFast) return
        followFast = fast
        val l = camera.flightTargetLog ?: camera.logDist
        val planetFloor = planetById(e.planetId)?.let { PlanetSpin.radiusKm(it) }?.let { SpaceCamera.floorLogFor(it) } ?: l
        camera.flyTo({ followPoint(f.id) }, if (fast) max(l, planetFloor) else l, key = "follow:" + f.id + fast, instant = reducedMotion, then = f)
    }

    private companion object {
        /**
         * How often the slow data of the solar system is recomputed, in milliseconds of simulated time: where the planets are, how fast they go, and
         * the vectors of the arrows. They move a few thousandths of a pixel a second, so ten seconds cannot be seen. When the clock is wound it
         * runs far ahead of this in every frame, so the data follows it without a rule of its own.
         */
        const val WORLD_REFRESH_MS = 10_000L

        /**
         * The shortest time between two pictures while anything moves (a drag, a pinch, a flight, a gliding label, a point of light): 15 ms, so the
         * view draws at most sixty pictures a second even on a 120 Hz screen. The activity's frame loop runs at the screen's rate and draws when this
         * much time has passed; nothing in this view asks for a picture on every screen frame.
         */
        const val MOVING_FRAME_MS = 15L

        /** Sgr A*: the camera stays 30,000 light-years out, which shows the bulge and the inner disc round it. */
        val SGRA_LOG_DIST = log10(3e4)

        /** The Sun's up-and-down path: 8 pieces of 8 steps for one cycle of 95 million years, a step of 1.5 million years. */
        private const val SUN_WAVE_PIECES = 8
        private const val SUN_WAVE_STEPS = 8

        /** How far from a marker or an arrow's shaft a tap still counts as a hit on it, in dp. A label counts over its whole drawn rectangle. */
        const val TOUCH_DP = 34f

        /** A tap on a planet's disc means a moon whose dot is this near, dp, and otherwise the planet. */
        const val MOON_OVER_DISC_DP = 12f
    }

    /** A planet as of the last refresh: where it is (in light-years), how fast it goes (km/s), and the second line of its label. */
    private class BodyState(val planet: Planet, val world: Vec3, val vel: Vec3, val isEarth: Boolean, val line2: String)
    private var worldEpoch = Long.MIN_VALUE
    private var worldVersion = 0                  // counts the refreshes, so that caches that depend on the world data can tell
    private var worldUnit: SpeedUnit? = null
    private var worldLat = Double.NaN
    private var worldLon = Double.NaN
    private var bodyStates: List<BodyState> = emptyList()
    private var vectorList: List<BodyVector> = emptyList()
    private var vectorsLater: Map<String, Vec3> = emptyMap()      // each vector's velocity ArrowLabelAnchor.PROBE_MS of sky time on

    /** Recomputes the planets and the arrows' vectors if [WORLD_REFRESH_MS] of simulated time has passed, or the unit or the place has changed. */
    private fun refreshWorld(ctx: Ctx) {
        if (abs(simMillis - worldEpoch) < WORLD_REFRESH_MS && speedUnit == worldUnit && latDeg == worldLat && lonDeg == worldLon) return
        worldEpoch = simMillis; worldUnit = speedUnit; worldLat = latDeg; worldLon = lonDeg; worldVersion++
        // a planet's pill has two lines, the orbit and the equator, each of which may wrap; a number and its unit stay together (a no-break
        // space, and word joiners round the slash of km/s, which is a place to break a line otherwise)
        val unit = "\u00A0" + speedUnit.label.replace("/", "\u2060/\u2060")
        bodyStates = (Planets.all + Planets.earth).map { pl ->
            val world = SpaceScene.planet(pl, simMillis)
            val vel = if (pl === Planets.earth) ctx.orbitKmS else Planets.heliocentricVelocityKmS(pl, simMillis)
            val spin = PlanetSpin.equatorKmS(pl)?.let { "\nequator ${Format.speed(it, speedUnit)}$unit" } ?: ""
            val orbit = "${Format.num(world.length / SpaceUnits.LY_PER_AU, 1)}\u00A0AU · ${Format.speed(vel.length, speedUnit)}$unit"
            BodyState(pl, world, vel, pl.id == "earth", orbit + spin)
        }
        vectorList = BodyVectors.all(ctx)
        vectorsLater = BodyVectors.all(Ctx(simMillis + ArrowLabelAnchor.PROBE_MS, latDeg, lonDeg)).associate { it.motion.id to it.velocityKmS }
    }
    private val starPos = Stars.all.mapNotNull { s -> SpaceScene.star(s)?.let { s to it } }
    // the giants' pictures, as in the Sky view (null: the star is a point)
    private val starIcons: Array<BodyIcon?> = Array(starPos.size) { i ->
        val n = starPos[i].first.name
        if (StarFacts.isGiant(n)) StarFacts.colour(n)?.let { BodyIcon.forGiant(it) } else null
    }

    /** Opens the view at a scale and angle (used by the start intent for screenshots and by the stops). It ends the following ([follow]). */
    fun setView(logDist: Double, yawDeg: Double? = null, pitchDeg: Double? = null, focus: Vec3? = null) {
        camera.stopFollowing()
        camera.logDist = logDist.coerceIn(SpaceCamera.ABS_MIN_LOG, SpaceCamera.MAX_LOG)
        yawDeg?.let { camera.yawDeg = it }
        pitchDeg?.let { camera.pitchDeg = it.coerceIn(-89.0, 89.0) }
        focus?.let { camera.focus = it }
        invalidate()
    }

    /** Follows the body [id] ("planet:jupiter", "moon:io", "moon") at once, from the camera's distance: for a saved view. Null ends it. */
    fun follow(id: String?) {
        frameNo++
        camera.followNow(id?.let(::followOf))
        invalidate()
    }

    /** The body the camera follows, or will when its flight arrives, or null: to be saved with the camera. */
    val followedId: String? get() = camera.followTarget?.id

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { camera.setViewport(w, h) }

    private fun readReducedMotion() {
        reducedMotion = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        readReducedMotion()
        val res = resources
        GalaxyLayer.shared.start(
            {
                val t0 = SystemClock.elapsedRealtime()
                val layer = requireNotNull(GalaxyLayer.read { res.openRawResource(R.raw.galaxy_field) }) { "not a galaxy field" }
                DebugLog.write("Galaxy field read: ${layer.field.size} galaxies in ${SystemClock.elapsedRealtime() - t0} ms")
                layer
            },
            onReady = { postInvalidate() },
            onFailed = { DebugLog.write("The galaxy field could not be read, so it is not shown") },
        )
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) { super.onWindowFocusChanged(hasWindowFocus); if (hasWindowFocus) readReducedMotion() }

    // ---------------------------------------------------------------- projection helpers
    private val near get() = camera.distanceLy * 1e-3
    private var eyeFwd = Vec3(0.0, 0.0, 1.0)

    private fun rel(p: Vec3) = Vec3(p.x - camera.eyeX, p.y - camera.eyeY, p.z - camera.eyeZ)

    /** Projects a camera-relative vector; the caller has already made sure that it is in front of the near plane. */
    private fun projRel(r: Vec3, out: FloatArray) {
        val z = r.x * camera.fX + r.y * camera.fY + r.z * camera.fZ
        out[0] = (camera.centreX + camera.focal * (r.x * camera.rX + r.y * camera.rY + r.z * camera.rZ) / z).toFloat()
        out[1] = (camera.centreY - camera.focal * (r.x * camera.uX + r.y * camera.uY + r.z * camera.uZ) / z).toFloat()
    }

    private fun proj(p: Vec3, out: FloatArray = tmp): FloatArray? = if (camera.project(p, out) < 0) null else out

    private fun visible(p: FloatArray?, m: Float = 0f) = p != null && p[0] > -m && p[0] < width + m && p[1] > -m && p[1] < height + m

    private val screenPoly = ScreenPolyline()
    private val pathSink = object : ScreenPolyline.Sink {
        override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
        override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
    }

    /**
     * A polyline through world points, cut at the near plane and then at the edges of the screen (with a margin). The second cut matters:
     * a dashed ring around the Local Group is millions of pixels long when you are near the Milky Way, and the dasher makes one piece per dash.
     * The cutting is in [ScreenPolyline], which allocates nothing; the camera is handed to it once a frame, in [onDraw].
     */
    private fun polyline(c: Canvas, pts: List<Vec3>, closed: Boolean = false) {
        path.reset()
        screenPoly.build(pts, closed, pathSink)
        c.drawPath(path, pLine)
    }

    private fun polygon(c: Canvas, pts: List<Vec3>) {
        val clipped = NearClip.polygon(pts.map(::rel), eyeFwd, near)
        if (clipped.size < 3) return
        path.reset()
        for ((i, r) in clipped.withIndex()) { projRel(r, tmp2); if (i == 0) path.moveTo(tmp2[0], tmp2[1]) else path.lineTo(tmp2[0], tmp2[1]) }
        path.close()
        c.drawPath(path, pFill)
    }

    // ---------------------------------------------------------------- small drawing helpers
    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) {
        pFill.shader = orbShader; pFill.colorFilter = filterFor(color); pFill.alpha = (a.coerceIn(0f, 1f) * 255).toInt()
        c.save(); c.translate(x, y); c.scale(r, r); c.drawCircle(0f, 0f, 1f, pFill); c.restore()
        pFill.shader = null; pFill.colorFilter = null; pFill.alpha = 255
    }

    private fun dot(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) {
        pFill.shader = null; pFill.colorFilter = null; pFill.color = withAlpha(color, a)
        c.drawCircle(x, y, r, pFill)
    }

    private fun withAlpha(color: Int, a: Float) = (color and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    /** Text with a dark halo; [align] is 0 for left of x, 1 for centred, 2 for right of x. */
    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, a: Float, bold: Boolean = false, align: Int = 0) {
        if (a < 0.03f) return
        pText.textSize = size * dp; pText.isFakeBoldText = bold
        pText.textAlign = when (align) { 1 -> Paint.Align.CENTER; 2 -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
        pText.setShadowLayer(3 * dp, 0f, 0f, withAlpha(0xFF050816.toInt(), a))
        pText.color = withAlpha(color, a)
        c.drawText(s, x, y, pText)
        pText.clearShadowLayer()
    }

    /** Half the width the text will have, for keeping it inside a space. */
    private fun halfWidth(s: String, size: Float, bold: Boolean): Float {
        pText.textSize = size * dp; pText.isFakeBoldText = bold
        return pText.measureText(s) / 2
    }

    // ---------------------------------------------------------------- the frame
    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0.0 else ((now - lastNanos) / 1e9).coerceIn(0.0, 0.05)
        lastNanos = now
        animK = EdgePills.animK(dt)
        tSec = (now - clockStart) / 1e9
        pulsing = false
        planetArrowDrawn = false
        if (camera.width != width.toFloat() || camera.height != height.toFloat()) camera.setViewport(width, height)
        val ctx = Ctx(simMillis, latDeg, lonDeg)
        refreshWorld(ctx)
        frameNo++
        checkFollowedMoon()
        camera.update(dt)                // a followed body is worked out here ([followPoint]), before what is near
        updateNear()
        eyeFwd = Vec3(camera.fX, camera.fY, camera.fZ)
        screenPoly.setCamera(camera, near, 60f * dp)
        picks.clear()
        val logD = camera.logDist

        c.drawColor(bg)
        drawCmb(c)
        drawField(c, SpaceLod.galaxyField(logD).toFloat())
        drawMilkyWay(c, SpaceLod.milkyWay(logD).toFloat())
        drawStructures(c, SpaceLod.structures(logD).toFloat())
        drawGalaxies(c, SpaceCatalog.nearby, SpaceLod.nearbyGalaxies(logD).toFloat(), 2f)
        drawLocalGroup(c, SpaceLod.localGroup(logD).toFloat())
        drawStars(c, SpaceLod.stars(logD).toFloat(), SpaceLod.starNames(logD) > 0.3)
        val solar = SpaceLod.solarSystem(logD).toFloat()
        drawSolarCached(c, solar)   // the rings and the orbits
        drawVectors(c)   // the arrows start under the discs of the Sun and the planets, so that the discs stay clear
        drawSolarBodies(c, solar)
        layoutHud(now)              // first, so that the labels end above the readout as it is laid out, wrapped lines and all
        flushPills(c)
        c.drawPicture(hudPic)
        val heavy = SpaceLod.galaxyField(logD) > 0.02 || cmbAlpha > 0f
        frameIntervalMs = if (pulsing) (if (heavy) 33L else MOVING_FRAME_MS) else 250L
        if (camera.isFlying || pills.animating || arrowWindow.moving) frameIntervalMs = min(frameIntervalMs, MOVING_FRAME_MS)
        // a hidden label that has found room comes back when its delay has run out: draw once then, even if everything else is still
        val deadline = pills.nextDeadlineMs
        if (deadline != Long.MAX_VALUE) frameIntervalMs = min(frameIntervalMs, max(MOVING_FRAME_MS, deadline - System.nanoTime() / 1_000_000L))   // the frame loop draws it, at most sixty a second
    }

    // ---------------------------------------------------------------- layers
    /**
     * The cosmic microwave background as a backdrop at infinity: it is the farthest thing there is (the light has travelled for about
     * 45 billion light-years of comoving distance, [CmbMap.LAST_SCATTERING_LY]), so only the direction counts, and the picture turns
     * with the camera. The camera can be up to six billion light-years from the Sun, which would shift directions by up to about 8° (asin 6/45) in a true 3D picture; that parallax is not drawn.
     */
    private fun drawCmb(c: Canvas) {
        val layer = cmb
        // nothing of it counts (the readout's line, the room kept for it, the heavier frame rate) until the map is there: not while it loads,
        // and never if it could not be read
        cmbAlpha = CmbVisibility.shown(cmbChoice, true, camera.distanceLy, layer?.ready == true)
        if (layer == null || cmbAlpha <= 0f) return
        cmbRot[0] = camera.rX; cmbRot[1] = camera.rY; cmbRot[2] = camera.rZ
        cmbRot[3] = camera.uX; cmbRot[4] = camera.uY; cmbRot[5] = camera.uZ
        cmbRot[6] = camera.fX; cmbRot[7] = camera.fY; cmbRot[8] = camera.fZ
        layer.draw(c, cmbAlpha * CmbLayer.OPACITY, cmbRot, width / 2f, height / 2f, camera.focal, 3f * max(width, height))
    }

    /** The galaxy field: real galaxies as faint dots, three colours by distance. */
    private fun drawField(c: Canvas, a: Float) {
        val g = galaxy ?: return
        if (a < 0.02f) return
        val f = g.field
        val ex = camera.eyeX; val ey = camera.eyeY; val ez = camera.eyeZ
        val zNear = camera.distanceLy * 1e-3
        val focal = camera.focal; val w = width.toFloat(); val h = height.toFloat()
        val cx = camera.centreX; val cy = camera.centreY
        var nn = 0; var nm = 0; var nf = 0
        for (i in 0 until f.size) {
            val dx = f.x[i] * 1e6 - ex; val dy = f.y[i] * 1e6 - ey; val dz = f.z[i] * 1e6 - ez
            val z = dx * camera.fX + dy * camera.fY + dz * camera.fZ
            if (z < zNear) continue
            val sx = (cx + focal * (dx * camera.rX + dy * camera.rY + dz * camera.rZ) / z).toFloat()
            if (sx < -4 || sx > w + 4) continue
            val sy = (cy - focal * (dx * camera.uX + dy * camera.uY + dz * camera.uZ) / z).toFloat()
            if (sy < -4 || sy > h + 4) continue
            val d = sqrt(f.x[i].toDouble() * f.x[i] + f.y[i].toDouble() * f.y[i] + f.z[i].toDouble() * f.z[i])   // from the Sun, million light-years
            if (d < 150) { g.near[nn++] = sx; g.near[nn++] = sy }
            else if (d < 450) { g.mid[nm++] = sx; g.mid[nm++] = sy }
            else { g.far[nf++] = sx; g.far[nf++] = sy }
        }
        pPts.strokeWidth = 1.7f * dp
        pPts.color = withAlpha(0xFFFFE2B0.toInt(), 0.55f * a); c.drawPoints(g.near, 0, nn, pPts)
        pPts.color = withAlpha(0xFFBFD2FF.toInt(), 0.5f * a); c.drawPoints(g.mid, 0, nm, pPts)
        pPts.color = withAlpha(0xFFA89CFF.toInt(), 0.45f * a); c.drawPoints(g.far, 0, nf, pPts)
    }

    /** The Milky Way: a schematic disc in the galactic plane with the galactic centre, a bulge glow and the Sun's circular orbit. */
    private fun drawMilkyWay(c: Canvas, a: Float) {
        if (a < 0.02f) return
        val gc = SpaceScene.galacticCentre
        // The disc is one polygon (the ring at 15 kpc, cut at the near plane) filled with a radial gradient. The gradient is stretched onto the
        // ellipse that the plane makes on the screen by an affine map through the centre and the two axes; it fades to nothing at the edge.
        val pc = proj(gc)?.let { floatArrayOf(it[0], it[1]) }
        val pa = proj(gc + mwEx * mwDiscRadiusLy)?.let { floatArrayOf(it[0], it[1]) }
        val pb = proj(gc + mwEy * mwDiscRadiusLy)?.let { floatArrayOf(it[0], it[1]) }
        if (pc != null && pa != null && pb != null) {
            discMatrix.setValues(floatArrayOf(pa[0] - pc[0], pb[0] - pc[0], pc[0], pa[1] - pc[1], pb[1] - pc[1], pc[1], 0f, 0f, 1f))
            discShader.setLocalMatrix(discMatrix)
            pFill.shader = discShader; pFill.colorFilter = null; pFill.alpha = (a.coerceIn(0f, 1f) * 255).toInt()
        } else {
            pFill.shader = null; pFill.colorFilter = null; pFill.color = withAlpha(0xFF9FB6FF.toInt(), 0.06f * a)
        }
        polygon(c, mwDisc)
        pFill.shader = null; pFill.alpha = 255
        // the Sun's orbit, a circle in the plane (schematic: the real orbit is not closed)
        pLine.pathEffect = DashPathEffect(floatArrayOf(5 * dp, 5 * dp), 0f)
        pLine.strokeWidth = 1.2f * dp; pLine.color = withAlpha(0xFFFF8A3D.toInt(), 0.55f * a)
        polyline(c, sunOrbitRing, closed = true)
        pLine.pathEffect = null
        for (i in 0 until SUN_WAVE_PIECES) {
            val fade = 1f - i.toFloat() / SUN_WAVE_PIECES
            pLine.strokeWidth = 0.8f * dp; pLine.color = withAlpha(0xFFFF8A3D.toInt(), 0.3f * a * fade)
            path.reset()
            for (d in sunWaveDrops[i]) screenPoly.build(d, false, pathSink)
            c.drawPath(path, pLine)
            pLine.strokeWidth = 1.4f * dp; pLine.color = withAlpha(0xFFFF8A3D.toInt(), 0.8f * a * fade)
            polyline(c, sunWavePieces[i])
        }
        if (a > 0.3f && camera.distanceLy < 1.5e6) proj(sunWaveLabelAt)?.let { p ->
            if (visible(p, 0f)) {
                pills.add(SolarOscillation.ID, p[0], p[1], 4 * dp, "The Sun's path", sunWaveSubtitle, 0xFFFF8A3D.toInt(), tappable = true)
                picks.addPoint(p[0], p[1], SolarOscillation.ID)
            }
        }
        if (pc != null) {
            val depth = camera.project(gc, tmp2)
            val rpx = (2.0 * SpaceUnits.LY_PER_KPC * camera.focal / depth).toFloat().coerceIn(4 * dp, 400 * dp)
            glow(c, pc[0], pc[1], rpx, 0xFFFFD27A.toInt(), 0.55f * a)
            dot(c, pc[0], pc[1], 2.4f * dp, 0xFFFFFFFF.toInt(), a)
            // only where the galaxy is the subject: from a million light-years out, the centre is just a point
            if (a > 0.3f && visible(pc, 0f) && camera.distanceLy < 1.5e6) {
                pills.add("sgra", pc[0], pc[1], 5 * dp, "Sgr A*", "black hole · ${SpaceFormat.length(Galaxy.centreDistanceLy, short = true)}", 0xFFFFD27A.toInt(), tappable = true)
                picks.addPoint(pc[0], pc[1], "sgra")
            }
        }
    }

    private fun drawGalaxies(c: Canvas, list: List<SpaceBody>, a: Float, r: Float) {
        if (a < 0.02f) return
        for (g in list) {
            val p = proj(g.position) ?: continue
            if (!visible(p, 30f)) continue
            glow(c, p[0], p[1], r * 3 * dp, g.color, 0.5f * a)
            dot(c, p[0], p[1], r * dp * 0.7f, 0xFFFFFFFF.toInt(), a)
            picks.addPoint(p[0], p[1], g.landmarkId ?: g.id)
        }
    }

    /** Local Group: the named galaxies, the boundary of the group (zero-velocity surface) and the barycentre. */
    private fun drawLocalGroup(c: Canvas, a: Float) {
        if (a < 0.02f) return
        // three circles of radius 1.06 Mpc around the barycentre, in the ecliptic frame (a dotted sphere)
        val centre = SpaceScene.localGroupBarycentre
        pLine.strokeWidth = 1f * dp; pLine.color = withAlpha(0xFFB98CFF.toInt(), 0.28f * a)
        pLine.pathEffect = DashPathEffect(floatArrayOf(2 * dp, 6 * dp), 0f)
        for (ring in lgRings) polyline(c, ring, closed = true)
        pLine.pathEffect = null
        val special = setOf("lg:Andromeda", "lg:Triangulum", "lg:LMC", "lg:SMC")
        for (g in SpaceCatalog.localGroup) {
            val p = proj(g.position) ?: continue
            if (!visible(p, 30f)) continue
            val big = g.id in special
            val icon = BodyIcon.forSpace(g.kind, g.id)
            glow(c, p[0], p[1], (if (big) 11f else 5f) * dp, g.color, (if (big) 0.7f else 0.4f) * a)
            if (icon != null) icons.draw(c, icon, p[0], p[1], BodyIcon.SPACE_GALAXY_DP * dp, a)
            else dot(c, p[0], p[1], (if (big) 2.6f else 1.5f) * dp, 0xFFFFFFFF.toInt(), a)
            val half = if (icon != null) BodyIcon.SPACE_GALAXY_DP / 2 * dp else 6 * dp
            if (big && a > 0.3f) pills.add(g.landmarkId ?: g.id, p[0], p[1], half, g.name, SpaceFormat.length(g.distanceLy, short = true), g.color, tappable = true)
            picks.addPoint(p[0], p[1], g.landmarkId ?: g.id)
        }
        proj(centre)?.let { p ->
            pLine.strokeWidth = 1.2f * dp; pLine.color = withAlpha(0xFFB98CFF.toInt(), 0.8f * a)
            c.drawCircle(p[0], p[1], 5 * dp, pLine)
            if (a > 0.3f && visible(p, 0f)) pills.add("label:lgb", p[0], p[1], 6 * dp, "Local Group barycentre", "midpoint, an assumption", 0xFFB98CFF.toInt())
        }
    }

    private fun drawStructures(c: Canvas, a: Float) {
        if (a < 0.02f) return
        for (g in SpaceCatalog.structures) {
            val p = proj(g.position) ?: continue
            if (!visible(p, 40f)) continue
            glow(c, p[0], p[1], 20 * dp, g.color, 0.45f * a)
            val icon = BodyIcon.forSpace(g.kind, g.id)
            var half = 9 * dp
            if (icon != null) {
                val size = when (g.kind) {
                    SpaceKind.STRUCTURE -> BodyIcon.SPACE_CLUSTER_DP
                    SpaceKind.BLACK_HOLE -> BodyIcon.SPACE_BLACK_HOLE_DP
                    else -> BodyIcon.SPACE_DEEP_DP
                } * dp
                icons.draw(c, icon, p[0], p[1], size, a)
                half = size / 2
            } else {
                pLine.strokeWidth = 1.4f * dp; pLine.color = withAlpha(g.color, 0.9f * a)
                when (g.kind) {
                    SpaceKind.QUASAR -> {
                        path.reset(); path.moveTo(p[0], p[1] - 7 * dp); path.lineTo(p[0] + 7 * dp, p[1]); path.lineTo(p[0], p[1] + 7 * dp); path.lineTo(p[0] - 7 * dp, p[1]); path.close()
                        c.drawPath(path, pLine)
                    }
                    SpaceKind.BLACK_HOLE -> { c.drawCircle(p[0], p[1], 5 * dp, pLine); dot(c, p[0], p[1], 2.8f * dp, bg, 1f) }
                    else -> c.drawCircle(p[0], p[1], 8 * dp, pLine)
                }
            }
            if (a > 0.3f) pills.add(g.landmarkId ?: g.id, p[0], p[1], half, g.name, SpaceFormat.length(g.distanceLy, short = true), g.color, tappable = g.landmarkId != null)
            g.landmarkId?.let { picks.addPoint(p[0], p[1], it) }
        }
    }

    private fun drawStars(c: Canvas, a: Float, named: Boolean) {
        if (a < 0.02f) return
        for (i in starPos.indices) {
            val (s, pos) = starPos[i]
            val p = proj(pos) ?: continue
            if (!visible(p, 30f)) continue
            val icon = starIcons[i]
            val r: Float
            if (icon != null) {
                r = BodyIcon.SPACE_GIANT_DP / 2 * dp
                icons.draw(c, icon, p[0], p[1], BodyIcon.SPACE_GIANT_DP * dp, a)
            } else {
                r = (1.1f + (2.2f - s.mag.toFloat()).coerceIn(0f, 3f) * 0.55f) * dp
                glow(c, p[0], p[1], r * 3.5f, 0xFFCFE0FF.toInt(), 0.45f * a)
                dot(c, p[0], p[1], r, 0xFFFFFFFF.toInt(), a)
            }
            if (named && s.mag < 1.0 && a > 0.3f) pills.add("star:" + s.name, p[0], p[1], r + 2 * dp, s.name, SpaceFormat.length(pos.length, short = true), 0xFFB5C6F5.toInt(), tappable = true)
            picks.addPoint(p[0], p[1], "star:" + s.name)
        }
    }

    /** A thin arrow for a planet's velocity round the Sun, on the same scale as the vectors' arrows (speed × T). Not drawn when it is too short to read. */
    private fun drawPlanetArrow(c: Canvas, x: Float, y: Float, world: Vec3, v: Vec3, color: Int, a: Float, from: Float) {
        val sp = v.length
        if (sp <= 0.0) return
        val end = proj(world + v * (SpaceUnits.travelLy(sp, arrowYears) / sp), tmp3) ?: return
        val dx = end[0] - x; val dy = end[1] - y
        val len = hypot(dx, dy)
        if (len < max(9 * dp, from + 7 * dp) || len > 3f * width) return
        pLine.pathEffect = null; pLine.strokeCap = Paint.Cap.ROUND; pLine.strokeWidth = 1.6f * dp; pLine.color = withAlpha(color or 0xFF000000.toInt(), 0.85f * a)
        // from the edge of the planet's picture ([from] px from its centre), so that the picture stays clear
        c.drawLine(x + dx / len * from, y + dy / len * from, end[0], end[1], pLine)
        planetArrowDrawn = true
        val ang = atan2(dy, dx)
        for (s in intArrayOf(-1, 1)) c.drawLine(end[0], end[1], end[0] - 7 * dp * cos(ang + s * 0.5).toFloat(), end[1] - 7 * dp * sin(ang + s * 0.5).toFloat(), pLine)
        pLine.strokeCap = Paint.Cap.BUTT
    }

    /** The ecliptic plane's rings at 1, 10 and 100 AU: fixed in space, so built once. */
    private val auRings: List<Pair<Double, List<Vec3>>> = run {
        val e3 = Astro.fromEcliptic(0.0, 90.0)
        val e1 = Vec3(1.0, 0.0, 0.0); val e2 = e3 cross e1
        listOf(1.0, 10.0, 100.0).map { au -> au to ringPts(SpaceScene.ORIGIN, e1, e2, SpaceUnits.au(au), 90) }
    }

    /** The orbits are recomputed once a day of simulated time. */
    private fun refreshOrbits() {
        if (abs(simMillis - orbitsEpoch) > 86_400_000L) {
            orbitsEpoch = simMillis
            orbits = (Planets.all + Planets.earth).map { it to SpaceScene.orbit(it, simMillis) }
        }
    }

    /**
     * The rings and the orbits of the solar system, as a picture that is recorded when the view changes (the camera moves, the screen changes size, a
     * day of simulated time has passed) and replayed in every other frame. A still view then costs no geometry at all: the points of light on the
     * arrows used to make the whole scene recompute about sixty times a second.
     */
    private fun drawSolarCached(c: Canvas, a: Float) {
        if (a < 0.02f) return
        refreshOrbits()
        when (solarCache.step(SolarKey(pose(), orbitsEpoch, if (anyDense()) worldVersion else -1))) {
            PictureCache.Step.DRAW -> { drawSolarSystem(c, a); return }      // a time-lapse that is followed: a recording would be used once
            PictureCache.Step.RECORD -> {
                val rc = solarPic.beginRecording(width, height)
                drawSolarSystem(rc, a)
                solarPic.endRecording()
            }
            PictureCache.Step.PLAY -> {}
        }
        c.drawPicture(solarPic)
    }
    private val solarCache = PictureCache<SolarKey>()

    /** Whether a planet's orbit has a dense piece now ([densePiece]): then the picture of the orbits moves on with the time as well. */
    private fun anyDense(): Boolean {
        for (st in bodyStates) {
            val z = camera.project(st.world, tmp)
            val r = st.world.length
            if (z > 0 && OrbitPiece.step(r, z, camera.focal, 0.0) < OrbitPiece.coarseStep(r)) return true
        }
        return false
    }
    /** Everything about the camera and the screen that decides where a point of the world lands on the screen. Equal poses give equal pictures. */
    private data class Pose(val ex: Double, val ey: Double, val ez: Double, val yaw: Double, val pitch: Double, val logD: Double, val w: Int, val h: Int)
    private fun pose() = Pose(camera.eyeX, camera.eyeY, camera.eyeZ, camera.yawDeg, camera.pitchDeg, camera.logDist, width, height)
    private data class SolarKey(val pose: Pose, val epoch: Long, val dense: Int)
    private val solarPic = Picture()

    private fun drawSolarSystem(c: Canvas, a: Float) {
        // the ecliptic plane: rings at round numbers of AU, gone near a planet (SpaceLod.auRings)
        pLine.pathEffect = null; pLine.strokeCap = Paint.Cap.BUTT
        val ra = a * SpaceLod.auRings(camera.logDist).toFloat()
        if (ra > 0.02f) {
            pLine.strokeWidth = 1f * dp; pLine.color = withAlpha(0xFF8FA3FF.toInt(), 0.16f * ra)
            for ((au, pts) in auRings) {
                polyline(c, pts, closed = true)
                proj(Vec3(1.0, 0.0, 0.0) * SpaceUnits.au(au))?.let { p -> if (visible(p)) text(c, "${au.toInt()} AU", p[0] + 4 * dp, p[1] - 4 * dp, 9f, 0xFF8FA3FF.toInt(), 0.7f * ra) }
            }
        }
        val oa = a * SpaceLod.planetOrbits(camera.logDist).toFloat()
        if (oa < 0.02f) return
        pLine.strokeWidth = 1.2f * dp
        for ((p, pts) in orbits) {
            pLine.color = withAlpha(p.color, 0.5f * oa)
            val dense = densePiece(p)
            if (dense == null) polyline(c, pts) else polyline(c, OrbitPiece.join(pts, dense, denseCentre), closed = true)
        }
    }

    /**
     * Near the camera a planet's orbit's 144 points are too far apart: where the chord between two of them bends away from the orbit by
     * more than [OrbitPiece.MAX_BEND_PX] at the planet, a dense piece along the orbit's own body (for the Earth, the Earth–Moon barycentre)
     * either side of the planet now, its points a tenth of the screen apart near the planet and farther apart the farther they are from the
     * camera ([OrbitPiece.step]), out to where the coarse points are near enough to each other again. Null when they are already at the
     * planet. Its planet is at [denseCentre].
     */
    private fun densePiece(p: Planet): List<Vec3>? {
        val centre = Planets.heliocentricEquatorial(p, simMillis) * SpaceUnits.LY_PER_AU
        val z = camera.project(centre, tmp)
        if (z <= 0) return null
        val radius = centre.length
        val coarse = OrbitPiece.coarseStep(radius)
        if (OrbitPiece.step(radius, z, camera.focal, 0.0) >= coarse) return null
        val speed = Planets.heliocentricVelocityKmS(p, simMillis).length * SpaceUnits.LY_PER_KM / 1000.0    // light-years a millisecond
        if (speed <= 0) return null
        val behind = denseSide(p, -1, centre, radius, coarse, speed)
        val ahead = denseSide(p, 1, centre, radius, coarse, speed)
        denseCentre = behind.size
        val out = ArrayList<Vec3>(behind.size + 1 + ahead.size)
        for (k in behind.indices.reversed()) out += behind[k]
        out += centre
        out.addAll(ahead)
        return out
    }
    private var denseCentre = 0

    /** One side of [densePiece], from the planet outwards ([dir] −1 behind it, 1 ahead), at most 200 points and less than half a lap. */
    private fun denseSide(p: Planet, dir: Int, centre: Vec3, radius: Double, coarse: Double, speed: Double): List<Vec3> {
        val out = ArrayList<Vec3>()
        val minStep = camera.spanLy / 10
        var t = simMillis.toDouble()
        var pt = centre
        var swept = 0.0
        while (out.size < 200) {
            val dx = pt.x - camera.eyeX; val dy = pt.y - camera.eyeY; val dz = pt.z - camera.eyeZ
            val step = min(coarse, OrbitPiece.step(radius, sqrt(dx * dx + dy * dy + dz * dz), camera.focal, minStep))
            t += dir * step / speed
            pt = Planets.heliocentricEquatorial(p, t.toLong()) * SpaceUnits.LY_PER_AU
            out += pt
            swept += step / radius
            if (step >= coarse || swept > 0.9 * PI) break
        }
        return out
    }

    /** The Sun, the planets and Earth: drawn after the arrows, so that the discs are clear where the arrows begin. The farthest first. */
    private fun drawSolarBodies(c: Canvas, a: Float) {
        drawSun(c, SpaceLod.sun(camera.logDist).toFloat(), a)
        if (a < 0.02f) return
        order.clear(); order.addAll(bodyStates)
        order.sortByDescending { depthOf(planetWorld(it)) }
        for (st in order) drawBody(c, st, a)
    }

    private fun depthOf(p: Vec3) = (p.x - camera.eyeX) * camera.fX + (p.y - camera.eyeY) * camera.fY + (p.z - camera.eyeZ) * camera.fZ

    /**
     * One planet: its picture, or near it its disc at its real size, lit from the Sun ([MoonLayer.drawDisc]), the two faded over each other
     * on the way, and when it is near its moons and their orbits, and Saturn's rings, the parts behind the planet drawn before it and the
     * parts in front after it. Then its label, its arrow and what a tap can hit.
     */
    private fun drawBody(c: Canvas, st: BodyState, a: Float) {
        val pl = st.planet; val isEarth = st.isEarth
        val world = planetWorld(st)
        val zp = camera.project(world, bodyPt)
        val x = bodyPt[0]; val y = bodyPt[1]
        val icon = BodyIcon.forPlanet(pl.id)
        val size = (if (isEarth) BodyIcon.SPACE_EARTH_DP else BodyIcon.SPACE_PLANET_DP) * (icon?.scale ?: 1f) * dp
        val iconDisc = if (icon != null) size * MoonRules.iconDiscShare(pl.id) else (if (isEarth) 3.6f else 2.6f) * dp
        val realR = if (zp > 0) ((PlanetSpin.radiusKm(pl) ?: 0.0) * SpaceUnits.LY_PER_KM * camera.focal / zp).toFloat() else 0f
        val share = MoonRules.discShare(realR, iconDisc, dp)
        val discR = if (share > 0f) max(realR, iconDisc) else iconDisc        // the planet's radius as drawn
        val list = if (pl.id in nearIds) MoonLayer.systems[pl.id] else null
        val nm = if (list != null) placeMoons(list, zp) else 0
        if (nm > 0) drawMoons(c, list!!, nm, world, zp, x, y, discR, true, a)
        val saturn = pl.id == "saturn" && share > 0f
        if (saturn) moons.drawRings(c, camera, world.x, world.y, world.z, Moons.saturnPole(simMillis), true, a * share, near)
        val shown = zp > 0 && x > -max(20f, discR) && x < width + max(20f, discR) && y > -max(20f, discR) && y < height + max(20f, discR)
        if (shown) {
            if (share < 1f) {
                if (icon != null) icons.draw(c, icon, x, y, size, a * (1 - share)) else dot(c, x, y, iconDisc, pl.color, a * (1 - share))
            }
            if (share > 0f) moons.drawDisc(c, camera, "planet:" + pl.id, x, y, realR, world, pl.color, a * share)
        }
        if (saturn) moons.drawRings(c, camera, world.x, world.y, world.z, Moons.saturnPole(simMillis), false, a * share, near)
        if (nm > 0) drawMoons(c, list!!, nm, world, zp, x, y, discR, false, a)
        if (!shown) return
        val half = if (share > 0f) discR else size / 2
        if (isEarth && share < 1f) {
            pLine.strokeWidth = 1.2f * dp; pLine.color = withAlpha(pl.color, 0.8f * a * (1 - share)); c.drawCircle(x, y, max(7 * dp, size / 2 + 3 * dp), pLine)
        }
        if (a > 0.3f) pills.add("planet:" + pl.id, x, y, max(5 * dp, half), pl.name, st.line2, pl.color, optional = !isEarth, tappable = true)
        if (!isEarth && a > 0.3f) drawPlanetArrow(c, x, y, world, st.vel, pl.color, a, half)
        picks.addPoint(x, y, "planet:" + pl.id)
        if (share > 0f) picks.addDisc(x, y, discR, MOON_OVER_DISC_DP * dp, "planet:" + pl.id)
    }

    /** Where the moons of [list] are drawn in this frame, and how large their orbits are on the screen: into mX … mGap. Returns how many. */
    private fun placeMoons(list: List<MoonLayer.Entry>, zp: Double): Int {
        val n = min(list.size, mX.size)
        for (i in 0 until n) {
            val w = drawn(list[i].id)
            mWorld[i] = w
            val z = if (w != null) camera.project(w, moonPt) else -1.0
            mX[i] = moonPt[0]; mY[i] = moonPt[1]; mZ[i] = z
            val zRef = if (zp > 0) zp else z
            mOrbitDp[i] = if (zRef > 0) (list[i].aKm * SpaceUnits.LY_PER_KM * camera.focal / zRef / dp).toFloat() else 0f
        }
        MoonRules.gaps(mOrbitDp, n, mGap)
        return n
    }

    /**
     * The moons of a planet at [world] (on the screen at [px], [py], depth [zp], drawn [discR] px wide), as [MoonRules] says: the parts of
     * their orbits behind the planet and the moons behind it ([behind]), or those in front. A moon behind the planet's disc is not drawn and
     * cannot be tapped; one too fast to show is only its orbit, drawn a little stronger.
     */
    private fun drawMoons(c: Canvas, list: List<MoonLayer.Entry>, n: Int, world: Vec3, zp: Double, px: Float, py: Float, discR: Float, behind: Boolean, a: Float) {
        val discDp = discR / dp
        for (i in 0 until n) {
            val e = list[i]
            val orbitDp = mOrbitDp[i]
            val fast = MoonRules.fast(e.periodDays, skySecondsPerSecond)
            if (MoonRules.orbitShown(orbitDp)) {
                moons.drawOrbit(c, camera, world.x, world.y, world.z, zp, e, simMillis, behind, e.color, (if (fast) 0.55f else 0.3f) * a, if (fast) 1.4f else 1f)
            }
            if (fast || !MoonRules.dotShown(orbitDp, discDp)) continue
            val z = mZ[i]
            val w = mWorld[i]
            if (z <= 0 || w == null) continue
            val isBehind = zp > 0 && z > zp
            if (isBehind != behind) continue
            val x = mX[i]; val y = mY[i]
            if (isBehind && hypot(x - px, y - py) < discR) continue
            if (x < -20f || x > width + 20f || y < -20f || y > height + 20f) continue
            val rReal = (e.radiusKm * SpaceUnits.LY_PER_KM * camera.focal / z).toFloat()
            val dotDp = if (e.elements == null) 2.4f else 2f
            if (rReal > dotDp * dp) moons.drawDisc(c, camera, e.id, x, y, rReal, w, e.color, a) else moons.drawDot(c, x, y, dotDp, e.color, a)
            if (!MoonRules.labelled(orbitDp, mGap[i])) continue
            if (a > 0.3f) pills.add(e.id, x, y, max(4 * dp, rReal), e.name, moonLine(e), e.color, optional = true, tappable = true)
            picks.addPoint(x, y, e.id)
        }
    }

    /** A moon's second label line: "421,800 km from Jupiter", its mean distance, or for the Earth's Moon how far it is now. */
    private fun moonLine(e: MoonLayer.Entry): String {
        if (e.elements == null) return "${MoonRules.distanceKm(SpaceScene.moonFromEarthKm(simMillis).length)} from Earth"
        return moonLines.getOrPut(e.id) { "${MoonRules.distanceKm(e.aKm)} from ${e.planetName}" }
    }

    /**
     * The Sun, faded by [a] ([SpaceLod.sun]): a disc with a wide glow while the solar system is there ([solar] 1), shrinking to the size of
     * a bright star as the solar system fades ([solar] 0), so that it is still where the stars and the arrows are seen from.
     */
    private fun drawSun(c: Canvas, a: Float, solar: Float) {
        if (a < 0.02f) return
        val p = proj(SpaceScene.ORIGIN) ?: return
        glow(c, p[0], p[1], (8 + 8 * solar) * dp, 0xFFFFD84D.toInt(), 0.9f * a)
        dot(c, p[0], p[1], (2.6f + 1.6f * solar) * dp, 0xFFFFF3C0.toInt(), a)
        if (a > 0.3f && visible(p)) pills.add("sun", p[0], p[1], (3 + 5 * solar) * dp, "Sun", "our star", 0xFFFFE08A.toInt(), tappable = true)
        picks.addPoint(p[0], p[1], "sun")
    }

    // ---------------------------------------------------------------- the arrows
    /** One arrow as it is on the screen (see [ArrowGeometry]). Kept between frames, so that only the points of light have to be drawn again. */
    private class ArrowRec(
        val id: String, val name: String, val line2: String, val color: Int, val selected: Boolean, val phase: Double,
        val placed: ArrowGeometry.Placed, val pill: Boolean,
        /** Drawn as a stub that is not to scale, with a break mark (never when the arrows only show directions). */
        val stub: Boolean,
        /** The label is at the arrow's start, as the arrow turns too fast for one at its tip ([ArrowLabelAnchor]). */
        val labelAtStart: Boolean,
    )
    private data class ArrowKey(val pose: Pose, val world: Int, val drawn: Int, val on: Set<String>, val sel: String?, val unit: SpeedUnit, val rate: Double)
    private var arrowKey: ArrowKey? = null
    private var arrowRecs: List<ArrowRec> = emptyList()
    private val arrowYears get() = arrowWindow.years
    private var anyStub = false                     // a stub that is not to scale is on the screen: the readout explains the break mark
    private var directionWeight = 0.0               // SpaceLod.directionOnly of the last scene: above 0 the arrows are not to scale and the readout says so instead of T

    /**
     * Works out where the arrows are on the screen, and how long a time they stand for, when the pose, the world data, the choice of arrows or the
     * unit has changed since the last time. Otherwise the last result stands: the arrows are as still as the camera. Only vectors that are switched
     * on are drawn, selected or not: the selection says which card is open, not what is visible.
     */
    private fun refreshArrows() {
        val on = HashSet(enabledIds())
        val sel = selectedId()
        val key = ArrowKey(pose(), worldVersion, if (earthStart != null) drawnMoves else 0, on, sel, speedUnit, skySecondsPerSecond)
        if (key == arrowKey && !arrowWindow.moving) return              // while T eases after a flight, the camera is still but the arrows are not
        arrowKey = key
        val all = vectorList.filter { it.motion.id in on }
        // the time window: so that the fastest arrow that starts on the screen is about a fifth of it
        var vmax = 0.0
        for (b in all) { val p = proj(startOf(b), tmp) ?: continue; if (visible(p, 40f)) vmax = max(vmax, b.velocityKmS.length) }
        val vectorOnScreen = vmax > 0.0
        // with no vector switched on, the planets' own arrows still need a scale
        var planetMax = 0.0
        if (SpaceLod.solarSystem(camera.logDist) > 0.3) for (st in bodyStates) {
            if (st.isEarth) continue
            val world = planetWorld(st)
            val z = camera.project(world, tmp)
            if (z <= 0) continue
            // a planet whose disc reaches into the screen counts, however far its centre is outside it
            val r = ((PlanetSpin.radiusKm(st.planet) ?: 0.0) * SpaceUnits.LY_PER_KM * camera.focal / z).toFloat()
            if (visible(tmp, max(20f, r))) planetMax = max(planetMax, st.vel.length)
        }
        // vectors that are on but none of which starts on the screen give the scale of the fastest of them, unless planets' arrows are there to be scaled
        if (!vectorOnScreen && all.isNotEmpty() && planetMax <= 0.0) vmax = all.maxOf { it.velocityKmS.length }
        val vectorSpeed = if (all.isNotEmpty() && (vectorOnScreen || planetMax <= 0.0)) vmax else null
        val planetSpeed = if (planetMax > 0.0) planetMax else null
        // null when there is nothing to scale, so that the next scene starts fresh; during a flight T follows the zoom (see ArrowWindow)
        val years = arrowWindow.update(camera.isFlying, camera.pxPerLy, System.nanoTime() / 1_000_000L, reducedMotion) { current ->
            ArrowTime.forScene(vectorSpeed, planetSpeed, camera.pxPerLy, 0.22 * min(width, height), current)
        }
        val w = SpaceLod.directionOnly(camera.logDist)
        arrowRecs = if (years == null) emptyList() else all.mapNotNull { buildArrow(it, years, it.motion.id == sel, w) }
        anyStub = arrowRecs.any { it.stub }
        directionWeight = w
    }

    private fun drawVectors(c: Canvas) {
        refreshArrows()
        for (r in arrowRecs) {
            val g = r.placed
            val col = r.color or 0xFF000000.toInt()
            // The light trail from A to B (style 02, see LightTrail). The part of the arrow that is on the screen is drawn; a cut end (at the edge of
            // the screen or at the camera's near plane) gets no head, so no false tip appears there.
            val moving = trails.draw(
                c, g.x0.toFloat(), g.y0.toFloat(), g.x1.toFloat(), g.y1.toFloat(), col, tSec, r.phase, reducedMotion, endClipped = g.endCut,
                opacity = LightTrail.opacity(r.selected, r.id in Motions.LOCAL_SHEET_PARTS),
            )
            if (moving) pulsing = true
            if (r.stub) drawBreakMark(c, g, col)
            if (r.selected && !g.startCut && g.startX.isFinite()) {
                // the one that is selected keeps a thin ring at the body it starts from
                pLine.pathEffect = null; pLine.strokeWidth = 1.2f * dp; pLine.color = withAlpha(col, 0.9f)
                c.drawCircle(g.startX.toFloat(), g.startY.toFloat(), 6f * dp, pLine)
            }
            // what can be tapped is the visible part of the shaft, from tail to tip
            picks.addSegment(g.x0.toFloat(), g.y0.toFloat(), g.x1.toFloat(), g.y1.toFloat(), r.id)
        }
        // the labels are pills in the edge columns (see flushPills)
        for (r in arrowRecs) if (r.pill) {
            val g = r.placed
            val x = if (r.labelAtStart) g.startX else g.tipX
            val y = if (r.labelAtStart) g.startY else g.tipY
            pills.add(r.id, x.toFloat(), y.toFloat(), 6 * dp, r.name, r.line2, r.color, selected = r.selected, optional = true, tappable = true)
        }
    }

    /**
     * The mark on an arrow that is drawn as a stub of fixed length because the real one is too short to see: two short bars across the shaft, the
     * break mark of a line that is not to scale. It is in the arrow's colour and does not depend on the label, which may be dropped.
     */
    private fun drawBreakMark(c: Canvas, g: ArrowGeometry.Placed, col: Int) {
        val dx = (g.x1 - g.x0).toFloat(); val dy = (g.y1 - g.y0).toFloat()
        val l = hypot(dx, dy)
        if (l < 1e-3f) return
        val ux = dx / l; val uy = dy / l                         // along the shaft
        val nx = -uy; val ny = ux                                // across it
        val mx = ((g.x0 + g.x1) / 2).toFloat(); val my = ((g.y0 + g.y1) / 2).toFloat()
        val half = 4.5f * dp; val sep = 1.6f * dp
        pLine.pathEffect = null; pLine.strokeCap = Paint.Cap.ROUND; pLine.strokeWidth = 1.3f * dp; pLine.color = withAlpha(col, 0.95f)
        for (side in intArrayOf(-1, 1)) {
            val ox = mx + ux * sep * side; val oy = my + uy * sep * side
            c.drawLine(ox - nx * half, oy - ny * half, ox + nx * half, oy + ny * half, pLine)
        }
        pLine.strokeCap = Paint.Cap.BUTT
    }

    /**
     * The arrow of one vector on the screen, or null if there is nothing to draw for it. [w] is how far the arrows have gone over to showing
     * directions only ([SpaceLod.directionOnly]): the length to scale and [ArrowTime.DIRECTION_DP] are blended by it.
     */
    /** Where an arrow starts: at its body, and for the Earth's where the Earth is drawn when it is near, so that they do not part. */
    private fun startOf(b: BodyVector): Vec3 = if (b.anchor == Anchor.EARTH) earthStart ?: b.position else b.position

    private fun buildArrow(b: BodyVector, years: Double, selected: Boolean, w: Double): ArrowRec? {
        val v = b.velocityKmS
        val speed = v.length
        if (speed <= 0.0) return null
        val start = startOf(b)
        val end = start + v * (SpaceUnits.travelLy(speed, years) / speed)
        val stubPx = ArrowTime.STUB_DP * dp
        val scaled = ArrowGeometry.place(camera, start.x, start.y, start.z, end.x, end.y, end.z, stubPx) ?: return null
        // Which arrows are drawn is decided to scale, also when they only show directions: a motion too small for the scene, a stub, stays out.
        // A stub is short seen from the side, so an arrow the view looks along (short on the screen, but not small) stays in.
        if (scaled.exaggerated && !ArrowTime.drawsStub(b.anchor, selected, camera.logDist)) return null
        val g = if (w <= 0.0) scaled else {
            // both lengths are as seen from the side, so that the arrow is foreshortened once, by the projection, however far the blend has gone
            val toScale = if (scaled.exaggerated) stubPx else ArrowGeometry.sideOnPx(camera, start.x, start.y, start.z, end.x, end.y, end.z)
            val px = ArrowTime.lengthPx(if (toScale.isFinite()) toScale else ArrowTime.DIRECTION_DP * dp, ArrowTime.DIRECTION_DP * dp, w)
            ArrowGeometry.place(camera, start.x, start.y, start.z, end.x, end.y, end.z, stubPx, px) ?: return null
        }
        val stub = scaled.exaggerated && w < 0.5
        val id = b.motion.id
        // an arrow that turns fast has its label at its start, if the start is on the screen
        val turns = vectorsLater[id]?.let { ArrowLabelAnchor.turnsPerSecond(v, it, skySecondsPerSecond) } ?: 0.0
        val atStart = ArrowLabelAnchor.atStart(turns) && onScreen(g.startX, g.startY)
        val labelShown = atStart || onScreen(g.tipX, g.tipY)
        val note = if (stub) " · not to scale" else ""
        return ArrowRec(id, b.motion.name, Format.speed(speed, speedUnit) + " " + speedUnit.label + note, b.motion.color, selected, LightTrail.phaseOf(id), g, labelShown, stub, atStart)
    }

    private fun onScreen(x: Double, y: Double) = x > 0.0 && x < width && y > 0.0 && y < height

    /** Places and draws all pills of the frame between the top bar (with the zoom row) and the readout at the bottom. */
    private fun flushPills(c: Canvas) {
        val bottom = hudAxisY - AXIS_CLEARANCE_DP * dp
        pills.flush(c, width, height, hudLabelsTop, bottom, animK, picks)
    }

    // ---------------------------------------------------------------- the readout and the stops
    /** What the readout at the bottom shows: when none of it has changed, the last picture of it is replayed. */
    private data class HudKey(
        val w: Int, val h: Int, val safeTop: Float, val safeBottom: Float, val years: String?, val cmb: Boolean, val fieldNote: Boolean,
        val hint: Boolean, val span: Double, val stubs: Boolean, val notToScale: String?, val following: String?,
    )
    private var hudKey: HudKey? = null
    private val hudPic = Picture()
    private var hudAxisY = 0f                       // where the scale axis is, as the readout was last laid out: the labels end above it
    private var hudLabelsTop = 0f                   // where the labels start: under the gesture hint while it shows

    /**
     * Records the readout into [hudPic] when what it shows has changed, and with it where the scale axis ends up. The readout steps aside when it
     * would leave less than a row of labels above it, as in a short window with a panel open (a phone on its side).
     */
    private fun layoutHud(now: Long) {
        val key = HudKey(
            width, height, safeTop, safeBottom,
            // the readout of the arrows' scale only when an arrow that uses it is on the screen, and T is on a step (not in a flight or its ease)
            arrowWindow.step?.takeIf { (arrowRecs.isNotEmpty() && ArrowTime.toScale(directionWeight)) || planetArrowDrawn }?.let { ArrowTime.label(it) },
            cmbAlpha > 0.3f, galaxy != null && SpaceLod.galaxyField(camera.logDist) > 0.3, hint.visible(now), camera.spanLy, anyStub,
            if (!ArrowTime.toScale(directionWeight) && arrowRecs.isNotEmpty()) ArrowTime.notToScaleNote(directionWeight) else null,
            followingText(),
        )
        if (key != hudKey) {
            val axis = drawHudNow(null, key)
            val labelsTop = if (key.hint) safeTop + 20 * dp + (hintLines().size - 1) * 15 * dp + 9 * dp else safeTop + 6 * dp
            val shown = axis - AXIS_CLEARANCE_DP * dp - labelsTop >= HUD_MIN_LABEL_ROOM_DP * dp
            val rc = hudPic.beginRecording(width, height)
            if (shown) drawHudNow(rc, key)
            hudPic.endRecording()
            hudAxisY = if (shown) axis else height - safeBottom + (AXIS_CLEARANCE_DP - 6) * dp
            hudLabelsTop = if (shown) labelsTop else safeTop + 6 * dp
            hudKey = key
        }
    }

    private fun hintLines() = TextWrap.lines(if (levelsAbove) "Drag to rotate · pinch to zoom · tap a level above to fly" else "Drag to rotate · pinch to zoom",
        width - 24 * dp) { halfWidth(it, 11f, false) * 2 }

    /** Draws the readout and returns the scale axis's y. With no canvas it only lays the readout out, to see how much room it takes. */
    private fun drawHudNow(c: Canvas?, k: HudKey): Float {
        // (the stops along the top are the zoom row, a view of its own above this one: see ZoomRow)
        // The readout at the bottom, from the bottom up: what is schematic, what the arrows mean, a note on the galaxy field, the break marks and
        // the backdrop, then the scale axis above them. The arrows' and the field's places are kept while they are empty, so that the axis does
        // not jump when they come and go. A note too wide for the screen is broken into lines and pushes the ones above it up (review finding N06).
        val x = 12 * dp
        val maxW = width - 24 * dp
        var top = height - safeBottom - 13 * dp + 15 * dp     // so that the lowest line's baseline is 13 dp above the safe area
        fun slot(s: String?, size: Float, color: Int, a: Float, gap: Float, keep: Boolean, bold: Boolean = false) {
            if (s == null) { if (keep) top -= gap; return }
            val lines = TextWrap.lines(s, maxW) { halfWidth(it, size, bold) * 2 }
            val lineH = (size + 4) * dp
            var b = top - gap - (lines.size - 1) * lineH
            top = b
            if (c != null) for (l in lines) { text(c, l, x, b, size, color, a, bold); b += lineH }
        }
        val schematic = if (k.years != null) "Straight arrows, not orbits. Disc, orbit ring and barycentre are schematic." else "Disc, orbit ring and barycentre are schematic."
        slot(schematic, 9f, 0xFF8D97C2.toInt(), 0.9f, 15 * dp, keep = true)
        val arrows = when {
            k.years != null -> "Arrows = speed × ${k.years} of travel"
            else -> k.notToScale
        }
        slot(arrows, 11f, 0xFFFFE08A.toInt(), 0.95f, 15 * dp, keep = true, bold = true)
        val field = galaxy?.field?.takeIf { k.fieldNote }
        slot(field?.let { "${Format.num(it.size.toDouble(), 0)} real galaxies from redshift catalogues · gaps are survey coverage, not voids" }, 9f, 0xFF9FB0E8.toInt(), 0.95f, 15 * dp, keep = true)
        slot(if (k.stubs) "A break mark across an arrow: too short to draw to scale, so it is drawn longer." else null, 9f, 0xFFFFE08A.toInt(), 0.95f, 14 * dp, keep = false)
        slot(if (k.cmb) "Backdrop: the cosmic microwave background, Planck 2018 (±300 µK). Really ≈ 45 billion ly away" else null, 9f, 0xFFFFB07A.toInt(), 0.95f, 14 * dp, keep = false)
        slot(k.following, 10f, 0xFF7EE0FF.toInt(), 0.95f, 15 * dp, keep = false)
        val axisY = top - 29 * dp
        if (c == null) return axisY
        drawScaleAxis(c, axisY)
        if (k.hint) {
            var b = safeTop + 20 * dp
            for (l in hintLines()) { text(c, l, width / 2f, b, 11f, 0xFFE8ECFF.toInt(), 0.9f, align = 1); b += 15 * dp }
        }
        return axisY
    }

    /**
     * What the readout says about the body the camera follows once it is there: "Following Jupiter", or for a moon too fast to show,
     * "Following Jupiter (Io too fast to show)". Null when nothing is followed.
     */
    private fun followingText(): String? {
        val f = camera.follow ?: return null
        val e = MoonLayer.entry(f.id)
        if (e != null && MoonRules.fast(e.periodDays, skySecondsPerSecond)) return "Following ${e.planetName} (${e.name} too fast to show)"
        return nameOfBody(f.id)?.let { "Following $it" }
    }

    /**
     * Tick labels of the scale axis: a length in light-years and what it is called. A million km is the only label nearer in: 100,000 km
     * would be a decade from it, about 20 dp on a phone, and the two labels would overlap (it has its tick, as every decade has).
     */
    private val axisTicks = listOf(
        "1 million km" to log10(SpaceUnits.km(1e6)), "1 AU" to log10(SpaceUnits.au(1.0)), "100 AU" to log10(SpaceUnits.au(100.0)), "1 ly" to 0.0,
        "1,000 ly" to 3.0, "1 million ly" to 6.0, "1 billion ly" to 9.0,
    )

    /**
     * A logarithmic length axis across the bottom: every tenfold step is a tick, the labelled ones are round lengths, and the marker shows how wide the
     * screen is right now. It runs over the whole zoom range, so you can see how far out you are.
     */
    private fun drawScaleAxis(c: Canvas, y: Float) {
        val l = 16 * dp; val r = width - 16 * dp
        val lo = SpaceCamera.ABS_MIN_LOG - 0.05; val hi = SpaceCamera.MAX_LOG + 0.05
        fun xOf(logLy: Double) = (l + (logLy - lo) / (hi - lo) * (r - l)).toFloat()
        pLine.pathEffect = null; pLine.strokeWidth = 1.2f * dp; pLine.color = 0x778FA3FF
        c.drawLine(l, y, r, y, pLine)
        for (k in ceil(lo).toInt()..floor(hi).toInt()) c.drawLine(xOf(k.toDouble()), y, xOf(k.toDouble()), y + 3 * dp, pLine)
        pLine.color = 0xCC8FA3FF.toInt()
        for ((label, v) in axisTicks) {
            val x = xOf(v)
            c.drawLine(x, y - 3 * dp, x, y + 6 * dp, pLine)
            AxisLabel.centre(x, l, r, halfWidth(label, 9f, false))?.let { cx -> text(c, label, cx, y + 17 * dp, 9f, 0xFF8FA3FF.toInt(), 0.85f, align = 1) }
        }
        // the marker: the width of the screen, in the same unit as the axis
        val xm = xOf(log10(camera.spanLy).coerceIn(lo, hi))
        path.reset(); path.moveTo(xm, y - 1 * dp); path.lineTo(xm - 5 * dp, y - 9 * dp); path.lineTo(xm + 5 * dp, y - 9 * dp); path.close()
        pFill.shader = null; pFill.colorFilter = null; pFill.color = 0xFF7EE0FF.toInt()
        c.drawPath(path, pFill)
        val caption = "screen ≈ ${SpaceFormat.length(camera.spanLy)}"
        AxisLabel.centre(xm, l, r, halfWidth(caption, 10f, true))?.let { cx -> text(c, caption, cx, y - 13 * dp, 10f, 0xFF7EE0FF.toInt(), 1f, bold = true, align = 1) }
    }

    // ---------------------------------------------------------------- touch
    private var lastX = 0f
    private var lastY = 0f
    private var moved = 0f
    private var multi = false      // more than one finger has been down during this touch
    private val scaler = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean { camera.zoomBy(d.scaleFactor.toDouble()); requestFrame(); return true }
    })

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaler.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX = e.x; lastY = e.y; moved = 0f; multi = false }
            // After a pinch the finger that stays has an old last position, so its first move would be a huge turn. Until all fingers are up
            // it does nothing, and a pinch is never a tap.
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> { multi = true; moved += 100f }
            MotionEvent.ACTION_MOVE -> if (!multi && !scaler.isInProgress && e.pointerCount == 1) {
                val dx = e.x - lastX; val dy = e.y - lastY
                moved += abs(dx) + abs(dy); lastX = e.x; lastY = e.y
                camera.orbit(dx, dy); requestFrame()
            } else moved += 100f
            MotionEvent.ACTION_UP -> if (moved < 8 * dp) {
                picks.pick(e.x, e.y, TOUCH_DP * dp)?.let { onSelect?.invoke(it); performClick() }
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    /** What a screen reader says for this view: the nearest zoom level, or what the camera follows, and how wide the screen is (see [ViewDescription]). */
    fun describe(): String =
        ViewDescription.space(SpaceStops.all.minBy { abs(it.logDist - camera.logDist) }.label, SpaceFormat.length(camera.spanLy),
            camera.follow?.let { f -> followingText()?.removePrefix("Following ") ?: nameOfBody(f.id) })

    /** Flies to the level [index] of [SpaceStops] (a tap on the zoom row); the Earth level follows the Earth when it is there. */
    fun flyToStop(index: Int) {
        val s = SpaceStops.all.getOrNull(index) ?: return
        val f = s.follows?.let(::followOf)
        camera.flyTo({ if (f != null) f.where() else s.focus }, s.logDist, key = s.label, instant = reducedMotion, then = f); invalidate(); performClick()
    }

    /** Flies to a fixed place: the focus moves there, and the camera backs off to the distance that shows [logDist]. */
    fun flyTo(position: Vec3, logDist: Double) { camera.flyTo({ position }, logDist, key = position, instant = reducedMotion); invalidate() }

    /**
     * Flies to a body that moves: [where] is asked again during the flight, so the camera arrives where the body is then (see [CameraFlight]),
     * and follows [then] from there, if it is given.
     */
    private fun flyToBody(key: Any, logDist: Double, then: SpaceCamera.Follow? = null, where: () -> Vec3) {
        camera.flyTo(where, logDist, key, instant = reducedMotion, then = then); invalidate()
    }

    /** "Fly there" to a planet or a moon: there, the camera follows it. */
    private fun flyToFollowed(id: String, logDist: Double): Boolean {
        val f = followOf(id) ?: return false
        flyToBody(id, max(logDist, f.floorLog), f) { followPoint(id) }
        return true
    }

    /**
     * "Fly there" on an info card: the vector's body, a landmark, a catalogue galaxy, the Sun, a planet (Earth too), a moon (the Moon too), a
     * star, Sgr A* or, for the Sun's up-and-down path, the whole disc. A planet's card frames its moons (the Earth's flies to the Earth level,
     * Mercury's and Venus's keep their distance), a moon's comes near it ([MoonRules.moonLog]), and the camera then follows the body. Returns
     * false if [id] has no place in the Space view, so that the caller can say so and leave the card open.
     */
    fun flyToCard(id: String, ctx: Ctx): Boolean {
        if (BodyVectors.all(ctx).any { it.motion.id == id }) return flyToVector(id, ctx)
        when {
            id == "sun" -> flyTo(SpaceScene.ORIGIN, log10(SpaceUnits.au(8.0)))
            id == "sgra" -> flyTo(SpaceScene.galacticCentre, SGRA_LOG_DIST)
            id == SolarOscillation.ID -> flyTo(SpaceStops.galaxy.focus, SpaceStops.galaxy.logDist)
            id.startsWith("planet:") -> {
                val pl = planetById(id.removePrefix("planet:")) ?: return false
                val log = when {
                    pl === Planets.earth -> SpaceStops.all[0].logDist
                    else -> MoonRules.framingLog(pl.id) ?: log10(max(SpaceScene.planet(pl, simMillis).length * 0.8, SpaceUnits.au(0.5)))
                }
                return flyToFollowed(id, log)
            }
            id == "moon" -> return flyToFollowed(id, MoonRules.logForSpanKm(0.6 * MoonLayer.MOON_A_KM))
            id.startsWith("moon:") -> {
                val e = MoonLayer.entry(id)?.elements ?: return false
                return flyToFollowed(id, MoonRules.moonLog(e))
            }
            id.startsWith("star:") -> {
                val pos = starPos.firstOrNull { it.first.name == id.removePrefix("star:") }?.second ?: return false
                flyTo(pos, log10(max(pos.length * 0.9, 2.0)))
            }
            else -> {
                val b = (SpaceCatalog.all.firstOrNull { it.landmarkId == id } ?: SpaceCatalog.all.firstOrNull { it.id == id }) ?: return false
                flyTo(b.position, log10(when (b.kind) { SpaceKind.LOCAL_GROUP -> 4e5; SpaceKind.NEARBY -> 3e6; SpaceKind.STRUCTURE -> 3e7; SpaceKind.QUASAR -> 3e8; SpaceKind.BLACK_HOLE -> 3e7 }))
            }
        }
        return true
    }

    /** The camera's distance at which the vector's arrow from [b] is comfortably in view. Returns false if there is no such vector. */
    fun flyToVector(id: String, ctx: Ctx): Boolean {
        val b = BodyVectors.all(ctx).firstOrNull { it.motion.id == id } ?: return false
        val logDist = log10(when (b.anchor) {
            Anchor.EARTH -> SpaceUnits.au(1.2); Anchor.SUN -> SpaceUnits.au(8.0); Anchor.GALAXY -> 1.2e5; Anchor.LOCAL_GROUP -> 5e6; Anchor.ANDROMEDA -> 1.2e6
        })
        // an Earth-anchored vector starts at Earth, which moves while the clock runs
        flyToBody(id, logDist) { BodyVectors.position(b.anchor, Ctx(simMillis, latDeg, lonDeg)) }
        return true
    }
}
