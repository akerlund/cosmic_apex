package com.cosmicapex.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifyDoneTest {
    private val day = 86_400_000L

    @Test fun handled_ids_are_kept_once_and_let_go_of_after_forty_days() {
        val t0 = 1_800_000_000_000L
        var e = NotifyDone.add(emptySet(), listOf("ga:2027-01-15", "moon:2027-01-22T12:00:00Z"), t0)
        assertEquals(setOf("ga:2027-01-15", "moon:2027-01-22T12:00:00Z"), NotifyDone.ids(e))
        // the same id again keeps its first time, so that it is let go of when that one is old
        e = NotifyDone.add(e, listOf("ga:2027-01-15", "year:2027:peri"), t0 + day)
        assertEquals(3, e.size)
        assertTrue("$t0 ga:2027-01-15" in e)
        // 40 days after the first: the first two go, the third stays until its own 40 days are up
        e = NotifyDone.add(e, emptyList(), t0 + 40 * day)
        assertEquals(setOf("year:2027:peri"), NotifyDone.ids(e))
        e = NotifyDone.add(e, emptyList(), t0 + 41 * day)
        assertTrue(e.isEmpty())
    }

    @Test fun entries_that_cannot_be_read_are_left_out() {
        val e = setOf("garbage", " ga:2027-01-15", "12 ", "x ga:2027-01-16", "1800000000000 ga:2027-01-17")
        assertEquals(setOf("ga:2027-01-17"), NotifyDone.ids(e))
        assertEquals(setOf("1800000000000 ga:2027-01-17"), NotifyDone.add(e, emptyList(), 1_800_000_000_000L + day))
    }

    @Test fun only_the_known_targets_are_taken_and_the_vectors_open_their_card() {
        for (t in NotifyDone.TARGETS) assertEquals(t, NotifyDone.target(t))
        assertNull(NotifyDone.target(null))
        assertNull(NotifyDone.target("star:Sirius"))
        assertNull(NotifyDone.target("vec:lg"))
        assertEquals("orb", NotifyDone.cardId("vec:orb"))
        assertEquals("tot", NotifyDone.cardId("vec:tot"))
        assertEquals("ga", NotifyDone.cardId("ga"))
        // every target a plan's event gives is one of them
        for (k in NotifyKind.entries) for (e in NotifyPlan.events(k, NotifyPlace(59.33, 18.07), java.time.ZoneId.of("Europe/Stockholm"), 1_800_000_000_000L, GaWhere.AUTOMATIC))
            assertTrue(e.target, e.target in NotifyDone.TARGETS)
    }
}
