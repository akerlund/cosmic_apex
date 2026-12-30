package com.cosmicapex.astro

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.tan

/**
 * The star clusters and nebulae that can be seen with the naked eye, as landmarks with their cards: the open clusters, the globular
 * clusters and the two nebulae of [SkyObjectsData], which tools/make_sky_objects.py writes (the rule that chooses them is in
 * tools/deep_sky.py). Each has its integrated magnitude in [Landmark.vmag], so the Sky view shows the fainter ones only when zoomed in,
 * and its other names in [Landmark.aliases] for the search. Pure Kotlin, unit tested.
 */
object DeepSky {
    private fun n(x: Double, dec: Int = 0) = NumberText.format(x, dec)
    const val OPEN_COLOR = 0xFF9CC8FF.toInt()       // as the Pleiades
    const val GLOBULAR_COLOR = 0xFFFFE0A8.toInt()
    const val NEBULA_COLOR = 0xFFFF9EC7.toInt()     // as the Orion Nebula

    /** The ages of Hunt & Reffert 2024 stop at log t = 6.4: below 6.5 at the 16th percentile, only the upper end is given. */
    const val AGE_FLOOR_LOG = 6.5

    private fun fixed(ra: Double, dec: Double): (Ctx) -> Vec3 { val v = Astro.fromRaDec(ra, dec); return { v } }

    /** [x] rounded to [digits] significant digits. */
    fun significant(x: Double, digits: Int): Double {
        if (x <= 0) return x
        val k = 10.0.pow(floor(log10(x)) - digits + 1)
        return (x / k).roundToLong() * k
    }

    /** A distance in light-years: whole light-years below a thousand, else three significant digits. */
    fun lightYears(ly: Double): String = n(if (ly < 1000) ly else significant(ly, 3)) + " light-years"

    /** An angle on the sky: in degrees with two decimals from 1°, else in arcminutes with one. */
    fun angle(deg: Double): String = if (deg >= 1) "${n(deg, 2)}°" else "${n(deg * 60, 1)}′"

    /** [x] with two significant digits, written with the decimals that they need ("4.1", "62", "620"). */
    fun twoDigits(x: Double): String {
        val v = significant(x, 2)
        return n(v, if (v > 0) (1 - floor(log10(v)).toInt()).coerceIn(0, 6) else 0)
    }

    /** An age from log10 of years: two significant digits, in millions of years, or billions from a thousand million. */
    fun years(logT: Double): String {
        val myr = significant(10.0.pow(logT) / 1e6, 2)
        return if (myr >= 1000) "${twoDigits(myr / 1000)} billion" else "${twoDigits(myr)} million"
    }

    /** The age row of a cluster from the 16th and 84th percentiles of log10 of its age. */
    fun ageText(log16: Double, log84: Double): String =
        if (log16 < AGE_FLOOR_LOG) "younger than about ${years(log84)} years (the catalogue's ages begin at 2.5 million years)"
        else "between ${years(log16)} and ${years(log84)} years (16th to 84th percentile)"

    /**
     * The uncertainty row of a distance from [loPc] to [hiPc]; when the cluster's own half radius [halfPc] is larger than half that span,
     * it says that the cluster is deeper than the error.
     */
    fun spanText(loPc: Double, hiPc: Double, halfPc: Double?): String {
        val lo = loPc * SpaceUnits.LY_PER_PC
        val hi = hiPc * SpaceUnits.LY_PER_PC
        val span = "distance between ${lightYears(lo).removeSuffix(" light-years")} and ${lightYears(hi)} (the Gaia DR3 parallax's error " +
            "with its systematic 0.010 mas)"
        return if (halfPc != null && halfPc > (hiPc - loPc) / 2)
            "$span; the cluster itself is deeper: half of its stars lie within ${lightYears(halfPc * SpaceUnits.LY_PER_PC)} of its centre"
        else span
    }

    fun openFacts(o: OpenCluster): List<Pair<String, String>> {
        val rows = ArrayList<Pair<String, String>>()
        rows += "Type" to "Open star cluster: ${n(o.nJ.toDouble())} stars bound to it (Gaia DR3)"
        rows += "Brightness" to if (o.hyades)
            "magnitude ${n(o.vmag, 2)} for the whole cluster: its members within 10 pc of its centre (Perryman et al. 1998), with their Hipparcos magnitudes, summed"
        else "magnitude ${n(o.vmag, 1)} for the whole cluster (Kharchenko et al. 2009; agrees with other measurements to about 0.6)"
        rows += "Size on the sky" to "half of those stars lie within ${angle(o.r50JDeg)} of its densest point " +
            "(${lightYears(o.r50JPc * SpaceUnits.LY_PER_PC)}); the dashed ring is ${angle(2 * o.r50JDeg)} across"
        rows += "Uncertainty" to spanText(o.distLoPc, o.distHiPc, o.r50JPc)
        rows += "Age" to ageText(o.logAge16, o.logAge84)
        if (o.hyades) StarFacts.parallax("Aldebaran")?.let {
            rows += "Aldebaran" to "the bright star in front of it is not a member: it is ${lightYears(it.distanceLy)} away (Hipparcos)"
        }
        rows += "Source" to "Hunt & Reffert 2024, A&A 686, A42 (Gaia DR3; ${o.hunt} there): position, distance, size, members and age. " +
            (if (o.hyades) "Brightness: Perryman et al. 1998, A&A 331, 81, and Hipparcos (ESA 1997)" else "Brightness: Kharchenko et al. 2009, A&A 504, 681") +
            ". Names: SIMBAD"
        return rows
    }

    fun globularFacts(g: GlobularCluster): List<Pair<String, String>> {
        val ly = g.distKpc * SpaceUnits.LY_PER_KPC
        return listOf(
            "Type" to "Globular cluster",
            "Brightness" to "magnitude ${n(g.vt, 1)} for the whole cluster",
            "Size on the sky" to "half of its light lies within ${angle(g.rhArcmin / 60)} of its centre (${lightYears(ly * tan(g.rhArcmin / 60 * DEG))})",
            "Uncertainty" to "distance ±${lightYears(g.errKpc * SpaceUnits.LY_PER_KPC)}",
            "Source" to "Position, brightness and size: Harris 1996, 2010 edition (mwgc.dat). Distance: Baumgardt's globular cluster database, " +
                "version 4, mostly from Baumgardt & Vasiliev 2021, MNRAS 505, 5957. Names: SIMBAD",
        )
    }

    fun nebulaFacts(b: NebulaWithClusters): List<Pair<String, String>> = listOf(
        "Type" to if (b.hii) "Glowing gas round young stars (an HII region)" else "Nebula round a young star cluster",
        "Clusters in it" to "${b.clusters.joinToString(", ")} (the clusters of Hunt & Reffert 2024 within 1.0° of ${b.centre} and 25 % of its distance)",
        "Brightness" to "magnitude ${n(b.vmag, 1)}: its brightest cluster, ${b.brightest} (Kharchenko et al. 2009); the glow of the gas is not counted",
        "Uncertainty" to spanText(b.distLoPc, b.distHiPc, null) + ", for ${b.centre}",
        "Source" to "Position: SIMBAD. Distance and clusters: Hunt & Reffert 2024, A&A 686, A42 (Gaia DR3). Brightness: Kharchenko et al. 2009, A&A 504, 681",
    )

    private fun open(o: OpenCluster) = Landmark(
        o.id, o.title, Kind.CLUSTER, OPEN_COLOR, fixed(o.raDeg, o.decDeg), { lightYears(o.distPc * SpaceUnits.LY_PER_PC) }, { openFacts(o) },
        "A group of stars born together, ${lightYears(o.distPc * SpaceUnits.LY_PER_PC)} away.",
        sizeDeg = 2 * o.r50JDeg, vmag = o.vmag, aliases = o.aliases,
    )

    private fun globular(g: GlobularCluster) = Landmark(
        g.id, g.title, Kind.GLOBULAR, GLOBULAR_COLOR, fixed(g.raDeg, g.decDeg), { lightYears(g.distKpc * SpaceUnits.LY_PER_KPC) },
        { globularFacts(g) }, "A globular cluster, a dense ball of stars, ${lightYears(g.distKpc * SpaceUnits.LY_PER_KPC)} away.",
        sizeDeg = 2 * g.rhArcmin / 60, vmag = g.vt, aliases = g.aliases,
    )

    private fun nebula(b: NebulaWithClusters) = Landmark(
        b.id, b.title, Kind.NEBULA, NEBULA_COLOR, fixed(b.raDeg, b.decDeg), { lightYears(b.distPc * SpaceUnits.LY_PER_PC) },
        { nebulaFacts(b) }, "A cloud of glowing gas where stars are born, ${lightYears(b.distPc * SpaceUnits.LY_PER_PC)} away.",
        vmag = b.vmag, aliases = b.aliases,
    )

    /** The landmarks, the open clusters first (brightest first, the Hyades last), then the globular clusters and the nebulae. */
    val landmarks: List<Landmark> by lazy {
        SkyObjectsData.OPEN_CLUSTERS.map(::open) + SkyObjectsData.GLOBULARS.map(::globular) + SkyObjectsData.NEBULAE.map(::nebula)
    }
}
