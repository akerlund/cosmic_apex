package com.cosmicapex.ui.sidemenu

import com.cosmicapex.R
import com.cosmicapex.ui.cmb.CmbChoice
import com.cosmicapex.ui.sky.HorizonPlace
import com.cosmicapex.ui.sky.SkyLayer
import com.cosmicapex.ui.sky.SkyLens

/**
 * What the side menu of the Sky view changes. MainActivity implements it: each setter applies the choice to the view and saves it.
 */
interface SkyMenuModel {
    fun layer(l: SkyLayer): Boolean
    fun setLayer(l: SkyLayer, on: Boolean)
    var starsByDistance: Boolean
    var planetPaths: Boolean
    var sunAndMoonPaths: Boolean
    var pathTimes: Boolean
    var horizon: HorizonPlace
    var lens: SkyLens
    var objectInfo: Boolean
    var cmb: CmbChoice
}

/**
 * The icons of the Sky view's side menu, top to bottom: what is drawn in the sky, then the info box at the crosshair and the microwave
 * background. Pure Kotlin (the icons are resource numbers), unit tested.
 */
object SkyMenuItems {
    const val STARS = "stars"
    const val PLANETS = "planets"
    const val GRID = "grid"
    const val HORIZON = "horizon"
    const val PROJECTION = "projection"
    const val CMB = "cmb"

    fun build(m: SkyMenuModel): List<SideMenuItem> {
        fun layer(id: String, l: SkyLayer, title: String, icon: Int) = SideMenuItem.Toggle(id, title, icon, { m.layer(l) }, { m.setLayer(l, it) })
        return listOf(
            SideMenuItem.Column(
                STARS, "Stars", R.drawable.ic_menu_stars,
                listOf(
                    layer("stars.shown", SkyLayer.STARS, "Stars", R.drawable.ic_menu_stars),
                    SideMenuItem.Toggle("stars.by_distance", "By distance", R.drawable.ic_menu_by_distance, { m.starsByDistance }, { m.starsByDistance = it }),
                ),
            ) { m.layer(SkyLayer.STARS) },
            layer("constellations", SkyLayer.CONSTELLATIONS, "Constellations", R.drawable.ic_menu_constellations),
            layer("milky_way", SkyLayer.MILKY_WAY, "Milky Way", R.drawable.ic_zoom_galaxy),
            layer("deep_sky", SkyLayer.DEEP_SKY, "Deep sky", R.drawable.ic_menu_deep_sky),
            SideMenuItem.Column(
                PLANETS, "Planets", R.drawable.ic_zoom_planets,
                listOf(
                    layer("planets.shown", SkyLayer.PLANETS, "Planets", R.drawable.ic_zoom_planets),
                    SideMenuItem.Toggle("planets.paths", "Planets\u2019 paths", R.drawable.ic_menu_planet_paths, { m.planetPaths }, { m.planetPaths = it }),
                ),
            ) { m.layer(SkyLayer.PLANETS) },
            SideMenuItem.Toggle("sun_paths", "Sun and Moon paths", R.drawable.ic_menu_sun_path, { m.sunAndMoonPaths }, { m.sunAndMoonPaths = it }),
            SideMenuItem.Toggle("path_times", "Times on paths", R.drawable.ic_menu_path_times, { m.pathTimes }, { m.pathTimes = it }),
            SideMenuItem.Column(
                GRID, "Grid", R.drawable.ic_menu_grid,
                listOf(
                    layer("grid.lines", SkyLayer.GRID, "Grid", R.drawable.ic_menu_grid),
                    layer("grid.ground", SkyLayer.GROUND, "Ground", R.drawable.ic_menu_ground),
                    layer("grid.compass", SkyLayer.COMPASS, "Compass", R.drawable.ic_menu_compass),
                ),
            ) { m.layer(SkyLayer.GRID) || m.layer(SkyLayer.GROUND) || m.layer(SkyLayer.COMPASS) },
            // where the crosshair sits has no "off": the icon is always lit
            SideMenuItem.Choice(
                HORIZON, "Horizon", R.drawable.ic_menu_horizon,
                HorizonPlace.entries.map { SideMenuItem.Option(it.name.lowercase(), it.label, it.help) },
                { m.horizon.name.lowercase() }, { id -> m.horizon = HorizonPlace.parse(id) },
            ) { true },
            // nor has how the sky is laid onto the screen
            SideMenuItem.Choice(
                PROJECTION, "Projection", R.drawable.ic_menu_projection,
                SkyLens.entries.map { SideMenuItem.Option(it.name.lowercase(), it.label, it.help) },
                { m.lens.name.lowercase() }, { id -> m.lens = SkyLens.parse(id) },
            ) { true },
            SideMenuItem.Toggle("object_info", "Object info", R.drawable.ic_menu_object_info, { m.objectInfo }, { m.objectInfo = it }),
            SideMenuItem.Choice(
                CMB, "Microwave background", R.drawable.ic_menu_cmb,
                CmbChoice.entries.map { SideMenuItem.Option(it.name.lowercase(), it.label, it.help) },
                { m.cmb.name.lowercase() }, { id -> m.cmb = CmbChoice.parse(id) },
            ) { m.cmb != CmbChoice.OFF },
        )
    }

    /** The ids of the icons that open the second column. */
    fun columns(items: List<SideMenuItem>): Set<String> = items.filter { it.opensColumn }.map { it.id }.toSet()
}
