package com.cosmicapex.ui.space

import com.cosmicapex.astro.Vec3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A planet's orbit near the camera, where the 144 coarse points of [com.cosmicapex.astro.SpaceScene.orbit] are too far apart: how far
 * apart the dense points drawn there instead may be, and how the dense piece and the coarse points join into one closed line.
 */
internal object OrbitPiece {
    /** The coarse orbit's points in one lap, as [com.cosmicapex.astro.SpaceScene.orbit] gives them. */
    const val COARSE_STEPS = 144

    /** The most a chord between two points may bend away from the orbit on the screen, pixels (at the corners up to half as much again). */
    const val MAX_BEND_PX = 0.3

    /**
     * How far apart two points of an orbit of [radius] may be at [eyeDistance] from the camera (both in the same unit), for the chord
     * between them to bend away from the orbit by at most [MAX_BEND_PX] on the screen, never less than [minStep]. A chord of length ℓ on a
     * circle of radius R lies ℓ²/(8R) inside it, which on the screen is focal·ℓ²/(8R·z), with [focalPx] the camera's focal length and z the
     * depth: the distance is used for z, which is at least two thirds of it anywhere on the screen.
     */
    fun step(radius: Double, eyeDistance: Double, focalPx: Double, minStep: Double): Double =
        max(minStep, sqrt(8 * radius * eyeDistance * MAX_BEND_PX / focalPx))

    /** The chord between two neighbouring coarse points of an orbit of [radius]. */
    fun coarseStep(radius: Double): Double = 2 * radius * sin(PI / COARSE_STEPS)

    /**
     * The dense piece followed by the coarse points it leaves out, round from its end to its start: drawn closed, one line for the whole
     * orbit, without a gap or a stretch drawn twice. [dense] runs the way the planet goes, with the planet at [centre] (its index) and at
     * least one point either side, less than half a lap either way; the coarse points are left out by their angle round the orbit, between
     * those of the dense piece's two ends. [coarse] is one lap with its first point repeated at the end, as
     * [com.cosmicapex.astro.SpaceScene.orbit] gives it, in the way the planet goes.
     */
    fun join(coarse: List<Vec3>, dense: List<Vec3>, centre: Int): List<Vec3> {
        require(centre > 0 && centre + 1 < dense.size) { "the dense piece must reach past the planet both ways" }
        val here = dense[centre]
        val ahead = dense[centre + 1]
        val u = here.normalized()
        val n = (here cross ahead).normalized()
        val w = n cross u
        fun angle(p: Vec3) = atan2(p dot w, p dot u)
        val start = angle(dense.first())                         // behind the planet: below zero
        val end = angle(dense.last())                            // ahead of it: above zero
        val lap = coarse.size - 1
        val kept = ArrayList<Pair<Double, Vec3>>(lap)
        for (i in 0 until lap) {
            val a = angle(coarse[i])
            if (a > start && a < end) continue                   // the dense piece draws this part
            kept += (if (a >= end) a - end else a - end + 2 * PI) to coarse[i]
        }
        kept.sortBy { it.first }
        val out = ArrayList<Vec3>(dense.size + kept.size)
        out.addAll(dense)
        for (k in kept) out += k.second
        return out
    }
}
