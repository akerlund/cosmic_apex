package com.cosmicapex.ui.sidemenu

import com.cosmicapex.ui.cmb.CmbChoice
import com.cosmicapex.ui.sky.HorizonPlace
import com.cosmicapex.ui.sky.SkyLayer
import com.cosmicapex.ui.sky.SkyLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The icons of the Sky view's side menu ([SkyMenuItems]), against a model that only remembers. */
class SkyMenuItemsTest {
    private class Model : SkyMenuModel {
        val layers = SkyLayer.entries.associateWith { true }.toMutableMap()
        override fun layer(l: SkyLayer) = layers.getValue(l)
        override fun setLayer(l: SkyLayer, on: Boolean) { layers[l] = on }
        override var starsByDistance = false
        override var planetPaths = true
        override var sunAndMoonPaths = true
        override var pathTimes = true
        override var horizon = HorizonPlace.DEFAULT
        override var lens = SkyLens.DEFAULT
        override var objectInfo = true
        override var cmb = CmbChoice.AUTO
    }

    private val m = Model()
    private val items = SkyMenuItems.build(m)
    private fun all() = items + items.filterIsInstance<SideMenuItem.Column>().flatMap { it.children }
    private fun toggle(id: String) = all().filterIsInstance<SideMenuItem.Toggle>().single { it.id == id }
    private fun item(id: String) = items.single { it.id == id }

    @Test fun twelveIconsInTheOrderOfThePlan() {
        assertEquals(
            listOf(
                "stars", "constellations", "milky_way", "deep_sky", "planets", "sun_paths", "path_times", "grid", "horizon", "projection",
                "object_info", "cmb",
            ),
            items.map { it.id },
        )
        assertEquals(setOf("stars", "planets", "grid", "horizon", "projection", "cmb"), SkyMenuItems.columns(items))
    }

    @Test fun everyIdIsUniqueAndEveryRowHasAnIconAndAName() {
        val ids = all().map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (i in all()) { assertTrue(i.id, i.icon != 0); assertTrue(i.id, i.title.isNotBlank()) }
    }

    @Test fun everyLayerIsSwitchedSomewhereAndExactlyOnce() {
        for (l in SkyLayer.entries) {
            val before = m.layers.toMap()
            val switches = all().filterIsInstance<SideMenuItem.Toggle>().filter { t ->
                m.layers[l] = true; t.set(false); val off = !m.layers.getValue(l); m.layers.putAll(before); off
            }
            assertEquals(l.name, 1, switches.size)
        }
    }

    @Test fun theNewKeysDoNotMeetTheOldOnes() {
        val old = setOf(
            "lat", "lon", "unit", "aim_info", "sun_path", "planet_paths", "stars_by_distance", "sky_fov", "labels", "label_placement", "how_to_offered", "cmb",
        )
        for (l in SkyLayer.entries) assertFalse(l.key, l.key in old)
        assertFalse("path_times" in old); assertFalse("horizon" in old); assertFalse("projection" in old)
        assertFalse(SkyLayer.entries.any { it.key == "path_times" })
    }

    @Test fun eachSwitchChangesWhatItSaysAndIsLitWhenOn() {
        val c = toggle("constellations")
        assertTrue(c.isLit()); c.set(false); assertFalse(m.layer(SkyLayer.CONSTELLATIONS)); assertFalse(c.isLit())
        toggle("stars.by_distance").set(true); assertTrue(m.starsByDistance)
        toggle("planets.paths").set(false); assertFalse(m.planetPaths)
        toggle("sun_paths").set(false); assertFalse(m.sunAndMoonPaths)
        val times = toggle("path_times")
        assertTrue(times.isLit()); times.set(false); assertFalse(m.pathTimes); assertFalse(times.isLit())
        toggle("object_info").set(false); assertFalse(m.objectInfo)
        toggle("grid.compass").set(false); assertFalse(m.layer(SkyLayer.COMPASS))
    }

    @Test fun aColumnIsLitByItsMainSwitchAndTheGridByAnyOfItsThree() {
        assertTrue(item("stars").isLit())
        m.starsByDistance = true; m.layers[SkyLayer.STARS] = false
        assertFalse(item("stars").isLit())                              // by distance stays chosen for when the stars come back
        assertTrue(m.starsByDistance)
        m.layers[SkyLayer.GRID] = false; m.layers[SkyLayer.GROUND] = false
        assertTrue(item("grid").isLit())                                // the compass is still on
        m.layers[SkyLayer.COMPASS] = false
        assertFalse(item("grid").isLit())
    }

    @Test fun theHorizonHasItsThreeChoicesAndIsAlwaysLit() {
        val hz = item("horizon") as SideMenuItem.Choice
        assertEquals(listOf("middle", "low", "lower"), hz.options.map { it.id })
        assertEquals("low", hz.chosen()); assertTrue(hz.isLit())
        hz.pick("lower"); assertEquals(HorizonPlace.LOWER, m.horizon); assertEquals("lower", hz.chosen())
        hz.pick("middle"); assertEquals(HorizonPlace.MIDDLE, m.horizon); assertTrue(hz.isLit())
    }

    @Test fun theProjectionHasItsFourChoicesAndIsAlwaysLit() {
        val p = item("projection") as SideMenuItem.Choice
        assertEquals(listOf("rectilinear", "stereographic", "fisheye", "equal_area"), p.options.map { it.id })
        assertEquals(SkyLens.DEFAULT.name.lowercase(), p.chosen()); assertTrue(p.isLit())
        p.pick("fisheye"); assertEquals(SkyLens.FISHEYE, m.lens); assertEquals("fisheye", p.chosen())
        p.pick("equal_area"); assertEquals(SkyLens.EQUAL_AREA, m.lens); assertTrue(p.isLit())
        for (o in p.options) assertTrue(o.id, o.help.isNotBlank())
    }

    @Test fun theMicrowaveBackgroundHasItsThreeChoicesAndIsLitUnlessOff() {
        val cmb = item("cmb") as SideMenuItem.Choice
        assertEquals(listOf("auto", "on", "off"), cmb.options.map { it.id })
        assertEquals("auto", cmb.chosen()); assertTrue(cmb.isLit())
        cmb.pick("off"); assertEquals(CmbChoice.OFF, m.cmb); assertFalse(cmb.isLit())
        cmb.pick("on"); assertEquals(CmbChoice.ON, m.cmb); assertEquals("on", cmb.chosen())
    }
}
