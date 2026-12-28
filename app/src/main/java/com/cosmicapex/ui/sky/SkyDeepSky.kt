package com.cosmicapex.ui.sky

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Andromeda
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.DEG
import com.cosmicapex.astro.Galaxy
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.cmb.CmbChoice
import com.cosmicapex.ui.cmb.CmbLayer
import com.cosmicapex.ui.cmb.CmbMesh
import com.cosmicapex.ui.cmb.CmbVisibility
import com.cosmicapex.ui.common.Colors
import com.cosmicapex.ui.common.EnuCache
import com.cosmicapex.ui.common.Format
import com.cosmicapex.ui.labels.HitTargets
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * The far background of the Sky view: the cosmic microwave background map (when chosen), the schematic Milky Way band along the galactic
 * plane, the Andromeda Galaxy at its true angular size next to a full Moon, and the galactic centre. Each gradient is made once as a unit
 * circle that is scaled and tinted per blob, so nothing is allocated per frame. The Andromeda Galaxy and the galactic centre are candidates
 * for the info box at the crosshair ([SkyAim.considerAim]).
 */
class SkyDeepSky(
    private val proj: SkyProjection, private val paints: SkyPaints, private val dp: Float, private val labels: SkyLabels, private val aim: SkyAim,
    private val hits: HitTargets,
) {
    private val sgra = Landmarks.byId.getValue("sgra")     // the galactic centre's box is its landmark's, which has no marker of its own

    // The Milky Way: a single unit gradient that is scaled and coloured per blob, so nothing is allocated per frame
    private val mwShader = RadialGradient(
        0f, 0f, 1f, intArrayOf(0xFFFFFFFF.toInt(), 0x5AFFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
    )
    private val pMw = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = mwShader }
    private val mwCool = 0xFFA8BEFF.toInt()
    private val mwWarm = 0xFFFFE0B0.toInt()
    private val mwFilters = Array(5) { PorterDuffColorFilter(Colors.mix(mwCool, mwWarm, it / 4f), PorterDuff.Mode.SRC_IN) }
    // Andromeda is tinted cool (disc) or warm (core)
    private val galCool = paints.tint(0xFFBFD2FF.toInt())
    private val galWarm = paints.tint(0xFFFFE2B0.toInt())
    private var m31Label: FloatArray? = null  // (x, y, radius) of the label, set when the galaxy is drawn

    private val gcFilter = PorterDuffColorFilter(0xFFFFD27A.toInt(), PorterDuff.Mode.SRC_IN)


    private val cmbRot = DoubleArray(9)
    private val equatorialAxes = arrayOf(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), Vec3(0.0, 0.0, 1.0))

    /** The cosmic microwave background behind everything (off unless the user chose it): a direction in the sky is a direction in the map. */
    fun drawCmb(c: Canvas, frame: LocalFrame, layer: CmbLayer?, choice: CmbChoice) {
        layer ?: return
        val a = CmbVisibility.alpha(choice, false, 0.0)
        if (a <= 0f || !layer.ready) return
        for (k in 0..2) {
            val e = frame.toEnu(equatorialAxes[k])
            cmbRot[k] = e dot proj.right; cmbRot[3 + k] = e dot proj.up; cmbRot[6 + k] = e dot proj.forward
        }
        val front = if (proj.lens == SkyLens.RECTILINEAR) CmbMesh.FRONT else proj.zNear
        layer.draw(c, a * CmbLayer.OPACITY, cmbRot, proj.cx, proj.cy, proj.focal, 3f * max(proj.width, proj.height), proj.lens, front)
    }

    /**
     * Schematic band along the galactic plane (b = 0°): soft blobs every three degrees, two layers (wide and narrow),
     * brightest towards the centre, cooler colour away from it. The position of the band is exact, the brightness itself is constructed.
     */
    fun drawMilkyWay(c: Canvas, ctx: Ctx) {
        val enus = galacticEnu.get(ctx)
        val maxR = max(proj.width, proj.height) * 1.5f
        for (layer in 0..1) {
            val halfRad = (if (layer == 0) 17.0 else 7.0) * DEG
            val base = if (layer == 0) 0.08 else 0.13
            for (i in 0 until enus.size - 1) {  // the last point (360°) is the same as the first
                val e = enus[i]
                val p = proj.project(e) ?: continue
                val rad = min((proj.pxPerRad(e) * tan(halfRad)).toFloat(), maxR)
                if (p[0] < -rad || p[0] > proj.width + rad || p[1] < -rad || p[1] > proj.height + rad) continue
                val inten = Galaxy.bandIntensity(i * 3.0)
                pMw.alpha = (255 * base * inten * (if (e.z < 0) 0.45 else 1.0)).toInt().coerceIn(0, 255)
                pMw.colorFilter = mwFilters[((inten - 0.3) / 0.7 * 4).roundToInt().coerceIn(0, 4)]
                c.save(); c.translate(p[0], p[1]); c.scale(rad, rad)
                c.drawCircle(0f, 0f, 1f, pMw)
                c.restore()
            }
        }
    }

    /**
     * The Andromeda Galaxy as it looks in a long exposure: an elongated ellipse with a bright core, the size and tilt of RC3's D25 ellipse
     * (3.2° × 1.0°, about six full Moons long). The gradient, the core and the smallest size on screen are drawing choices, not catalogue
     * values. Size and tilt follow the sky and scale with the zoom. The direction of the major axis is projected
     * from two points so that the ellipse is rotated correctly in the image. The Moon is drawn alongside for comparison when it becomes visible.
     */
    fun drawAndromeda(c: Canvas, frame: LocalFrame) {
        val centre = frame.toEnu(Andromeda.dir)
        val pc = proj.project(centre) ?: return
        if (proj.onScreen(pc)) { aim.considerAim(AimFacts.ANDROMEDA, pc, proj.cx, proj.cy); hits.addPassivePoint(pc[0], pc[1]) }
        val axis = Andromeda.axisDir(Andromeda.POSITION_ANGLE_DEG)
        val end = frame.toEnu((Andromeda.dir + axis * tan(Andromeda.MAJOR_DEG / 2 * DEG)).normalized())
        val pe = proj.project(end) ?: return
        val dx = pe[0] - pc[0]
        val dy = pe[1] - pc[1]
        val la = max(hypot(dx, dy), 3 * dp)               // half major axis in pixels
        val lb = max(la * (Andromeda.MINOR_DEG / Andromeda.MAJOR_DEG).toFloat(), 1.2f * dp)
        val angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
        val dim = if (centre.z < 0) 0.45f else 1f

        if (pc[0] > -la && pc[0] < proj.width + la && pc[1] > -la && pc[1] < proj.height + la) {
            fun stamp(sx: Float, sy: Float, alpha: Int, warm: Boolean) {
                paints.galaxy.alpha = (alpha * dim).toInt().coerceIn(0, 255)
                paints.galaxy.colorFilter = if (warm) galWarm else galCool
                c.save(); c.translate(pc[0], pc[1]); c.rotate(angle); c.scale(sx, sy)
                c.drawCircle(0f, 0f, 1f, paints.galaxy)
                c.restore()
            }
            stamp(la * 1.05f, lb * 1.05f, 140, false)   // faint outer disc
            stamp(la * 0.75f, lb * 0.75f, 170, false)   // disc
            stamp(la * 0.28f, lb * 0.45f, 210, true)    // inner bulge
            val core = max(2 * dp, lb * 0.30f)
            stamp(core, core, 255, true)                // core
        }

        // The full Moon for comparison, at the south-western end of the major axis
        val moonDir = (Andromeda.dir - axis * tan((Andromeda.MAJOR_DEG / 2 + 0.55) * DEG)).normalized()
        val moonEnu = frame.toEnu(moonDir)
        val pm = proj.project(moonEnu)
        if (pm != null) {
            val mr = (proj.pxPerRad(moonEnu) * tan(Andromeda.MOON_DEG / 2 * DEG)).toFloat()
            if (mr >= 2 * dp) {
                paints.line.color = (0xFFE8ECFF.toInt() and 0x00FFFFFF) or ((140 * dim).toInt() shl 24)
                paints.line.strokeWidth = 1 * dp; paints.line.pathEffect = paints.dash
                c.drawCircle(pm[0], pm[1], mr, paints.line); paints.line.pathEffect = null
                if (mr >= 6 * dp) {
                    paints.text.textAlign = Paint.Align.CENTER; paints.text.textSize = 10 * dp; paints.text.isFakeBoldText = false
                    paints.text.color = (0xFFE8ECFF.toInt() and 0x00FFFFFF) or ((170 * dim).toInt() shl 24)
                    c.drawText("Moon (0.5°)", pm[0], pm[1] + mr + 12 * dp, paints.text)
                }
            }
        }
        m31Label = floatArrayOf(pc[0], pc[1], max(6 * dp, lb * 1.1f))
    }

    /** The galactic centre (Sgr A*): warm glow, four rays and a label with the distance. */
    fun drawGalacticCentre(c: Canvas, ctx: Ctx, selected: String?) {
        val e = ctx.frame.toEnu(Galaxy.sgrADir)
        val p = proj.projectOnScreen(e) ?: return
        aim.considerAim(sgra, p, proj.cx, proj.cy)
        hits.addPassivePoint(p[0], p[1])        // the glow opens nothing; its label opens the card
        val dim = if (e.z < 0) 0.5f else 1f
        val glow = 26 * dp
        c.save(); c.translate(p[0], p[1]); c.scale(glow, glow)
        pMw.colorFilter = gcFilter; pMw.alpha = (200 * dim).toInt()
        c.drawCircle(0f, 0f, 1f, pMw)
        c.restore()
        paints.fill.shader = null
        paints.fill.color = ((255 * dim).toInt() shl 24) or 0xFFF0C8
        c.drawCircle(p[0], p[1], 3.5f * dp, paints.fill)
        paints.line.color = ((200 * dim).toInt() shl 24) or 0xFFD27A; paints.line.strokeWidth = 1.2f * dp; paints.line.pathEffect = null
        val a = 12 * dp
        c.drawLine(p[0] - a, p[1], p[0] + a, p[1], paints.line)
        c.drawLine(p[0], p[1] - a, p[0], p[1] + a, paints.line)
        val ly = (Galaxy.centreDistanceLy / 100).roundToInt() * 100.0
        labels.queue(
            p, 5 * dp, "sgra", "Galactic centre · Sgr A*",
            "black hole · ≈ ${Format.num(ly, 0)} ly",
            0xFFFFD27A.toInt(), selected == "sgra", true,
        )
    }

    /** The Milky Way's plane as local directions, cached. The Sky view draws its line from the same list. */
    val galacticEnu = EnuCache((0..360 step 3).map { Astro.fromGalactic(it.toDouble(), 0.0) })

    fun clearM31Label() { m31Label = null }

    /** The label of the Andromeda Galaxy, queued only when its landmark is not shown (the landmark has its own). */
    fun queueM31Label(landmarkShown: Boolean) {
        if (landmarkShown) return
        val m = m31Label ?: return
        val p = floatArrayOf(m[0], m[1])
        if (proj.onScreen(p)) labels.queue(
            p, m[2], "m31", "Andromeda Galaxy · M31",
            "${Format.num(Andromeda.DISTANCE_MLY, 1)} million ly · ≈ 6 Moons wide",
            0xFFBFD2FF.toInt(), false, false,
        )
    }
}
