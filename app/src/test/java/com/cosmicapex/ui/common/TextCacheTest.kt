package com.cosmicapex.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCacheTest {
    @Test fun keepsTheTextUntilItIsOldEnough() {
        val cache = TextCache(maxAgeMs = 250)
        var made = 0
        val make = { made++; "text$made" }
        assertEquals("text1", cache.get("a", 1_000, make))
        assertEquals("text1", cache.get("a", 1_249, make))
        assertEquals(1, made)
        assertEquals("text2", cache.get("a", 1_250, make))
        assertEquals(2, made)
    }

    @Test fun separateIdsHaveSeparateTexts() {
        val cache = TextCache()
        assertEquals("x", cache.get("a", 0) { "x" })
        assertEquals("y", cache.get("b", 0) { "y" })
        assertEquals("x", cache.get("a", 10) { "never made" })
    }

    @Test fun clearForgetsEverything() {
        val cache = TextCache()
        cache.get("a", 0) { "old" }
        cache.clear()
        assertEquals("new", cache.get("a", 1) { "new" })
    }

    @Test fun aClockThatMovesBackwardsMakesTheTextAgain() {
        val cache = TextCache()
        cache.get("a", 5_000) { "later" }
        assertEquals("earlier", cache.get("a", 100) { "earlier" })
    }
}
