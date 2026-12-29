package com.cosmicapex

import android.content.Context
import com.cosmicapex.notify.GaEvery
import com.cosmicapex.notify.GaWhere
import com.cosmicapex.notify.NotifyDone
import com.cosmicapex.notify.NotifyKind
import com.cosmicapex.notify.NotifyPlace
import com.cosmicapex.ui.cmb.CmbChoice
import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.labels.GutterLayout
import com.cosmicapex.ui.sky.HorizonPlace
import com.cosmicapex.ui.sky.SkyLayer
import com.cosmicapex.ui.sky.SkyLens
import com.cosmicapex.ui.sky.SkyView

/**
 * What the app remembers between runs, in one place: the last known position and the choices in the settings panel. The keys are the ones
 * the app has always used, so saved values survive an update. The position is stored as floats (about 1 m), which is far more than needed.
 */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("cosmic_apex", Context.MODE_PRIVATE)

    var latitude: Double
        get() = prefs.getFloat("lat", DEFAULT_LAT).toDouble()
        set(v) { prefs.edit().putFloat("lat", v.toFloat()).apply() }

    var longitude: Double
        get() = prefs.getFloat("lon", DEFAULT_LON).toDouble()
        set(v) { prefs.edit().putFloat("lon", v.toFloat()).apply() }

    fun savePosition(lat: Double, lon: Double) {
        prefs.edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()
    }

    /**
     * The last position saved from a real fix, or null before the first one: the notifications are worked out for it. [latitude] and
     * [longitude] give Stockholm until then; a debug build's place is never saved, so it is never this.
     */
    fun savedPlace(): NotifyPlace? = if (prefs.contains("lat") && prefs.contains("lon")) NotifyPlace(latitude, longitude) else null

    /** Whether a kind of notification is on (Settings' switches); all are off until chosen. */
    fun notifyOn(k: NotifyKind): Boolean = prefs.getBoolean("notify_${k.key}", false)

    fun setNotifyOn(k: NotifyKind, on: Boolean) { prefs.edit().putBoolean("notify_${k.key}", on).apply() }

    /** Where the Great Attractor's notification asks for it: automatic until chosen. */
    var notifyGaWhere: GaWhere
        get() = GaWhere.parse(runCatching { prefs.getString("notify_ga_where", null) }.getOrNull())
        set(v) { prefs.edit().putString("notify_ga_where", v.key).apply() }

    /** How often the Great Attractor's notification comes: every day until chosen. */
    var notifyGaEvery: GaEvery
        get() = GaEvery.parse(runCatching { prefs.getString("notify_ga_every", null) }.getOrNull())
        set(v) { prefs.edit().putString("notify_ga_every", v.key).apply() }

    /** The ids of the notifications' events that have been handled (shown or let go of), from the last [NotifyDone.KEEP_MS]. */
    fun notifyDone(): Set<String> = NotifyDone.ids(doneEntries())

    fun addNotifyDone(ids: Collection<String>, nowMs: Long) {
        val before = doneEntries()
        val after = NotifyDone.add(before, ids, nowMs)
        if (after != before) prefs.edit().putStringSet("notify_done", after).apply()
    }

    /** A copy: the set that SharedPreferences gives must not be changed. */
    private fun doneEntries(): Set<String> = HashSet(runCatching { prefs.getStringSet("notify_done", null) }.getOrNull().orEmpty())

    var speedUnit: SpeedUnit
        get() = runCatching { SpeedUnit.valueOf(prefs.getString("unit", null) ?: "KM_S") }.getOrDefault(SpeedUnit.KM_S)
        set(v) { prefs.edit().putString("unit", v.name).apply() }

    /** The info box for the object in the crosshair. */
    var showAimBox: Boolean
        get() = prefs.getBoolean("aim_info", true)
        set(v) { prefs.edit().putBoolean("aim_info", v).apply() }

    var showSunPath: Boolean
        get() = prefs.getBoolean("sun_path", true)
        set(v) { prefs.edit().putBoolean("sun_path", v).apply() }

    /** The hours and the times of rise and set on every path across the sky that is drawn, not only on the chosen body's; on until chosen otherwise. */
    var pathTimes: Boolean
        get() = prefs.getBoolean("path_times", true)
        set(v) { prefs.edit().putBoolean("path_times", v).apply() }

    var showPlanetPaths: Boolean
        get() = prefs.getBoolean("planet_paths", true)
        set(v) { prefs.edit().putBoolean("planet_paths", v).apply() }

    /** The stars of the Sky view in their colours by distance, with a key; off until chosen. */
    var starsByDistance: Boolean
        get() = prefs.getBoolean("stars_by_distance", false)
        set(v) { prefs.edit().putBoolean("stars_by_distance", v).apply() }

    /** Whether a layer of the Sky view is shown (the side menu's switches), saved under the layer's own key: all of them until chosen otherwise. */
    fun layer(l: SkyLayer): Boolean = prefs.getBoolean(l.key, true)

    fun setLayer(l: SkyLayer, shown: Boolean) { prefs.edit().putBoolean(l.key, shown).apply() }

    /** How far down the Sky view's crosshair is (the side menu's "Horizon"), saved by its name in lower case; [HorizonPlace.DEFAULT] until chosen. */
    var horizonPlace: HorizonPlace
        get() = HorizonPlace.parse(runCatching { prefs.getString("horizon", null) }.getOrNull())
        set(v) { prefs.edit().putString("horizon", v.name.lowercase()).apply() }

    /** How the Sky view lays the sky onto the screen (the side menu's "Projection"), saved by its name in lower case; [SkyLens.DEFAULT] until chosen. */
    var lens: SkyLens
        get() = SkyLens.parse(runCatching { prefs.getString("projection", null) }.getOrNull())
        set(v) { prefs.edit().putString("projection", v.name.lowercase()).apply() }

    /** The Sky view's zoom: the degrees it spans across its shorter side, as the last pinch left it (saved when a pinch ends). */
    var skyFovDeg: Double
        get() = prefs.getFloat("sky_fov", SkyView.DEFAULT_FOV_DEG.toFloat()).toDouble().coerceIn(15.0, 140.0)
        set(v) { prefs.edit().putFloat("sky_fov", v.toFloat()).apply() }

    /** The labels at the screen's edges in Sky and Space. */
    var showLabels: Boolean
        get() = prefs.getBoolean("labels", true)
        set(v) { prefs.edit().putBoolean("labels", v).apply() }

    /** Where the labels may go; the side columns first, then the top and bottom rows, until chosen otherwise. */
    var labelPlacement: GutterLayout.Placement
        get() = runCatching { GutterLayout.Placement.valueOf(prefs.getString("label_placement", null) ?: "") }.getOrDefault(GutterLayout.Placement.SIDES_FIRST)
        set(v) { prefs.edit().putString("label_placement", v.name).apply() }

    /** Whether the offer of How to use has been answered: it is offered once, and Settings has it after that. */
    var howToOffered: Boolean
        get() = prefs.getBoolean("how_to_offered", false)
        set(v) { prefs.edit().putBoolean("how_to_offered", v).apply() }

    var cmbChoice: CmbChoice
        get() = CmbChoice.parse(runCatching { prefs.getString("cmb", null) }.getOrNull())
        set(v) { prefs.edit().putString("cmb", v.name.lowercase()).apply() }

    companion object {
        /** Stockholm, used until the first fix. */
        const val DEFAULT_LAT = 59.33f
        const val DEFAULT_LON = 18.07f
    }
}
