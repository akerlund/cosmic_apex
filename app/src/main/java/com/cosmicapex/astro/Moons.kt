package com.cosmicapex.astro

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The major moons of Mars, Jupiter, Saturn, Uranus and Neptune: where each one is from its planet's centre, in km and equatorial J2000 axes
 * (ICRF), from the elements in [MoonsData]. Those are simple models fitted to JPL Horizons' positions for 2000–2050 by tools/make_moons.py,
 * which describes the model; this is the same arithmetic as the script's `Model.position`, and `MoonsTest` checks it against the script's
 * own positions in `moons_check.csv` to a metre. They are there to be looked at, not to navigate by: within 3° of Horizons over 2000–2050
 * seen from the planet, and less and less in step before 2000. Pure Kotlin; with the caller's [Ellipse], [position] and [orbit] allocate nothing.
 */
internal object Moons {
    val all: List<MoonsData.Elements> = MoonsData.ALL
    private val byId = all.associateBy { it.id }
    private val byPlanet = all.groupBy { it.planet }

    /** The moon with the id [id] ("io"), or null. */
    fun byId(id: String): MoonsData.Elements? = byId[id]

    /** The moons of the planet with the id [planetId] ("jupiter"), from the innermost out, or an empty list. */
    fun of(planetId: String): List<MoonsData.Elements> = byPlanet[planetId] ?: emptyList()

    /** The moon's mean orbital period, days. */
    fun periodDays(m: MoonsData.Elements): Double = 360.0 / abs(m.nDegPerDay)

    private const val J2000 = 2451545.0
    private const val DEG = PI / 180

    /** The obliquity of J2000 (IAU 1976), for the ecliptic's pole in equatorial axes, as the script has it. */
    private val EPS = 84381.448 / 3600 * DEG

    /** Days from J2000 in UTC, as the app's clock counts and the script fitted (no ΔT). */
    fun days(epochMillis: Long): Double = Astro.julianDay(epochMillis) - J2000

    /**
     * Where moon [m] is from its planet's centre at [epochMillis]: km, equatorial J2000, written to [out] from [offset]. [scratch] is the
     * caller's, so that nothing is allocated (one per thread).
     */
    fun position(m: MoonsData.Elements, epochMillis: Long, out: DoubleArray, offset: Int = 0, scratch: Ellipse = Ellipse()) =
        positionAt(m, days(epochMillis), out, offset, scratch)

    /** [position] at [t] days from J2000. */
    fun positionAt(m: MoonsData.Elements, t: Double, out: DoubleArray, offset: Int = 0, scratch: Ellipse = Ellipse()) {
        scratch.set(m, t)
        var lam = m.lambda0Deg + m.nDegPerDay * t
        var j = 0
        while (j + 2 < m.terms.size) {
            val ph = 2 * PI * m.terms[j + 2] * t
            lam += m.terms[j] * sin(ph) + m.terms[j + 1] * cos(ph)
            j += 3
        }
        var mean = (lam * DEG - scratch.varpi + PI) % (2 * PI)
        if (mean < 0) mean += 2 * PI
        scratch.place(kepler(mean - PI, scratch.e), out, offset)
    }

    /**
     * The orbit of [m] as it is at [epochMillis]: [steps] points of the ellipse, evenly in eccentric anomaly, as km from the planet's centre
     * in equatorial J2000 axes, written to [out] (3 · [steps] values). The ellipse turns slowly (its periapsis and node), so it is good for a day.
     */
    fun orbit(m: MoonsData.Elements, epochMillis: Long, steps: Int, out: DoubleArray, scratch: Ellipse = Ellipse()) {
        scratch.set(m, days(epochMillis))
        for (k in 0 until steps) scratch.place(2 * PI * k / steps, out, 3 * k)
    }

    /** Kepler's equation for the eccentric anomaly, by Newton's method from M + e sin M, as the script does. */
    fun kepler(mean: Double, e: Double): Double {
        var ea = mean + e * sin(mean)
        for (i in 0 until 50) {
            val d = (ea - e * sin(ea) - mean) / (1 - e * cos(ea))
            ea -= d
            if (abs(d) < 1e-15) break
        }
        return ea
    }

    /** One moon's ellipse at one time: its shape and its axes in ICRF, so that a point of it is a few multiplications. Reused by [set]. */
    class Ellipse {
        var e = 0.0; private set
        var varpi = 0.0; private set
        private var a = 0.0
        private var b = 0.0
        // the orbit's axes in ICRF: towards periapsis (p*) and 90° on in the direction of motion (q*)
        private var px = 0.0; private var py = 0.0; private var pz = 0.0
        private var qx = 0.0; private var qy = 0.0; private var qz = 0.0
        // the reference plane's pole
        private var poleX = 0.0; private var poleY = 0.0; private var poleZ = 1.0

        fun set(m: MoonsData.Elements, t: Double) {
            val w1 = m.varpiDotDegPerDay * t * DEG
            var k = m.k * cos(w1) - m.h * sin(w1)
            var h = m.k * sin(w1) + m.h * cos(w1)
            m.forced?.let { f ->
                val w2 = f[2] * t * DEG
                k += f[0] * cos(w2) - f[1] * sin(w2)
                h += f[0] * sin(w2) + f[1] * cos(w2)
            }
            e = hypot(k, h); varpi = atan2(h, k)
            a = m.aKm; b = a * sqrt(1 - e * e)
            var s = hypot(m.p, m.q)
            if (s >= 1) s = 1 - 1e-12
            val ci = sqrt(1 - s * s) * (if (m.retrograde) -1 else 1)
            val node = atan2(m.p, m.q) + m.nodeDotDegPerDay * t * DEG
            val w = varpi - node
            val cw = cos(w); val sw = sin(w); val cn = cos(node); val sn = sin(node)
            // in the reference plane: X, Y, Z of the unit vectors along x and y of the orbit's own frame
            val xX = cw * cn - sw * sn * ci; val xY = cw * sn + sw * cn * ci; val xZ = sw * s
            val yX = -sw * cn - cw * sn * ci; val yY = -sw * sn + cw * cn * ci; val yZ = cw * s
            // the reference plane's pole P and its axes: x towards its ascending node on the ICRF equator (z × P), y = P × x
            setPole(m, t)
            val pX = poleX; val pY = poleY; val pZ = poleZ
            val n = hypot(pX, pY)
            val bxX = -pY / n; val bxY = pX / n                       // bx's z is 0
            val byX = -pZ * bxY; val byY = pZ * bxX; val byZ = pX * bxY - pY * bxX
            px = xX * bxX + xY * byX + xZ * pX; py = xX * bxY + xY * byY + xZ * pY; pz = xY * byZ + xZ * pZ
            qx = yX * bxX + yY * byX + yZ * pX; qy = yX * bxY + yY * byY + yZ * pY; qz = yY * byZ + yZ * pZ
        }

        /** The point at eccentric anomaly [ea], written to [out] from [offset]. */
        fun place(ea: Double, out: DoubleArray, offset: Int) {
            val x = a * (cos(ea) - e); val y = b * sin(ea)
            out[offset] = x * px + y * qx; out[offset + 1] = x * py + y * qy; out[offset + 2] = x * pz + y * qz
        }

        private fun setPole(m: MoonsData.Elements, t: Double) {
            when (m.frame) {
                MoonsData.Frame.LAPLACE -> setPoleRaDec(m.poleRaDeg, m.poleDecDeg)
                MoonsData.Frame.ECLIPTIC -> { poleX = 0.0; poleY = -sin(EPS); poleZ = cos(EPS) }
                // Uranus's moons go round the way the planet turns: the IAU north pole (257.311°, −15.175°) turned round (IAU WGCCRE 2015)
                MoonsData.Frame.URANUS -> setPoleRaDec(257.311 - 180.0, 15.175)
                // Neptune's pole moves with N = 357.85° + 52.316° T (IAU WGCCRE 2015); Triton's node follows it
                MoonsData.Frame.NEPTUNE -> {
                    val n = (357.85 + 52.316 * t / 36525.0) * DEG
                    setPoleRaDec(299.36 + 0.70 * sin(n), 43.46 - 0.51 * cos(n))
                }
            }
        }

        private fun setPoleRaDec(raDeg: Double, decDeg: Double) {
            val ra = raDeg * DEG; val dec = decDeg * DEG
            poleX = cos(dec) * cos(ra); poleY = cos(dec) * sin(ra); poleZ = sin(dec)
        }
    }

    /**
     * Saturn's north pole, the plane of its rings: α = 40.589° − 0.036° T, δ = 83.537° − 0.004° T, T in Julian centuries from J2000
     * (IAU WGCCRE 2015, Archinal et al. 2018, as NAIF's pck00011.tpc gives it).
     */
    fun saturnPole(epochMillis: Long): Vec3 {
        val tc = days(epochMillis) / 36525.0
        val ra = (40.589 - 0.036 * tc) * DEG; val dec = (83.537 - 0.004 * tc) * DEG
        return Vec3(cos(dec) * cos(ra), cos(dec) * sin(ra), sin(dec))
    }
}
