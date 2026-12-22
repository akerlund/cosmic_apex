package com.cosmicapex.ui.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * F33: the Sky layers drew their radial gradients with the shared `fill` paint, whose alpha multiplies the gradient's. After the ground had
 * set it to 140, the Sun pulse's glow (220 in its colours) came out at about 121. The glows now use `glow`, a paint whose alpha is never set.
 *
 * A `Paint` cannot be drawn with on the JVM (the Android classes are stubs there), so this test reads the layers' source instead. It
 * guards the rule itself: no layer gives `fill` a shader, and no layer sets `glow`'s alpha, colour or colour filter.
 */
class SkyGlowPaintTest {
    private val sources = File("src/main/java/com/cosmicapex/ui/sky").listFiles { f -> f.name.endsWith(".kt") }!!
        .associate { it.name to it.readText() }

    @Test fun noLayerDrawsAGradientWithTheSharedFill() {
        val bad = sources.flatMap { (name, text) ->
            Regex("""\.fill\.shader\s*=(?!\s*null\b)""").findAll(text).map { "$name: ${text.substring(it.range.first).lineSequence().first()}" }.toList()
        }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun theGlowPaintKeepsFullAlpha() {
        val bad = sources.flatMap { (name, text) ->
            Regex("""\bglow\.(alpha|color|colorFilter)\s*=""").findAll(text).map { "$name: ${it.value}" }.toList()
        }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun theFiveGlowsUseTheGlowPaint() {
        // The Sun pulse's head and each planet pulse's head, the regions, the black hole and the Moon's halo.
        val uses = sources.values.sumOf { Regex("""\bglow\.shader\s*=\s*RadialGradient""").findAll(it).count() }
        assertTrue("found $uses", uses >= 5)
    }
}
