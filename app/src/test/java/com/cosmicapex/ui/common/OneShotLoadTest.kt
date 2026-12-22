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
 * [OneShotLoad]. These tests run the work on the calling thread.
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

    @Test fun otherErrorsAreBugsAndAreNotHidden() {
        val l = load()
        assertThrows(StackOverflowError::class.java) { l.go { throw StackOverflowError() } }
    }
}
