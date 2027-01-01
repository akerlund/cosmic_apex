package com.cosmicapex

import android.Manifest
import android.annotation.TargetApi
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Typeface
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.Motions
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Probes
import com.cosmicapex.astro.Vec3
import com.cosmicapex.location.LocationTracker
import com.cosmicapex.notify.GaEvery
import com.cosmicapex.notify.GaSky
import com.cosmicapex.notify.GaWhere
import com.cosmicapex.notify.NotifyCore
import com.cosmicapex.notify.NotifyDone
import com.cosmicapex.notify.NotifyKind
import com.cosmicapex.sensors.OrientationProvider
import com.cosmicapex.sensors.SensorControl
import com.cosmicapex.ui.cmb.CmbChoice
import com.cosmicapex.ui.cmb.CmbLayer
import com.cosmicapex.ui.common.Format
import com.cosmicapex.ui.common.SpeedUnit
import com.cosmicapex.ui.howto.HowToFrame
import com.cosmicapex.ui.howto.HowToOffer
import com.cosmicapex.ui.howto.HowToOverlay
import com.cosmicapex.ui.howto.HowToStep
import com.cosmicapex.ui.howto.HowToTour
import com.cosmicapex.ui.intro.IntroView
import com.cosmicapex.ui.labels.Box
import com.cosmicapex.ui.labels.GutterLayout
import com.cosmicapex.ui.menu.CappedScrollView
import com.cosmicapex.ui.menu.ChoiceRow
import com.cosmicapex.ui.menu.CollapsibleRow
import com.cosmicapex.ui.menu.LinkRow
import com.cosmicapex.ui.menu.MenuBar
import com.cosmicapex.ui.menu.MenuStyle
import com.cosmicapex.ui.menu.Panel
import com.cosmicapex.ui.menu.PanelState
import com.cosmicapex.ui.menu.SegmentedControl
import com.cosmicapex.ui.menu.SettingRow
import com.cosmicapex.ui.menu.SheetBackground
import com.cosmicapex.ui.menu.TopBarButton
import com.cosmicapex.ui.menu.VectorRow
import com.cosmicapex.ui.menu.WordmarkView
import com.cosmicapex.ui.sidemenu.SideMenu
import com.cosmicapex.ui.sidemenu.SideMenuItem
import com.cosmicapex.ui.sidemenu.SideMenuState
import com.cosmicapex.ui.sidemenu.SkyMenuItems
import com.cosmicapex.ui.sidemenu.SkyMenuModel
import com.cosmicapex.ui.panels.About
import com.cosmicapex.ui.panels.AboutPage
import com.cosmicapex.ui.panels.ActionRow
import com.cosmicapex.ui.panels.Card
import com.cosmicapex.ui.panels.Cards
import com.cosmicapex.ui.panels.PanelStyle
import com.cosmicapex.ui.panels.ProcessFigures
import com.cosmicapex.ui.panels.TerminalPage
import com.cosmicapex.ui.search.SearchEntry
import com.cosmicapex.ui.search.SearchPanel
import com.cosmicapex.ui.sky.CameraLimits
import com.cosmicapex.ui.sky.HorizonPlace
import com.cosmicapex.ui.sky.SkyBackdrop
import com.cosmicapex.ui.sky.SkyLayer
import com.cosmicapex.ui.sky.SkyLens
import com.cosmicapex.ui.sky.SkyView
import com.cosmicapex.ui.space.SpaceStops
import com.cosmicapex.ui.space.SpaceView
import com.cosmicapex.ui.space.ZoomRow
import java.io.FileDescriptor
import java.io.PrintWriter
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/** How often the lists and the cards are updated with new numbers. */
private const val PANEL_REFRESH_MS = 250L

/** The narrowest the zoom row may be beside the top bar: about what it has under the bar of an upright phone 411 dp wide. */
private const val ZOOM_ROW_MIN_DP = 390f

/** The lowest a panel is made when the window is very short, so that a row of it still shows. */
private const val PANEL_MIN_DP = 72

/** What an open panel leaves of the view under the top bar, at least: room for a row of labels. */
private const val VIEW_STRIP_DP = 56

/** How long the sky is shown on its own after the intro, before How to use is offered. */
private const val OFFER_DELAY_MS = 400L

/** The motion whose card the tour of How to use opens when it has pointed at none: the best known of them. */
private const val TOUR_CARD = "cmb"

/** The icon of the side menu that How to use points at: a plain switch, the constellations. */
private const val TOUR_ICON = "constellations"

/** How to use's rings: round the crosshair (its own ring is 14 dp) and round a motion's marker; and the zone round the crosshair its box keeps clear of. */
private const val CROSSHAIR_RING_DP = 26f
private const val MARKER_RING_DP = 18f
private const val CROSSHAIR_CLEAR_DP = 48f

// keys of the state saved with the activity (see MainActivity.onSaveInstanceState)
private const val STATE_RATE = "rate"
private const val STATE_MILLIS = "millis"
private const val STATE_SENSORS = "sensors"
private const val STATE_AZ = "az"
private const val STATE_ALT = "alt"
private const val STATE_FOV = "fov"
private const val STATE_SPACE = "space"
private const val STATE_SPACE_CAMERA = "spaceCamera"
private const val STATE_SPACE_FOLLOW = "spaceFollow"
private const val STATE_PANEL = "panel"
private const val STATE_ABOUT = "about"
private const val STATE_TERMINAL = "terminal"
private const val STATE_SELECTED = "selected"
private const val STATE_CARD_OPEN = "cardOpen"
private const val STATE_ENABLED = "enabled"
private const val STATE_DEBUG_PLACE = "debugPlace"
private const val STATE_QUERY = "query"
private const val STATE_GUIDE = "guide"
private const val STATE_HOW_TO = "howTo"
private const val STATE_HOW_TO_FROM_SPACE = "howToFromSpace"
private const val STATE_HOW_TO_VECTOR = "howToVector"
private const val STATE_SIDE_MENU = "sideMenu"
private const val STATE_SIDE_COLUMN = "sideColumn"
private const val STATE_NOTIFY_PENDING = "notifyPending"
private const val STATE_NOTIFY_REFUSED = "notifyRefused"
private const val REQUEST_LOCATION = 1
private const val REQUEST_NOTIFY = 2

class MainActivity : Activity(), OrientationProvider.Listener {

    private lateinit var sky: SkyView
    private lateinit var topBar: View
    private lateinit var sheet: View
    private lateinit var aboutView: AboutPage
    private var terminalView: TerminalPage? = null          // the debug build's terminal; none in a release build
    private lateinit var howToView: HowToOverlay           // How to use: its offer and the boxes of its tour, over everything but About and the terminal
    private val panels = PanelState()       // which panel of the bottom sheet is open: the vectors, the settings or none (never both)
    private lateinit var vectorsPanel: View
    private lateinit var settingsPanel: View
    private lateinit var searchPanel: SearchPanel
    private lateinit var vectorsScroll: CappedScrollView    // the parts of the Vectors and Settings panels that scroll (see capPanels)
    private lateinit var settingsScroll: CappedScrollView
    private lateinit var speedRow: View                     // the unit, above the vectors' list
    private lateinit var menuBar: MenuBar                // the two buttons at the top of the sheet, Vectors and Settings
    private lateinit var explain: CollapsibleRow
    private val vectorRows = mutableMapOf<String, VectorRow>()
    private lateinit var unitControl: SegmentedControl<SpeedUnit>
    private lateinit var labelsRow: SettingRow                              // in Settings, set again when the start intent changes the labels
    private lateinit var placementRow: ChoiceRow<GutterLayout.Placement>
    private lateinit var cmbRow: ChoiceRow<CmbChoice>                       // in Settings, kept in step with the side menu's choice
    private val sideState = SideMenuState()      // the Sky view's side menu: open or not, and its second column
    private lateinit var sideItems: List<SideMenuItem>
    private lateinit var sideMenu: SideMenu
    private lateinit var zoomRow: ZoomRow   // the levels Earth to Cosmos with the marker, under the top bar in the Space view
    private lateinit var subtitle: TextView
    private lateinit var msg: TextView
    private lateinit var info: LinearLayout
    private lateinit var btnSensors: TopBarButton
    private lateinit var btnMode: TopBarButton
    private lateinit var space: SpaceView
    private val cmbLayer = CmbLayer()                   // the Planck map, shared by the Sky and Space views
    private var cmbChoice = CmbChoice.AUTO             // AUTO: only far out in Space; ON / OFF: everywhere (saved)
    private var spaceMode = false
    private lateinit var btnRate: TopBarButton
    private lateinit var orient: OrientationProvider
    private lateinit var sensors: SensorControl

    private val clock = SimClock()
    private lateinit var settings: Settings
    private val ticks = TickScheduler { SystemClock.uptimeMillis() }         // monotonic: the wall clock can be set back

    private val dp by lazy { resources.displayMetrics.density }
    private fun Int.dp() = (this * dp).toInt()
    private fun Float.dp() = (this * dp).toInt()
    private val style by lazy { PanelStyle(this) }

    // ---------------------------------------------------------------- lifecycle
    override fun onCreate(savedInstanceState: Bundle?) {
        // The manifest gives the starting theme, which is what Android shows while the app starts (the icon on the night sky); the window itself
        // has the plain sky behind it.
        setTheme(R.style.Theme_CosmicApex)
        super.onCreate(savedInstanceState)
        // The screen stays on, and is not dimmed, for as long as the app is in front: it is for looking at and is often held still for minutes.
        // The flag belongs to the window, so it ends by itself when you leave the app or turn the screen off by hand. It needs no permission.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        orient = OrientationProvider(getSystemService(Context.SENSOR_SERVICE) as SensorManager, ::displayRotation)
        orient.listener = this
        sensors = SensorControl(orient.available, register = orient::start, unregister = orient::stop)

        sky = SkyView(this).apply { simMillis = clock.millis }
        // the vectors switched on in this session, before the rows of the list are made from them (see onSaveInstanceState)
        savedInstanceState?.getStringArrayList(STATE_ENABLED)?.let { saved -> sky.enabled = saved.filter { id -> Motions.all.any { it.id == id } }.toMutableSet() }
        settings = Settings(this)
        offered = settings.howToOffered
        sky.latDeg = settings.latitude
        sky.lonDeg = settings.longitude
        orient.updateLocation(sky.latDeg, sky.lonDeg)
        sky.onSelect = { select(it) }
        // a tap on the open sky opens or closes the side menu, and closes an open card first (the two are never shown together)
        sky.onEmptyTap = { toggleSideMenu() }
        sky.onCloseCard = { closeCard() }
        sky.onMenuAction = { if (info.visibility == View.VISIBLE) closeCard(); toggleSideMenu() }
        sky.menuOpen = { sideState.open }
        unit = settings.speedUnit
        sky.speedUnit = unit
        sky.showAimBox = settings.showAimBox
        sky.showSunPath = settings.showSunPath
        sky.pathTimes = settings.pathTimes
        sky.horizonPlace = settings.horizonPlace
        sky.lens = settings.lens
        sky.showPlanetPaths = settings.showPlanetPaths
        sky.starsByDistance = settings.starsByDistance
        for (l in SkyLayer.entries) sky.layers[l] = settings.layer(l)
        sky.fovDeg = settings.skyFovDeg
        sky.onZoomed = { settings.skyFovDeg = sky.fovDeg }
        sky.showLabels = settings.showLabels; sky.labelPlacement = settings.labelPlacement

        val root = FrameLayout(this)
        // Do not draw under the status bar, the camera cutout, the navigation bar or the keyboard (the search's field stays above it). Before
        // Android 11 the window is not drawn edge to edge, and adjustResize (in the manifest) makes room for the keyboard.
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            } else insets
        }
        root.addView(sky, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        space = SpaceView(this).apply {
            simMillis = clock.millis
            latDeg = sky.latDeg; lonDeg = sky.lonDeg; speedUnit = unit; visibility = View.GONE
            enabledIds = { sky.enabled }; selectedId = { sky.selected }
            onSelect = { select(it) }
            showLabels = sky.showLabels; labelPlacement = sky.labelPlacement
        }
        root.addView(space, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        cmbChoice = settings.cmbChoice
        applyCmbChoice()
        topBar = buildTopBar().apply { isClickable = true }              // a touch on the bar, gaps too, never reaches the sky behind it
        root.addView(topBar, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
        sideItems = SkyMenuItems.build(skyMenu)
        sideMenu = SideMenu(this, sideItems, sideState).apply {
            // what the menu covers, in the sky's coordinates: no label is drawn under it (the two views lie on each other)
            onBounds = { b ->
                val dx = (left - sky.left).toFloat(); val dy = (top - sky.top).toFloat()
                sky.sideMenuBox = b?.let { Box(it.left + dx, it.top + dy, it.right + dx, it.bottom + dy) }
                if (howToView.isOpen) howToView.requestLayout()          // its box keeps clear of the menu, which is laid out after it
            }
            onChanged = { syncBack() }
        }
        root.addView(sideMenu, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        msg = TextView(this).apply {
            setTextColor(0xFFFFD98A.toInt()); textSize = 13f; visibility = View.GONE; isClickable = true
            background = style.rounded(0xCC281C00.toInt(), 10); setPadding(10.dp(), 8.dp(), 10.dp(), 8.dp())
        }
        // The card: a scrolling body over a row of actions that stays in view. The row runs from edge to edge, so the card clips it to its round corners.
        info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE; isClickable = true
            background = style.rounded(0xF00A1026.toInt(), 14); clipToOutline = true
        }
        sky.cardBottom = { if (info.visibility == View.VISIBLE) (info.bottom - sky.top).toFloat() else null }
        sky.cardBox = {
            if (info.visibility != View.VISIBLE) null
            else Box((info.left - sky.left).toFloat(), (info.top - sky.top).toFloat(), (info.right - sky.left).toFloat(), (info.bottom - sky.top).toFloat())
        }
        root.addView(info, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP).apply { setMargins(12.dp(), 72.dp(), 12.dp(), 0) })
        // The message box is added after the card so that it is drawn on top of it.
        root.addView(msg, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP).apply { setMargins(12.dp(), 72.dp(), 12.dp(), 0) })
        sheet = buildSheet()
        root.addView(sheet, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        // On a phone on its side the view gets the whole screen: the top bar (with the Space view's levels), the menu bar and its lists are left
        // out, and they are back when the phone is turned upright (turning re-creates the activity, and an open panel is taken up again). Zoom is
        // then by pinching. A tablet keeps them, as it is often held so.
        if (onItsSide()) { topBar.visibility = View.GONE; sheet.visibility = View.GONE; space.levelsAbove = false }
        // The card ends above the bottom menu, so that a tall card (large text on a small screen) scrolls and its actions stay in reach.
        sheet.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val lp = info.layoutParams as FrameLayout.LayoutParams
            val margin = bottom - top + 8.dp()
            if (lp.bottomMargin != margin) info.post { lp.bottomMargin = margin; info.layoutParams = lp }
        }
        howToView = HowToOverlay(this).apply { locate = ::locateHowTo }
        root.addView(howToView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        aboutView = AboutPage(this).apply { onOpenChanged = { applyScene() } }
        root.addView(aboutView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (BuildConfig.DEBUG) terminalView = TerminalPage(this).also { root.addView(it, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        // The sky view needs to know what the top bar and the open panel cover, so that labels end up outside them.
        val safeAreas = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateSafeAreas(); capPanels() }
        topBar.addOnLayoutChangeListener(safeAreas); sheet.addOnLayoutChangeListener(safeAreas)
        sky.addOnLayoutChangeListener(safeAreas); space.addOnLayoutChangeListener(safeAreas)
        setContentView(root)
        if (savedInstanceState != null) restoreState(savedInstanceState)      // the start intent was for the first start, not for a re-creation
        else if (BuildConfig.DEBUG) {
            DebugIntent(
                sky, space,
                setSensors = { setSensors(it) }, showAbout = { aboutView.show() },
                openPanel = { panels.open = it; applyPanels() }, unfoldExplain = { explain.setExpanded(true) }, setMode = ::setMode, setPlace = ::setPlace,
                select = ::select, showTerminal = { terminalView?.show() }, showHowTo = ::debugHowTo, showSideMenu = ::debugSideMenu,
                notify = { NotifyCore.debugShow(this, it) }, notifyAt = { NotifyCore.debugRun(this, it) },
            ).apply(intent)
            labelsRow.setChecked(sky.showLabels); placementRow.select(sky.labelPlacement)   // shown as chosen, but not saved
        }

        if (!orient.available) toast("This phone has no rotation sensor. Drag with your finger to look around (manual mode).")
        if (!debugPlace) requestLocation()
        // a tap on a notification: what it tells of, once the sensors run (onResume; the intro is left out for it); the plan runs at every
        // start of the app
        val fromNotification = savedInstanceState == null && NotifyDone.target(intent?.getStringExtra(NotifyCore.EXTRA_TARGET)) != null
        if (fromNotification) pendingTarget = intent
        if (savedInstanceState == null) NotifyCore.runInBackground(this, "start")

        // The intro, on a start of the app: not when the activity is made anew (the phone was turned), not for a start of the debug build that
        // sets up a screenshot, and not with a screen reader, for which it is only a picture in the way.
        // Such a start is not offered How to use either (see offerDue).
        setUp = BuildConfig.DEBUG && DebugIntent.leavesOutIntro(intent?.extras?.keySet().orEmpty(), intent?.getBooleanExtra("intro", false) == true)
        if (savedInstanceState == null && !setUp && !fromNotification && !accessibility.isTouchExplorationEnabled) {
            introShowing = true
            IntroView.showOver(window.decorView as ViewGroup) { introShowing = false }
            // From Android 12 the system's splash screen would fade out over the intro, which begins with the same picture: it goes at once instead.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashScreen.setOnExitAnimationListener { it.remove() }
        }
        val size = "${resources.displayMetrics.widthPixels} × ${resources.displayMetrics.heightPixels} px"
        DebugLog.write(
            (if (savedInstanceState == null) "Started" else "Made anew from the saved session") +
                ": " + (if (onItsSide()) "on its side" else "upright") + ", " + size,
        )
    }

    // ---------------------------------------------------------------- saved state
    // A change of dark mode, font size, display size or language re-creates the activity, and so does the system when it ends the app in the
    // background and the user comes back. What the user set up in this session is saved here and taken up again in onCreate (review finding
    // N03). The settings that last between sessions are in [Settings]; the place comes back from there.
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt(STATE_RATE, clock.index); out.putLong(STATE_MILLIS, clock.millis)
        out.putBoolean(STATE_SENSORS, sensors.wanted)
        // the pose turned by hand also when the sensors are wanted, for a phone whose sensor could not be started (manual fallback)
        out.putDouble(STATE_AZ, sky.camAz); out.putDouble(STATE_ALT, sky.camAlt); out.putDouble(STATE_FOV, sky.fovDeg)
        out.putStringArrayList(STATE_ENABLED, ArrayList(sky.enabled))
        out.putBoolean(STATE_SPACE, spaceMode)
        val cam = space.camera
        out.putDoubleArray(STATE_SPACE_CAMERA, doubleArrayOf(cam.focus.x, cam.focus.y, cam.focus.z, cam.logDist, cam.yawDeg, cam.pitchDeg))
        out.putString(STATE_SPACE_FOLLOW, space.followedId)
        out.putString(STATE_PANEL, panels.open?.name)
        out.putString(STATE_QUERY, searchPanel.query)
        if (sky.guiding) out.putString(STATE_GUIDE, guideId)
        out.putBoolean(STATE_ABOUT, aboutView.isOpen)
        out.putBoolean(STATE_TERMINAL, terminalView?.isOpen == true)
        // the selection and its card apart: Aim there and Fly there hide the card and keep the selection
        out.putString(STATE_SELECTED, sky.selected)
        out.putBoolean(STATE_CARD_OPEN, info.visibility == View.VISIBLE)
        if (BuildConfig.DEBUG && debugPlace) out.putDoubleArray(STATE_DEBUG_PLACE, doubleArrayOf(sky.latDeg, sky.lonDeg))
        // the step of How to use's tour that is shown; its offer is not kept, as it comes back by itself until it is answered
        // the side menu as it is, in Sky; a step of the tour sets up its own
        if (tour == null && !spaceMode && sideState.open) { out.putBoolean(STATE_SIDE_MENU, true); out.putString(STATE_SIDE_COLUMN, sideState.column) }
        out.putString(STATE_NOTIFY_PENDING, notifyPending?.key); out.putBoolean(STATE_NOTIFY_REFUSED, notifyRefused)
        tour?.let { out.putString(STATE_HOW_TO, it.step.name); out.putBoolean(STATE_HOW_TO_FROM_SPACE, tourFromSpace); out.putString(STATE_HOW_TO_VECTOR, tourVector) }
    }

    private fun restoreState(b: Bundle) {
        // a place given by the debug start intent stays in force, so that no permission is asked for and no real fix is listened to
        if (BuildConfig.DEBUG) b.getDoubleArray(STATE_DEBUG_PLACE)?.takeIf { it.size == 2 }?.let { setPlace(it[0], it[1]) }
        clock.restore(b.getInt(STATE_RATE), b.getLong(STATE_MILLIS))
        notifyPending = NotifyKind.entries.firstOrNull { it.key == b.getString(STATE_NOTIFY_PENDING) }
        notifyRefused = b.getBoolean(STATE_NOTIFY_REFUSED)
        sky.simMillis = clock.millis; space.simMillis = clock.millis
        if (!b.getBoolean(STATE_SENSORS, true)) setSensors(false)
        sky.camAz = b.getDouble(STATE_AZ, sky.camAz); sky.camAlt = CameraLimits.clampAlt(b.getDouble(STATE_ALT, sky.camAlt))
        sky.fovDeg = b.getDouble(STATE_FOV, sky.fovDeg).coerceIn(15.0, 140.0)
        // Space's camera in either view, so that it is where it was when Space is opened again
        b.getDoubleArray(STATE_SPACE_CAMERA)?.takeIf { it.size == 6 }?.let { v -> space.setView(v[3], v[4], v[5], Vec3(v[0], v[1], v[2])) }
        b.getString(STATE_SPACE_FOLLOW)?.let { space.follow(it) }      // the body it followed, after the view, which ends the following
        if (b.getBoolean(STATE_SPACE)) setMode(true)
        b.getString(STATE_QUERY)?.let { searchPanel.query = it }
        b.getString(STATE_GUIDE)?.let { id -> if (sky.useSensors) cardFor(id)?.let(::guideSky) }    // turning the phone does not lose the way
        b.getString(STATE_PANEL)?.let { name -> panels.open = Panel.entries.firstOrNull { it.name == name }; applyPanels() }
        if (b.getBoolean(STATE_ABOUT)) aboutView.show()
        if (b.getBoolean(STATE_TERMINAL)) terminalView?.show()
        if (!spaceMode && b.getBoolean(STATE_SIDE_MENU) && b.getString(STATE_HOW_TO) == null) {
            sideState.restore(true, b.getString(STATE_SIDE_COLUMN), SkyMenuItems.columns(sideItems)); sideMenu.sync(animate = false)
        }
        // last, because changing the mode closes the card
        b.getString(STATE_SELECTED)?.let { id -> if (b.getBoolean(STATE_CARD_OPEN)) select(id) else if (cardFor(id) != null) sky.selected = id }
        // the tour after that, as it sets up its own view and card
        b.getString(STATE_HOW_TO)?.let { name -> HowToStep.entries.firstOrNull { it.name == name } }?.let { step ->
            tourVector = b.getString(STATE_HOW_TO_VECTOR)
            tourFromSpace = b.getBoolean(STATE_HOW_TO_FROM_SPACE)
            tour = HowToTour(HowToStep.forPhone(orient.available), step)
            showTourStep(animate = false)
        }
    }

    /**
     * The debug build's terminal as text, for a computer: `adb shell dumpsys activity com.cosmicapex/.MainActivity terminal` gives its figures
     * (the CPU since the previous reading of this kind) and all its lines. Any other dump is Android's own.
     */
    override fun dump(prefix: String, fd: FileDescriptor?, writer: PrintWriter, args: Array<out String>?) {
        if (!BuildConfig.DEBUG || args?.firstOrNull() != "terminal") return super.dump(prefix, fd, writer, args)
        writer.write(dumpFigures.read() + "\n\n" + DebugLog.lines().joinToString("\n") + "\n")
        writer.flush()
    }

    private val dumpFigures by lazy { ProcessFigures() }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (!debugPlace && location.hasPermission()) location.start()      // the updates stop in onPause
        showRate()
        applyScene()
        showPendingTarget()                                               // after applyScene, which starts the sensors
        refreshNotify()                                                   // the permission or a channel may have changed meanwhile
    }

    /**
     * The intent of a tap on a notification, until the activity is resumed with its sensors running: before that (in onCreate, or in
     * onNewIntent for an activity that is stopped or made anew) the view is in manual mode, so the Sky would be turned and the card left
     * open, and the sensors would then take the view over, with no arrow to show the way.
     */
    private var pendingTarget: Intent? = null

    private fun showPendingTarget() { pendingTarget?.let { pendingTarget = null; openTarget(it) } }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingTarget = intent
        if (resumed) showPendingTarget()
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        applyScene()
        location.stop()
    }

    // ---------------------------------------------------------------- the work behind the screen
    private val scene = SceneGate()
    private var resumed = false

    /**
     * Starts or stops the rotation sensor, the clock and the frame loop as the activity is resumed or paused and About opens or closes: About
     * covers the whole screen, so nothing behind it needs to be measured or drawn. The time-lapse waits meanwhile, as it does in a pause.
     */
    private fun applyScene() {
        when (scene.update(resumed, aboutView.isOpen)) {
            SceneGate.Change.START -> {
                if (!spaceMode) setSensors(sensors.wanted)
                clock.resume()
                sky.removeCallbacks(tickRunnable)
                tick()
            }
            SceneGate.Change.STOP -> {
                sky.removeCallbacks(tickRunnable)
                orient.stop()
            }
            SceneGate.Change.NONE -> Unit
        }
        // The frame loop keeps Back in step while it runs. Without it Back must still close About, also when the activity starts or is
        // taken up again with About open, which is no change of the scene at all (it is stopped from the start).
        if (!scene.running) syncBack()
    }

    private val tickRunnable = Runnable { tick() }

    private fun updateSafeAreas() {
        // Measured from the view that is shown: the other one is GONE and gets no layout, so when the app starts straight in Space
        // (the start intent) the sky's bounds are still zero and the readout at the bottom would end up under the bar.
        val shown = if (spaceMode) space else sky
        sky.safeTop = if (topBar.visibility == View.VISIBLE) max(0, topBar.bottom - shown.top).toFloat() else 0f
        sky.safeBottom = if (sheet.visibility == View.VISIBLE) max(0, shown.bottom - sheet.top).toFloat() else 0f
        space.safeTop = sky.safeTop; space.safeBottom = sky.safeBottom
        // The cards sit just under the top bar, whatever its height (in the Space view it holds the zoom row too), or at the top on a phone on its
        // side, which has no top bar. They are as wide as the screen less their margins, but in a landscape window they keep to the left of the
        // middle, so that the crosshair (Sky) or the focus (Space) stays in view, and they are never wider than reads well.
        val below = if (topBar.visibility == View.VISIBLE) topBar.bottom - (topBar.parent as View).paddingTop + 2.dp() else 8.dp()
        updateMenuBand()
        val wide = if (shown.width > shown.height) min(shown.width / 2 - 36.dp(), 560.dp()) else MATCH_PARENT
        // This runs while the views are laid out. A layout asked for now would be lost for the card, which is laid out after the view that
        // changed and clears the request as it is, keeping the width it was measured with: a card open at the first layout (a start that opens
        // it, or the activity made anew with it open, as when the phone is turned) stayed as wide as the screen. So it is asked for afterwards.
        for (v in listOf(info, msg)) (v.layoutParams as FrameLayout.LayoutParams).let {
            if (it.topMargin != below || it.width != wide) { it.topMargin = below; it.width = wide; v.post { v.requestLayout() } }
        }
    }

    /**
     * The band the side menu keeps to: under the top bar (8 dp from the top on a phone on its side, which has none), and above the bottom
     * sheet and the key to the stars' colours when it is shown.
     */
    private fun updateMenuBand() {
        val top = if (topBar.visibility == View.VISIBLE) topBar.bottom - sideMenu.top + 6.dp() else 8.dp()
        val key = if (sky.starsByDistance && sky.layers[SkyLayer.STARS]) (SkyBackdrop.KEY_DP * dp).toInt() else 0
        val bottom = (if (sheet.visibility == View.VISIBLE) sheet.top - sideMenu.top else sideMenu.height) - key - 8.dp()
        sideMenu.setBand(top, bottom)
    }

    /**
     * A phone (not a tablet: its shorter side is under 600 dp) in a landscape window of its own. A window in split screen is left out: on an
     * upright phone it is landscape too, and turning the phone would not bring the menus back.
     */
    private fun onItsSide(): Boolean = !isInMultiWindowMode &&
        resources.configuration.let { it.orientation == Configuration.ORIENTATION_LANDSCAPE && it.smallestScreenWidthDp < 600 }

    /**
     * A panel is at most 46 % of the screen's height, and scrolls if it needs more. In a short window (split screen, a tablet on its side) it also leaves a strip
     * of the view under the top bar, for a row of labels: what scrolls gets the room the window has under the top bar, less that strip, the menu
     * bar and what is above the list.
     */
    private fun capPanels() {
        val root = sheet.parent as View
        val room = root.height - root.paddingTop - root.paddingBottom - topBar.height - menuBar.height - VIEW_STRIP_DP.dp()
        if (room <= 0) return                                                   // not laid out yet
        val screen = (resources.displayMetrics.heightPixels * 0.46).toInt()
        vectorsScroll.maxPx = min(screen, room - max(speedRow.height, 48.dp())).coerceAtLeast(PANEL_MIN_DP.dp())
        searchPanel.scroll.maxPx = min(screen, room - max(searchPanel.input.height + 10.dp(), 56.dp())).coerceAtLeast(PANEL_MIN_DP.dp())
        settingsScroll.maxPx = min(screen, room).coerceAtLeast(PANEL_MIN_DP.dp())
    }

    /** Shows the open panel of the bottom sheet (at most one) and moves the marker under the open button. Closed, only the bar is left. */
    private fun applyPanels() {
        vectorsPanel.visibility = if (panels.isOpen(Panel.VECTORS)) View.VISIBLE else View.GONE
        settingsPanel.visibility = if (panels.isOpen(Panel.SETTINGS)) View.VISIBLE else View.GONE
        searchPanel.visibility = if (panels.isOpen(Panel.SEARCH)) View.VISIBLE else View.GONE
        if (!panels.isOpen(Panel.SEARCH)) searchPanel.stopTyping()
        menuBar.setOpen(panels.open)
    }

    /** Switches between the sky seen from Earth and the view from outside (planets, galaxies, vectors as arrows). */
    private fun setMode(toSpace: Boolean) {
        spaceMode = toSpace
        DebugLog.write(if (toSpace) "Space view" else "Sky view")
        if (toSpace) sky.stopGuide()                // the way to a target in the sky is for the Sky view; Space flies there instead
        if (toSpace) closeSideMenu(animate = false) // the side menu is the Sky view's
        // The sky is for looking at: the open panel goes away when you switch to it, and comes back with Space if it was the switch that hid it.
        if (toSpace) panels.enterSpace() else panels.enterSky()
        applyPanels()
        zoomRow.visibility = if (toSpace) View.VISIBLE else View.GONE
        space.visibility = if (toSpace) View.VISIBLE else View.GONE
        sky.visibility = if (toSpace) View.GONE else View.VISIBLE
        btnMode.label = if (toSpace) "Space" else "Sky"
        btnMode.setIconResource(if (toSpace) R.drawable.ic_space else R.drawable.ic_sky)
        btnSensors.isEnabled = !toSpace         // the sensors only steer the sky: dimmed in Space, so the buttons stay where they are
        if (toSpace) orient.stop() else setSensors(sensors.wanted)
        info.visibility = View.GONE
    }

    private fun tick() {
        syncBack()
        val wasLimited = clock.limited
        val hadProbes = Probes.covers(sky.simMillis)
        sky.simMillis = clock.tick()
        space.simMillis = sky.simMillis
        space.skySecondsPerSecond = if (clock.advancingFast) clock.rate.factor.toDouble() else 1.0
        val probesChanged = hadProbes != Probes.covers(sky.simMillis)
        if (wasLimited != clock.limited) {
            showRate()
            if (clock.limited) toast("Planet model limit reached. Tap Limit to return to now.")
        } else if (probesChanged && hadProbes) toast("Voyager markers hidden. Positions cover ${Probes.RANGE}.")
        // The sky follows the sensors every frame. Space only needs a new picture when something changes (a touch, a glide, a fast clock); otherwise
        // four a second is plenty for the slowly moving planets. It used to redraw every frame, which made the heavy scales lag. The one thing that
        // asks for more is the light on the arrows (see SpaceView.frameIntervalMs): a frame at a time while a point of light is in view, and no more.
        if (spaceMode) zoomRow.setZoom(space.camera.logDist)          // the marker goes where the camera's own zoom says, every frame
        val due = ticks.next(spaceMode, !clock.advancingFast, space.frameIntervalMs, PANEL_REFRESH_MS)
        if (!spaceMode) { if (clock.advancingFast) sky.markActive(); sky.redrawIfDue() }
        else if (due.drawSpace) space.invalidate()
        if (due.refreshPanels || probesChanged || wasLimited != clock.limited) { refreshList(); refreshInfo(); refreshSubtitle(); describeView() }
        // a label moves with the sky, and the side menu's icon comes into place as the menu is laid out
        if (howToView.isOpen) { if (tour?.step?.target.let { it == HowToStep.Target.VECTOR || it == HowToStep.Target.SIDE_MENU }) howToView.track() }
        else if (!offerPosted && offerDue()) { offerPosted = true; sky.postDelayed(offerRunnable, OFFER_DELAY_MS) }
        if (!isFinishing) sky.postOnAnimation(tickRunnable)
    }

    private val accessibility by lazy { getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager }

    /**
     * Gives the drawn view on show a text for screen readers (review finding N09): where the sky looks and what is aimed at, or the Space level.
     * Only while an accessibility service is on, and only when the text changes, so that nothing is made four times a second for no one.
     */
    private fun describeView() {
        if (!accessibility.isEnabled) return
        val view: View = if (spaceMode) space else sky
        val text = if (spaceMode) space.describe() else sky.describe()
        if (view.contentDescription?.toString() != text) view.contentDescription = text
    }

    // ---------------------------------------------------------------- Back
    /**
     * What Back does now: About or the terminal, then How to use, then the side menu or the card, then the open panel, then Space; with none of them open it leaves the app as
     * usual.
     */
    private fun backStep() = BackStep.next(
        aboutOpen = aboutView.isOpen, cardOpen = info.visibility == View.VISIBLE, panelOpen = panels.open != null && sheet.visibility == View.VISIBLE, inSpace = spaceMode,
        guiding = !spaceMode && sky.guiding, terminalOpen = terminalView?.isOpen == true, howToOpen = howToView.isOpen,
        sideMenuOpen = !spaceMode && sideState.open,
    )

    private fun goBack(step: BackStep) {
        when (step) {
            BackStep.CLOSE_ABOUT -> aboutView.hide()
            BackStep.CLOSE_TERMINAL -> terminalView?.hide()
            BackStep.CLOSE_HOW_TO -> if (tour != null) endTour() else declineOffer()
            BackStep.CLOSE_SIDE_MENU -> { sideState.back(); sideMenu.sync() }
            BackStep.CLOSE_CARD -> closeCard()
            BackStep.CLOSE_PANEL -> { panels.open?.let { panels.toggle(it) }; applyPanels() }
            BackStep.STOP_GUIDE -> sky.stopGuide()
            BackStep.LEAVE_SPACE -> setMode(false)
            BackStep.EXIT -> Unit
        }
    }

    /**
     * Android 13 and newer: the app opts in to the back callback (`enableOnBackInvokedCallback` in the manifest), and the callback is registered
     * only while there is something to close. With nothing open the system's own Back runs, with its animation back to the home screen. [tick]
     * keeps the registration in step every frame. That catches every way a layer opens or closes, About's own Close button among them, without
     * a hook in each.
     */
    private var backCallback: OnBackInvokedCallback? = null

    private fun syncBack() { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) syncBackCallback() }

    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private fun syncBackCallback() {
        val wanted = backStep() != BackStep.EXIT
        val registered = backCallback
        if (wanted && registered == null) {
            backCallback = OnBackInvokedCallback { goBack(backStep()) }
                .also { onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, it) }
        } else if (!wanted && registered != null) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(registered)
            backCallback = null
        }
    }

    /** Android 12 and older: Back arrives here. From Android 13 the callback above takes it, and the system no longer calls this. */
    @Deprecated("Back on Android 12 and older; Android 13 and newer use syncBack")
    override fun onBackPressed() {
        val step = backStep()
        @Suppress("DEPRECATION")
        if (step == BackStep.EXIT) super.onBackPressed() else goBack(step)
    }

    // ---------------------------------------------------------------- sensors
    override fun onPose(pose: OrientationProvider.Pose) { sky.sensorPose = pose }

    override fun onAccuracy(accuracy: Int) {
        if (accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW && sky.useSensors)
            toast("The compass needs calibration: draw a figure eight in the air with the phone and keep it away from metal.")
    }

    /** The display's rotation in quarter turns, which the sensor axes do not follow (see `PoseMath.upAndForward`). */
    @Suppress("DEPRECATION")
    private fun displayRotation() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display.rotation else windowManager.defaultDisplay.rotation

    /** [on] is also what comes back at the next resume, so a debug start intent that aims by hand is not undone by `onResume`. */
    private fun setSensors(on: Boolean) {
        sky.useSensors = sensors.want(on)
        if (!sky.useSensors) sky.sensorPose = null               // an old pose must not steer the view when the sensors are on again
        if (on && !sky.useSensors && orient.available) toast("The rotation sensor could not be started. Drag with your finger to look around (manual mode).")
        btnSensors.label = if (sky.useSensors) "Sensors" else "Manual"  // the text shows the mode, no colour marking
    }

    // ---------------------------------------------------------------- location
    private val location = LocationTracker(this) { setLocation(it) }

    /** Asks for the permission if it is missing. With it, [onResume] starts the updates (and [onPause] stops them). */
    private fun requestLocation() {
        if (!location.hasPermission()) { permissionPending = true; requestPermissions(LocationTracker.PERMISSIONS, REQUEST_LOCATION) }
    }

    /** The location permission has been asked for and not yet answered: How to use waits, as the system's question is over the app. */
    private var permissionPending = false

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == REQUEST_NOTIFY) return answerNotify(res)               // its own question, before the location's
        permissionPending = false
        when (LocationTracker.outcome(res)) {
            LocationTracker.Companion.Outcome.GRANTED -> location.start()
            LocationTracker.Companion.Outcome.DENIED -> toast("Without location access the last saved position is used (default: Stockholm).")
            LocationTracker.Companion.Outcome.INTERRUPTED -> Unit      // an empty result is a cancelled request, not a refusal
        }
    }

    private var debugPlace = false

    /** The debug start intent's observer: shown everywhere like a position fix, but not saved. While it is set the app neither asks for the location permission nor listens for fixes. */
    private fun setPlace(latDeg: Double, lonDeg: Double) {
        debugPlace = true
        sky.latDeg = latDeg; sky.lonDeg = lonDeg
        space.latDeg = latDeg; space.lonDeg = lonDeg
        orient.updateLocation(latDeg, lonDeg)
        refreshSubtitle()
    }

    private fun setLocation(l: Location) {
        sky.latDeg = l.latitude; sky.lonDeg = l.longitude
        space.latDeg = l.latitude; space.lonDeg = l.longitude
        orient.updateLocation(l.latitude, l.longitude, l.altitude)
        val first = settings.savedPlace() == null
        settings.savePosition(l.latitude, l.longitude)
        refreshSubtitle()
        if (first) refreshNotify()                                         // the notifications can be switched on now
    }

    // ---------------------------------------------------------------- UI
    private fun buildTopBar(): View {
        // The layout of assets/brand/header.html: on the left the wordmark with the coordinates under it, on the right three buttons, each an
        // icon with its label under it. Sizes follow the width of the screen, as the mock-up's container units do; in a landscape window they
        // follow its height, the shorter side, so that the bar is as large as with the phone upright and does not fill a short screen.
        val widthDp = min(resources.configuration.screenWidthDp, resources.configuration.screenHeightDp).toFloat()
        // A window wide enough for the bar and the zoom row side by side has them in one row (a phone or tablet on its side); otherwise the
        // zoom row is under the bar. The zoom row is given at least the width it has under the bar of an upright phone.
        val oneRow = resources.configuration.screenWidthDp >= widthDp + ZOOM_ROW_MIN_DP
        val narrow = widthDp < 355f
        val iconDp = TopBarButton.iconSizeDp(widthDp); val textSp = TopBarButton.textSizeSp(widthDp)
        val gap = (widthDp * 0.02f * dp).toInt()
        val sidePad = (widthDp * 0.026f * dp).toInt()
        val vertPad = (widthDp * 0.021f).coerceIn(7f, 20f).dp()
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(sidePad, vertPad, sidePad, vertPad)
        }
        // brand column: the wordmark as wide as the column, the coordinates under it
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, min(1.3f * widthDp / 100f, 11f).dp(), 0, 0)
            // The wordmark draws outside its own bounds: the star's light below the letters, and the apex of the A up into this column's
            // top padding. A column clips its children to its padding unless told not to, whatever clipChildren says.
            clipChildren = false; clipToPadding = false
        }
        brand.addView(WordmarkView(this).apply {
            contentDescription = "Cosmic Apex"
            setOnClickListener { aboutView.show() }      // tap the logo for the About page
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        subtitle = TextView(this).apply {
            textSize = textSp.coerceAtLeast(10f) - 0.8f; setTextColor(0xFFA0B6F1.toInt()); letterSpacing = 0.025f; maxLines = 2; includeFontPadding = false
        }
        brand.addView(subtitle, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = min(1.05f * widthDp / 100f, 9f).dp() })
        val brandShare = if (narrow) 36f else 39f; val toolsShare = if (narrow) 58f else 55f

        btnMode = TopBarButton(this, R.drawable.ic_sky, "Sky", iconDp, textSp).apply { setOnClickListener { setMode(!spaceMode) } }
        btnSensors = TopBarButton(this, R.drawable.ic_sensors, "Sensors", iconDp, textSp).apply { setOnClickListener { setSensors(!sky.useSensors) } }
        btnRate = TopBarButton(this, R.drawable.ic_real_time, clock.rates[0].label, iconDp, textSp).apply {
            setOnClickListener { changeRate(returnToNow = false) }
            setOnLongClickListener { changeRate(returnToNow = true); true }
        }
        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val w = if (narrow) floatArrayOf(0.8f, 1f, 1.2f) else floatArrayOf(0.87f, 1f, 1.13f)
        tools.addView(btnMode, LinearLayout.LayoutParams(0, WRAP_CONTENT, w[0]))
        tools.addView(btnSensors, LinearLayout.LayoutParams(0, WRAP_CONTENT, w[1]))
        tools.addView(btnRate, LinearLayout.LayoutParams(0, WRAP_CONTENT, w[2]))
        // The levels of the Space view under the buttons, on the same dark ground; a tap flies where the old stop buttons flew.
        zoomRow = ZoomRow(this, SpaceStops.all, intArrayOf(
            R.drawable.ic_zoom_earth, R.drawable.ic_zoom_planets, R.drawable.ic_zoom_stars, R.drawable.ic_zoom_galaxy,
            R.drawable.ic_zoom_group, R.drawable.ic_zoom_virgo, R.drawable.ic_zoom_cosmos,
        )) { space.flyToStop(it) }.apply { visibility = View.GONE }
        if (oneRow) {
            // the wordmark and the buttons as wide as on an upright screen of this height, and the zoom row between them (empty in Sky)
            val inner = widthDp * dp - 2 * sidePad - gap
            bar.setBackgroundColor(0xB3050816.toInt())
            bar.addView(brand, LinearLayout.LayoutParams((inner * brandShare / 94f).toInt(), WRAP_CONTENT))
            bar.addView(FrameLayout(this).apply { addView(zoomRow, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER_VERTICAL)) },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = gap })
            bar.addView(tools, LinearLayout.LayoutParams((inner * toolsShare / 94f).toInt(), WRAP_CONTENT).apply { marginStart = gap })
            return bar
        }
        bar.addView(brand, LinearLayout.LayoutParams(0, WRAP_CONTENT, brandShare))
        bar.addView(tools, LinearLayout.LayoutParams(0, WRAP_CONTENT, toolsShare).apply { marginStart = gap })
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(0xB3050816.toInt())
            addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(zoomRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    private fun changeRate(returnToNow: Boolean) {
        val hadProbes = Probes.covers(sky.simMillis)
        if (returnToNow) clock.backToNow() else clock.nextRate()
        sky.simMillis = clock.millis
        space.simMillis = clock.millis
        if (spaceMode) space.invalidate() else sky.invalidate()
        showRate()
        refreshList(); refreshInfo(); refreshSubtitle()
        toast(when {
            clock.limited -> "Planet model limit reached. Dates are limited to 1800–2050."
            clock.isRealTime -> "Back to real time."
            hadProbes && !Probes.covers(clock.millis) -> "Voyager markers hidden. Positions cover ${Probes.RANGE}."
            else -> "Time-lapse: ${clock.rate.label} (sky time per real second). Tap again to go faster, long-press to return to now."
        })
    }

    /** Shows the time rate on its button: the rate as the label, and the button lit while time is not running in real time. */
    private fun showRate() {
        btnRate.label = clock.label; btnRate.highlighted = !clock.isRealTime
        btnRate.setIconResource(if (clock.isRealTime) R.drawable.ic_real_time else R.drawable.ic_time_lapse)      // the green point is real time's; a time-lapse has none
    }

    /**
     * The bottom sheet: the menu bar (Vectors, Search and Settings) on top of the one panel that is open. Only one panel is open at a time, and the bar stays
     * where it is while the panel scrolls. The design's measurements are in `assets/brand/reference/bottom-menus-layout.svg`.
     */
    private fun buildSheet(): View {
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = SheetBackground(dp)
            isClickable = true                                          // a touch on the sheet is never passed on to the sky behind it
        }
        val cap = (resources.displayMetrics.heightPixels * 0.46).toInt()      // until the first layout: then see capPanels
        val side = 16.dp()

        // ---- Vectors: the unit stays at the top while the list scrolls
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(side, 0, side, 12.dp()) }
        for (v in Motions.all) {
            val row = VectorRow(
                this, v.id, v.name, v.color, v.id in sky.enabled,
                onChoose = { on -> if (on) sky.enabled += v.id else sky.enabled -= v.id },
                onDetails = { select(v.id) },
            )
            vectorRows[v.id] = row
            list.addView(row)
        }
        explain = CollapsibleRow(
            this, R.drawable.ic_menu_info, "How these speeds add up",
            About.FRAMES_NOTE + "\n\nTouch a row to show or hide that vector, and touch and hold it for its details. The thin coloured line under a row is its speed on a " +
                "logarithmic scale, from 0.01 km/s (nothing) to 1,000 km/s (the whole width): every tenfold step is the same length.",
        )
        list.addView(explain)
        unitControl = SegmentedControl(this, SpeedUnit.entries, { it.label }, { "Show speeds in ${it.spoken}" }) { u ->
            unit = u; sky.speedUnit = unit; space.speedUnit = unit
            settings.speedUnit = unit
            refreshList(); refreshInfo(); sky.invalidate()
        }.also { it.select(unit) }
        val speedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(side, 0, side, 0) }
        this.speedRow = speedRow
        speedRow.addView(TextView(this).apply {
            text = "Speed"; textSize = 14.5f; setTextColor(MenuStyle.INACTIVE); setTypeface(MenuStyle.medium())
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        speedRow.addView(unitControl)
        val vectors = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        vectors.addView(speedRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        vectorsScroll = CappedScrollView(this, cap).apply { addView(list) }
        vectors.addView(vectorsScroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // ---- Settings: the labels, the microwave background, How to use and the About page. What the sky draws is in its side menu. Each choice is saved.
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(side, 0, side, 12.dp()) }
        labelsRow = SettingRow(this, R.drawable.ic_menu_labels, "Labels", "Names and speeds at the screen\u2019s edges, in Sky and Space", sky.showLabels) { on ->
            sky.showLabels = on; space.showLabels = on; settings.showLabels = on; sky.invalidate()
        }
        box.addView(labelsRow)
        placementRow = ChoiceRow(
            this, R.drawable.ic_menu_labels, "Where the labels go", GutterLayout.Placement.entries, sky.labelPlacement, ::placementLabel, ::placementHelp,
        ) { p ->
            sky.labelPlacement = p; space.labelPlacement = p; settings.labelPlacement = p; sky.invalidate()
        }
        box.addView(placementRow)
        // in the side menu too, as it is for Space as well: both change it the same way (setCmb)
        cmbRow = ChoiceRow(
            this, R.drawable.ic_menu_cmb, "Cosmic microwave background (Planck 2018 map)", CmbChoice.entries, cmbChoice, { it.label }, { it.help },
        ) { choice -> setCmb(choice) }
        box.addView(cmbRow)
        buildNotifyRows(box)
        box.addView(LinkRow(this, R.drawable.ic_menu_how_to, "How to use") { startTour() })
        box.addView(LinkRow(this, R.drawable.ic_menu_info, "About & sources") { aboutView.show() })
        if (BuildConfig.DEBUG) box.addView(LinkRow(this, R.drawable.ic_menu_terminal, "Terminal") { terminalView?.show() })
        box.addView(TextView(this).apply {
            textSize = 12.5f; setTextColor(MenuStyle.HELP); setPadding(0, 14.dp(), 0, 4.dp())
            text = "Cosmic Apex v${BuildConfig.VERSION_NAME}" + if (BuildConfig.DEBUG) " (debug build)" else ""
        })
        val settings = CappedScrollView(this, cap).apply { addView(box) }
        settingsScroll = settings

        // ---- Search: a field, and what it finds as you type
        searchPanel = SearchPanel(this, cap, ::pickFound)

        // ---- the bar: a tap on a button opens its panel (and closes the open one), or closes it if it is the open one. Search brings up the keyboard.
        menuBar = MenuBar(this) { p ->
            panels.toggle(p); applyPanels()
            if (panels.isOpen(Panel.SEARCH)) searchPanel.startTyping()
        }
        sheet.addView(menuBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        sheet.addView(vectors, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        sheet.addView(searchPanel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        sheet.addView(settings, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        vectorsPanel = vectors; settingsPanel = settings
        applyPanels()
        return sheet
    }

    // ---------------------------------------------------------------- notifications
    // A switch for each kind in Settings, the Great Attractor's two choices, and a line that says what they need. A switch is on only once
    // Android lets the app show notifications (asked for from Android 13) and a place has been saved; the plan runs in NotifyCore.
    private val notifyRows = HashMap<NotifyKind, SettingRow>()
    private lateinit var gaWhereRow: ChoiceRow<GaWhere>
    private lateinit var gaEveryRow: ChoiceRow<GaEvery>
    private lateinit var notifyStatus: TextView
    private lateinit var notifyLink: LinkRow
    private var notifyLinkAction: () -> Unit = {}
    private var notifyPending: NotifyKind? = null       // the switch that waits for the answer to Android's question
    private var notifyRefused = false                    // the question was answered no: Android's settings are where to turn them on

    private fun buildNotifyRows(box: LinearLayout) {
        for (k in NotifyKind.entries) {
            val row = SettingRow(this, R.drawable.ic_menu_notifications, notifyTitle(k), notifyHelp(k), settings.notifyOn(k)) { on -> switchNotify(k, on) }
            notifyRows[k] = row
            box.addView(row)
            if (k != NotifyKind.GA) continue
            gaWhereRow = ChoiceRow(this, R.drawable.ic_menu_notifications, "Where the Great Attractor is told of", GaWhere.entries, settings.notifyGaWhere,
                { it.label }, ::gaWhereHelp) { w -> settings.notifyGaWhere = w; notifyChoiceChanged() }
            gaEveryRow = ChoiceRow(this, R.drawable.ic_menu_notifications, "How often", GaEvery.entries, settings.notifyGaEvery,
                { it.label }, ::gaEveryHelp) { e -> settings.notifyGaEvery = e; notifyChoiceChanged() }
            box.addView(gaWhereRow); box.addView(gaEveryRow)
        }
        notifyStatus = TextView(this).apply { textSize = 12.25f; setTextColor(MenuStyle.HELP); setPadding(0, 8.dp(), 0, 6.dp()) }
        box.addView(notifyStatus)
        notifyLink = LinkRow(this, R.drawable.ic_menu_notifications, "Notifications in Android\u2019s settings") { notifyLinkAction() }
        box.addView(notifyLink)
        refreshNotify()
    }

    private fun notifyTitle(k: NotifyKind) = "${k.title} notification"

    private fun notifyHelp(k: NotifyKind) = when (k) {
        NotifyKind.GA -> "Once a day: the Great Attractor under your feet, over your head or on the horizon"
        NotifyKind.SUNSET -> "A quarter of an hour before the Sun sets, and which way to look"
        NotifyKind.MOON -> "On the day of a full Moon, a quarter of an hour before it rises"
        NotifyKind.YEAR -> "Closest to and farthest from the Sun, and the year\u2019s fastest and slowest day"
    }

    private fun gaWhereHelp(w: GaWhere): String =
        settings.savedPlace()?.let { GaSky.describe(w, it.latDeg, it.lonDeg) } ?: "How near it comes is worked out once a place is saved."

    private fun gaEveryHelp(e: GaEvery) = when (e) {
        GaEvery.DAY -> "Every day it is there between 08:00 and 22:00."
        GaEvery.WEEK -> "On the first day of each week, from Monday, that it is there between 08:00 and 22:00."
    }

    /** The rows as saved, the line under them, and the link to Android's settings when the app's notifications or a channel are off. */
    private fun refreshNotify() {
        if (!::notifyStatus.isInitialized) return
        val place = settings.savedPlace()
        val wanted = NotifyKind.entries.filter { settings.notifyOn(it) }
        for ((k, row) in notifyRows) row.setChecked(settings.notifyOn(k))
        gaWhereRow.select(settings.notifyGaWhere); gaEveryRow.select(settings.notifyGaEvery)
        val enabled = getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() != false
        // from Android 13 they are off until asked for, which is not a refusal
        val appOff = !enabled && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notifyRefused || wanted.isNotEmpty())
        val blocked = if (appOff) null else wanted.firstOrNull { NotifyCore.channelBlocked(this, it) }
        notifyStatus.text = when {
            place == null -> "The notifications need your position once: allow location access, and they are worked out for the last saved place."
            appOff -> "Notifications are off for Cosmic Apex in Android\u2019s settings."
            blocked != null -> "\u201C${blocked.title}\u201D is switched off in Android\u2019s settings."
            else -> "Worked out for the last saved place, and never between 22:00 and 08:00."
        }
        notifyLinkAction = when {
            appOff -> { { openNotifySettings(null) } }
            blocked != null -> { { openNotifySettings(blocked) } }
            else -> { {} }
        }
        notifyLink.visibility = if (place != null && (appOff || blocked != null)) View.VISIBLE else View.GONE
    }

    private fun switchNotify(k: NotifyKind, on: Boolean) {
        if (!on) {
            settings.setNotifyOn(k, false)
            NotifyCore.runInBackground(this, "switched off")
            return refreshNotify()
        }
        if (settings.savedPlace() == null) {
            refreshNotify()
            return toast("The notifications need your position once. Allow location access, and they are worked out for the last saved place.")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifyPending = k
            notifyRows[k]?.setChecked(false)                    // on only when Android says yes
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFY)
            return
        }
        turnOnNotify(k)
    }

    private fun turnOnNotify(k: NotifyKind) {
        settings.setNotifyOn(k, true)
        NotifyCore.switchedOnInBackground(this, setOf(k))
        refreshNotify()
    }

    /** Android's answer: yes switches on the one that asked; no is remembered, so that the line points to Android's settings; none is a cancel. */
    private fun answerNotify(res: IntArray) {
        val k = notifyPending
        notifyPending = null
        when {
            res.isEmpty() -> Unit
            res[0] == PackageManager.PERMISSION_GRANTED -> k?.let(::turnOnNotify)
            else -> notifyRefused = true
        }
        refreshNotify()
    }

    /** The Great Attractor's choice changed: what fell due before now under the new choice is let go of, and the plan runs again. */
    private fun notifyChoiceChanged() {
        if (settings.notifyOn(NotifyKind.GA)) NotifyCore.switchedOnInBackground(this, setOf(NotifyKind.GA))
    }

    /** Android's page for the app's notifications, or for one kind's channel. */
    private fun openNotifySettings(k: NotifyKind?) {
        val i = if (k == null) Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        else Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, NotifyCore.channelIdOf(k))
        i.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
        runCatching { startActivity(i) }.onFailure { toast("Android\u2019s settings for the notifications could not be opened.") }
    }

    /**
     * A tap on a notification ([NotifyCore.EXTRA_TARGET]), at a fresh start or in [onNewIntent], once the activity is resumed
     * ([pendingTarget]), and used once: a re-creation of the activity does not show it again. The Great Attractor, the Sun and the Moon are shown in Sky in real time, the way a search shows them; the
     * year's notifications open the card of the Earth's orbit or of the total motion, in the view that is open.
     */
    private fun openTarget(i: Intent?) {
        val target = NotifyDone.target(i?.getStringExtra(NotifyCore.EXTRA_TARGET)) ?: return
        i?.removeExtra(NotifyCore.EXTRA_TARGET)
        if (tour != null) endTour()
        if (aboutView.isOpen) aboutView.hide()
        terminalView?.takeIf { it.isOpen }?.hide()
        panels.open?.let { panels.toggle(it) }; applyPanels()
        closeSideMenu(animate = false)
        val id = NotifyDone.cardId(target)
        if (id != target) return select(id)
        if (spaceMode) setMode(false)
        if (!clock.isRealTime) {
            clock.backToNow()
            sky.simMillis = clock.millis; space.simMillis = clock.millis
            showRate(); refreshList(); refreshSubtitle()
        }
        showInSky(id, saveLayer = false)
    }

    private fun placementLabel(p: GutterLayout.Placement) = when (p) {
        GutterLayout.Placement.SIDES -> "Sides"
        GutterLayout.Placement.SIDES_FIRST -> "Sides first"
        GutterLayout.Placement.NEAREST_EDGE -> "Nearest edge"
    }

    private fun placementHelp(p: GutterLayout.Placement) = when (p) {
        GutterLayout.Placement.SIDES -> "In columns at the left and right edges. When a column is full, the landmarks\u2019 labels wait for room."
        GutterLayout.Placement.SIDES_FIRST -> "In the side columns, and along the top or bottom edge when a column is full."
        GutterLayout.Placement.NEAREST_EDGE -> "At the edge nearest each marker: left, right, top or bottom."
    }

    /** The microwave background is chosen, in Settings or in the side menu: saved, applied, and shown as chosen in both. */
    private fun setCmb(choice: CmbChoice) {
        if (choice == cmbChoice) return
        cmbChoice = choice
        settings.cmbChoice = choice
        applyCmbChoice()
        if (choice == CmbChoice.ON) toast(About.CMB_NOTE)
        cmbRow.select(choice); sideMenu.refresh()
    }

    /** Gives the choice to both views and makes sure that the map is loaded when it can be seen (it is read once, on a background thread). */
    private fun applyCmbChoice() {
        sky.cmb = cmbLayer; space.cmb = cmbLayer
        sky.cmbChoice = cmbChoice; space.cmbChoice = cmbChoice
        if (cmbChoice != CmbChoice.OFF) cmbLayer.load(
            { resources.openRawResource(R.raw.cmb_map) },
            onReady = { runOnUiThread { sky.invalidate(); space.invalidate() } },
            onFailed = {
                DebugLog.write("The CMB map could not be read, so it is not shown")
                runOnUiThread { toast("The map of the cosmic microwave background could not be read, so it is not shown.") }
            },
        )
        sky.invalidate(); space.invalidate()
    }

    private fun refreshList() {
        val ctx = Ctx(sky.simMillis, sky.latDeg, sky.lonDeg)
        for (v in Motions.all) {
            val row = vectorRows[v.id] ?: continue
            val s = v.speedKmS(ctx)
            // The thin line under the row: logarithmic, always computed in km/s. 0.01-1000 km/s fills 0-100 %.
            val frac = ((log10(s) + 2) / 5).coerceIn(0.03, 1.0)
            row.setValue(Format.speed(s, unit), unit, frac.toFloat())
        }
    }

    private fun refreshSubtitle() {
        val df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.US)
        // Date and time are only shown during time-lapse, when they are needed to see the simulated time.
        val coords = "${Format.num(sky.latDeg, 2)}°, ${Format.num(sky.lonDeg, 2)}°"
        subtitle.setIfChanged(when {
            clock.limited -> if (clock.millis == SimClock.END) "Model limit\n1 Jan 2050 UTC" else "Model limit\n1 Jan 1800 UTC"
            clock.isRealTime -> coords
            else -> "${df.format(Date(sky.simMillis))}\n$coords"
        })
    }

    private var unit = SpeedUnit.KM_S
    private var infoSpeed: TextView? = null
    private var infoFactsBox: LinearLayout? = null           // holds one TextView per fact; their number follows the card
    private var infoCard: Card? = null
    private var infoCardKey: Pair<String, SpeedUnit>? = null

    /** The card for [id] in the current unit. It is made once and reused by every refresh: making it is part of what a refresh would cost again. */
    private fun cardFor(id: String): Card? {
        val key = id to unit
        if (infoCardKey != key) { infoCard = Cards.forId(id, unit, Ctx(sky.simMillis, sky.latDeg, sky.lonDeg)); infoCardKey = key }
        return infoCard
    }

    private fun select(id: String) {
        val card = cardFor(id) ?: return
        sky.selected = id
        closeSideMenu()                             // the card and the side menu are never shown together
        info.visibility = View.VISIBLE
        buildInfo(card)
        refreshInfo()
    }

    private fun TextView.setIfChanged(t: String) { if (text.toString() != t) text = t }

    /**
     * Builds the card once per selection. It is then only updated with new text, so that the buttons are not replaced in the middle of a tap
     * (earlier everything was rebuilt every 15th frame and taps on Close/Aim there were lost).
     */
    private fun buildInfo(v: Card) {
        info.removeAllViews()
        val pad = 14.dp()
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        body.addView(TextView(this).apply { text = v.title; textSize = 18f; setTextColor(PanelStyle.INK); setTypeface(typeface, Typeface.BOLD) })
        infoSpeed = TextView(this).apply { textSize = 30f; setTextColor(v.color); setTypeface(typeface, Typeface.BOLD) }.also { body.addView(it) }
        infoFactsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { body.addView(it) }   // filled by refreshInfo
        body.addView(TextView(this).apply { text = v.description; textSize = 14f; setTextColor(PanelStyle.INK); setPadding(0, 8.dp(), 0, 0) })
        // The body takes what is left after the actions, and scrolls when that is not enough.
        info.addView(ScrollView(this).apply { overScrollMode = View.OVER_SCROLL_NEVER; addView(body) },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1f))
        val actions = ActionRow(this, lineInset = pad)
        cardAction = actions.add(if (spaceMode) "Fly there" else "Aim there", R.drawable.ic_aim_there, 28, MenuStyle.ACTIVE, MenuStyle.semiBold()) { aimCard(v) }
        actions.add("Close", R.drawable.ic_close, 22, PanelStyle.CLOSE_INK, MenuStyle.medium()) { closeCard() }
        info.addView(actions, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private var cardAction: View? = null           // the card's Aim there or Fly there, which the tour of How to use points at

    private fun closeCard() { sky.selected = null; info.visibility = View.GONE }

    /** "Aim there" (Sky) or "Fly there" (Space) on the card of [v]. */
    private fun aimCard(v: Card) {
        val c = Ctx(sky.simMillis, sky.latDeg, sky.lonDeg)
        if (spaceMode) {
            // the card stays open if the thing has no place in Space, and says so
            if (space.flyToCard(v.id, c)) info.visibility = View.GONE else toast("${v.title} has no place in the Space view.")
            return
        }
        val enu = v.enu(c) ?: return toast("No position for ${v.title} at this date.")
        if (sky.useSensors) guideSky(v) else turnSky(enu)
        info.visibility = View.GONE  // the card otherwise covers exactly what you want to see. The selection remains.
    }

    /** Manual mode: turns the Sky view to [enu]. [note] comes first in the message (a layer that a search showed again). */
    private fun turnSky(enu: Vec3, note: String = "") {
        sky.aimAt(enu)
        if (Astro.toAltAz(enu).second < -5) toast(note + "That direction is below the horizon right now: you are looking through the Earth.")
        else if (note.isNotEmpty()) toast(note.trim())
    }

    private var guideId: String? = null

    /**
     * Sensor mode: the phone turns the view, so instead of turning it an arrow at the crosshair shows the way to turn the phone to [v], until it
     * is in the crosshair (`SkyGuide`), and a message says where it is.
     */
    private fun guideSky(v: Card, note: String = "") {
        val enu = v.enu(Ctx(sky.simMillis, sky.latDeg, sky.lonDeg)) ?: return
        guideId = v.id
        sky.guideTo(v.title, v.color) { v.enu(it) }
        val (az, alt) = Astro.toAltAz(enu)
        val where = "${Format.num(abs(alt), 0)}° ${if (alt >= 0) "above" else "below"} the horizon, to the ${Format.compass(az)}"
        toast(note + if (alt >= 0) "Follow the arrow to ${v.title}: $where." else "${v.title} is $where, behind the Earth right now: the arrow points through the ground.")
    }

    /**
     * A row of the search was chosen: the panel and the keyboard go away and its card opens. In Space the camera flies to it, if it has a place
     * there, and the card closes, as it would cover the destination in the middle. In Sky, in manual mode, the view turns to it and the card
     * stays at the top; in sensor mode the phone is what turns the view, so an arrow shows the way to turn it and the card closes, as it would
     * cover the crosshair the arrow starts at. A thing in a layer of the sky that is switched off shows the layer again (not from Space).
     */
    private fun pickFound(e: SearchEntry) {
        searchPanel.stopTyping()
        panels.open?.let { panels.toggle(it) }; applyPanels()
        if (!spaceMode) return showInSky(e.id, saveLayer = true)
        select(e.id)
        val card = cardFor(e.id) ?: return
        if (space.flyToCard(e.id, Ctx(sky.simMillis, sky.latDeg, sky.lonDeg))) info.visibility = View.GONE else toast("${card.title} has no place in the Space view.")
    }

    /**
     * The Sky part of [pickFound], also for a tap on a notification: opens the card of [id] and shows the way to it. A thing in a layer of the
     * sky that is switched off shows the layer again, and the message says so: saved for a search ([saveLayer]), and only for now for a
     * notification, as an intent from outside the app never changes a saved choice.
     */
    private fun showInSky(id: String, saveLayer: Boolean) {
        select(id)
        val card = cardFor(id) ?: return
        val enu = card.enu(Ctx(sky.simMillis, sky.latDeg, sky.lonDeg)) ?: return toast("No position for ${card.title} at this date.")
        val hidden = SkyLayer.ofId(id)?.takeIf { !sky.layers[it] }
        val note = when {
            hidden == null -> ""
            saveLayer -> { skyMenu.setLayer(hidden, true); sideMenu.refresh(); "${hidden.title} shown again. " }
            else -> { sky.layers[hidden] = true; sideMenu.refresh(); sky.invalidate(); "${hidden.title} shown for now. " }
        }
        if (!sky.useSensors) return turnSky(enu, note)
        guideSky(card, note)
        info.visibility = View.GONE
    }

    private fun refreshInfo() {
        val id = sky.selected ?: return
        if (info.visibility != View.VISIBLE) return
        val v = cardFor(id) ?: return
        val text = v.read(Ctx(sky.simMillis, sky.latDeg, sky.lonDeg))      // one snapshot: the big line and the facts come from the same moment
        infoSpeed?.setIfChanged(text.big)
        val box = infoFactsBox ?: return
        // The number of facts can change while the card is open (the Sun has fewer rows on a polar day). Only the fact rows are added or removed,
        // so the buttons, the title and the selection stay as they are.
        while (box.childCount < text.facts.size) box.addView(TextView(this).apply { textSize = 13f; setTextColor(PanelStyle.INK) })
        if (box.childCount > text.facts.size) box.removeViews(text.facts.size, box.childCount - text.facts.size)
        text.facts.forEachIndexed { i, (k, value) -> (box.getChildAt(i) as TextView).setIfChanged("$k:  $value") }
    }

    // ---------------------------------------------------------------- How to use
    private var tour: HowToTour? = null          // the tour, while one of its boxes is shown
    private var tourFromSpace = false            // the view it was started in, which it goes back to
    private var tourVector: String? = null       // the motion it pointed at, whose card it then opens
    private var introShowing = false
    private var setUp = false                    // a debug start that sets up a screenshot: no intro and no offer
    private var offerForced = false              // a debug start asked for the offer
    private var offered = false                  // the offer has been answered (Settings.howToOffered, read once: the frame loop asks every frame)
    private var offerPosted = false
    private val offerRunnable = Runnable { offerPosted = false; if (offerDue()) showOffer() }

    /** Whether to offer How to use now ([HowToOffer.due]): once, after the intro, on a screen that nothing else covers. */
    private fun offerDue() = HowToOffer.due(
        offered = offered, setUp = setUp, forced = offerForced, introShowing = introShowing, permissionPending = permissionPending,
        resumed = resumed, pageOpen = aboutView.isOpen || terminalView?.isOpen == true, shown = howToView.isOpen,
    )

    private fun showOffer() {
        DebugLog.write("How to use offered")
        howToView.showOffer(onYes = { answerOffer(); startTour() }, onNo = ::declineOffer)
    }

    /** The offer was answered: it does not come back. A debug start's offer leaves the saved answer as it was. */
    private fun answerOffer() {
        if (!offerForced) { offered = true; settings.howToOffered = true }
        offerForced = false
    }

    private fun declineOffer() {
        answerOffer()
        howToView.hide()
        toast(HowToOffer.NOTE)
    }

    /** `--es howto offer` or `--es howto 3`: the offer, or that step of the tour. */
    private fun debugHowTo(value: String) {
        if (value.equals("offer", ignoreCase = true)) offerForced = true
        else HowToTour.numbered(value, HowToStep.forPhone(orient.available))?.let { startTour(it) }
    }

    /**
     * Starts the tour (at [from], for a debug start): the open panel, the card, the side menu and the way to a target are put away first, and a tour started
     * in Space begins in the Sky view, where its first step is. The panel is closed as a tap on its button would close it, so that the tour's
     * own switch to Space does not bring it back.
     */
    private fun startTour(from: HowToStep? = null) {
        searchPanel.stopTyping()
        panels.open?.let { panels.toggle(it) }; applyPanels()
        sky.stopGuide()
        if (info.visibility == View.VISIBLE) closeCard()
        closeSideMenu(animate = false)
        tourFromSpace = spaceMode
        tourVector = null
        tour = HowToTour(HowToStep.forPhone(orient.available), from)
        DebugLog.write("How to use started")
        showTourStep(animate = true)
    }

    /** Sets up the step's view and card, again on every step (so nothing changed under a box stays changed), and shows its box. */
    private fun showTourStep(animate: Boolean) {
        val t = tour ?: return
        val s = t.step
        if (spaceMode != s.inSpace) setMode(s.inSpace)
        if (s.inSpace) space.endGestureHint()              // the levels' step says the same, where the hint would be
        if (s.opensCard) {
            val id = tourVector ?: TOUR_CARD
            if (info.visibility != View.VISIBLE || sky.selected != id) select(id)
        } else if (info.visibility == View.VISIBLE) closeCard()
        // the side menu's step shows it, at once and with no second column; every other step (and the end) closes it
        if (s.target == HowToStep.Target.SIDE_MENU) { sideState.close(); sideState.show(); sideMenu.sync(animate = false) } else closeSideMenu(animate = false)
        val text = s.body(HowToStep.Situation(sensorsOn = sky.useSensors, objectInfo = sky.showAimBox, onItsSide = onItsSide()))
        howToView.showStep(t, text, animate, onNext = ::nextTourStep, onEnd = ::endTour)
    }

    private fun nextTourStep() {
        val t = tour ?: return
        if (t.next()) showTourStep(animate = true) else endTour()
    }

    /** Ends the tour: the card and the side menu it opened are closed, the view it was started in comes back, and a note says where to find it again. */
    private fun endTour() {
        val t = tour ?: return
        DebugLog.write("How to use ended at step ${t.index + 1} of ${t.steps.size}")
        tour = null
        if (t.step.opensCard && info.visibility == View.VISIBLE) closeCard()
        closeSideMenu(animate = false)
        tourVector = null
        howToView.hide()
        if (spaceMode != tourFromSpace) setMode(tourFromSpace)
        toast(HowToOffer.NOTE)
    }

    private val overlayAt = IntArray(2)
    private val viewAt = IntArray(2)
    private val targetAt = FloatArray(4)
    private val tourVectors = listOf(TOUR_CARD) + Motions.all.map { it.id }   // the best known first

    /**
     * Where How to use's box may go and what its ring is round, in the overlay's coordinates ([HowToOverlay.locate]): the part of the screen
     * between the bars, the step's target, and what the box must keep clear of (the crosshair and the info box at it, an open card).
     */
    private fun locateHowTo(f: HowToFrame) {
        howToView.getLocationInWindow(overlayAt)
        val top = if (topBar.isShown) yIn(topBar) + topBar.height else 0f
        val bottom = if (sheet.isShown) yIn(sheet) else howToView.height.toFloat()
        f.area = Box(0f, top, howToView.width.toFloat(), bottom)
        val s = tour?.step ?: return                          // the offer: nothing to point at or keep clear of
        val shown: View = if (spaceMode) space else sky
        // the crosshair in Sky (which need not be in the middle, see HorizonPlace), the focus in the middle in Space
        val cx = xIn(shown) + if (spaceMode) shown.width / 2f else sky.crosshairX
        val cy = yIn(shown) + if (spaceMode) shown.height / 2f else sky.crosshairY
        if (!spaceMode) {
            // the crosshair, unless it is what the step points at: then its ring is what the box keeps clear of, and the box is just below it
            val k = CROSSHAIR_CLEAR_DP * dp
            if (s.target != HowToStep.Target.CROSSHAIR) f.keepOut += Box(cx - k, cy - k, cx + k, cy + k)
            sky.aimBoxBounds()?.let { b -> f.keepOut += Box(b.left + xIn(sky), b.top + yIn(sky), b.right + xIn(sky), b.bottom + yIn(sky)) }
        }
        if (info.visibility == View.VISIBLE) f.keepOut += Box(xIn(info), yIn(info), xIn(info) + info.width, yIn(info) + info.height)
        sideMenu.bounds?.let { b -> val x = xIn(sideMenu); val y = yIn(sideMenu); f.keepOut += Box(b.left + x, b.top + y, b.right + x, b.bottom + y) }
        when (s.target) {
            HowToStep.Target.NONE, HowToStep.Target.BACK_EDGE -> Unit
            HowToStep.Target.CROSSHAIR -> { val r = CROSSHAIR_RING_DP * dp; f.ring(cx - r, cy - r, cx + r, cy + r, round = true) }
            HowToStep.Target.SENSORS_BUTTON -> ringRound(f, btnSensors)
            HowToStep.Target.TIME_BUTTON -> ringRound(f, btnRate)
            HowToStep.Target.MODE_BUTTON -> ringRound(f, btnMode)
            HowToStep.Target.MENU_BAR -> ringRound(f, menuBar)
            HowToStep.Target.ZOOM_ROW -> ringRound(f, zoomRow)
            HowToStep.Target.CARD_ACTION -> cardAction?.takeIf { info.visibility == View.VISIBLE }?.let { ringRound(f, it) }
            HowToStep.Target.SIDE_MENU -> (sideMenu.iconView(TOUR_ICON) ?: sideItems.firstNotNullOfOrNull { sideMenu.iconView(it.id) })?.let { ringRound(f, it) }
            HowToStep.Target.VECTOR -> {
                // a label of a motion, the best known first, or else its marker
                val id = tourVectors.firstOrNull { sky.targetBounds(it, targetAt) } ?: return
                tourVector = id
                val x = xIn(sky); val y = yIn(sky)
                if (targetAt[0] == targetAt[2]) {
                    val r = MARKER_RING_DP * dp
                    f.ring(x + targetAt[0] - r, y + targetAt[1] - r, x + targetAt[0] + r, y + targetAt[1] + r, round = true)
                } else f.ring(x + targetAt[0], y + targetAt[1], x + targetAt[2], y + targetAt[3], round = false)
            }
        }
    }

    /** A ring round a view on the screen; none for one that is not shown (the bars of a phone on its side). */
    private fun ringRound(f: HowToFrame, v: View) {
        if (!v.isShown || v.width == 0) return
        f.ring(xIn(v), yIn(v), xIn(v) + v.width, yIn(v) + v.height, round = false)
    }

    private fun xIn(v: View): Float { v.getLocationInWindow(viewAt); return (viewAt[0] - overlayAt[0]).toFloat() }
    private fun yIn(v: View): Float { v.getLocationInWindow(viewAt); return (viewAt[1] - overlayAt[1]).toFloat() }

    // ---------------------------------------------------------------- the side menu
    /** A tap on the open sky: the side menu opens, or closes if it is open. Not in Space, and not under How to use. */
    private fun toggleSideMenu() {
        if (spaceMode || tour != null || howToView.isOpen) return
        sideState.toggle(); sideMenu.sync(); syncBack()
    }

    private fun closeSideMenu(animate: Boolean = true) {
        if (!sideState.open) return
        sideState.close(); sideMenu.sync(animate); syncBack()
    }

    /** `--ez side_menu true`, `--es side_column grid`: the side menu, with that second column if there is one. Not in Space, not with a card open. */
    private fun debugSideMenu(column: String?) {
        if (spaceMode || tour != null || info.visibility == View.VISIBLE) return
        sideState.restore(true, column, SkyMenuItems.columns(sideItems)); sideMenu.sync(animate = false)
    }

    /** What the side menu changes: each choice goes to the Sky view, is saved, and lets go of what is no longer drawn. */
    private val skyMenu = object : SkyMenuModel {
        override fun layer(l: SkyLayer) = sky.layers[l]
        override fun setLayer(l: SkyLayer, on: Boolean) {
            if (sky.layers[l] == on) return
            sky.layers[l] = on; settings.setLayer(l, on)
            if (!on) {
                sky.layerOff(l)                                   // the box, the crosshair's target and their facts of that layer
                if (sky.guiding && guideId?.let { SkyLayer.ofId(it) } == l) sky.stopGuide()
            }
            if (l == SkyLayer.STARS) updateSafeAreas()               // the key to the stars' colours goes with the stars
            sky.invalidate()
        }
        override var starsByDistance: Boolean
            get() = sky.starsByDistance
            set(v) { sky.starsByDistance = v; settings.starsByDistance = v; updateSafeAreas(); sky.invalidate() }
        override var planetPaths: Boolean
            get() = sky.showPlanetPaths
            set(v) { sky.showPlanetPaths = v; settings.showPlanetPaths = v; sky.invalidate() }
        override var sunAndMoonPaths: Boolean
            get() = sky.showSunPath
            set(v) { sky.showSunPath = v; settings.showSunPath = v; sky.invalidate() }
        override var pathTimes: Boolean
            get() = sky.pathTimes
            set(v) { sky.pathTimes = v; settings.pathTimes = v; sky.invalidate() }
        override var horizon: HorizonPlace
            get() = sky.horizonPlace
            set(v) {
                sky.horizonPlace = v; settings.horizonPlace = v
                if (sky.clampZoom(v.fraction)) settings.skyFovDeg = sky.fovDeg  // a crosshair lower down brings the far corner farther out
                sky.invalidate()
            }
        override var lens: SkyLens
            get() = sky.lens
            set(v) {
                sky.lens = v; settings.lens = v
                if (sky.clampZoom()) settings.skyFovDeg = sky.fovDeg       // a lens with a lower widest zoom pulls it in, and that is kept
                sky.invalidate()
            }
        override var objectInfo: Boolean
            get() = sky.showAimBox
            set(v) { sky.showAimBox = v; settings.showAimBox = v; sky.invalidate() }
        override var cmb: CmbChoice
            get() = cmbChoice
            set(v) { setCmb(v) }
    }

    // ---------------------------------------------------------------- helpers
    private val hideMsg = Runnable { msg.visibility = View.GONE }
    private fun toast(text: String) {
        msg.text = text; msg.visibility = View.VISIBLE
        msg.removeCallbacks(hideMsg); msg.postDelayed(hideMsg, 5000)
    }

}
