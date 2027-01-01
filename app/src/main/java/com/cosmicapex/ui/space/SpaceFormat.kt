package com.cosmicapex.ui.space

import com.cosmicapex.astro.Galaxy
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.SpaceScene
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Stars
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.Format
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Text for the Space view: distances in the unit that fits the scale. */
object SpaceFormat {
    /**
     * A length in light-years as "23,300 km", "1.2 million km", "2.5 AU", "3,162 AU", "0.25 light-years", "26,700 light-years", "2.5 million
     * light-years" or "2.2 billion light-years". Under 0.1 AU it is in km, to three figures; AU are kept up to 0.1 light-years (6,324 AU) and
     * light-years under 1 get two decimals, so that no short distance is written as 0.0 light-years. [short] writes "ly" for the unit, as a
     * label does.
     */
    fun length(ly: Double, short: Boolean = false): String {
        val au = ly / SpaceUnits.LY_PER_AU
        val unit = if (short) "ly" else "light-years"
        return when {
            au < 0.1 -> km(ly / SpaceUnits.LY_PER_KM)
            ly < 0.1 -> "${Format.num(au, if (au < 10) 1 else 0)} AU"
            ly < 1000 -> "${Format.num(ly, if (ly < 1) 2 else if (ly < 10) 1 else 0)} $unit"
            ly < 1e6 -> "${Format.num(Math.round(ly / 100.0) * 100.0, 0)} $unit"
            ly < 1e9 -> "${Format.num(ly / 1e6, if (ly < 1e7) 1 else 0)} million $unit"
            else -> "${Format.num(ly / 1e9, 1)} billion $unit"
        }
    }

    /** A length in km to three figures: "9,380 km", "253,000 km", "1.2 million km", "15 million km". */
    fun km(km: Double): String {
        if (km >= 1e6) return "${Format.num(km / 1e6, if (km < 1e7) 1 else 0)} million km"
        val step = 10.0.pow(max(0.0, floor(log10(max(km, 1.0))) - 2))
        return "${Format.num(Math.round(km / step) * step, 0)} km"
    }
}

/** The seven levels of the zoom row under the top bar of the Space view: where the camera flies and how far out it goes. */
object SpaceStops {
    /**
     * One level: its [focus] and distance, or for a level at a body that moves, the body it [follows] (an id as the cards have it), whose
     * position at a moment [focusAt] gives.
     */
    class Stop(val label: String, val focus: Vec3, val logDist: Double, val follows: String? = null) {
        fun focusAt(epochMillis: Long): Vec3 = if (follows == EARTH) SpaceScene.earth(epochMillis) else focus
    }

    /** The id of the Earth, which the Earth level follows. */
    const val EARTH = "planet:earth"

    val all: List<Stop> = listOf(
        // the Earth and the Moon: the shorter side of the screen about 1.2 million km wide, the Moon's orbit across most of it
        Stop("Earth", SpaceScene.ORIGIN, log10(SpaceUnits.km(1.2e6) / SpaceCamera.SPAN_PER_DISTANCE), follows = EARTH),
        Stop("Planets", SpaceScene.ORIGIN, log10(SpaceUnits.au(100.0))),
        Stop("Stars", SpaceScene.ORIGIN, log10(60.0)),
        Stop("Galaxy", SpaceScene.galacticCentre, log10(1.6e5)),
        Stop("Group", SpaceScene.localGroupBarycentre, log10(7e6)),
        Stop("Virgo", SpaceScene.ORIGIN, log10(2e8)),
        Stop("Cosmos", SpaceScene.ORIGIN, log10(2.5e9)),
    )

    /** The Galaxy stop: the whole disc. */
    val galaxy: Stop = all[3]

    /** The stop whose distance is nearest to [logDist]. */
    fun nearest(logDist: Double): Int = all.indices.minBy { abs(all[it].logDist - logDist) }
}
