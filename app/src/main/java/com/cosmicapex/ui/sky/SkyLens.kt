package com.cosmicapex.ui.sky

import com.cosmicapex.astro.DEG
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * How the Sky view lays the sphere of directions onto the flat screen (the side menu's "Projection", saved by its name in lower case).
 * All four are azimuthal: a direction θ from the crosshair lands at the distance `focal · radius(θ)` from it, in the same direction as on the
 * sky, so what is up, down and sideways from the crosshair stays so, and only how far out a direction lands differs.
 *
 * - [RECTILINEAR] (gnomonic), `tan θ`: a camera lens. Great circles are straight lines, and the edges are stretched, by 1/cos²θ along
 *   the radius. It cannot show 90° or more from the crosshair.
 * - [STEREOGRAPHIC], `2 tan(θ/2)`: conformal, so a constellation has its true shape anywhere, and circles stay circles. The edges are
 *   stretched less, by 1/cos²(θ/2).
 * - [FISHEYE] (equidistant), `θ`: every degree from the crosshair is as long; the edges are squeezed sideways.
 * - [EQUAL_AREA] (Lambert's azimuthal equal-area), `2 sin(θ/2)`: every part of the sky has its true area, so the stars are as dense on the
 *   screen as on the sky; the edges are squeezed the most.
 *
 * Near the crosshair all four are the same (`radius(θ) ≈ θ`), so a narrow view looks alike in each. Pure Kotlin, unit tested.
 */
enum class SkyLens(val label: String, val help: String) {
    RECTILINEAR("Rectilinear", "Straight lines stay straight, as through a camera; the edges are stretched."),
    STEREOGRAPHIC("Stereographic", "Shapes are true everywhere, and the edges are stretched less."),
    FISHEYE("Fisheye", "Every degree is as long, so the edges are squeezed instead of stretched."),
    EQUAL_AREA("Equal area", "Every part of the sky has its true area; the edges are squeezed the most.");

    /** How far from the crosshair a direction [theta] radians from it lands, in focal lengths. */
    fun radius(theta: Double): Double = when (this) {
        RECTILINEAR -> tan(theta)
        STEREOGRAPHIC -> 2 * tan(theta / 2)
        FISHEYE -> theta
        EQUAL_AREA -> 2 * sin(theta / 2)
    }

    /** The other way: how far from the crosshair, in radians, the direction is that lands [r] focal lengths from it. */
    fun angle(r: Double): Double = when (this) {
        RECTILINEAR -> atan(r)
        STEREOGRAPHIC -> 2 * atan(r / 2)
        FISHEYE -> r
        EQUAL_AREA -> 2 * asin((r / 2).coerceAtMost(1.0))
    }

    /** The focal length in pixels for which [fovDeg] spans the screen's shorter side ([shortSidePx]) through the crosshair. */
    fun focal(shortSidePx: Int, fovDeg: Double): Double = (shortSidePx / 2.0) / radius(fovDeg * DEG / 2)

    /**
     * The factor that takes a direction to the screen: it lands at `(cx + s·x, cy − s·y)` for its components ([x] along the camera's right,
     * [y] up and [z] forward; any length, the result does not depend on it). For [RECTILINEAR] that is `focal / z`, the perspective divide.
     * Right behind the camera, where the other lenses have no single place, the factor is made large but finite.
     */
    fun scale(x: Double, y: Double, z: Double, focal: Double): Double = when (this) {
        RECTILINEAR -> focal / z
        STEREOGRAPHIC -> 2 * focal / maxOf(sqrt(x * x + y * y + z * z) + z, TINY)
        FISHEYE -> {
            val rho = hypot(x, y)
            if (rho < TINY * maxOf(1.0, z)) focal / maxOf(z, TINY) else focal * atan2(rho, z) / rho
        }
        EQUAL_AREA -> {
            val n = sqrt(x * x + y * y + z * z)
            focal * sqrt(2 / maxOf(n * (n + z), TINY))
        }
    }

    /**
     * Pixels per radian across the direction from the crosshair, at [theta] from it, `focal · radius(θ) / sin θ`: what the angular radius
     * of a small disc there is multiplied by. It is [focal] at the crosshair for every lens.
     */
    fun pxPerRad(theta: Double, focal: Double): Double = if (theta < 1e-9) focal else focal * radius(theta) / sin(theta)

    /** How many degrees from the crosshair the farthest screen corner is, [cornerPx] from it, with this [focal] length. */
    fun cornerDeg(cornerPx: Double, focal: Double): Double = angle(cornerPx / focal) / DEG

    /**
     * The widest zoom (degrees across the shorter side) for a screen whose farthest corner is [cornerPx] from the crosshair: [MAX_FOV_DEG],
     * or less, so that no corner is more than [MAX_CORNER_DEG] from the crosshair. Beyond that the lenses other than [RECTILINEAR] come
     * near the point right behind the camera, where the picture tears; the rectilinear one is held by its own near plane.
     */
    fun maxFovDeg(shortSidePx: Int, cornerPx: Double): Double {
        if (this == RECTILINEAR) return MAX_FOV_DEG
        val r = (shortSidePx / 2.0) * radius(MAX_CORNER_DEG * DEG) / cornerPx
        return min(MAX_FOV_DEG, 2 * angle(r) / DEG)
    }

    /**
     * For the lenses other than [RECTILINEAR]: the cosine of the angle from the crosshair beyond which nothing is drawn, 5° past the
     * farthest corner ([cornerPx] from the crosshair) and never past 179°. Everything on the screen is inside it.
     */
    fun capCos(cornerPx: Double, focal: Double): Double = cos(min(cornerDeg(cornerPx, focal) + CAP_MARGIN_DEG, 179.0) * DEG)

    companion object {
        /** The lens until another is chosen. */
        val DEFAULT = RECTILINEAR

        const val MIN_FOV_DEG = 15.0
        const val MAX_FOV_DEG = 140.0

        /** No screen corner is farther than this from the crosshair (see [maxFovDeg]). */
        const val MAX_CORNER_DEG = 140.0

        /** How far past the farthest corner a lens other than [RECTILINEAR] still draws (see [capCos]). */
        const val CAP_MARGIN_DEG = 5.0

        private const val TINY = 1e-9

        fun parse(s: String?): SkyLens = entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: DEFAULT
    }
}
