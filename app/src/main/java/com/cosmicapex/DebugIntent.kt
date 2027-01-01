package com.cosmicapex

import android.content.Intent
import com.cosmicapex.ui.labels.GutterLayout
import com.cosmicapex.ui.menu.Panel
import com.cosmicapex.ui.panels.About
import com.cosmicapex.ui.sky.CameraLimits
import com.cosmicapex.ui.sky.HorizonPlace
import com.cosmicapex.ui.sky.SkyLens
import com.cosmicapex.ui.sky.SkyView
import com.cosmicapex.ui.space.SpaceStops
import com.cosmicapex.ui.space.SpaceView
import kotlin.math.log10

/**
 * Lets the start intent put the app in a chosen state, which is what makes screenshots and measurements possible without touching the phone.
 * Only the debug build reads it ([MainActivity] checks `BuildConfig.DEBUG`), so a release build ignores every extra below.
 *
 * - Space view: `adb shell am start -n com.cosmicapex/.MainActivity --es mode space --ei stop 3 --ef dist_ly 2e5 --ef yaw 40 --ef pitch 30`
 *   (`stop` is the index in [SpaceStops], `dist_ly` overrides its distance, `yaw` and `pitch` are in degrees). `--es follow moon:io` follows a
 *   body (planet:jupiter, moon:io, moon), from the distance given; the Earth level follows the Earth.
 * - Sky view, aimed by hand (manual mode): `--ef az 120 --ef alt 30 --ef fov 100` (degrees; any of them may be left out).
 * - Place: `--ef lat 69.65 --ef lon 18.96` (degrees, both together) puts the observer elsewhere, for polar days and nights. It is not saved in
 *   [com.cosmicapex.Settings], but a re-creation of the activity keeps it (review finding R07), and the app neither asks for the location
 *   permission nor listens for real fixes while it is set.
 * - Panels: `--es panel vectors|settings|none`, `--ez explain true` unfolds the note, `--ez about true` shows the About page.
 * - Info card: `--es select lg` opens the card of that id (a vector, landmark or Space object), in the view chosen by `mode`.
 * - Labels: `--es labels off|sides|sides_first|nearest_edge` hides them or chooses where they go, in both views (not saved).
 * - Terminal: `--ez terminal true` opens the debug build's terminal.
 * - Times on the paths of the Sun, the Moon and the planets: `--ez path_times false` writes them only on the chosen body's path (not saved).
 * - Where the crosshair sits: `--es horizon middle|low|lower` (not saved).
 * - The Sky view's projection: `--es projection rectilinear|stereographic|fisheye|equal_area` (not saved); the zoom is pulled in to what it allows.
 * - Side menu of the Sky view: `--ez side_menu true` opens it, `--es side_column grid` with that second column (`stars`, `planets`, `grid` or
 *   `cmb`; another name opens the menu alone). Neither does anything in Space, with a card open or in How to use's tour.
 * - How to use: `--es howto offer` shows its offer (after the intro, if that is asked for too), `--es howto 3` its third step.
 * - Notifications: `--es notify ga|sunset|moon|year` shows the next one of that kind at once; `--el notify_now <ms>` runs the plan as if it
 *   were that moment and shows what it would show. Neither marks anything handled nor touches the alarm, and no clock is changed.
 * - Intro: a start with any of the extras above is for a screenshot or a measurement, so the intro is left out; `--ez intro true` shows it
 *   all the same ([leavesOutIntro]).
 *
 * To check a re-creation (the saved session), start with `-a android.intent.action.MAIN -c android.intent.category.LAUNCHER` as well: a
 * start with `-n` alone makes a task of its own, and the launcher icon then opens a new, empty one instead of bringing it back.
 */
class DebugIntent(
    private val sky: SkyView,
    private val space: SpaceView,
    private val setSensors: (Boolean) -> Unit,
    private val showAbout: () -> Unit,
    private val openPanel: (Panel?) -> Unit,
    private val unfoldExplain: () -> Unit,
    private val setMode: (Boolean) -> Unit,
    private val setPlace: (Double, Double) -> Unit,
    private val select: (String) -> Unit,
    private val showTerminal: () -> Unit,
    private val showHowTo: (String) -> Unit,
    private val showSideMenu: (String?) -> Unit,
    private val notify: (String) -> Unit,
    private val notifyAt: (Long) -> Unit,
) {
    fun apply(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra("about", false)) showAbout()
        if (intent.getBooleanExtra("terminal", false)) showTerminal()
        val az = float(intent, "az")
        val alt = float(intent, "alt")
        val fov = float(intent, "fov")
        if (az != null || alt != null || fov != null) {
            setSensors(false)                                          // aimed by hand, so the sensors must not take the view back
            az?.let { sky.camAz = it.toDouble() }
            alt?.let { sky.camAlt = CameraLimits.clampAlt(it.toDouble()) }
            fov?.let { sky.fovDeg = it.toDouble().coerceIn(15.0, 140.0) }
        }
        val lat = float(intent, "lat")
        val lon = float(intent, "lon")
        if (lat != null && lon != null) setPlace(lat.toDouble().coerceIn(-90.0, 90.0), lon.toDouble().coerceIn(-180.0, 180.0))
        intent.getStringExtra("panel")?.let { name -> openPanel(Panel.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }) }
        if (intent.getBooleanExtra("explain", false)) unfoldExplain()
        intent.getStringExtra("labels")?.let { name ->
            val placement = GutterLayout.Placement.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            if (placement != null || name.equals("off", ignoreCase = true)) {
                sky.showLabels = placement != null; space.showLabels = placement != null
                placement?.let { sky.labelPlacement = it; space.labelPlacement = it }
            }
        }
        if (intent.hasExtra("path_times")) sky.pathTimes = intent.getBooleanExtra("path_times", true)
        intent.getStringExtra("horizon")?.let { name -> HorizonPlace.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { sky.horizonPlace = it } }
        intent.getStringExtra("projection")?.let { name -> SkyLens.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { sky.lens = it } }
        if (intent.getStringExtra("mode") == "space") {
            setMode(true)
            val stop = intent.getIntExtra("stop", -1).takeIf { it in SpaceStops.all.indices }?.let { SpaceStops.all[it] }
            val dist = float(intent, "dist_ly")?.takeIf { it > 0f }?.let { log10(it.toDouble()) } ?: stop?.logDist
            space.setView(
                dist ?: space.camera.logDist,
                yawDeg = float(intent, "yaw")?.toDouble(),
                pitchDeg = float(intent, "pitch")?.toDouble(),
                focus = stop?.focus,
            )
            // a level at a body follows it (the Earth), and `follow` follows a body by its id: planet:jupiter, moon:io, moon
            (intent.getStringExtra("follow") ?: stop?.follows)?.let { space.follow(it) }
        }
        intent.getStringExtra("select")?.let(select)                    // last, because changing the mode closes the card
        val column = intent.getStringExtra("side_column")
        if (intent.getBooleanExtra("side_menu", false) || column != null) showSideMenu(column)
        intent.getStringExtra("howto")?.let(showHowTo)                  // after that: the tour sets up its own view and card
        intent.getStringExtra("notify")?.let(notify)
        if (intent.hasExtra("notify_now")) notifyAt(intent.getLongExtra("notify_now", 0L))
    }

    private fun float(intent: Intent, name: String): Float? = intent.getFloatExtra(name, Float.NaN).takeIf { !it.isNaN() }

    companion object {
        /** Every extra that [apply] reads. */
        val EXTRAS = setOf(
            "about", "terminal", "az", "alt", "fov", "lat", "lon", "panel", "explain", "labels", "mode", "stop", "dist_ly", "yaw", "pitch", "select", "howto",
            "side_menu", "side_column", "path_times", "horizon", "projection", "notify", "notify_now",
        )

        /** Whether a start with these extras leaves out the intro: it does when it gives any of [EXTRAS], unless it asks for the intro. */
        fun leavesOutIntro(extras: Set<String>, introAsked: Boolean) = !introAsked && extras.any { it in EXTRAS }
    }
}
