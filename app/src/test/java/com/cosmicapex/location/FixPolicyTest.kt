package com.cosmicapex.location

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixPolicyTest {
    private val hour = 3_600L * 1_000_000_000
    private val now = 1_000 * hour                       // elapsedRealtime far enough from boot that "old" fixes have a positive stamp

    // ---- F10: order by elapsed time
    @Test fun anOlderFixCannotReplaceANewerOne() {
        val order = FixOrder()
        assertTrue(order.accept(500L))
        assertFalse(order.accept(400L))                  // e.g. a late network fix after the GPS has answered
        assertTrue(order.accept(600L))
    }

    @Test fun aRepeatedFixIsStillAccepted() {
        val order = FixOrder()
        assertTrue(order.accept(500L))
        assertTrue(order.accept(500L))                   // the last known fix is delivered again after a resume
    }

    @Test fun orderIsIndependentOfTheWallClock() {
        // The wall clock is not an input at all: a fix is only a number of nanoseconds since boot, so setting the clock back changes nothing.
        val order = FixOrder()
        assertTrue(order.accept(now))
        assertFalse(order.accept(now - hour))
    }

    @Test fun aFixWithoutElapsedTimeCannotReplaceATimestampedOne() {
        val order = FixOrder()
        assertTrue(order.accept(500L))
        assertFalse(order.accept(0L))
        assertFalse(order.accept(-1L))
        assertFalse(order.accept(400L))                  // the newest stamp is not lowered by the rejected fix
        assertTrue(order.accept(600L))
    }

    @Test fun aFixWithoutElapsedTimeIsTakenWhenNothingIsKnownYet() {
        val order = FixOrder()
        assertTrue(order.accept(0L))
        assertTrue(order.accept(500L))                   // and does not block the first timestamped fix
    }

    // ---- N05: last known fix
    @Test fun aRecentAccurateLastKnownFixIsUsed() {
        assertTrue(FixPolicy.usableLastKnown(now - 2 * hour, 30f, now))
    }

    @Test fun theAgeLimitIsInclusive() {
        val limit = FixPolicy.MAX_LAST_KNOWN_AGE_NANOS
        assertTrue(FixPolicy.usableLastKnown(now - limit, 30f, now))
        assertFalse(FixPolicy.usableLastKnown(now - limit - 1, 30f, now))
    }

    @Test fun aFixFromTheFutureIsRejected() {
        assertTrue(FixPolicy.usableLastKnown(now, 30f, now))                 // stamped this very instant
        assertFalse(FixPolicy.usableLastKnown(now + 1, 30f, now))
        assertFalse(FixPolicy.usableLastKnown(now + 10 * hour, 30f, now))
    }

    @Test fun theAccuracyLimitIsInclusive() {
        assertTrue(FixPolicy.usableLastKnown(now - hour, FixPolicy.MAX_LAST_KNOWN_ACCURACY_M, now))
        assertFalse(FixPolicy.usableLastKnown(now - hour, Math.nextUp(FixPolicy.MAX_LAST_KNOWN_ACCURACY_M), now))
    }

    @Test fun anOldLastKnownFixIsRejected() {
        assertTrue(FixPolicy.usableLastKnown(now - 23 * hour, 30f, now))
        assertFalse(FixPolicy.usableLastKnown(now - 25 * hour, 30f, now))
        assertFalse(FixPolicy.usableLastKnown(now - 900 * hour, 30f, now))   // weeks old
    }

    @Test fun aCoarseLastKnownFixIsRejectedButApproximateLocationIsKept() {
        assertTrue(FixPolicy.usableLastKnown(now - hour, 3_000f, now))       // approximate location, a few kilometres
        assertTrue(FixPolicy.usableLastKnown(now - hour, 10_000f, now))
        assertFalse(FixPolicy.usableLastKnown(now - hour, 50_000f, now))     // a single cell tower
    }

    @Test fun aFixWithoutAccuracyIsJudgedByAgeOnly() {
        assertTrue(FixPolicy.usableLastKnown(now - hour, null, now))
        assertFalse(FixPolicy.usableLastKnown(now - 30 * hour, null, now))
    }

    @Test fun aFixWithoutATimestampIsRejected() {
        assertFalse(FixPolicy.usableLastKnown(0L, 30f, now))
    }

    // ---- N05: the permission result
    // ---- N05: Android replays the last known fix to a new subscription, through the update listener
    private val subscribed = now - 5_000_000L           // the updates were asked for 5 ms before the replay arrives

    @Test fun aReplayedCoarseFixIsJudgedAsTheLastKnownFixItIs() {
        val cached = now - 3 * hour                    // the fix the first look rejected, handed back with the same stamp
        assertFalse(FixPolicy.usableUpdate(cached, Math.nextUp(FixPolicy.MAX_LAST_KNOWN_ACCURACY_M), subscribed, now))
        assertTrue(FixPolicy.usableUpdate(cached, FixPolicy.MAX_LAST_KNOWN_ACCURACY_M, subscribed, now))
        assertTrue("a replay that says nothing of its accuracy is judged by age", FixPolicy.usableUpdate(cached, null, subscribed, now))
    }

    @Test fun aReplayedOldFixIsRejectedAtTheSameAgeLimit() {
        val limit = FixPolicy.MAX_LAST_KNOWN_AGE_NANOS
        assertTrue(FixPolicy.usableUpdate(now - limit, 30f, subscribed, now))
        assertFalse(FixPolicy.usableUpdate(now - limit - 1, 30f, subscribed, now))
    }

    @Test fun aFixStampedAtTheSubscriptionIsAReplay() {
        assertFalse(FixPolicy.usableUpdate(subscribed, 20_000f, subscribed, now))
        assertTrue("a nanosecond later it is a new measurement", FixPolicy.usableUpdate(subscribed + 1, 20_000f, subscribed, now))
    }

    @Test fun aNewFixIsTakenAsItComesHoweverCoarse() {
        // measured after the subscription: the best the phone has now, as before the fix for N05
        assertTrue(FixPolicy.usableUpdate(now - 1_000_000L, 50_000f, subscribed, now))
        assertTrue(FixPolicy.usableUpdate(now, null, subscribed, now))
    }

    @Test fun anUpdateFromTheFutureIsRefused() {
        // stamped after the subscription, so it would otherwise count as new and be taken however it looks
        assertFalse(FixPolicy.usableUpdate(now + 1, 30f, subscribed, now))
        assertFalse(FixPolicy.usableUpdate(now + 10 * hour, 30f, subscribed, now))
    }

    @Test fun aNewSubscriptionMakesTheLastOnesUpdatesReplays() {
        // a coarse fix taken as an update under the first subscription, then handed back after a pause and a resume
        val first = now - 2 * hour
        val coarse = first + hour
        assertTrue(FixPolicy.usableUpdate(coarse, 20_000f, first, coarse + 1_000_000L))
        val second = now - 1_000_000L
        assertFalse(FixPolicy.usableUpdate(coarse, 20_000f, second, now))
    }

    /** What the tracker does with a replay: the order of F10 still decides among the fixes that pass. */
    @Test fun replaysAndUpdatesTogetherKeepTheOrderOfTheMeasurements() {
        val order = FixOrder()
        val tracker = { stamp: Long, accuracy: Float -> FixPolicy.usableUpdate(stamp, accuracy, subscribed, now) && order.accept(stamp) }
        assertTrue("a fresh update", tracker(now - 1_000_000L, 40f))
        assertFalse("then the coarse replay", tracker(now - 3 * hour, 20_000f))
        assertFalse("and an accurate replay that is older than the update", tracker(now - 2 * hour, 40f))
        assertTrue("a newer update still comes through", tracker(now, 60f))
    }

    @Test fun anEmptyPermissionResultIsAnInterruptedRequestNotARefusal() {
        assertEquals(LocationTracker.Companion.Outcome.INTERRUPTED, LocationTracker.outcome(intArrayOf()))
    }

    @Test fun permissionResultsAreGrantedIfAnyIsGranted() {
        val ok = PackageManager.PERMISSION_GRANTED; val no = PackageManager.PERMISSION_DENIED
        assertEquals(LocationTracker.Companion.Outcome.GRANTED, LocationTracker.outcome(intArrayOf(ok, no)))
        assertEquals(LocationTracker.Companion.Outcome.DENIED, LocationTracker.outcome(intArrayOf(no, no)))
    }
}
