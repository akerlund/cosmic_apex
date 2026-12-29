package com.cosmicapex.astro

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** What the info box shows for the object in the crosshair. [rows] are (label, value); [source] is a short line saying where the numbers come from. */
class AimInfo(val title: String, val subtitle: String, val rows: List<Pair<String, String>>, val source: String, val color: Int)

/**
 * Builds the [AimInfo] for a star, a planet, the Sun, the Moon, a landmark, a vector or the Andromeda Galaxy. Distances and masses of the stars
 * are in [StarFacts].
 */
object AimFacts {
    /** Light-minutes per astronomical unit: 149,597,870,700 m / 299,792,458 m/s / 60 (IAU 2012 definition of the AU). */
    const val LIGHT_MINUTES_PER_AU = SpaceUnits.KM_PER_AU / SpaceUnits.C_KM_S / 60.0
    const val SUN = "sun"
    const val MOON = "moon"
    const val EARTH = "earth"
    const val ANDROMEDA = "andromeda"

    private fun f(x: Double, d: Int) = NumberText.format(x, d)

    fun build(ref: Any, ctx: Ctx): AimInfo? = when (ref) {
        is Star -> star(ref)
        is Planet -> planet(ref, ctx)
        is Landmark -> landmark(ref, ctx)
        is MotionVector -> vector(ref, ctx)
        ANDROMEDA -> andromeda()
        SUN -> sun(ctx)
        EARTH -> earth(ctx)
        MOON -> moon(ctx)
        else -> null
    }

    fun star(s: Star): AimInfo {
        val p = StarFacts.parallax(s.name)
        val m = StarFacts.mass(s.name)
        val d = StarFacts.diameter(s.name)
        val type = StarFacts.spectralType(s.name)
        val rows = listOfNotNull(
            "Distance" to (p?.let { StarFacts.distanceText(it) } ?: "unknown"),
            "Size" to (StarFacts.sizeText(s.name) ?: "not measured"),
            type?.let { "Spectral type" to it },
            "Mass" to (m?.let { "${it.value} solar masses" } ?: "not sourced yet"),
            StarFacts.note(s.name)?.let { "Note" to it },
        )
        val size = when {
            s.name == "Capella" -> " Size: ${StarFacts.CAPELLA_SIZE_SOURCE}."
            d != null -> " Size: angular diameter ${mas(d.mas)} ± ${mas(d.errMas)} mas (" +
                listOfNotNull(if (d.limbDarkened) "limb-darkened" else "uniform disc", d.method, d.band, d.bibcode).joinToString(", ") +
                ") from JMDC (Duvert 2016), times the distance."
            else -> ""
        }
        val src = (p?.let { "Distance: Hipparcos parallax (${it.reduction.citation})." } ?: "") + size +
            (type?.let { " Spectral type: Bright Star Catalogue (Hoffleit & Warren 1991)." } ?: "") +
            (m?.let { " Mass: ${it.source}, ${it.method}." } ?: "")
        val mag = String.format(Locale.US, "%.2f", s.mag).replace('-', '−')
        return AimInfo(s.name, "${s.constellation} · magnitude $mag", rows, src, 0xFFE8ECFF.toInt())
    }

    /** A diameter or its error in mas with the digits JMDC gives and no more: 42.28, not 42.280; 0.0003, not 0. */
    internal fun mas(x: Double): String = BigDecimal(x.toString()).stripTrailingZeros().toPlainString()

    /** Earth as a body of the Space view: where it is on its orbit and how fast it goes (the planet card's "distance now" would be from itself). */
    fun earth(ctx: Ctx): AimInfo {
        val au = Planets.heliocentricEquatorial(Planets.earth, ctx.epochMillis).length
        val rows = listOf(
            "Distance from the Sun" to "${f(au, 3)} AU · ${f(au * LIGHT_MINUTES_PER_AU, 1)} light-minutes",
            "Speed round the Sun" to ctx.orbitKmS.length.let { "${f(it, 1)} km/s · ${f(it * 3600, 0)} km/h" },
        ) + listOfNotNull(spin(Planets.earth))
        val src = "Orbital elements: JPL (Standish), see docs/SOURCES.md. They give the Earth–Moon barycentre, which lies inside the Earth. $SPIN_SOURCE"
        return AimInfo("Earth", "Planet · where you are", rows, src, Planets.earth.color)
    }

    fun planet(pl: Planet, ctx: Ctx): AimInfo {
        val au = Planets.distanceAu(pl, ctx.epochMillis)
        val rows = listOf("Distance now" to "${f(au, 2)} AU · ${f(au * LIGHT_MINUTES_PER_AU, 1)} light-minutes (${f(au * SpaceUnits.KM_PER_AU / 1e6, 0)} million km)") +
            listOfNotNull(spin(pl))
        return AimInfo(pl.name, "Planet", rows, "Orbital elements: JPL (Standish), see docs/SOURCES.md. $SPIN_SOURCE", pl.color)
    }

    /** How fast the equator of [pl] goes round as it turns, and how long one turn takes ([PlanetSpin]). */
    private fun spin(pl: Planet): Pair<String, String>? {
        val v = PlanetSpin.equatorKmS(pl) ?: return null
        val h = PlanetSpin.periodHours(pl) ?: return null
        // the days are rounded from the decimal hours of the fact sheet: in binary, 1407.6 / 24 comes out a hair under 58.65 and would round
        // down to 58.6
        val days = BigDecimal.valueOf(abs(h)).divide(BigDecimal.valueOf(24), 1, RoundingMode.HALF_UP).toDouble()
        val turn = if (abs(h) >= 48) "${f(days, 1)} days" else "${f(abs(h), 1)} hours"
        return "Equator turns at" to "${f(v, if (v < 1) 3 else 1)} km/s · ${f(v * 3600, 0)} km/h · once in $turn" + if (h < 0) ", backwards" else ""
    }

    private const val SPIN_SOURCE = "Size and rotation: NASA planetary fact sheets."

    fun sun(ctx: Ctx, zone: ZoneId = ZoneId.systemDefault()): AimInfo {
        val au = Planets.sunGeocentricEcliptic(ctx.epochMillis).length
        val day = SunTimes.forDay(ctx.epochMillis, ctx.latDeg, ctx.lonDeg, zone)
        val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        fun at(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(clock)
        val now = SunTimes.altitudeDeg(ctx.epochMillis, ctx.latDeg, ctx.lonDeg)
        val rows = ArrayList<Pair<String, String>>()
        when (day.state) {
            SunTimes.State.ALWAYS_UP -> rows += "Today" to "The Sun does not set (midnight sun)"
            SunTimes.State.ALWAYS_DOWN -> rows += "Today" to "The Sun does not rise (polar night)"
            SunTimes.State.NORMAL -> {
                rows += "Rises" to (day.rise?.let { at(it) } ?: "not today")
                rows += "Sets" to (day.set?.let { at(it) } ?: "not today")
                day.daylightMs?.let { rows += "Daylight" to "${it / 3_600_000} h ${(it / 60_000) % 60} min" }
            }
        }
        rows += "Highest" to "${at(day.noon)} · ${height(day.noonAltDeg)}"
        rows += "Now" to height(now)
        rows += "Distance now" to "${f(au, 3)} AU · ${f(au * LIGHT_MINUTES_PER_AU, 1)} light-minutes (${f(au * SpaceUnits.KM_PER_AU / 1e6, 1)} million km)"
        rows += "Mass" to "1 solar mass (the unit)"
        val source = "${offsetNote(zone, listOfNotNull(day.rise?.let { "Rises" to it }, day.set?.let { "Sets" to it }, "Highest" to day.noon))} for your position and date, for the Sun's upper edge with standard refraction (the centre 0.83° below the horizon), checked against the U.S. Naval Observatory within 2 minutes. 1 AU = 149,597,870,700 m (IAU 2012)."
        return AimInfo("Sun", "Our star", rows, source, 0xFFFFE27A.toInt())
    }

    /** The Sun's height as a sentence. The side of the horizon comes from the value as it is shown: 0.0 is not above or below anything. */
    internal fun height(altDeg: Double): String {
        val shown = f(abs(altDeg), 1)
        return when {
            shown == "0.0" -> "at the horizon"
            altDeg > 0 -> "$shown° above the horizon"
            else -> "$shown° below the horizon"
        }
    }

    /**
     * Which UTC offset the times are in. Each time is converted with the offset that applies at that moment, so on the day the clocks change
     * a sunrise and a sunset can be in different ones; then the note gives each, and otherwise there is one offset for them all.
     */
    internal fun offsetNote(zone: ZoneId, events: List<Pair<String, Long>>): String {
        val offsets = events.map { (name, ms) -> name to zone.rules.getOffset(Instant.ofEpochMilli(ms)) }
        val distinct = offsets.map { it.second }.distinct()
        fun show(o: java.time.ZoneOffset) = if (o.totalSeconds == 0) "UTC" else o.toString()     // ZoneOffset prints UTC as "Z"
        if (distinct.size == 1) return "Times are local (${show(distinct[0])})"
        return "Times are local (" + offsets.joinToString(", ") { (name, off) -> "$name ${show(off)}" } + ", as the clocks change this day)"
    }

    fun moon(ctx: Ctx): AimInfo {
        val km = Moon.topocentricDistanceKm(ctx)
        val rows = listOf(
            "Distance now" to "${f(km, 0)} km · ${f(km / SpaceUnits.C_KM_S, 2)} light-seconds",
            "Lit" to "${f(Moon.illuminatedFraction(ctx.epochMillis) * 100, 0)} %",
        )
        return AimInfo("Moon", Moon.phaseName(ctx.epochMillis), rows, "Position and distance: Schlyter's elements, see docs/SOURCES.md.", 0xFFE8ECFF.toInt())
    }

    /**
     * A vector's marker: how fast, in both units as for the planets, relative to what and how well it is known; its card has the rest. A
     * vector without a source row of its own has its sources in its card and in docs/SOURCES.md, and the box then has no source line.
     */
    fun vector(v: MotionVector, ctx: Ctx): AimInfo {
        val kmS = v.speedKmS(ctx)
        val rows = listOf("Reference frame" to v.reference, "Uncertainty" to v.uncertainty)
        val src = v.extraFacts?.invoke(ctx)?.firstOrNull { it.first == "Source" }?.second ?: ""
        return AimInfo(v.name, "${f(kmS, if (kmS < 1) 3 else 1)} km/s · ${f(kmS * 3600, 0)} km/h", rows, src, v.color)
    }

    /** The Andromeda Galaxy, the ellipse of the Sky view (and the marker of its vector, which is at its centre), from the values in [Andromeda]. */
    fun andromeda(): AimInfo {
        val rows = listOf(
            "Size on the sky" to "${f(Andromeda.MAJOR_DEG, 1)}° × ${f(Andromeda.MINOR_DEG, 1)}°, ≈ ${f(Andromeda.MAJOR_DEG / Andromeda.MOON_DEG, 0)} full Moons long",
            "Approaching" to "${f(-Andromeda.RADIAL_VELOCITY_HELIO_KMS, 0)} km/s along our line of sight; ${f(-Andromeda.RADIAL_VELOCITY_MW_KMS, 0)} km/s " +
                "relative to the Milky Way",
        )
        val src = "Distance: McConnachie et al. 2005. Size: RC3 (the D25 ellipse). Speeds: van der Marel & Guhathakurta 2008; van der Marel et al. 2012."
        return AimInfo("Andromeda Galaxy · M31", "Galaxy · ${f(Andromeda.DISTANCE_MLY, 2)} million light-years", rows, src, 0xFFBFD2FF.toInt())
    }

    fun landmark(lm: Landmark, ctx: Ctx): AimInfo {
        val facts = lm.facts(ctx)
        val rows = facts.filter { it.first != "Source" }.take(2)
        val src = facts.firstOrNull { it.first == "Source" }?.second ?: ""
        return AimInfo(lm.name, lm.big(ctx), rows, src, lm.color)
    }
}
