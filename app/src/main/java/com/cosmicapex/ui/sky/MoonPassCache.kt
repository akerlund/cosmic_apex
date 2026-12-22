package com.cosmicapex.ui.sky

import java.time.ZoneId

/**
 * The Moon's pass that the sky draws ([DayPath.moonPass]), kept from frame to frame and built again only when it no longer holds (the next
 * rise or set, the hour where the Moon stays up or down, or a jump back in time), or when the observer or the time zone changes. The place
 * is compared exactly, as the pass is computed for it: a key rounded to 0.1° kept the pass of a place up to 0.1° away (11 km north or
 * south), and near the polar circles that can be a pass with a rise and a set where the new place has neither (review finding R14-B). A
 * new place comes only with a location fix, so the exact key costs at most a build per fix.
 */
class MoonPassCache(private val build: (Long, Double, Double, ZoneId) -> DayPath.MoonPass = DayPath::moonPass) {
    private var pass: DayPath.MoonPass? = null
    private var latDeg = Double.NaN
    private var lonDeg = Double.NaN

    fun at(epochMillis: Long, latDeg: Double, lonDeg: Double, zone: ZoneId): DayPath.MoonPass {
        val kept = pass
        if (kept != null && kept.span.zone == zone && latDeg == this.latDeg && lonDeg == this.lonDeg && kept.holds(epochMillis)) return kept
        return build(epochMillis, latDeg, lonDeg, zone).also { pass = it; this.latDeg = latDeg; this.lonDeg = lonDeg }
    }
}
