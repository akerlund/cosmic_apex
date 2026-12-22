package com.cosmicapex.ui.sky

import kotlin.math.abs
import kotlin.math.exp

/** The limits of the manual camera's altitude: dragging stops here, and so does "Aim there", so that both reach the same places. */
object CameraLimits {
    const val MAX_ALT_DEG = 89.0

    fun clampAlt(altDeg: Double) = altDeg.coerceIn(-MAX_ALT_DEG, MAX_ALT_DEG)

    /** [azDeg] in 0 until 360, whatever it was before (including negative). */
    fun wrapAz(azDeg: Double): Double { val a = azDeg % 360.0; return if (a < 0) a + 360.0 else a }
}

/**
 * A smooth turn of the manual camera towards a direction ("Aim there"). It eases out exponentially, takes the short way round in azimuth,
 * and ends exactly on the target. It is cancelled by anything else that takes control of the camera: a finger, or the sensors.
 * No Android types, so it is unit tested.
 */
class AimTurn {
    var active = false; private set
    private var az = 0.0
    private var alt = 0.0

    /** The camera's new direction after [step]. */
    var camAz = 0.0; private set
    var camAlt = 0.0; private set

    fun start(azDeg: Double, altDeg: Double) { az = CameraLimits.wrapAz(azDeg); alt = CameraLimits.clampAlt(altDeg); active = true }

    fun cancel() { active = false }

    /** Moves the camera ([fromAz], [fromAlt]) a step of [dtSec] towards the target. Does nothing, and returns false, if no turn is active. */
    fun step(fromAz: Double, fromAlt: Double, dtSec: Double): Boolean {
        if (!active) return false
        val dAz = ((az - fromAz) % 360.0 + 540.0) % 360.0 - 180.0   // the shorter way round, also when fromAz is outside 0..360
        val dAlt = alt - fromAlt
        val k = 1 - exp(-dtSec / TIME_CONSTANT_S)
        if (abs(dAz) < ARRIVED_DEG && abs(dAlt) < ARRIVED_DEG) {
            camAz = az; camAlt = alt; active = false
        } else {
            camAz = CameraLimits.wrapAz(fromAz + dAz * k); camAlt = CameraLimits.clampAlt(fromAlt + dAlt * k)
        }
        return true
    }

    private companion object {
        const val TIME_CONSTANT_S = 0.15
        const val ARRIVED_DEG = 0.05
    }
}
