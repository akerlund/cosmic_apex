package com.cosmicapex.ui.common

import com.cosmicapex.astro.CmbMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * N08: the CMB map was read on a thread with no catch, so a bad resource or a failed bitmap ended the app. The load now goes through
 * [OneShotLoad]. It is also kept for the whole process, so that turning the phone does not read the map and the galaxy field again; the
 * tests of the callers that come later are for that. These tests run the work on the calling thread.
 */
class OneShotLoadTest {
    private var ready = 0
    private var failedCalls = 0
    private var runs = 0
    private fun load() = OneShotLoad<String> { runs++; it.run() }
    private fun OneShotLoad<String>.go(work: () -> String) = start(work, onReady = { ready++ }, onFailed = { failedCalls++ })

    @Test fun aResultIsPublishedAndReportedOnce() {
        val l = load()
        l.go { "map" }
        assertEquals("map", l.result); assertFalse(l.failed)
        assertEquals(1, ready); assertEquals(0, failedCalls)
    }

    @Test fun aBadResourceIsAFailureAndNotACrash() {
        val l = load()
        // The real failure of the CMB load: the parser refuses bytes that are not a CMB1 file.
        l.go { CmbMap.parse(byteArrayOf(1, 2, 3)); "map" }
        assertNull(l.result); assertTrue(l.failed)
        assertEquals(0, ready); assertEquals(1, failedCalls)
    }

    @Test fun runningOutOfMemoryIsAFailureToo() {
        val l = load()
        l.go { throw OutOfMemoryError("bitmap") }
        assertNull(l.result); assertTrue(l.failed); assertEquals(1, failedCalls)
    }

    @Test fun aFailureIsNotTriedAgainNorReportedAgain() {
        val l = load()
        l.go { throw IllegalArgumentException("not a CMB1 file") }
        var second = false
        l.go { second = true; "map" }
        assertFalse(second); assertEquals(1, runs); assertEquals(1, failedCalls); assertNull(l.result)
    }

    @Test fun aSecondStartWhileTheFirstRunsDoesNothing() {
        var pending: Runnable? = null
        val l = OneShotLoad<String> { runs++; pending = it }      // the work has not run yet
        l.go { "map" }
        l.go { "other" }
        assertEquals(1, runs)
        pending!!.run()
        assertEquals("map", l.result); assertEquals(1, ready)
    }

    // Turning the phone makes a new activity while the map is still being read: the new one must be told when it is there (or it may not be
    // drawn until the next touch), and the one that has gone must not be.
    @Test fun aCallerWhileTheWorkRunsIsToldInsteadOfTheOneBefore() {
        var pending: Runnable? = null
        val l = OneShotLoad<String> { runs++; pending = it }
        var first = 0; var second = 0
        l.start({ "map" }, onReady = { first++ }, onFailed = { first-- })
        l.start({ "other" }, onReady = { second++ }, onFailed = { second-- })
        pending!!.run()
        assertEquals(1, runs); assertEquals("map", l.result)
        assertEquals(0, first); assertEquals(1, second)
    }

    @Test fun aFailureWhileASecondCallerWaitsIsReportedToThatCaller() {
        var pending: Runnable? = null
        val l = OneShotLoad<String> { pending = it }
        var firstFailed = 0; var secondFailed = 0
        l.start({ error("not a CMB1 file") }, onReady = {}, onFailed = { firstFailed++ })
        l.start({ "map" }, onReady = {}, onFailed = { secondFailed++ })
        pending!!.run()
        assertTrue(l.failed); assertEquals(0, firstFailed); assertEquals(1, secondFailed)
    }

    // The new activity after the map was read: it finds the map, the file is not read again, and nobody is told twice.
    @Test fun aCallerAfterTheResultIsThereFindsItAndIsToldNothing() {
        val l = load()
        l.go { "map" }
        var told = 0; var readAgain = false
        l.start({ readAgain = true; "other" }, onReady = { told++ }, onFailed = { told++ })
        assertFalse(readAgain); assertEquals(1, runs); assertEquals(0, told); assertEquals("map", l.result)
    }

    @Test fun otherErrorsAreBugsAndAreNotHidden() {
        val l = load()
        assertThrows(StackOverflowError::class.java) { l.go { throw StackOverflowError() } }
    }
}
