package com.cosmicapex.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultVectorsTest {
    @Test fun theTotalIsOffByDefaultButStillExistsInTheList() {
        assertEquals(setOf("tot"), Motions.OFF_BY_DEFAULT)
        val ids = Motions.all.map { it.id }
        assertTrue("tot" in ids)                       // still listed, so it can be ticked
        assertTrue(Motions.OFF_BY_DEFAULT.all { it in ids })
        val shown = ids.filter { it !in Motions.OFF_BY_DEFAULT }
        assertEquals(ids.size - 1, shown.size)         // every other vector is shown from the start
    }
}
