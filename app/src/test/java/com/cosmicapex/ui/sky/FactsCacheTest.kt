package com.cosmicapex.ui.sky

import com.cosmicapex.astro.AimInfo
import com.cosmicapex.astro.Ctx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.util.TimeZone

class FactsCacheTest {
    private val zone0 = TimeZone.getDefault()
    @Before fun pinZone() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Stockholm"))
    @After fun restoreZone() = TimeZone.setDefault(zone0)

    private val sim0 = 1_797_854_400_000L
    private val ctx0 = Ctx(sim0, 57.7, 11.9)
    private var builds = 0
    private var text = "a"                       // what the fake facts say; change it to make the text differ

    private val cache = FactsCache { ref, _ -> builds++; AimInfo(ref.toString(), "sub", listOf("Now" to text), "src", 0xFF00FF) }

    @Test fun nothingIsBuiltWithoutATarget() {
        assertNull(cache.get(null, ctx0, 1_000L))
        assertEquals(0, builds)
    }

    @Test fun theFactsAreKeptWithinTheRealTimeLimit() {
        val first = cache.get("sun", ctx0, 1_000L)
        assertSame(first, cache.get("sun", ctx0, 1_400L))
        assertEquals(1, builds)
    }

    @Test fun theFactsAreRebuiltAfterTheRealTimeLimit() {
        cache.get("sun", ctx0, 1_000L)
        cache.get("sun", ctx0, 1_600L)
        assertEquals(2, builds)
    }

    /** One week a second: the 500 ms limit alone would show facts that are days old. */
    @Test fun aTimeLapseRebuildsWhileTheRealTimeLimitHasNotPassed() {
        cache.get("sun", ctx0, 1_000L)
        cache.get("sun", Ctx(sim0 + 604_800_000L * 36 / 1000, 57.7, 11.9), 1_036L)
        assertEquals(2, builds)
    }

    @Test fun aJumpBackToNowRebuilds() {
        cache.get("sun", Ctx(sim0 + 30 * 86_400_000L, 57.7, 11.9), 1_000L)
        cache.get("sun", ctx0, 1_040L)
        assertEquals(2, builds)
    }

    @Test fun aNewObserverRebuilds() {
        cache.get("sun", ctx0, 1_000L)
        cache.get("sun", Ctx(sim0, 69.65, 18.96), 1_050L)
        assertEquals(2, builds)
    }

    @Test fun anotherObjectRebuildsAndKeepsNothingOfTheOld() {
        val sun = cache.get("sun", ctx0, 1_000L)
        val moon = cache.get("moon", ctx0, 1_010L)
        assertEquals(2, builds)
        assertNotSame(sun, moon)
        assertEquals("moon", moon?.title)
    }

    @Test fun aRebuildWithTheSameTextKeepsTheSameObjectSoItsLayoutsSurvive() {
        val first = cache.get("sun", ctx0, 1_000L)
        val again = cache.get("sun", ctx0, 2_000L)
        assertEquals(2, builds)
        assertSame(first, again)
    }

    @Test fun aRebuildWithOtherTextIsANewObject() {
        val first = cache.get("sun", ctx0, 1_000L)
        text = "b"
        val again = cache.get("sun", ctx0, 2_000L)
        assertNotSame(first, again)
        assertEquals("b", again?.rows?.single()?.second)
    }

    @Test fun clearingForgetsTheFactsAndTheObject() {
        cache.get("sun", ctx0, 1_000L)
        cache.clear()
        assertNull(cache.info)
        cache.get("sun", ctx0, 1_010L)                    // inside the limit, but there is nothing to reuse
        assertEquals(2, builds)
    }

    @Test fun anEmptyTargetEmptiesTheCache() {
        cache.get("sun", ctx0, 1_000L)
        assertNull(cache.get(null, ctx0, 1_010L))
        assertNull(cache.info)
    }

    @Test fun aTargetThatHasNoFactsIsTriedAgainOnTheNextCall() {
        val none = FactsCache { _, _ -> builds++; null }
        none.get("x", ctx0, 1_000L); none.get("x", ctx0, 1_010L)
        assertEquals(2, builds)
    }

    @Test fun factsBuiltBeforeLocalMidnightAreRebuiltAfterIt() {
        val zone = ZoneId.of("Europe/Stockholm")
        val midnight = 1_797_894_000_000L
        cache.get("sun", Ctx(midnight - 3_000, 57.7, 11.9), 1_000L, zone)
        cache.get("sun", Ctx(midnight + 3_000, 57.7, 11.9), 1_100L, zone)      // 6 s on, 100 ms of real time: only the date says it is stale
        assertEquals(2, builds)
    }

    @Test fun factsAreRebuiltWhenTheZoneChanges() {
        val ctx = Ctx(1_797_854_400_000L, 57.7, 11.9)
        cache.get("sun", ctx, 1_000L, ZoneId.of("Europe/Stockholm"))
        cache.get("sun", ctx, 1_100L, ZoneId.of("Asia/Tokyo"))
        assertEquals(2, builds)
    }
}
