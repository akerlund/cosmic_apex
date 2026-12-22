package com.cosmicapex.sensors

import com.cosmicapex.astro.DEG
import com.cosmicapex.astro.Vec3
import kotlin.math.cos
import kotlin.math.sin

/** The maths behind [OrientationProvider], without Android dependencies so that it can be unit tested on the JVM. */
internal object PoseMath {

    /**
     * Rotates a vector from magnetic to geographic ENU (x east, y north, z up).
     * Declination > 0 means magnetic north lies east of geographic north,
     * so a direction with magnetic azimuth α has geographic azimuth α + declination.
     */
    fun toTrueNorth(v: Vec3, declinationDeg: Double): Vec3 {
        val d = declinationDeg * DEG
        return Vec3(v.x * cos(d) + v.y * sin(d), -v.x * sin(d) + v.y * cos(d), v.z)
    }

    /**
     * From the row-major 3×3 rotation matrix R (device → world, as SensorManager.getRotationMatrixFromVector gives it)
     * we take the screen's up direction and the viewing direction (−z, out through the back), both in magnetic ENU. Returns (up, forward).
     *
     * The sensor axes are fixed to the phone's natural orientation (x right, y up, z out of the screen) and do not follow the display. When the
     * display is turned by [displayRotation] quarter turns (`Display.getRotation()`, which is the way the drawing is turned: 1 means the
     * phone has been turned counter-clockwise), screen up is another device axis:
     * 0 → +y, 1 → +x, 2 → −y, 3 → −x. The viewing direction is the same for all four.
     */
    fun upAndForward(r: FloatArray, displayRotation: Int = 0): Pair<Vec3, Vec3> {
        val x = Vec3(r[0].toDouble(), r[3].toDouble(), r[6].toDouble())
        val y = Vec3(r[1].toDouble(), r[4].toDouble(), r[7].toDouble())
        val back = Vec3(r[2].toDouble(), r[5].toDouble(), r[8].toDouble())
        val up = when (displayRotation and 3) { 1 -> x; 2 -> -y; 3 -> -x; else -> y }
        return up to -back
    }
}
