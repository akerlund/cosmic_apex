package com.cosmicapex.ui.space

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Moons
import com.cosmicapex.astro.MoonsData
import com.cosmicapex.astro.SpaceScene
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.NearClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * The near view of a planet in the Space view: its moons' orbits, Saturn's rings and the discs of the planets and moons at their real size,
 * lit from the Sun. The Space view decides what is shown ([MoonRules]) and where the bodies are; this draws them. The orbits are kept as
 * offsets from the planet and computed again once a day of sky time; what is drawn round the planet's position now, every frame.
 */
internal class MoonLayer(private val dp: Float) {
    /** One moon as the Space view shows it: a moon of [Moons], or the Earth's Moon ([elements] null), which [Moon] computes. */
    class Entry(
        val id: String, val name: String, val planetId: String, val planetName: String, val aKm: Double, val periodDays: Double,
        val radiusKm: Double, val color: Int, val elements: MoonsData.Elements?,
    )

    companion object {
        const val DAY_MS = 86_400_000L
        private const val ORBIT_POINTS = 180
        private const val LUNAR_POINTS = 181

        // the kinds of step in a kept orbit line: (MOVE or LINE, x, y)
        private const val MOVE = 0f
        private const val LINE = 1f

        /** The mean distance and the sidereal month of the Moon in [Moon]'s series (Schlyter): 60.2666 Earth radii, 13.1763964649°/day. */
        const val MOON_A_KM = 60.2666 * Moon.EARTH_RADIUS_KM
        const val MOON_PERIOD_DAYS = 360.0 / (13.0649929509 + 0.1643573223 - 0.0529538083)

        const val MOON_COLOR = 0xFFC9CED9.toInt()
        const val EARTH_MOON_COLOR = 0xFFE8E4D6.toInt()

        /**
         * Saturn's rings, km from its centre (NASA NSSDCA, "Saturnian Rings Fact Sheet"): the C ring 74,658–91,975, the B ring to 117,507, the
         * Cassini division to 122,340 and the A ring to 136,780.
         */
        private val RINGS = arrayOf(
            doubleArrayOf(74_658.0, 91_975.0), doubleArrayOf(91_975.0, 117_507.0), doubleArrayOf(122_340.0, 136_780.0),
        )
        /** Their colours: opaque, so that nothing is blended on the processor; the C ring dim, the B ring brightest. */
        private val RING_COLORS = intArrayOf(0xFF5A5446.toInt(), 0xFFD6C599.toInt(), 0xFFB3A47F.toInt())

        /** The moons of each planet, from the innermost out, and the Earth's Moon. */
        val systems: Map<String, List<Entry>> = run {
            val names = mapOf("mars" to "Mars", "jupiter" to "Jupiter", "saturn" to "Saturn", "uranus" to "Uranus", "neptune" to "Neptune")
            val m = Moons.all.groupBy { it.planet }.mapValues { (planet, list) ->
                list.map { Entry("moon:" + it.id, it.name, planet, names[planet] ?: planet, it.aKm, Moons.periodDays(it), it.radiusKm, MOON_COLOR, it) }
            }
            m + ("earth" to listOf(Entry("moon", "Moon", "earth", "Earth", MOON_A_KM, MOON_PERIOD_DAYS, Moon.RADIUS_KM, EARTH_MOON_COLOR, null)))
        }

        /** The moon with the id [id] ("moon:io", or "moon" for the Earth's), or null. */
        fun entry(id: String): Entry? = byId[id]
        private val byId: Map<String, Entry> = systems.values.flatten().associateBy { it.id }
    }

    private val scratch = Moons.Ellipse()
    private val orbits = HashMap<String, DoubleArray>()
    private val orbitEpochs = HashMap<String, Long>()
    private val path = Path()
    private val rect = RectF()
    private val pt = FloatArray(2)
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT }
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    // the half circle of the rings in 2° steps: cos and sin of 0°, 2° … 180°
    private val halfSteps = 90
    private val cosK = DoubleArray(halfSteps + 1) { cos(PI * it / halfSteps) }
    private val sinK = DoubleArray(halfSteps + 1) { sin(PI * it / halfSteps) }

    /** A large shape kept between frames ([KeptShape]), and the path built from it. */
    private class Shape(values: Int) { val kept = KeptShape(values); val path = Path() }

    // each half of each ring, round the planet's centre on the screen: the halves behind first, then those in front
    private val ringShapes = Array(2 * RINGS.size) { Shape(4 * (halfSteps + 1)) }
    // each body's lit side: its radius, the terminator's signed half width and which way it bows
    private val discShapes = HashMap<String, Shape>()
    // each moon's orbit: the part behind its planet, and the part in front
    private val orbitsBehind = HashMap<String, Shape>()
    private val orbitsFront = HashMap<String, Shape>()

    /** Where moon [e] is from its planet's centre now, km, equatorial J2000: written to [out] from [offset]. */
    fun offsetKm(e: Entry, simMillis: Long, out: DoubleArray, offset: Int = 0) {
        val el = e.elements
        if (el != null) { Moons.position(el, simMillis, out, offset, scratch); return }
        val v = SpaceScene.moonFromEarthKm(simMillis)
        out[offset] = v.x; out[offset + 1] = v.y; out[offset + 2] = v.z
    }

    /**
     * Moon [e]'s orbit as offsets from its planet, km: the ellipse of the day for a moon of [Moons] (closed), and for the Earth's Moon its
     * positions for half a sidereal month either side of now (open, so that it is not drawn twice where it does not close). Computed again
     * once a day of sky time.
     */
    fun orbitOf(e: Entry, simMillis: Long): DoubleArray {
        val el = e.elements
        val buf = orbits.getOrPut(e.id) { DoubleArray(3 * (if (el != null) ORBIT_POINTS else LUNAR_POINTS)) }
        val at = orbitEpochs[e.id]
        if (at == null || abs(simMillis - at) > DAY_MS) {
            orbitEpochs[e.id] = simMillis
            if (el != null) Moons.orbit(el, simMillis, ORBIT_POINTS, buf, scratch)
            else for (k in 0 until LUNAR_POINTS) {
                val t = simMillis + ((k.toDouble() / (LUNAR_POINTS - 1) - 0.5) * MOON_PERIOD_DAYS * DAY_MS).toLong()
                val v = SpaceScene.moonFromEarthKm(t)
                buf[3 * k] = v.x; buf[3 * k + 1] = v.y; buf[3 * k + 2] = v.z
            }
        }
        return buf
    }

    fun closed(e: Entry) = e.elements != null

    /**
     * Draws the part of an orbit round a planet at ([px], [py], [pz]) light-years that lies behind the plane through the planet's centre
     * across the view ([behind]), or the part in front of it, the planet's depth being [zPlanet] (≤ 0: the planet is behind the camera, and
     * the whole orbit counts as in front). The two parts meet where the orbit crosses that plane. Points behind the camera, or so near it
     * that they land far off the screen, break the line.
     */
    fun drawOrbit(c: Canvas, cam: SpaceCamera, px: Double, py: Double, pz: Double, zPlanet: Double, e: Entry, simMillis: Long,
                  behind: Boolean, color: Int, alpha: Float, widthDp: Float) {
        val buf = orbitOf(e, simMillis)
        val n = buf.size / 3
        val count = if (closed(e)) n + 1 else n
        val limit = 8f * max(cam.width, cam.height)
        val k = SpaceUnits.LY_PER_KM
        // the line round the planet's centre on the screen (round the screen's corner if the planet is behind the camera), as moves and
        // lines (MOVE or LINE, x, y), kept between frames (KeptShape): a camera that follows the planet sees the same line frame after frame
        var cx = 0f; var cy = 0f
        if (zPlanet > 0 && cam.project(px, py, pz, pt) > 0) { cx = pt[0]; cy = pt[1] }
        val shape = (if (behind) orbitsBehind else orbitsFront).getOrPut(e.id) { Shape(6 * count) }
        val ops = shape.kept.next
        var m = 0
        var pen = false
        var x0 = 0f; var y0 = 0f; var z0 = 0.0; var ok0 = false
        for (j in 0 until count) {
            val i = 3 * (j % n)
            val z = cam.project(px + buf[i] * k, py + buf[i + 1] * k, pz + buf[i + 2] * k, pt)
            val ok = z > 0 && abs(pt[0]) < limit && abs(pt[1]) < limit
            val x = pt[0] - cx; val y = pt[1] - cy
            if (j > 0 && ok && ok0) {
                val s0 = zPlanet > 0 && z0 > zPlanet; val s1 = zPlanet > 0 && z > zPlanet
                when {
                    s0 == behind && s1 == behind -> {
                        if (!pen) { ops[m++] = MOVE; ops[m++] = x0; ops[m++] = y0 }
                        ops[m++] = LINE; ops[m++] = x; ops[m++] = y
                        pen = true
                    }
                    s0 != s1 -> {
                        val t = ((zPlanet - z0) / (z - z0)).toFloat()
                        val mx = x0 + (x - x0) * t; val my = y0 + (y - y0) * t
                        if (s0 == behind) {
                            if (!pen) { ops[m++] = MOVE; ops[m++] = x0; ops[m++] = y0 }
                            ops[m++] = LINE; ops[m++] = mx; ops[m++] = my
                            pen = false
                        } else {
                            ops[m++] = MOVE; ops[m++] = mx; ops[m++] = my
                            ops[m++] = LINE; ops[m++] = x; ops[m++] = y
                            pen = true
                        }
                    }
                    else -> pen = false
                }
            } else pen = false
            x0 = x; y0 = y; z0 = z; ok0 = ok
        }
        if (shape.kept.changed(m)) {
            val v = shape.kept.xy
            shape.path.reset()
            var q = 0
            while (q < m) {
                if (v[q] == MOVE) shape.path.moveTo(v[q + 1], v[q + 2]) else shape.path.lineTo(v[q + 1], v[q + 2])
                q += 3
            }
        }
        if (m == 0) return
        pLine.strokeWidth = widthDp * dp; pLine.color = withAlpha(color, alpha)
        c.save(); c.translate(cx, cy)
        c.drawPath(shape.path, pLine)
        c.restore()
    }

    /**
     * Saturn's rings round its centre ([px], [py], [pz] light-years) in the plane of its equator, whose pole is [pole]: the half behind the
     * plane through the centre across the view ([behind]) or the half in front, as one shape per ring, so that the half behind can go under
     * the disc and the half in front over it. [near] is the camera's near plane, for a ring that reaches behind the camera.
     */
    fun drawRings(c: Canvas, cam: SpaceCamera, px: Double, py: Double, pz: Double, pole: Vec3, behind: Boolean, alpha: Float, near: Double) {
        if (alpha < 0.02f) return
        // the ring plane's axes: u towards its node on the equator of J2000, v = pole × u
        val n = hypot(pole.x, pole.y)
        val ux = -pole.y / n; val uy = pole.x / n
        val vx = -pole.z * uy; val vy = pole.z * ux; val vz = pole.x * uy - pole.y * ux
        // a point at angle θ is (u cos θ + v sin θ) r from the centre, (A cos θ + B sin θ) r deeper: behind from φ − 90° to φ + 90°
        val a = ux * cam.fX + uy * cam.fY
        val b = vx * cam.fX + vy * cam.fY + vz * cam.fZ
        val phi = atan2(b, a)
        val th0 = if (behind) phi - PI / 2 else phi + PI / 2
        val c0 = cos(th0); val s0 = sin(th0)
        val upX = ux * c0 + vx * s0; val upY = uy * c0 + vy * s0; val upZ = vz * s0
        val vpX = vx * c0 - ux * s0; val vpY = vy * c0 - uy * s0; val vpZ = vz * c0
        val k = SpaceUnits.LY_PER_KM
        for (r in RINGS.indices) {
            pFill.color = withAlpha(RING_COLORS[r], alpha)
            val rIn = RINGS[r][0] * k; val rOut = RINGS[r][1] * k
            if (!ringHalf(c, cam, px, py, pz, upX, upY, upZ, vpX, vpY, vpZ, rIn, rOut, ringShapes[r + if (behind) 0 else RINGS.size])) {
                // a ring that reaches behind the camera: cut at the near plane, in camera-relative coordinates
                val pts = ArrayList<Vec3>(2 * halfSteps + 2)
                for (j in 0..halfSteps) pts += ringPoint(px, py, pz, upX, upY, upZ, vpX, vpY, vpZ, j, rOut, cam)
                for (j in halfSteps downTo 0) pts += ringPoint(px, py, pz, upX, upY, upZ, vpX, vpY, vpZ, j, rIn, cam)
                val clipped = NearClip.polygon(pts, Vec3(cam.fX, cam.fY, cam.fZ), near)
                if (clipped.size < 3) continue
                path.reset()
                for ((i, q) in clipped.withIndex()) {
                    val z = q.x * cam.fX + q.y * cam.fY + q.z * cam.fZ
                    val x = (cam.centreX + cam.focal * (q.x * cam.rX + q.y * cam.rY + q.z * cam.rZ) / z).toFloat()
                    val y = (cam.centreY - cam.focal * (q.x * cam.uX + q.y * cam.uY + q.z * cam.uZ) / z).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                c.drawPath(path, pFill)
            }
        }
    }

    /**
     * One half of one ring as a closed shape, all in front of the camera; false (and nothing drawn) if a point of it or the centre is not.
     * Its points are taken round the planet's centre on the screen and the path is built again only when one of them has moved
     * ([KeptShape]): a camera that follows Saturn sees the same shape frame after frame, and the renderer then draws it from its cache.
     */
    private fun ringHalf(c: Canvas, cam: SpaceCamera, px: Double, py: Double, pz: Double, upX: Double, upY: Double, upZ: Double,
                         vpX: Double, vpY: Double, vpZ: Double, rIn: Double, rOut: Double, shape: Shape): Boolean {
        if (cam.project(px, py, pz, pt) <= 0) return false
        val x0 = pt[0]; val y0 = pt[1]
        val next = shape.kept.next
        var i = 0
        for (j in 0..halfSteps) {
            val dx = upX * cosK[j] + vpX * sinK[j]; val dy = upY * cosK[j] + vpY * sinK[j]; val dz = upZ * cosK[j] + vpZ * sinK[j]
            if (cam.project(px + dx * rOut, py + dy * rOut, pz + dz * rOut, pt) <= 0) return false
            next[i++] = pt[0] - x0; next[i++] = pt[1] - y0
        }
        for (j in halfSteps downTo 0) {
            val dx = upX * cosK[j] + vpX * sinK[j]; val dy = upY * cosK[j] + vpY * sinK[j]; val dz = upZ * cosK[j] + vpZ * sinK[j]
            if (cam.project(px + dx * rIn, py + dy * rIn, pz + dz * rIn, pt) <= 0) return false
            next[i++] = pt[0] - x0; next[i++] = pt[1] - y0
        }
        if (shape.kept.changed()) {
            val xy = shape.kept.xy
            shape.path.reset()
            shape.path.moveTo(xy[0], xy[1])
            var k = 2
            while (k < xy.size) { shape.path.lineTo(xy[k], xy[k + 1]); k += 2 }
            shape.path.close()
        }
        c.save(); c.translate(x0, y0)
        c.drawPath(shape.path, pFill)
        c.restore()
        return true
    }

    private fun ringPoint(px: Double, py: Double, pz: Double, upX: Double, upY: Double, upZ: Double, vpX: Double, vpY: Double, vpZ: Double,
                          j: Int, r: Double, cam: SpaceCamera): Vec3 {
        val dx = upX * cosK[j] + vpX * sinK[j]; val dy = upY * cosK[j] + vpY * sinK[j]; val dz = upZ * cosK[j] + vpZ * sinK[j]
        return Vec3(px + dx * r - cam.eyeX, py + dy * r - cam.eyeY, pz + dz * r - cam.eyeZ)
    }

    /**
     * A body's disc at ([x], [y]) with the radius [r] px, lit from the Sun as the camera sees it ([world] light-years, the Sun at the origin):
     * the dark side, then the lit part, a half circle on the Sun's side and a half ellipse for the terminator whose half width is
     * |cos(phase)|·r, as the Moon is drawn in the Sky view. Opaque, so that it hides what is behind it. [id] is the body's, for the shape
     * kept between frames.
     */
    fun drawDisc(c: Canvas, cam: SpaceCamera, id: String, x: Float, y: Float, r: Float, world: Vec3, color: Int, alpha: Float) {
        if (alpha < 0.02f) return
        val wl = world.length
        // towards the Sun, and towards the camera
        val sx = -world.x / wl; val sy = -world.y / wl; val sz = -world.z / wl
        val ex = cam.eyeX - world.x; val ey = cam.eyeY - world.y; val ez = cam.eyeZ - world.z
        val el = sqrtOf(ex, ey, ez)
        val cosE = (-(sx * ex + sy * ey + sz * ez) / el).toFloat()      // as the Sky view's cos(elongation): 1 new, −1 full
        val ang = atan2(-(sx * cam.uX + sy * cam.uY + sz * cam.uZ), sx * cam.rX + sy * cam.rY + sz * cam.rZ)
        pFill.color = withAlpha(dark(color), alpha)
        c.drawCircle(x, y, r, pFill)
        // the lit part, kept while its radius and terminator stay (KeptShape); its turn in steps of 0.1°, so that it is not drawn anew
        // in every frame of a time-lapse for a change nobody sees
        val shape = discShapes.getOrPut(id) { Shape(4) }
        val hw = max(abs(cosE) * r, 0.01f)
        val next = shape.kept.next
        next[0] = r; next[1] = hw; next[2] = if (cosE > 0) 1000f else -1000f; next[3] = 0f
        if (shape.kept.changed()) {
            shape.path.reset()
            rect.set(-r, -r, r, r)
            shape.path.arcTo(rect, -90f, 180f, true)
            rect.set(-hw, -r, hw, r)
            shape.path.arcTo(rect, 90f, if (cosE > 0) -180f else 180f, false)
            shape.path.close()
        }
        c.save(); c.translate(x, y); c.rotate(Math.round(Math.toDegrees(ang) * 10) / 10f)
        pFill.color = withAlpha(color, alpha)
        c.drawPath(shape.path, pFill)
        c.restore()
    }

    /** A moon too small for its disc: a dot. */
    fun drawDot(c: Canvas, x: Float, y: Float, rDp: Float, color: Int, alpha: Float) {
        pFill.color = withAlpha(color, alpha)
        c.drawCircle(x, y, rDp * dp, pFill)
    }

    private fun sqrtOf(x: Double, y: Double, z: Double) = kotlin.math.sqrt(x * x + y * y + z * z)

    /** The night side: the colour a fifth of the way from the background. */
    private fun dark(color: Int): Int {
        fun mix(shift: Int, bg: Int) = (((color shr shift) and 0xFF) * 0.2 + bg * 0.8).toInt() shl shift
        return 0xFF000000.toInt() or mix(16, 0x05) or mix(8, 0x08) or mix(0, 0x16)
    }

    private fun withAlpha(color: Int, a: Float) = (color and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
}
