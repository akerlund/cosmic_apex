package com.cosmicapex.ui.space

import com.cosmicapex.astro.Galaxy
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.SpaceScene
import com.cosmicapex.astro.SpaceUnits
import com.cosmicapex.astro.Stars
import com.cosmicapex.astro.Vec3
import com.cosmicapex.ui.common.Format
import kotlin.math.abs
import kotlin.math.log10

/** Text for the Space view: distances in the unit that fits the scale. */
object SpaceFormat {
    /**
     * A length in light-years as "2.5 AU", "3,162 AU", "0.25 light-years", "26,700 light-years", "2.5 million light-years" or "2.2 billion
     * light-years". AU are kept up to 0.1 light-years (6,324 AU) and light-years under 1 get two decimals, so that no short distance is written
     * as 0.0 light-years. [short] writes "ly" for the unit, as a label does.
     */
    fun length(ly: Double, short: Boolean = false): String {
        val au = ly / SpaceUnits.LY_PER_AU
        val unit = if (short) "ly" else "light-years"
        return when {
            ly < 0.1 -> "${Format.num(au, if (au < 10) 1 else 0)} AU"
            ly < 1000 -> "${Format.num(ly, if (ly < 1) 2 else if (ly < 10) 1 else 0)} $unit"
            ly < 1e6 -> "${Format.num(Math.round(ly / 100.0) * 100.0, 0)} $unit"
            ly < 1e9 -> "${Format.num(ly / 1e6, if (ly < 1e7) 1 else 0)} million $unit"
            else -> "${Format.num(ly / 1e9, 1)} billion $unit"
        }
    }
}

/** The seven levels of the zoom row under the top bar of the Space view: where the camera flies and how far out it goes. */
object SpaceStops {
    class Stop(val label: String, val focus: Vec3, val logDist: Double)

    val all: List<Stop> = listOf(
        Stop("Earth", SpaceScene.ORIGIN, log10(SpaceUnits.au(3.0))),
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
