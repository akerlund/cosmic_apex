package com.cosmicapex.astro

import java.time.Instant

/** Geometric, heliocentric ICRF position (km) and velocity (km/s) at the same instant. */
class ProbeState(val position: Vec3, val velocity: Vec3) {
    // First-order light travel with the observer fixed at reception. Ignore the Sun's
    // barycentric displacement during flight and acceleration over the roughly one day.
    fun receivedFrom(observerKm: Vec3): Vec3 {
        val relative = position - observerKm
        return relative - velocity * (relative.length / SpaceUnits.C_KM_S)
    }

    val distanceAu get() = receivedFrom(Vec3(0.0, 0.0, 0.0)).length / SpaceUnits.KM_PER_AU
}

class Probe internal constructor(
    val id: String,
    val name: String,
    val color: Int,
    val launched: String,
    private val samples: List<ProbeState>,
) {
    /** Cubic Hermite interpolation through the two bracketing states. Never extrapolate. */
    fun state(epochMillis: Long): ProbeState {
        require(Probes.covers(epochMillis))
        val i = Probes.times.indexOfFirst { it >= epochMillis }.coerceAtLeast(1)
        val start = Probes.times[i - 1]
        val millis = Probes.times[i] - start
        val dt = millis / 1000.0
        val u = (epochMillis - start).toDouble() / millis
        val a = samples[i - 1]
        val b = samples[i]
        val delta = b.position - a.position
        val quadratic = delta * 3.0 - (a.velocity * 2.0 + b.velocity) * dt
        val cubic = (a.velocity + b.velocity) * dt - delta * 2.0
        return ProbeState(
            a.position + (a.velocity * dt + (quadratic + cubic * u) * u) * u,
            a.velocity + (quadratic * 2.0 + cubic * (3.0 * u)) * (u / dt),
        )
    }

    /** Geocentric astrometric approximation. As elsewhere, use the Earth–Moon barycentre for Earth. */
    fun direction(ctx: Ctx): Vec3 = state(ctx.epochMillis).receivedFrom(ctx.earthKm).normalized()
}

object Probes {
    // Horizons VECTORS, targets −31 and −32, centre 500@10, UT, FRAME, KM-S, geometric.
    // 1 January 00:00 UTC each year. See docs/SOURCES.md for the daily validation.
    internal val times = (2025..2030).map { Instant.parse("${it}-01-01T00:00:00Z").toEpochMilli() }
    fun covers(t: Long) = t >= times.first() && t <= times.last()
    const val RANGE = "Jan 2025 to 1 Jan 2030, 00:00 UTC"

    val voyager1 = Probe(
        "v1", "Voyager 1", 0xFFB6FFE0.toInt(), "5 September 1977",
        listOf(
            ProbeState(Vec3(-4697263884.13, -23766491589.11, 5246493196.09), Vec3(-2.0741365349, -16.4002491192, 3.6129084959)),
            ProbeState(Vec3(-4762659882.65, -24283686715.64, 5360366774.68), Vec3(-2.0728169076, -16.3999688035, 3.6089555745)),
            ProbeState(Vec3(-4827969205.51, -24800860401.42, 5474122953.51), Vec3(-2.0687734379, -16.3988287421, 3.6054861063)),
            ProbeState(Vec3(-4893112679.69, -25317967917.72, 5587784115.52), Vec3(-2.0626688331, -16.3955398586, 3.6030456234)),
            ProbeState(Vec3(-4958232045.50, -25836356804.58, 5701694929.24), Vec3(-2.0559906719, -16.3902310046, 3.6015901414)),
            ProbeState(Vec3(-5022971824.64, -26353121810.11, 5815268566.25), Vec3(-2.0502181247, -16.3825538546, 3.6013340387)),
        ),
    )

    val voyager2 = Probe(
        "v2", "Voyager 2", 0xFF8FE6FF.toInt(), "20 August 1977",
        listOf(
            ProbeState(Vec3(5735760443.51, -8913212685.69, -17810491774.66), Vec3(4.2061615882, -4.0652906559, -14.1081145467)),
            ProbeState(Vec3(5868355551.74, -9041448406.51, -18255317625.40), Vec3(4.2034289065, -4.0672747789, -14.1025757238)),
            ProbeState(Vec3(6000912341.46, -9169733289.26, -18699967938.16), Vec3(4.2035956024, -4.0683479119, -14.0969547008)),
            ProbeState(Vec3(6133515337.26, -9298020993.84, -19144432592.99), Vec3(4.2059874616, -4.0672213126, -14.0906814878)),
            ProbeState(Vec3(6266569106.97, -9426592478.78, -19589906458.51), Vec3(4.2090968151, -4.0640300873, -14.0837550914)),
            ProbeState(Vec3(6399350911.62, -9554671060.43, -20033930479.45), Vec3(4.2114543057, -4.0584150371, -14.0759860860)),
        ),
    )
}
