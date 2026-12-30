package com.cosmicapex.ui.common

import com.cosmicapex.R
import com.cosmicapex.astro.Kind
import com.cosmicapex.astro.SpaceKind
import com.cosmicapex.astro.StarFacts

/**
 * The pictures drawn for bodies in Sky and Space: one for each planet, and one for each kind of deep-sky object. They are stylised drawings
 * (assets/brand/icons/body, made into drawables by tools/svg_to_vector.py): not to scale, not lit or turned the way the body is now, and
 * the same picture for every object of a kind. [res] is the drawable. [scale] is how much wider than a plain planet's picture this one is
 * drawn, so that a planet with rings has a disc about as large as the others: the rings reach past it.
 */
enum class BodyIcon(val res: Int, val scale: Float = 1f) {
    MERCURY(R.drawable.ic_body_mercury),
    VENUS(R.drawable.ic_body_venus),
    EARTH(R.drawable.ic_body_earth),
    MARS(R.drawable.ic_body_mars),
    JUPITER(R.drawable.ic_body_jupiter),
    SATURN(R.drawable.ic_body_saturn, 1.4f),
    URANUS(R.drawable.ic_body_uranus, 1.15f),
    NEPTUNE(R.drawable.ic_body_neptune),
    SPIRAL_GALAXY(R.drawable.ic_body_spiral_galaxy),
    IRREGULAR_GALAXY(R.drawable.ic_body_irregular_galaxy),
    NEBULA(R.drawable.ic_body_nebula),
    STAR_CLUSTER(R.drawable.ic_body_star_cluster),
    GLOBULAR_CLUSTER(R.drawable.ic_body_globular_cluster),
    BLACK_HOLE(R.drawable.ic_body_black_hole),
    QUASAR(R.drawable.ic_body_quasar),
    XRAY_BINARY(R.drawable.ic_body_xray_binary),
    GALAXY_CLUSTER(R.drawable.ic_body_galaxy_cluster),
    RED_GIANT(R.drawable.ic_body_red_giant),
    YELLOW_GIANT(R.drawable.ic_body_yellow_giant),
    BLUE_GIANT(R.drawable.ic_body_blue_giant);

    companion object {
        /** The picture of a planet by its id (`Planets.all` and `Planets.earth`), or null for an id this set has no picture for. */
        fun forPlanet(id: String): BodyIcon? = when (id) {
            "mercury" -> MERCURY
            "venus" -> VENUS
            "earth" -> EARTH
            "mars" -> MARS
            "jupiter" -> JUPITER
            "saturn" -> SATURN
            "uranus" -> URANUS
            "neptune" -> NEPTUNE
            else -> null
        }

        /**
         * The picture for a landmark of the Sky view, or null where it keeps its drawn marker: the poles, Barnard's Star with its trail,
         * the Moon with its phase, and single objects this set has no picture for (the space probes). Andromeda has a picture of its own
         * and is not a landmark marker.
         */
        fun forLandmark(id: String, kind: Kind): BodyIcon? = when (kind) {
            Kind.GALAXY -> if (id == "lmc" || id == "smc") IRREGULAR_GALAXY else SPIRAL_GALAXY
            Kind.NEBULA -> NEBULA
            Kind.CLUSTER -> STAR_CLUSTER
            Kind.GLOBULAR -> GLOBULAR_CLUSTER
            Kind.BLACK_HOLE -> BLACK_HOLE
            Kind.REGION -> GALAXY_CLUSTER
            Kind.OBJECT -> when (id) {
                "3c273" -> QUASAR
                "cygx1" -> XRAY_BINARY
                else -> null
            }
            Kind.POLE, Kind.STAR, Kind.MOON -> null
        }

        /**
         * The picture for a named body of the Space view (`SpaceCatalog`): the large-scale structures, the quasar, the black hole and the
         * four large galaxies of the Local Group. The other galaxies of the group, and the nearby ones, stay points: there are dozens.
         */
        fun forSpace(kind: SpaceKind, id: String): BodyIcon? = when (kind) {
            SpaceKind.STRUCTURE -> GALAXY_CLUSTER
            SpaceKind.QUASAR -> QUASAR
            SpaceKind.BLACK_HOLE -> BLACK_HOLE
            SpaceKind.LOCAL_GROUP -> when (id) {
                "lg:Andromeda", "lg:Triangulum" -> SPIRAL_GALAXY
                "lg:LMC", "lg:SMC" -> IRREGULAR_GALAXY
                else -> null
            }
            SpaceKind.NEARBY -> null
        }

        /**
         * How wide a planet's picture is drawn in the Sky view, in dp, before its [scale]: about 14 dp, a little larger for a bright planet
         * than for a faint one (as the point was), growing with the zoom ([zoom] is `SkyBackdrop.zoomOf`, 1 at 60° and wider).
         */
        fun skyPlanetDp(typicalMag: Double, zoom: Float): Float {
            val bright = (1f + 0.06f * (0.5f - typicalMag.toFloat())).coerceIn(0.85f, 1.2f)
            return (SKY_PLANET_DP * bright * zoom).coerceIn(SKY_PLANET_MIN_DP, SKY_PLANET_MAX_DP)
        }

        const val SKY_PLANET_DP = 14f
        const val SKY_PLANET_MIN_DP = 11f
        const val SKY_PLANET_MAX_DP = 24f

        /** The picture of a giant star by the colour of its class (StarFacts.colourOf). */
        fun forGiant(colour: StarFacts.Colour): BodyIcon = when (colour) {
            StarFacts.Colour.RED -> RED_GIANT
            StarFacts.Colour.YELLOW -> YELLOW_GIANT
            StarFacts.Colour.BLUE_WHITE -> BLUE_GIANT
        }

        /**
         * How wide a giant star's picture is drawn in the Sky view, in dp: from 14 dp at magnitude 0 (and brighter) to 9 dp at magnitude 6,
         * growing with the zoom ([zoom] as for the planets), from [SKY_GIANT_MIN_DP] to [SKY_GIANT_MAX_DP].
         */
        fun skyGiantDp(mag: Double, zoom: Float): Float {
            val base = 14f - 5f / 6f * mag.toFloat().coerceIn(0f, 6f)
            return (base * zoom).coerceIn(SKY_GIANT_MIN_DP, SKY_GIANT_MAX_DP)
        }

        const val SKY_GIANT_MIN_DP = 8f
        const val SKY_GIANT_MAX_DP = 20f

        /** A deep-sky picture in the Sky view, in dp: [base] at 60° and wider, growing with the zoom to at most [max]. */
        fun skyDeepDp(base: Float, max: Float, zoom: Float): Float = (base * zoom).coerceAtMost(max)

        /** The widths in the Space view, in dp, fixed: a planet (before its [scale]), Earth, a large galaxy of the Local Group, the quasar, the
         * black hole (smaller, as M87* is at the centre of the Virgo Cluster) and a cluster of galaxies. */
        const val SPACE_PLANET_DP = 12f
        const val SPACE_EARTH_DP = 13f
        const val SPACE_GALAXY_DP = 16f
        /** A giant star's picture in Space, a little smaller than a planet's. */
        const val SPACE_GIANT_DP = 10f
        const val SPACE_DEEP_DP = 18f
        const val SPACE_BLACK_HOLE_DP = 14f
        const val SPACE_CLUSTER_DP = 22f

        /** The widest any picture is drawn, in dp (Saturn at the closest zoom, with its rings); the bitmaps are made at this size. */
        const val LARGEST_DP = SKY_PLANET_MAX_DP * 1.4f
    }
}
