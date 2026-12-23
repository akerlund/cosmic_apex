package com.cosmicapex.ui.intro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The intro after a start: it must begin as the splash screen ends, end with the sky fully shown, and let a tap skip it. */
class IntroTimelineTest {
    private fun at(t: Long, skipAt: Long? = null) = IntroTimeline.at(t, skipAt, IntroTimeline.Frame())
    private val eps = 1e-4f

    @Test fun itBeginsAsTheSplashScreenEnds() {
        // the icon alone, in the middle, at the splash screen's size, on the opaque night sky
        val f = at(0)
        assertEquals(1f, f.scale, eps); assertEquals(0f, f.lift, eps); assertEquals(0f, f.turnDeg, eps)
        assertEquals(1f, f.backdrop, eps); assertEquals(1f, f.content, eps)
        assertEquals(0f, f.wordmark, eps); assertEquals(0f, f.tagline, eps)
        assertFalse(f.done)
    }

    @Test fun theIconTurnsAQuarterAndSettlesAboveTheWords() {
        val f = at(IntroTimeline.LIFT_MS)
        assertEquals(90f, f.turnDeg, eps)                         // four arms at right angles: a quarter turn ends as it began
        assertEquals(IntroTimeline.SMALL, f.scale, eps); assertEquals(1f, f.lift, eps)
        // the words have come up in turn, the wordmark first
        val mid = at(IntroTimeline.TAGLINE_FROM_MS)
        assertTrue(mid.wordmark > 0.5f); assertEquals(0f, mid.tagline, eps)
        val all = at(IntroTimeline.EXIT_FROM_MS)
        assertEquals(1f, all.wordmark, eps); assertEquals(1f, all.tagline, eps); assertEquals(0f, all.taglineRise, eps)
        assertEquals(1f, all.backdrop, eps)
    }

    @Test fun itEndsWithTheSkyFullyShown() {
        val end = IntroTimeline.EXIT_FROM_MS + IntroTimeline.EXIT_MS
        assertFalse(at(end - 1).done)
        val f = at(end)
        assertTrue(f.done); assertEquals(0f, f.backdrop, eps); assertEquals(0f, f.content, eps)
        // the backdrop thins out all the way through the exit, never back
        var last = 2f
        for (t in IntroTimeline.EXIT_FROM_MS..end step 25) { val b = at(t).backdrop; assertTrue(b <= last); last = b }
        assertEquals(IntroTimeline.SMALL * IntroTimeline.GROW, f.scale, eps)
    }

    @Test fun aTapFadesOutWhatIsShownWithoutMovingIt() {
        val tap = 400L
        val before = at(tap)
        val after = at(tap + 100, skipAt = tap)
        assertEquals(before.lift, after.lift, eps); assertEquals(before.turnDeg, after.turnDeg, eps)   // the turn stops where it was
        assertTrue(after.backdrop < 1f)
        assertFalse(at(tap + IntroTimeline.SKIP_MS - 1, skipAt = tap).done)
        assertTrue(at(tap + IntroTimeline.SKIP_MS, skipAt = tap).done)
    }

    @Test fun aTapDuringTheExitChangesNothing() {
        val t = IntroTimeline.EXIT_FROM_MS + 200
        val plain = at(t); val tapped = at(t, skipAt = IntroTimeline.EXIT_FROM_MS + 100)
        assertEquals(plain.backdrop, tapped.backdrop, eps); assertEquals(plain.scale, tapped.scale, eps)
        assertTrue(at(IntroTimeline.EXIT_FROM_MS + IntroTimeline.EXIT_MS, skipAt = IntroTimeline.EXIT_FROM_MS + 100).done)
    }

    @Test fun withoutAnimationsTheFinishedPictureStandsStill() {
        val f = IntroTimeline.composed(IntroTimeline.Frame())
        assertEquals(1f, f.lift, eps); assertEquals(IntroTimeline.SMALL, f.scale, eps)
        assertEquals(1f, f.wordmark, eps); assertEquals(1f, f.tagline, eps); assertEquals(1f, f.backdrop, eps); assertFalse(f.done)
    }

    @Test fun theIconAndTheWordsAreCentredTogether() {
        // an icon 100 across above 22 of gap and 54 of words: the whole is 176 tall, so it runs from -88 to +88 about the middle
        val d = 100f; val gap = 22f; val words = 54f
        val y = IntroTimeline.iconLift(gap, words)
        assertEquals(-88f, y - d / 2, eps)
        assertEquals(88f, y + d / 2 + gap + words, eps)
    }
}
