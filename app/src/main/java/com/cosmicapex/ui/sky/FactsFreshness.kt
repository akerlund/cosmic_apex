package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Ctx
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** When the facts of an info box were built: the real time (a monotonic clock), the simulated time and its local date and zone, and the observer. */
class FactsStamp(val realMs: Long, val simMs: Long, val latDeg: Double, val lonDeg: Double, val zone: ZoneId, val epochDay: Long)

/**
 * Whether facts built earlier can still be shown. Building them is not free (the Sun's card searches the whole day for rise and set), so
 * they are kept for a while, but not past anything that makes them wrong:
 * - [MAX_REAL_AGE_MS] of real time, as before. That is all it takes in real time.
 * - [MAX_SIM_DRIFT_MS] of simulated time. In a time-lapse 500 ms can be days (3.5 at one week a second), and a jump back to now is a jump of any size.
 *   10 s is under the 24 s that the Sun's altitude needs to change by the 0.1° that the card shows, and in real time it is never reached
 *   inside the real age limit, so real time and a paused clock cost what they did. At 1 min a second the facts are rebuilt about six
 *   times a second, and from about 10 min a second on, once per frame.
 * - A different observer, because everything on the card depends on the place.
 * - A different local date or time zone. The Sun's rise, set and highest point belong to a local calendar day, so a few seconds across midnight
 *   (or a change of zone) make them another day's although the drift is small.
 */
object FactsFreshness {
    const val MAX_REAL_AGE_MS = 500L
    const val MAX_SIM_DRIFT_MS = 10_000L

    fun isFresh(built: FactsStamp?, ctx: Ctx, nowRealMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (built == null) return false
        val age = nowRealMs - built.realMs
        if (age < 0 || age > MAX_REAL_AGE_MS) return false
        if (abs(ctx.epochMillis - built.simMs) > MAX_SIM_DRIFT_MS) return false
        if (ctx.latDeg != built.latDeg || ctx.lonDeg != built.lonDeg) return false
        return zone == built.zone && epochDay(ctx.epochMillis, zone) == built.epochDay
    }

    private fun epochDay(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()

    fun stamp(ctx: Ctx, nowRealMs: Long, zone: ZoneId = ZoneId.systemDefault()) =
        FactsStamp(nowRealMs, ctx.epochMillis, ctx.latDeg, ctx.lonDeg, zone, epochDay(ctx.epochMillis, zone))
}
