package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Landmark

/**
 * Which landmarks the Sky view draws, and the order in which it places their pictures so that they do not overlap. Only the landmarks with
 * a magnitude, the star clusters and nebulae of [com.cosmicapex.astro.DeepSky], give way: one whose picture would overlap a picture placed
 * before it is left out, with its label and tap target, and the box cannot show it. Placed first, whatever they overlap: the giant stars'
 * pictures (the stars are drawn before the landmarks), what is chosen (the landmark whose card is open, and the one the box shows, from the
 * frame before, so that it cannot vanish while it is shown) and the landmarks without a magnitude, which are drawn as before (the galaxies,
 * the Pleiades, the Orion Nebula, the regions, black holes, single objects, poles and the Moon). Then the others from the brightest down. A
 * landmark with a magnitude follows the stars' rule ([SkyStarRules.shown]): fainter than magnitude 4.0 it waits for the zoom. Pure Kotlin,
 * unit tested.
 */
object LandmarkPlacing {
    /** Whether [lm] is left out where its picture would overlap one placed before it: a landmark with a magnitude. */
    fun yields(lm: Landmark): Boolean = lm.vmag != null

    /** Whether a landmark of magnitude [vmag] (null: none) is drawn at [fovDeg], or at any zoom when [chosen]. */
    fun shown(vmag: Double?, fovDeg: Double, chosen: Boolean): Boolean = vmag == null || SkyStarRules.shown(vmag, fovDeg, chosen)

    /**
     * The indices of [all] in the order in which their pictures are placed: those without a magnitude first, in their order, then the others
     * from the brightest down (equal magnitudes in their order).
     */
    fun order(all: List<Landmark>): IntArray =
        all.indices.sortedWith(compareBy({ all[it].vmag != null }, { all[it].vmag ?: 0.0 }, { it })).toIntArray()
}
