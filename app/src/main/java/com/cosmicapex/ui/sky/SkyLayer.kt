package com.cosmicapex.ui.sky

import com.cosmicapex.astro.AimFacts
import com.cosmicapex.astro.Kind
import com.cosmicapex.astro.Landmark
import com.cosmicapex.astro.Landmarks
import com.cosmicapex.astro.Planet
import com.cosmicapex.astro.Star

/**
 * The layers of the Sky view that the side menu switches on and off, each saved under its [key] (see `Settings`). What is always shown has
 * no layer: the horizon, the Sun, the real Moon and the motions' markers and arrows, which Vectors has a list of its own for.
 *
 * Which layer a thing belongs to is decided here once, for the search, the box pinned by a tap, the crosshair and the way shown to a target:
 * when a layer is switched off they let go of what is in it, and a search for something in it switches it on again.
 * Pure Kotlin, unit tested.
 */
enum class SkyLayer(val key: String, val title: String) {
    STARS("stars", "Stars"),
    CONSTELLATIONS("constellations", "Constellations"),
    MILKY_WAY("milky_way", "Milky Way"),
    DEEP_SKY("deep_sky", "Deep sky"),
    PLANETS("planets", "Planets"),
    GRID("grid", "Grid"),
    GROUND("ground", "Ground"),
    COMPASS("compass", "Compass");

    companion object {
        /** The layer of a landmark of this kind: the Moon has none, as it is always shown. */
        fun of(kind: Kind): SkyLayer? = when (kind) {
            Kind.GALAXY, Kind.NEBULA, Kind.CLUSTER, Kind.GLOBULAR, Kind.REGION, Kind.OBJECT, Kind.BLACK_HOLE -> DEEP_SKY
            Kind.STAR -> STARS
            Kind.POLE -> GRID
            Kind.MOON -> null
        }

        /** The layer of [lm]: Sgr A* has no marker of its own, its glow is the Milky Way's galactic centre. */
        fun of(lm: Landmark): SkyLayer? = if (lm.id == SGR_A) MILKY_WAY else of(lm.kind)

        /**
         * The layer of the thing with this card id (the ids of the search): a star, a planet, a landmark, or the Andromeda Galaxy of the Space
         * view, whose picture is in Deep sky. A motion (`m31` too: it is its own marker, chosen under Vectors), the Sun, the Moon and a galaxy that
         * has a place only in Space have none, and neither has an id that is not known.
         */
        fun ofId(id: String): SkyLayer? = when {
            id.startsWith(STAR_PREFIX) -> STARS
            id.startsWith(PLANET_PREFIX) -> PLANETS
            id == ANDROMEDA_ID -> DEEP_SKY
            else -> Landmarks.byId[id]?.let { of(it) }
        }

        /** The layer of an object that the crosshair or a tap can take ([SkyAim]): the Andromeda Galaxy's picture is in Deep sky. */
        fun ofRef(ref: Any?): SkyLayer? = when (ref) {
            is Star -> STARS
            is Planet -> PLANETS
            is Landmark -> of(ref)
            AimFacts.ANDROMEDA -> DEEP_SKY
            else -> null
        }

        const val SGR_A = "sgra"
        const val ANDROMEDA_ID = "lg:Andromeda"
        const val STAR_PREFIX = "star:"
        const val PLANET_PREFIX = "planet:"
    }
}

/** Which layers are shown: all of them until chosen otherwise. Pure Kotlin. */
class SkyLayers {
    private val on = BooleanArray(SkyLayer.entries.size) { true }

    operator fun get(l: SkyLayer) = on[l.ordinal]
    operator fun set(l: SkyLayer, shown: Boolean) { on[l.ordinal] = shown }
}
