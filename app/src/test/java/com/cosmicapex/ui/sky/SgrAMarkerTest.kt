package com.cosmicapex.ui.sky

import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Galaxy
import com.cosmicapex.astro.Landmarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Sgr A*'s marker, its card and Aim there, and its Space destination must be one point. The card and the flight are checked in the astro
 * tests; the marker is drawn by `SkyDeepSky` and the Space pill at the scene's centre, which need Android, so their sources are read here.
 */
class SgrAMarkerTest {
    private val ui = File("src/main/java/com/cosmicapex/ui")

    @Test fun theSkyMarkerIsDrawnAtSgrAStar() {
        val sky = File(ui, "sky/SkyDeepSky.kt").readText()
        assertTrue(sky.contains("toEnu(Galaxy.sgrADir)"))
    }

    /** No view places anything by the coordinate origin, which is 0.07° off: the centre is always Sgr A*. */
    @Test fun noViewUsesTheCoordinateOriginAsTheCentre() {
        val uses = ui.walkTopDown().filter { it.isFile && it.extension == "kt" && it.readText().contains("Galaxy.centreDir") }.map { it.name }.toList()
        assertTrue("$uses", uses.isEmpty())
    }

    @Test fun theCardAndAimThereUseTheSameDirection() {
        val ctx = Ctx(1_797_854_400_000L, 0.0, 0.0)
        assertEquals(0.0, (Landmarks.byId["sgra"]!!.direction(ctx) - Galaxy.sgrADir).length, 0.0)
    }
}
