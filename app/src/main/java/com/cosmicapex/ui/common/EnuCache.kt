package com.cosmicapex.ui.common

import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Vec3

/**
 * The local (east-north-up) copy of a fixed list of equatorial directions (the ecliptic, the galactic plane, a planet's orbit as seen from Earth).
 * The sky turns by 0.004° a second, so a copy that is up to [QUANTUM_MS] old is off by less than a hundredth of a degree, far less than a pixel:
 * the list is converted again only when that time has passed, when the place has changed or when the clock has been set to another time,
 * not on every frame. (The Sun, the Moon and the planets themselves are not cached: they are converted exactly, every frame.)
 */
class EnuCache(private val source: List<Vec3>) {
    private var key = Long.MIN_VALUE
    private var lat = Double.NaN
    private var lon = Double.NaN
    private var enu: List<Vec3> = emptyList()

    fun get(ctx: Ctx): List<Vec3> {
        val k = ctx.epochMillis.floorDiv(QUANTUM_MS)
        if (k != key || ctx.latDeg != lat || ctx.lonDeg != lon) {
            enu = source.map(ctx.frame::toEnu)
            key = k; lat = ctx.latDeg; lon = ctx.lonDeg
        }
        return enu
    }

    companion object {
        const val QUANTUM_MS = 2_000L
    }
}
