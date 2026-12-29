package com.cosmicapex.notify

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.DEG
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.LocalFrame
import com.cosmicapex.ui.common.Format
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.tan

/** Where the Great Attractor notification wants the marker: the owner's choice in Settings. */
enum class GaWhere(val key: String, val label: String) {
    AUTOMATIC("automatic", "Automatic"),
    BELOW("below", "Under your feet"),
    ABOVE("above", "Over your head"),
    HORIZON("horizon", "In front of you");

    companion object {
        fun parse(key: String?): GaWhere = entries.firstOrNull { it.key == key } ?: AUTOMATIC
    }
}

/** How often the Great Attractor's notification comes: every day, or on the first day of each week (from Monday) that has one. */
enum class GaEvery(val key: String, val label: String) {
    DAY("day", "Every day"),
    WEEK("week", "Once a week");

    companion object {
        fun parse(key: String?): GaEvery = entries.firstOrNull { it.key == key } ?: DAY
    }
}

/** The four moments of the Great Attractor's day: lowest and highest (on the meridian), rise and set (on the geometric horizon). */
enum class GaMoment { LOWEST, HIGHEST, RISE, SET }

/**
 * The Great Attractor's marker (the Norma Cluster, [Landmarks.normaDir]) on the local sky, for the notifications. The sky is the Sky
 * view's own: J2000 directions turned by the mean sidereal time ([Astro.localSiderealTime], linear in time), so the moments below are
 * found exactly from it, and the marker is where the Sky view draws it at that moment. Pure Kotlin.
 */
object GaSky {
    private val raDec = Astro.toRaDec(Landmarks.normaDir)
    val raDeg: Double = raDec.first
    val decDeg: Double = raDec.second

    /** The latitude below which (in size) the marker rises and sets: 90° less the size of its declination, 29.13309°. */
    val horizonLatDeg: Double = 90.0 - abs(decDeg)

    // Astro.localSiderealTime: 280.46061837° + 360.98564736629° per day from J2000.0, plus the longitude
    private const val GMST0_DEG = 280.46061837
    private const val GMST_RATE_DEG_PER_DAY = 360.98564736629
    private const val J2000_EPOCH_MS = 946_728_000_000L     // 2000-01-01 12:00 UTC, JD 2451545.0
    private const val DAY_MS = 86_400_000.0

    /** The hour angle of the marker at the rise and set, degrees (rise at −H₀, set at +H₀), or null where it never crosses the horizon. */
    fun horizonHourAngleDeg(latDeg: Double): Double? {
        val c = -tan(latDeg * DEG) * tan(decDeg * DEG)
        return if (c > -1.0 && c < 1.0) acos(c) / DEG else null
    }

    /** The hour angle that [moment] is at, degrees, or null when it does not happen at [latDeg]. */
    fun hourAngleDeg(moment: GaMoment, latDeg: Double): Double? = when (moment) {
        GaMoment.LOWEST -> 180.0
        GaMoment.HIGHEST -> 0.0
        GaMoment.RISE -> horizonHourAngleDeg(latDeg)?.let { 360.0 - it }
        GaMoment.SET -> horizonHourAngleDeg(latDeg)
    }

    /** Every moment in [fromMs, toMs) when the marker is at [moment], in order (none where it does not happen). */
    fun times(moment: GaMoment, fromMs: Long, toMs: Long, latDeg: Double, lonDeg: Double): List<Long> {
        val h = hourAngleDeg(moment, latDeg) ?: return emptyList()
        // the sidereal time is the hour angle plus the right ascension: GMST0 + rate · d + lon = h + ra + 360 k
        val base = h + raDeg - GMST0_DEG - lonDeg
        fun dayOf(ms: Long) = (ms - J2000_EPOCH_MS) / DAY_MS
        val kFrom = ceil((dayOf(fromMs) * GMST_RATE_DEG_PER_DAY - base) / 360.0).toLong() - 1
        val kTo = floor((dayOf(toMs) * GMST_RATE_DEG_PER_DAY - base) / 360.0).toLong() + 1
        val out = ArrayList<Long>()
        for (k in kFrom..kTo) {
            val t = J2000_EPOCH_MS + Math.round((base + 360.0 * k) / GMST_RATE_DEG_PER_DAY * DAY_MS)
            if (t >= fromMs && t < toMs) out += t
        }
        return out
    }

    /** The marker's (azimuth, altitude) in degrees at [epochMillis], as the Sky view draws it. */
    fun altAz(epochMillis: Long, latDeg: Double, lonDeg: Double): Pair<Double, Double> =
        Astro.toAltAz(LocalFrame(epochMillis, latDeg, lonDeg).toEnu(Landmarks.normaDir))

    /** The lowest and highest altitudes at [latDeg], degrees: on the meridian, below and above the pole. */
    fun lowestAltDeg(latDeg: Double) = abs(latDeg + decDeg) - 90.0
    fun highestAltDeg(latDeg: Double) = 90.0 - abs(latDeg - decDeg)

    /** What [where] comes to at [latDeg]: Automatic, or In front of you where the marker never meets the horizon, picks one of the others. */
    fun resolve(where: GaWhere, latDeg: Double): GaWhere = when {
        where == GaWhere.AUTOMATIC || (where == GaWhere.HORIZON && horizonHourAngleDeg(latDeg) == null) -> when {
            horizonHourAngleDeg(latDeg) != null -> GaWhere.HORIZON
            latDeg >= 0 -> GaWhere.BELOW
            else -> GaWhere.ABOVE
        }
        else -> where
    }

    /** The moment the notification is for, and the one it falls back to when that one is in the quiet hours, for [resolved]. */
    fun momentsFor(resolved: GaWhere): Pair<GaMoment, GaMoment> = when (resolved) {
        GaWhere.ABOVE -> GaMoment.HIGHEST to GaMoment.LOWEST
        GaWhere.HORIZON -> GaMoment.RISE to GaMoment.SET
        else -> GaMoment.LOWEST to GaMoment.HIGHEST
    }

    /**
     * What [where] means at the last saved place [latDeg], [lonDeg], for the line under the choice in Settings: how near it comes and
     * what happens when that falls in the quiet hours. Where In front of you cannot be had, it says that Automatic is used instead.
     */
    fun describe(where: GaWhere, latDeg: Double, lonDeg: Double): String {
        val resolved = resolve(where, latDeg)
        val what = when (resolved) {
            GaWhere.ABOVE -> {
                val high = highestAltDeg(latDeg)
                "At its highest it is ${Format.num(90.0 - high, 1)}° from straight up here. If that falls in quiet hours, you are told " +
                    "at its lowest point that day."
            }
            GaWhere.HORIZON -> {
                val rise = times(GaMoment.RISE, 0L, 2 * DAY_MS.toLong(), latDeg, lonDeg).first()
                val az = altAz(rise, latDeg, lonDeg).first
                "It rises ${Words.where(az)} here. If that falls in quiet hours, you are told when it sets that day."
            }
            else -> {
                val low = lowestAltDeg(latDeg)
                "At its lowest it is ${Format.num(90.0 + low, 1)}° from straight down here. If that falls in quiet hours, you are told " +
                    "at its highest point that day" + (if (highestAltDeg(latDeg) < 0) ", even if it is still below the horizon." else ".")
            }
        }
        return when {
            where == GaWhere.HORIZON && resolved != GaWhere.HORIZON -> "It never reaches the horizon here, so Automatic is used. $what"
            where == GaWhere.AUTOMATIC -> "Here that is ${resolved.label.lowercase()}. $what"
            else -> what
        }
    }
}
