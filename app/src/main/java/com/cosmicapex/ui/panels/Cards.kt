package com.cosmicapex.ui.panels

import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.AimInfo
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Landmark
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Moons
import com.cosmicapex.astro.MoonsData
import com.cosmicapex.astro.MotionVector
import com.cosmicapex.astro.Motions
import com.cosmicapex.astro.Planet
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.SolarOscillation
import com.cosmicapex.astro.SpaceCatalog
import com.cosmicapex.astro.SpaceKind
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Star
import com.cosmicapex.astro.Stars
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.Format
import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.space.MoonLayer
import com.cosmicapex.ui.space.MoonRules
import com.cosmicapex.ui.space.SpaceFormat
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** The text of a card at one moment: the big line and the facts, as (label, value). The number of facts can change from one moment to the next. */
class CardText(val big: String, val facts: List<Pair<String, String>>)

    /**
     * What an info card needs, whether it concerns a motion vector or a landmark. [read] gives the big line and the facts together, so that what
     * is behind both (for the Sun, a search of the whole day) is worked out once per refresh.
     */
class Card(
        val id: String,
        val title: String,
        val color: Int,
        val read: (Ctx) -> CardText,
        val description: String,
        val enu: (Ctx) -> Vec3?,
    )

/**
 * The content of the info cards: what the title, the big number, the facts and the description of a vector, a landmark, a planet, a star or a
 * catalogue galaxy are at a given moment. No Android here: [MainActivity] turns a [Card] into views and updates only the text.
 */
object Cards {
    fun forId(id: String, unit: SpeedUnit, nowCtx: Ctx, build: (Any, Ctx) -> AimInfo? = AimFacts::build): Card? {
        Motions.all.firstOrNull { it.id == id }?.let { v ->
            return Card(
                id, v.name, v.color, { CardText("${Format.speed(v.speedKmS(it), unit)} ${unit.label}", infoFactsFor(v, it, unit)) },
                v.description, { c -> c.frame.toEnu(v.direction(c)) },
            )
        }
        Landmarks.byId[id]?.let { lm ->
            return Card(id, lm.name, lm.color, { CardText(lm.big(it), landmarkFacts(lm, it)) }, lm.description,
                { if (lm.available(it)) lm.enuOf(it) else null })
        }
        if (id == SolarOscillation.ID) return sunWaveCard(unit)
        if (id.startsWith("moon:")) return Moons.byId(id.removePrefix("moon:"))?.let(::moonCard)
        return spaceCardFor(id, nowCtx, build)
    }

    /**
     * The card of a moon of the Space view ([Moons]). Its orbit is a model fitted to JPL Horizons for 2000–2050, so the card says how far
     * to trust it. It has no place in the sky of this app: the card closes when the view goes back to Sky.
     */
    private fun moonCard(m: MoonsData.Elements): Card {
        val planet = Planets.all.firstOrNull { it.id == m.planet }?.name ?: m.planet
        val days = Moons.periodDays(m)
        val period = if (days < 10) Format.num(days, 2) else Format.num(days, 1)
        val text = CardText(
            "Moon of $planet",
            listOf(
                "Distance" to "${MoonRules.distanceKm(m.aKm)} from $planet (mean)",
                "Period" to "$period days" + if (m.retrograde) ", against the way $planet turns" else "",
                "Size" to "radius ${Format.num(m.radiusKm, if (m.radiusKm < 100) 1 else 0)} km",
                "Source" to "Orbit: JPL's planetary satellite mean elements, fitted to JPL Horizons for 2000–2050. Radius: JPL's planetary " +
                    "satellite physical parameters.",
            ),
        )
        return Card(
            "moon:" + m.id, m.name, MoonLayer.MOON_COLOR, { text },
            if (m.id == "nereid") "Its orbit is a simple model fitted to where JPL Horizons has it in 2000–2050: within 2 % of the size of the orbit " +
                "in those years, and less and less in step before 2000."
            else "Its orbit is a simple model fitted to where JPL Horizons has it in 2000–2050: within 3° of the real place, seen from $planet, " +
                "in those years, and less and less in step before 2000.",
            { null },
        )
    }

    /**
     * The card of the Sun's up-and-down path through the disc in the Space view ([SolarOscillation]). The numbers are for today and do not
     * change on the scale of the app's clock. It has no place in the sky: the card closes when the view goes back to Sky.
     */
    private fun sunWaveCard(unit: SpeedUnit): Card {
        val o = SolarOscillation
        fun myr(years: Double) = abs(years / 1e6).roundToInt()
        val text = CardText(
            "${Format.num(o.heightNowLy, 0)} light-years above the midplane",
            listOf(
                "Height now" to "${Format.num(o.HEIGHT_PC, 1)} ± 0.3 pc above the local midplane",
                "Moving" to "${Format.speed(o.speedKmS, unit)} ${unit.label} north, away from the midplane",
                "One cycle" to "${myr(o.PERIOD_MYR * 1e6)} million years (${myr((o.PERIOD_MYR - o.PERIOD_MINUS_MYR) * 1e6)}–" +
                    "${myr((o.PERIOD_MYR + o.PERIOD_PLUS_MYR) * 1e6)})",
                "Crossed it" to "northwards, about ${myr(o.lastCrossingYears)} million years ago",
                "Highest" to "about ${(o.amplitudeLy / 10).roundToInt() * 10} light-years above it, in about ${myr(o.highestInYears)} million years",
                "Next crossing" to "southwards, in about ${myr(o.nextCrossingYears)} million years",
                "Drawn" to "${o.DRAWN_TALLER.toInt()} times taller than it is, on the circle of the Sun's orbit, for one cycle",
                "Source" to "Height: Bennett & Bovy 2019. Speed: Schönrich, Binney & Dehnen 2010. Period: Konietzka et al. 2024 (from the " +
                    "Radcliffe Wave). The sine through them is computed here.",
            ),
        )
        return Card(
            o.ID, "The Sun's path up and down", 0xFFFF8A3D.toInt(), { text },
            "A sine through today's height and speed with the measured period, drawn from the Sun along the circle of its orbit for one " +
                "cycle, with thin lines down to the circle for the height, and faded towards the end. It is a sketch. The pull towards the disc " +
                "weakens with height, so the real curve is a little flatter, and the motion is not strictly periodic: the period's uncertainty " +
                "alone moves the end of the cycle by about ten million years. The height depends on how the midplane is measured (earlier star " +
                "counts give 15–25 pc), and the orbit's in-and-out motion is left out.",
            { null },
        )
    }

    /** Cards for what you can tap in the Space view that has no card of its own: the Sun, planets, stars and the catalogue galaxies. */
    private fun spaceCardFor(id: String, nowCtx: Ctx, build: (Any, Ctx) -> AimInfo?): Card? {
        val ref: Any? = when {
            id == "sun" -> AimFacts.SUN
            id == "planet:earth" -> AimFacts.EARTH
            id.startsWith("planet:") -> Planets.all.firstOrNull { it.id == id.removePrefix("planet:") }
            id.startsWith("star:") -> Stars.all.firstOrNull { it.name == id.removePrefix("star:") }
            else -> null
        }
        if (ref != null) {
            fun zone() = if (ref == AimFacts.SUN) ZoneId.systemDefault() else null
            var lastZone = zone()
            val first = build(ref, nowCtx) ?: return null       // the title and the colour need one build; the first read of the same moment reuses it
            // the moons the Space view shows round it, so that a screen reader can name them (their own cards are reached by tapping them)
            val shown = when (ref) { is Planet -> MoonLayer.systems[ref.id]; AimFacts.EARTH -> MoonLayer.systems["earth"]; else -> null }
            val moonsRow = shown?.let { list -> listOf("Moons shown" to list.joinToString { if (it.id == "moon") "the Moon" else it.name }) } ?: emptyList()
            var last: Pair<Ctx, AimInfo?> = nowCtx to first
            fun infoAt(c: Ctx): AimInfo? {
                val (at, info) = last
                val currentZone = zone()
                if (at.epochMillis == c.epochMillis && at.latDeg == c.latDeg && at.lonDeg == c.lonDeg && currentZone == lastZone) return info
                lastZone = currentZone
                return build(ref, c).also { last = c to it }
            }
            return Card(
                id, first.title, first.color,
                { c -> infoAt(c)?.let { i -> CardText(i.subtitle, i.rows + moonsRow + ("Source" to i.source)) } ?: CardText("", emptyList()) },
                "", { c -> skyDirection(ref, c) },
            )
        }
        val b = SpaceCatalog.all.firstOrNull { it.id == id } ?: return null
        val (ra, dec) = Astro.toRaDec(b.position)
        val what = when (b.kind) {
            SpaceKind.LOCAL_GROUP -> "Galaxy in or near the Local Group"
            SpaceKind.NEARBY -> "Bright nearby galaxy"
            SpaceKind.STRUCTURE -> "Large structure"
            SpaceKind.QUASAR -> "Quasar"
            SpaceKind.BLACK_HOLE -> "Supermassive black hole (imaged by the Event Horizon Telescope)"
        }
        return Card(
            id, b.name, b.color,
            { CardText(SpaceFormat.length(b.distanceLy) + " from the Sun", listOf("Kind" to what, "RA / Dec" to "${Format.num(ra / 15, 2)} h / ${Format.num(dec, 1)}°", "Source" to b.source)) },
            "Its place in the Space view is its direction and distance from the Sun. Positions of single galaxies are only as good as their distance errors.",
            { c -> c.frame.toEnu(b.position.normalized()) },     // so far away that the direction from the Sun is the direction from here
        )
    }

    /** Where in the sky the Sun, a planet or a star of [spaceCardFor] is (ENU): the direction its card's "Aim there" and the search turn to. Earth has none. */
    private fun skyDirection(ref: Any, c: Ctx): Vec3? = when (ref) {
        AimFacts.SUN -> c.frame.toEnu(Astro.fromEcliptic(c.sunLonDeg))
        is Planet -> c.frame.toEnu(Planets.directionEquatorial(ref, c.epochMillis))
        is Star -> c.frame.toEnu(ref.dir)
        else -> null
    }


    private fun landmarkFacts(lm: Landmark, ctx: Ctx): List<Pair<String, String>> {
        if (!lm.available(ctx)) return lm.facts(ctx)
        val enu = lm.enuOf(ctx)
        val dir = lm.direction(ctx)
        val (az, alt) = Astro.toAltAz(enu)
        val (ra, dec) = Astro.toRaDec(dir)
        val (star, dist) = Stars.nearest(dir)
        return listOf(
            "Right now" to "altitude ${Format.num(alt, 0)}°, ${Format.compass(az)} (${Format.num(az, 0)}°)" + if (alt < 0) " · below horizon" else "",
            "RA / Dec" to "${Format.num(ra / 15, 2)} h / ${Format.num(dec, 1)}°",
            "Nearest" to "${star.name} in ${star.constellation}, ${Format.num(dist, 0)}° away",
        ) + lm.facts(ctx)
    }

    private fun infoFactsFor(v: MotionVector, ctx: Ctx, unit: SpeedUnit): List<Pair<String, String>> {
        val dir = v.direction(ctx)
        val (az, alt) = Astro.toAltAz(ctx.frame.toEnu(dir))
        val (ra, dec) = Astro.toRaDec(dir)
        val (star, dist) = Stars.nearest(dir)
        val speed = v.speedKmS(ctx)
        val au = speed * SpaceUnits.SECONDS_PER_YEAR / SpaceUnits.KM_PER_AU
        return listOf(
            "Reference frame" to v.reference,
            "Uncertainty" to v.uncertainty,
            // the other unit is shown as an extra row
            if (unit == SpeedUnit.KM_S) "Per hour" to "${Format.num(speed * 3600, 0)} km/h" else "Per second" to "${Format.speed(speed)} km/s",
            "Per year" to "${Format.num(au, if (au < 1) 3 else 1)} AU",
            "Right now" to "altitude ${Format.num(alt, 0)}°, ${Format.compass(az)} (${Format.num(az, 0)}°)" + if (alt < 0) " · below horizon" else "",
            "RA / Dec" to "${Format.num(ra / 15, 2)} h / ${Format.num(dec, 1)}°",
            "Nearest" to "${star.name} in ${star.constellation}, ${Format.num(dist, 0)}° away",
        ) + (v.extraFacts?.invoke(ctx) ?: emptyList())
    }
}
