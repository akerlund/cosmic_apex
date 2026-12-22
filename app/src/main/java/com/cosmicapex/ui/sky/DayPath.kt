package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Planets
import java.time.Instant
import java.time.ZoneId
import kotlin.math.sin

/** Pure helpers for a body's path across the local sky during one day (no Android). */
object DayPath {
    const val STEP_MS = 600_000L

    /** A local day of ten-minute samples shared by the Sun and planets at the same observing site. */
    class Window(ctx: Ctx, val zone: ZoneId) {
        private val lat = Math.round(ctx.latDeg * 10)
        private val lon = Math.round(ctx.lonDeg * 10)
        private val date = Instant.ofEpochMilli(ctx.epochMillis).atZone(zone).toLocalDate()
        val startMs = date.atStartOfDay(zone).toInstant().toEpochMilli()
        private val endMs = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val sampleCount = ((endMs - startMs) / STEP_MS).toInt() + 1

        val supportsPlanetPaths get() = startMs >= Planets.interval.first && endMs <= Planets.interval.last

        fun matches(ctx: Ctx, currentZone: ZoneId): Boolean =
            zone == currentZone && ctx.epochMillis >= startMs && ctx.epochMillis < endMs &&
                lat == Math.round(ctx.latDeg * 10) && lon == Math.round(ctx.lonDeg * 10)

        fun sampleTime(index: Int) = startMs + index * STEP_MS

        fun position(epochMillis: Long) = (epochMillis - startMs).toDouble() / STEP_MS
    }

    /**
     * The altitude at which a point source (a planet or a star) counts as rising or setting: atmospheric refraction lifts it by about 34′ at the horizon,
     * so it is seen on the horizon when it is geometrically 34′ below it. (The Sun's rise and set in `SunTimes` also include its 16′ radius.)
     */
    const val POINT_SOURCE_H0_DEG = -34.0 / 60.0

    /** The first moments in the day when the body crosses upwards ([rise]) and downwards ([set]) through the altitude `h0`, as epoch milliseconds, or null. */
    class Crossings(val rise: Long?, val set: Long?)

    /**
     * [sinAlt] is the sine of the altitude (the `z` of the unit vector in the east-north-up frame) at [startMs] + i · [stepMs]. A crossing is
     * placed by linear interpolation between the two samples around it, so the error is far below the step for a path this smooth.
     * A body that stays above or below the altitude all day (polar day or night, circumpolar) gives null.
     */
    fun crossings(sinAlt: DoubleArray, startMs: Long, stepMs: Long, h0Deg: Double = POINT_SOURCE_H0_DEG): Crossings {
        val limit = sin(Math.toRadians(h0Deg))
        var rise: Long? = null
        var set: Long? = null
        for (i in 0 until sinAlt.size - 1) {
            val a = sinAlt[i] - limit
            val b = sinAlt[i + 1] - limit
            val at = { startMs + ((i + a / (a - b)) * stepMs).toLong() }
            if (rise == null && a <= 0.0 && b > 0.0) rise = at()
            if (set == null && a > 0.0 && b <= 0.0) set = at()
        }
        return Crossings(rise, set)
    }
}
