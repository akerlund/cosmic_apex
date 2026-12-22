package com.cosmicapex.ui.common

import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class EnuCacheTest {
    private val dirs = listOf(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 0.0, 1.0))
    private val t0 = 1_700_000_000_000L

    @Test fun returnsTheSameListWithinTheQuantum() {
        val cache = EnuCache(dirs)
        val first = cache.get(Ctx(t0, 59.0, 18.0))
        assertSame(first, cache.get(Ctx(t0 + 1_000, 59.0, 18.0)))
    }

    @Test fun convertsAgainAfterTheQuantumOrAChangeOfPlace() {
        val cache = EnuCache(dirs)
        val first = cache.get(Ctx(t0, 59.0, 18.0))
        assertNotSame(first, cache.get(Ctx(t0 + EnuCache.QUANTUM_MS + 1, 59.0, 18.0)))
        val second = cache.get(Ctx(t0 + EnuCache.QUANTUM_MS + 1, 59.0, 18.0))
        assertNotSame(second, cache.get(Ctx(t0 + EnuCache.QUANTUM_MS + 1, 60.0, 18.0)))
    }

    @Test fun theCopyEqualsADirectConversion() {
        val ctx = Ctx(t0, 59.0, 18.0)
        assertEquals(dirs.map(ctx.frame::toEnu), EnuCache(dirs).get(ctx))
    }
}
