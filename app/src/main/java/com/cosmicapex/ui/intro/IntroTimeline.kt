package com.cosmicapex.ui.intro

import kotlin.math.min

/**
 * The intro's motion as a function of the time since it began. It starts where the splash screen ends, with the icon alone in the middle
 * at the size the system showed it, so that the two look like one:
 *
 * 1. 0–700 ms: the icon makes a quarter turn while it shrinks and rises. Its four arms are at right angles, so it ends as it began.
 * 2. From 450 ms the wordmark comes up under it, and from 750 ms the question "Where are we heading now?".
 * 3. 1800–2300 ms: the dark backdrop fades and the sky shows through, while the icon grows a little and fades, as if the view flew on
 *    through it.
 *
 * A tap skips the rest: whatever stage it is in fades out in [SKIP_MS]. With the system's animations off ([composed]) there is no motion:
 * the finished picture is shown for [EXIT_FROM_MS] and then taken away.
 * Pure Kotlin, unit tested.
 */
object IntroTimeline {
    const val LIFT_MS = 700L
    const val WORDMARK_FROM_MS = 450L
    const val TAGLINE_FROM_MS = 750L
    const val FADE_IN_MS = 500L
    const val EXIT_FROM_MS = 1800L
    const val EXIT_MS = 500L
    const val SKIP_MS = 250L

    /** The icon's size at the end of its rise, as a share of its size in the splash screen. */
    const val SMALL = 0.58f
    /** How much larger the icon grows while it fades out. */
    const val GROW = 1.5f
    private const val TURN_DEG = 90f

    /** One frame. [lift] goes from 0 (the icon in the middle) to 1 (in its place above the words); the alphas are 0–1. */
    class Frame {
        var lift = 0f
        var turnDeg = 0f
        var scale = 1f
        var wordmark = 0f
        var tagline = 0f
        /** How far the words still have to rise into their places, 1 to 0. */
        var wordmarkRise = 1f
        var taglineRise = 1f
        var backdrop = 1f
        var content = 1f
        var done = false
    }

    /** The frame [t] ms after the start, with [skipAt] the time of a tap that skipped the rest (null if there was none). */
    fun at(t: Long, skipAt: Long?, out: Frame): Frame {
        val skipped = skipAt != null && skipAt < EXIT_FROM_MS
        val exitFrom = if (skipped) skipAt!! else EXIT_FROM_MS
        val exitMs = if (skipped) SKIP_MS else EXIT_MS
        val still = min(t, exitFrom)                // the composition stops where the exit begins
        val lift = easeInOut(progress(still, 0, LIFT_MS))
        val word = easeOut(progress(still, WORDMARK_FROM_MS, FADE_IN_MS))
        val tag = easeOut(progress(still, TAGLINE_FROM_MS, FADE_IN_MS))
        val exit = progress(t, exitFrom, exitMs)
        out.lift = lift
        out.turnDeg = TURN_DEG * lift
        out.scale = (1f + (SMALL - 1f) * lift) * (1f + (GROW - 1f) * easeIn(exit))
        out.wordmark = word; out.wordmarkRise = 1f - word
        out.tagline = tag; out.taglineRise = 1f - tag
        out.backdrop = 1f - easeIn(exit)
        out.content = 1f - exit
        out.done = t >= exitFrom + exitMs
        return out
    }

    /** The finished picture, without motion: for when the system's animations are off. */
    fun composed(out: Frame): Frame {
        out.lift = 1f; out.turnDeg = 0f; out.scale = SMALL
        out.wordmark = 1f; out.wordmarkRise = 0f; out.tagline = 1f; out.taglineRise = 0f
        out.backdrop = 1f; out.content = 1f; out.done = false
        return out
    }

    /**
     * Where the icon's centre ends up, measured from the middle of the screen (negative is up), with the words [wordsHeight] tall under it after
     * [gap], so that the icon and the words are centred together on the middle. The icon's own size drops out: half of it is above its centre
     * and half below.
     */
    fun iconLift(gap: Float, wordsHeight: Float): Float = -(gap + wordsHeight) / 2f

    private fun progress(t: Long, from: Long, length: Long): Float = ((t - from).toFloat() / length).coerceIn(0f, 1f)
    private fun easeInOut(x: Float) = if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
    private fun easeOut(x: Float) = 1f - (1f - x).let { it * it * it }
    private fun easeIn(x: Float) = x * x
}
