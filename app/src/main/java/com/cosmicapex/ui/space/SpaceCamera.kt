package com.cosmicapex.ui.space

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Vec3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * An orbit camera for the Space view. It looks at [focus] (light-years, equatorial J2000 axes) from a distance of 10^[logDist] light-years;
 * [yawDeg] and [pitchDeg] say where it sits around the focus, measured in the ecliptic frame (the pitch is the height above the ecliptic plane),
 * so the planets' orbits lie flat when you look from above. Perspective projection with a fixed field of view. Everything is Double:
 * the view spans 14 orders of magnitude, so positions are always taken relative to the camera.
 *
 * The camera can follow a body ([Follow]): after a flight to a planet, a moon or the Earth stop it keeps the body at the focus while the clock
 * runs, through drags and pinches, until another flight, another stop or [followNow] with null. Without a body it comes no closer than
 * 0.3 AU; with one, no closer than the body's own floor ([floorLogFor]), so that it never goes inside a planet.
 */
class SpaceCamera {
    companion object {
        const val FOV_DEG = 50.0
        /** Closest view without a body to follow, and furthest view: 0.3 AU and six billion light-years (3C 273 is at 2.2 billion). */
        val MIN_LOG = log10(SpaceUnits.au(0.3))
        val MAX_LOG = log10(6e9)

        /** The closest view of all, following a small body: 25,000 km, where the screen is about 23,000 km wide and Phobos's orbit fits. */
        val ABS_MIN_LOG = log10(SpaceUnits.km(25_000.0))

        /** The floor for following a body of radius [radiusKm]: 2.6 radii from its centre (186,000 km for Jupiter), but never under 25,000 km. */
        fun floorLogFor(radiusKm: Double): Double = log10(SpaceUnits.km(max(25_000.0, 2.6 * radiusKm)))

        /** How wide the screen's shorter side is at the focus for a camera distance of one: 2 tan(FOV / 2), 0.93. */
        val SPAN_PER_DISTANCE = 2 * tan(Math.toRadians(FOV_DEG) / 2)
        private val E1 = Vec3(1.0, 0.0, 0.0)
        private val E3 = Astro.fromEcliptic(0.0, 90.0)   // the ecliptic's north pole in equatorial axes
        private val E2 = E3 cross E1
    }

    var focus = Vec3(0.0, 0.0, 0.0)
    var logDist = log10(SpaceUnits.au(5.0))
    var yawDeg = 40.0
    var pitchDeg = 28.0

    private var flight: CameraFlight? = null

    /** A body the camera keeps at its focus: [id] as the cards have it, [floorLog] its floor, and [where] its position now, light-years. */
    class Follow(val id: String, val floorLog: Double, val where: () -> Vec3)

    /** The body followed now, or null (not during a flight: see [followTarget]). */
    var follow: Follow? = null
        private set
    private var arriving: Follow? = null              // the body a flight in progress will follow when it arrives

    /** The body followed, or to be followed when the flight in progress arrives. */
    val followTarget: Follow? get() = follow ?: arriving

    /** Where the flight in progress ends up, as log10 of the distance; null with no flight. */
    val flightTargetLog: Double? get() = flight?.targetLog

    /** The lowest distance a pinch may reach now: the followed body's floor, or 0.3 AU, but never pushing a camera that is closer outwards. */
    private val zoomFloor: Double get() = min(follow?.floorLog ?: MIN_LOG, logDist)

    var width = 1f; private set
    var height = 1f; private set

    /** The centre of the picture in px, as a Double: 540.5 for a width of 1,081, not 540. Every layer projects through this one. */
    val centreX: Double get() = width / 2.0
    val centreY: Double get() = height / 2.0
    var focal = 1.0; private set

    // the basis, valid after update()/setViewport(): eye position and forward, right, up unit vectors
    var eyeX = 0.0; private set
    var eyeY = 0.0; private set
    var eyeZ = 0.0; private set
    var fX = 0.0; private set; var fY = 0.0; private set; var fZ = 0.0; private set
    var rX = 0.0; private set; var rY = 0.0; private set; var rZ = 0.0; private set
    var uX = 0.0; private set; var uY = 0.0; private set; var uZ = 0.0; private set

    val distanceLy: Double get() = 10.0.pow(logDist)

    init { updateBasis() }

    fun setViewport(w: Int, h: Int) {
        width = w.toFloat(); height = h.toFloat()
        focal = (min(w, h) / 2.0) / tan(Math.toRadians(FOV_DEG) / 2)
        updateBasis()
    }

    /** Pixels per light-year in the plane through the focus that faces the camera. */
    val pxPerLy: Double get() = focal / distanceLy

    /** Width of the screen's shorter side at the focus, in light-years. */
    val spanLy: Double get() = min(width, height) / pxPerLy

    /**
     * A pinch is the user taking the camera: a flight in progress ends where it is, and the body it was flying to is not followed. A body that
     * is followed already stays followed.
     */
    fun zoomBy(scale: Double) {
        logDist = (logDist - log10(scale)).coerceIn(zoomFloor, MAX_LOG)
        if (flight != null) { flight = null; arriving = null }
        updateBasis()
    }

    /** Follows [f] at once, with no flight: the focus jumps to it (restoring a saved view); null ends the following. */
    fun followNow(f: Follow?) {
        flight = null; arriving = null; follow = f
        if (f != null) focus = f.where()
        updateBasis()
    }

    fun orbit(dxPx: Float, dyPx: Float) {
        yawDeg = (yawDeg - dxPx * 0.3 + 360.0) % 360.0
        pitchDeg = (pitchDeg + dyPx * 0.3).coerceIn(-89.0, 89.0)
        updateBasis()
    }

    /**
     * Fly to a fixed [newFocus] and distance; [update] glides there (see [CameraFlight] for the path). Passing null keeps the current value. A second
     * call for the destination that is already being flown to changes nothing, so a repeated tap does not restart the flight.
     */
    fun flyTo(newFocus: Vec3?, newLogDist: Double?, instant: Boolean = false) {
        val to = newFocus ?: focus
        flyTo({ to }, newLogDist, key = to, instant = instant)
    }

    /** Ends the following, as a flight somewhere else would: the camera stays where it is. */
    fun stopFollowing() { follow = null; arriving = null }

    /**
     * Fly to a destination that may move: [destination] is asked for its position at every step and the camera arrives where it is *then*. [key]
     * says which destination it is (the same key and distance as the flight in progress means "already on the way"). After arrival the camera
     * follows [then], if it is given, and otherwise stays where it landed. The distance is kept above the floor of [then] (0.3 AU without one).
     * A flight ends the following of whatever was followed before. With [instant] it is there at once (reduced motion).
     */
    fun flyTo(destination: () -> Vec3, newLogDist: Double?, key: Any?, instant: Boolean = false, then: Follow? = null) {
        val l1 = (newLogDist ?: logDist).coerceIn(then?.floorLog ?: MIN_LOG, MAX_LOG)
        val current = flight
        if (!instant && current != null && key != null && current.key == key && abs(current.targetLog - l1) < 1e-9 && arriving?.id == then?.id) return
        follow = null
        if (instant) {
            flight = null; arriving = null; focus = destination(); logDist = l1; follow = then; updateBasis(); return
        }
        arriving = then
        flight = CameraFlight(focus, logDist, l1, destination, key)
    }

    val isFlying: Boolean get() = flight != null

    /** Moves the camera along the flight, if there is one, and otherwise keeps the followed body at the focus. */
    fun update(dtSec: Double) {
        val f = flight
        if (f == null) {
            val p = follow?.where() ?: return
            if (p != focus) { focus = p; updateBasis() }
            return
        }
        f.step(dtSec)
        focus = f.focus; logDist = f.logDist
        if (f.finished) { flight = null; follow = arriving; arriving = null }
        updateBasis()
    }

    private fun updateBasis() {
        val y = Math.toRadians(yawDeg); val p = Math.toRadians(pitchDeg)
        val d = (E1 * (cos(p) * cos(y))) + (E2 * (cos(p) * sin(y))) + (E3 * sin(p))      // from the focus to the camera
        val dist = distanceLy
        eyeX = focus.x + d.x * dist; eyeY = focus.y + d.y * dist; eyeZ = focus.z + d.z * dist
        val f = -d
        val up = (E3 - f * (E3 dot f)).normalized()
        val right = f cross up
        fX = f.x; fY = f.y; fZ = f.z
        uX = up.x; uY = up.y; uZ = up.z
        rX = right.x; rY = right.y; rZ = right.z
    }

    /**
     * Projects a world point (light-years) to screen pixels, writing x, y into [out] and returning the depth along the view direction in
     * light-years, or a negative number if the point is behind the camera (or closer than a thousandth of the viewing distance).
     */
    fun project(wx: Double, wy: Double, wz: Double, out: FloatArray): Double {
        val dx = wx - eyeX; val dy = wy - eyeY; val dz = wz - eyeZ
        val z = dx * fX + dy * fY + dz * fZ
        if (z < distanceLy * 1e-3) return -1.0
        out[0] = (centreX + focal * (dx * rX + dy * rY + dz * rZ) / z).toFloat()
        out[1] = (centreY - focal * (dx * uX + dy * uY + dz * uZ) / z).toFloat()
        return z
    }

    fun project(p: Vec3, out: FloatArray): Double = project(p.x, p.y, p.z, out)
}
