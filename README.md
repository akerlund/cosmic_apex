# Cosmic Apex

An Android app that shows on the sky which way we are travelling through space: the Earth's rotation, its orbit around
the Sun, the Sun's motion among the nearby stars and in the Milky Way, and the motion relative to the cosmic microwave
background (CMB). Hold the phone up as in Sky Map, or drag with a finger. A second view, **Space**, zooms out from the
Earth to the cosmic web and draws each vector as an arrow from the body that moves.

("Cosmic Apex" is the working name for the release. The name is not decided.)

The app also shows the Moon with its phase, the planets and their orbits, Andromeda, the Milky Way and a number of
landmarks (see [How the positions are computed](#how-the-positions-are-computed)).

Design specification: [docs/DESIGN.md](docs/DESIGN.md)

## Building

Requires JDK 17 and the Android SDK (API 36). No AndroidX or third-party dependencies. The package and application id is
`com.cosmicapex`.

```bash
# First time: tell Gradle where the SDK is (the file is gitignored)
echo "sdk.dir=$HOME/Android/Sdk" > local.properties      # Windows: sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk

export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64     # if the default java is not 17
./gradlew testDebugUnitTest     # unit tests (astro/, sensors/PoseMath and the pure parts of ui/)
./gradlew lintDebug             # Android Lint; every warning is an error (see "Lint" below)
./gradlew assembleDebug         # builds app/build/outputs/apk/debug/cosmic-apex-<version>-debug.apk
./gradlew installDebug          # installs on a connected phone
adb logcat -s AndroidRuntime:E  # crashes
```

The phone needs *Developer options → USB debugging* switched on, and the computer must be approved in the dialog on the
phone. `adb devices` should show the device as `device` (not `unauthorized`). On Linux a udev rule for the phone's vendor
id is usually needed as well.

### Lint

`./gradlew lintDebug` runs Android Lint, the checker that ships with the Android Gradle Plugin (no extra dependency). The build turns
every warning into an error (`app/build.gradle.kts`), CI runs it before it builds the APK, and `./gradlew check` includes it. The
decisions that remain are written down where they are made, each with its reason: `SetTextI18n` (the UI is English only) and
`DrawAllocation` (a few small objects once per frame) in [app/lint.xml](app/lint.xml). Kotlin's official code style is selected (`kotlin.code.style=official`). A style linter such as ktlint or detekt
is not used: it would be a build plugin, and it would want hundreds of the long lines in the code reflowed.

### On an emulator

The app runs on Android Emulator 36.4.10 with an Android 15 image (API 35, Google APIs, x86_64) when the emulator draws through
ANGLE: `-gpu swangle`, with Vulkan left at its default. With `swiftshader_indirect`, with `guest`, or with SwiftShader and Vulkan
switched off, the emulator process itself crashed with a segmentation fault in its RenderThread a few seconds after the app started.
Which part of the change matters has not been isolated.

```bash
sdkmanager "emulator" "system-images;android-35;google_apis;x86_64"
avdmanager create avd -n apex35 -k "system-images;android-35;google_apis;x86_64" -d medium_phone
# in ~/.android/avd/apex35.avd/config.ini: hw.gpu.enabled=yes and hw.gpu.mode=swangle
$ANDROID_SDK_ROOT/emulator/emulator -avd apex35 -no-snapshot -no-boot-anim -gpu swangle
./gradlew installDebug
```

`-d pixel_tablet` gives a tablet whose natural orientation is landscape (2560 × 1600), for the display rotations.
`adb shell settings put system accelerometer_rotation 0` and then `adb shell settings put system user_rotation 1` turn the emulator a
quarter turn (`0` turns it back). The commands were
checked with `-no-window -no-audio` added, so a windowed emulator has not been tried. Use an emulator, not a phone, for narrow
or wide windows: `adb shell wm size` on a phone makes its launcher lay out the home screen again, and icons that no longer fit
are removed and do not come back with `wm size reset`.

### Without your own Android SDK: GitHub Actions

`.github/workflows/android.yml` runs the tests and builds an APK on every push. Download it under
*Actions → latest run → Artifacts*.

## Versioning

The version is `MAJOR.MINOR.PATCH` ([Semantic Versioning](https://semver.org/)). The three numbers live in one file,
[version.properties](version.properties), and nothing else needs editing: Gradle derives the app's `versionName`
(`1.0.0`) and `versionCode` (`MAJOR × 10000 + MINOR × 100 + PATCH`, so `1.0.0` is 10000 and `1.2.3` is 10203) from it. MINOR and
PATCH must stay below 100, otherwise the build stops. The APK file is named with the version, for example
`cosmic-apex-1.0.0-debug.apk`, and the version is shown at the bottom of the list in the app.

| Raise | When | Examples |
| --- | --- | --- |
| **PATCH** (1.0.0 → 1.0.1) | Fixes only. No new feature and no change in what the user sees or what a number means | A label overlap, a crash, a wrong citation, a typo |
| **MINOR** (1.0.1 → 1.1.0) | A new feature or a visible change, backwards compatible. Each roadmap step in [docs/DESIGN.md](docs/DESIGN.md) is a minor version | A new object, precession, more stars |
| **MAJOR** (1.x → 2.0.0) | An incompatible change, such as saved settings that can no longer be read | A new storage format for the saved choices |

`1.0.0` is the first release. The next gate is the field test (Polaris within 5°), after which the next MINOR version is started.

To make a version:

1. Edit the three numbers in `version.properties`.
2. Write the new version and its date as a heading in [CHANGELOG.md](CHANGELOG.md), with what changed under it.
3. Run the tests and build (`./gradlew testDebugUnitTest assembleDebug`).
4. Commit, and tag the commit `v<version>` (`git tag -a v1.1.0 -m "Cosmic Apex 1.1.0"`). The CI workflow stops if a tag `v…` does
   not match `version.properties`. `./gradlew -q printVersion` prints the current version.

The package name `com.cosmicapex` is the application id and does not change with the version. A release build must be signed
with your own key before it goes to Google Play, and the `versionCode` must then only ever increase, which this scheme
guarantees as long as the version only goes up.

## Files

The code is split so that each file has one job, and the maths is kept apart from the drawing so that it can be tested without a phone.
`astro/`, `sensors/PoseMath.kt` and the layout classes in `ui/` do not use Android and are covered by unit tests. The tests live in
`app/src/test/java/com/cosmicapex/`, in the same packages as the code they test (one test file per class, named `<Class>Test.kt`).

### The app (`app/src/main/java/com/cosmicapex/`)

| Path | Contents | Depends on Android? |
| --- | --- | --- |
| `MainActivity.kt` | Lifecycle, the top bar and the two bottom sheets, the time loop; ties the pieces below together | yes |
| `Settings.kt` | The saved choices (position, unit, the switches) in `SharedPreferences`, one typed property each | yes |
| `SimClock.kt` | Real time or the sped-up clock of the time control (one week per second at most) | no |
| `TickScheduler.kt`, `Throttle.kt` | Whether Space is redrawn and the panels refreshed on a frame; work at most once per interval, measured on a monotonic clock | no |
| `BackStep.kt` | What Back does: close About or the terminal, How to use, the info card, the open panel, the Sky view's arrow to a target or the Space view, in that order, or leave the app | no |
| `SceneGate.kt` | Whether the sensor, the clock and the frame loop run: only while the app is in front and About is closed, started and stopped once each | no |
| `DebugIntent.kt` | Start-intent extras for screenshots and tests (`--es mode space` and so on); only read in debug builds | yes |
| `DebugLog.kt` | The debug build's terminal: its lines, kept in memory (`TerminalLog`), and the CPU and memory figures at its top (`TerminalFigures`) | no |
| `location/LocationTracker.kt` | Permission, a last known position and updates every 10 minutes or 5 km while the app is in front | yes |
| `location/FixPolicy.kt` | Which fixes are believed: the newer by the time since boot, and no last known fix older than 24 hours or coarser than 10 km, also when Android replays one to a new subscription | no |
| `sensors/PoseMath.kt` | Declination rotation and extraction of up/forward from the rotation matrix | no |
| `sensors/OrientationProvider.kt` | Sensors → `Pose` (right, up, forward) in geographic ENU, smoothing, calibration status | yes |
| `sensors/SensorControl.kt` | Whether the sensors steer the view: the wish kept apart from what runs, so that a refused sensor falls back to manual and the next resume tries again | no |
| `astro/Astro.kt` | `Vec3`, Julian date, sidereal time, the Sun's longitude, coordinate conversions, `LocalFrame`, the tangent basis | no |
| `astro/Vectors.kt`, `BodyVectors.kt` | The motions with their sources (`Motions.all`), the total, `Ctx` (time + place); which body each vector belongs to | no |
| `astro/Planets.kt`, `Moon.kt`, `SunTimes.kt` | Mercury–Neptune (JPL Keplerian elements), the Moon (Schlyter's series, parallax, phase), rise, noon and set | no |
| `astro/PlanetSpin.kt` | How fast each planet's equator turns: its equatorial radius and sidereal rotation period from NASA's planetary fact sheets | no |
| `astro/Stars.kt`, `StarFacts.kt`, `SkyObjectsData.kt` | 103 bright stars and 74 naked-eye giants, constellation lines, nearest-star search; distance, size, spectral type and mass of each star with the publication; the naked-eye star clusters and nebulae (`SkyObjectsData.kt` is written by `tools/make_sky_objects.py`, the clusters' rule is `tools/deep_sky.py`) | no |
| `astro/Landmarks.kt`, `DeepSky.kt`, `Probes.kt`, `Andromeda.kt`, `Galaxy.kt` | The landmarks (the star clusters' and nebulae's with their cards made from the catalogues) and the space probes, the Andromeda Galaxy (position, size, tilt), the galactic centre and the Milky Way band | no |
| `astro/EarthYear.kt`, `EarthYearData.kt` | The full Moons, the Earth's perihelion and aphelion (a table from USNO, written by `tools/make_earth_year.py`), the distance to the Sun, and the year's fastest and slowest day against the CMB | no |
| `astro/SolarOscillation.kt` | The Sun's up and down through the galaxy's disc: a sine through its height, vertical speed and period, and the curve the Space view draws | no |
| `astro/AimFacts.kt`, `NumberText.kt` | What the info box shows for each kind of object; the one number formatter (HALF_UP, English) | no |
| `astro/SpaceUnits.kt`, `Cosmology.kt` | Light-years, AU, parsecs and km/s in one place; comoving distance from a redshift (Planck 2018), and a heliocentric redshift moved to the CMB frame | no |
| `astro/SpaceScene.kt`, `SpaceCatalog.kt`, `SpaceCatalogData.kt` | The Space view's world in light-years, the Earth and the Moon round their barycentre; named galaxies and structures (the data file is generated by `tools/make_space_catalog.py`) | no |
| `astro/Moons.kt`, `MoonsData.kt` | The 21 major moons of Mars to Neptune: each orbit a simple model fitted to JPL Horizons for 2000–2050 (the data file is generated by `tools/make_moons.py`), and Saturn's pole | no |
| `astro/CmbMap.kt`, `GalaxyField.kt` | Readers for `res/raw/cmb_map.bin` and `res/raw/galaxy_field.bin`; the palette, the distance to last scattering | no |
| `notify/NotifyPlan.kt`, `GaSky.kt`, `NotifyText.kt`, `NotifyDone.kt` | The notifications: when each comes and how long it may be shown, where the Great Attractor is and when, the words, and which events have been handled | no |
| `notify/NotifyCore.kt`, `NotifyReceiver.kt`, `RescheduleReceiver.kt` | The notifications' channels, showing them and the one inexact alarm; the alarm's receiver, and the one that sets it again after a restart, a change of clock or zone, or an update | yes |
| `ui/sky/SkyView.kt` | The Sky view: owns the layers, the gestures and the redraw policy; draws by calling the layers in order | yes |
| `ui/sky/SkyProjection.kt`, `SkyPaints.kt`, `SkyLabels.kt` | The camera and projection, the shared `Paint` objects, the label pills | yes |
| `ui/sky/SkyLens.kt` | The four projections: where a direction lands, the focal length, the widest zoom and the cap that is drawn | no |
| `ui/sky/GroundFill.kt`, `LensGround.kt`, `DotLine.kt` | Where the ground is on the screen (a rotated rectangle along the horizon line through the rectilinear lens, an outline through the others); dots at equal distances along a curve, inside a rectangle | no |
| `ui/sky/SkyBackdrop.kt`, `SkyDeepSky.kt`, `SkyPlanets.kt`, `SkyLandmarks.kt`, `SkyVectors.kt`, `SkyDayPaths.kt`, `SkyPulses.kt` | One drawing layer each: ground, guides, stars and compass; CMB, Milky Way and Andromeda; planets and the Moon; landmarks; the vector markers; the Sun's and planets' paths; the light pulses | yes |
| `ui/sky/LandmarkPlacing.kt` | Which landmarks are drawn at a zoom, and the order in which their pictures are placed so that they do not overlap | no |
| `ui/sky/SkyAim.kt` | The crosshair, the pinned object, the info box and what a tap picks | yes |
| `ui/sky/TapPick.kt`, `AimBoxLayout.kt`, `ArrowLayout.kt`, `TravelArc.kt`, `DayPath.kt`, `OrbitPulse.kt` | The maths behind them: the nearest tap target, where the box goes, edge arrows, the arc from "where we come from", rise/set crossings, the pulse timing | no |
| `ui/sky/DragTracker.kt`, `AimTurn.kt`, `FactsCache.kt`, `FactsFreshness.kt` | A drag tracked by pointer id, so that a pinch does not make the view jump; the manual camera's altitude limits; the info box's facts, built again only when the time, the date, the zone or the observer has moved on | no |
| `ui/space/SpaceView.kt`, `SpaceCamera.kt`, `SpaceLod.kt`, `SpaceFormat.kt`, `ArrowTime.kt`, `ScreenPolyline.kt` | The Space view, its orbit camera (25,000 km to 6 billion ly) and the body it follows, which layer shows at which distance, length texts, the arrows' time window, lines cut to the screen without allocating | yes (the last five: no) |
| `ui/space/MoonLayer.kt`, `MoonRules.kt`, `OrbitPiece.kt` | The moons, their orbits, the planets' discs and Saturn's rings; when a moon, its orbit and its label show; a planet's orbit near the camera | yes (the last two: no) |
| `ui/space/PictureCache.kt`, `KeptShape.kt` | When the solar system's recorded picture is played, recorded again or left out for a direct draw; a large shape (the rings, a lit side, a moon's orbit) kept between frames while it does not move, so that the renderer draws it from its cache | no |
| `ui/space/ZoomRow.kt`, `ZoomScale.kt` | The zoom row (seven columns and the star marker) and its position maths | yes / no |
| `ui/space/LightTrail.kt`, `LightTrailPainter.kt` | The arrows' light trails: geometry and timing; drawing | no / yes |
| `ui/space/ArrowWindow.kt` | The arrows' time window T from frame to frame: a ladder step at rest, following the zoom during a flight, easing to the new step after it | no |
| `ui/space/CameraFlight.kt`, `ArrowGeometry.kt`, `ArrowLabelAnchor.kt`, `GalaxyLayer.kt` | The path of a camera flight (focus and distance driven by one progress value); where an arrow is on the screen, cut at the camera's near plane and then at the screen; whether an arrow turns too fast for a label at its tip; the galaxy field published together with its drawing buffers | no |
| `ui/labels/EdgePills.kt`, `GutterLayout.kt`, `Box.kt`, `HitTargets.kt`, `PillCache.kt` | Label pills along the screen edges with leader lines: two columns and, as the setting allows, a row along the top and the bottom; side, row and nearest edge with hysteresis, stacking, steering clear of markers; what a tap hits (pills, markers, arrows); when the recorded pills may be played again | yes / no / no / no / no |
| `ui/cmb/CmbLayer.kt`, `CmbMesh.kt`, `CmbVisibility.kt` | The CMB map as 18 × 9 tile meshes; the mesh geometry; when the map is drawn | yes / no / no |
| `ui/menu/` | The bottom menu bar, the rows and controls of the two menus, their colours, `PanelState` (which panel is open), the top-bar button, the wordmark (`WordmarkView`) | mostly yes |
| `ui/intro/IntroView.kt`, `IntroTimeline.kt` | The intro after a start: the splash screen's icon turns and rises above the wordmark and the question, and fades into the sky; its timing | yes / no |
| `ui/howto/HowTo.kt`, `HowToLayout.kt`, `HowToOverlay.kt` | How to use: the steps, their words and when the offer is due; where the box goes beside the ring; the overlay that draws the dim, the ring and the box | no / no / yes |
| `ui/panels/` | The About page and its text, the debug build's terminal (`TerminalPage`), the object and vector cards (`Cards`), the info card's row of actions (`ActionRow`), the shared panel style | yes (`About`, `Cards`: no) |
| `ui/common/` | Number formatting, colour mixing, the text and ENU caches, clipping against the camera's near plane, a load that runs once in the background (`OneShotLoad`), line breaking for the Space view's notes (`TextWrap`), the screen reader's text for the two drawn views (`ViewDescription`), the pictures of the planets and the deep sky (`BodyIcon`, drawn by `BodyIconAtlas`) | no |

### Resources and tools

| Path | Contents |
| --- | --- |
| `app/src/main/res/raw/cmb_map.bin` | The CMB map: 1440 × 720 cells of 0.25° in J2000 equatorial coordinates, one byte each (about 1 MB) |
| `app/src/main/res/raw/galaxy_field.bin` | The galaxy field: 41,637 galaxies, positions in million light-years |
| `app/src/main/res/values-v31/themes.xml`, `res/drawable/starting_window.xml` | What Android shows while the app starts: the icon on the night sky, by the splash screen from Android 12 and by the starting window before |
| `app/src/main/res/drawable/` | The icons as vector drawables, converted from the masters in `assets/brand/icons/` (checked against them, see `assets/brand/README.md`) |
| `assets/brand/` | The icon layers, the wordmark and all other icons as SVG masters, and the design's reference files. The app reads none of them: the drawables in `res/drawable` are converted from the SVGs |
| `tools/make_cmb_map.py`, `make_galaxy_field.py`, `make_space_catalog.py`, `make_sky_objects.py`, `make_earth_year.py`, `make_moons.py` | Rebuild the data files from the published sources, with the checks printed each time (the CMB map needs a 2 GB download that is not in the repository) |
| `tools/verify_galaxy_field.py`, `svg_to_vector.py`, `wordmark_to_vector.py` | Cross-check random galaxies against NED; convert a brand SVG to a VectorDrawable and compare the paints and the renderings pixel by pixel; convert the wordmark, whose star is made of gradients |
| `tools/measure_cpu.sh` | Restarts the debug app on a connected phone and prints its CPU use per thread and the frames drawn; see `docs/PERFORMANCE.md` |
| `docs/PERFORMANCE.md` | What was measured, what was found and what was changed to make the views cheaper; how to measure |
| `app/lint.xml` | The Android Lint decisions (what is ignored and why) |
| `.github/workflows/android.yml` | CI: tests, lint, APK, a check that no debugging code is left, and the catalogue tools' offline tests |
| `version.properties`, `CHANGELOG.md` | The app version (the only place it is edited); what changed in each version |
| `docs/DESIGN.md`, `docs/SOURCES.md` | The design, test plan and roadmap; every source and how each value was checked |

## How the positions are computed

### 1. Coordinate systems

- **Equatorial J2000** (`Vec3` with x towards RA 0°/Dec 0°, z towards the celestial north pole). All directions (stars and
  vectors) are stored as unit vectors here, so they are compared at the same epoch.
- **Local ENU** (x east, y geographic north, z up). This is what is drawn and what the sensors give.
- **Galactic** (x towards the galactic centre, y towards l = 90°, z towards the galactic north pole), used for velocities
  and the CMB dipole.

### 2. Time → local sidereal time

`Astro.kt`: `julianDay = ms/86 400 000 + 2 440 587.5`. With `d = JD − 2 451 545.0`:

```text
GMST (°) = 280.46061837 + 360.98564736629 · d
LST      = GMST + longitude (east positive)
```

### 3. Equatorial → local (`LocalFrame.toEnu`)

With LST = θ and latitude φ, for an equatorial vector (x, y, z):

```text
xm = cos θ · x + sin θ · y        (towards the meridian)
East  = −sin θ · x + cos θ · y
North = −sin φ · xm + cos φ · z
Up    =  cos φ · xm + sin φ · z
```

The east point in equatorial coordinates is `(−sin θ, cos θ, 0)` (`LocalFrame.eastEquatorial`).

### 4. The vectors (`Vectors.kt`)

| Vector | Speed | Direction (equatorial J2000) |
| --- | --- | --- |
| Earth's rotation | 0.4651 · cos(latitude) km/s | `eastEquatorial`, that is the east point on the horizon |
| Earth around the Sun | ≈29.29–30.29 km/s | Tangent to the modelled elliptical orbit of the Earth–Moon barycentre |
| Sun among nearby stars | \|(11.1, 12.24, 7.25)\| = 18.04 km/s | (U, V, W) in galactic axes → equatorial. Apex RA 267.1°, Dec +23.1° (Hercules) |
| Sun around the Milky Way | \|(11.1, 12.24 + 230, 7.25)\| = 242.6 km/s | As above with 230 km/s added along V. RA 313.5°, Dec +47.5° (Cygnus) |
| Solar system vs CMB | 369.82 km/s | Galactic (l, b) = (264.021°, 48.253°) → RA 167.94°, Dec −6.94° |
| Milky Way vs CMB (**derived**) | 557–558 km/s | The Sun's CMB velocity minus the Sun's velocity around the centre, in galactic axes: (−36.8, −487.0, +268.7) km/s → (l, b) ≈ (265.7°, 28.8°). Not measured, ±10 km/s (the rotation speed), see [docs/SOURCES.md](docs/SOURCES.md) |
| Local Group vs CMB | 620 km/s | Galactic (l, b) = (271.9°, 29.6°) → RA 163.0°, Dec −26.0° |
| Towards Virgo | 185 km/s | (283.8°, +74.5°) → RA 187.7°, Dec +12.4°. One of three parts of the Local Sheet's motion (below) |
| Away from the Local Void | 259 km/s | (210°, −2°) → RA 99.7°, Dec +1.7°. The second part |
| Large-scale pull | 455 km/s | (299°, +15°) → RA 187.2°, Dec −47.7°, near the Centaurus Cluster. The third part |
| Andromeda approaching | 301 km/s (line of sight only, relative to the Sun) | Towards Andromeda (RA 10.68°, Dec +41.27°). Comparison vector, not part of the total |
| Heliosphere nose | 25.4 km/s | Ecliptic (λ, β) = (255.7°, +5.1°) → RA 255.0°, Dec −17.6° (Ophiuchus). Comparison vector |
| Total | \|v_rot + v_orbit + v_CMB\| | The direction of the same vector sum |

- **The three parts** are Tully et al. 2008's split (ApJ 676, 184, Table 3) of the Local Sheet's 631 km/s relative to the CMB: the fall
  towards Virgo, the motion away from the Local Void and the pull of everything beyond 3000 km/s, near the Centaurus Cluster (the Great
  Attractor region, with Shapley behind it). They add up to 631 km/s towards (270°, +27°), 3° from the Local Group's arrow, and show why
  that arrow does not point straight at the Great Attractor. The Local Sheet is the layer of galaxies the Local Group is part of; the
  Local Group moves 66 ± 24 km/s relative to it. In the Space view they are drawn fainter than the motions themselves.
- **Total** estimates the observer's velocity relative to the CMB. It adds east × 0.4651 cos φ, the modelled orbital
  velocity and Planck's solar-system barycentre velocity. The orbit approximates Earth's barycentric motion. Omitting
  the Sun's wobble and Earth's motion about the Earth–Moon barycentre leaves a small residual. See the
  [2027 comparison with Horizons](docs/SOURCES.md#total-relative-to-the-cmb) for both speed and direction.
- The Sun's motion around the galaxy and through the LSR is **not added** to the total. It is already contained in the CMB
  dipole. The Local Group, Andromeda and the heliosphere nose are separate comparison vectors.
- **Antapex** ("where we come from") is drawn as the opposite direction, `−e`.

### 5. The Sun's position

`Astro.sunLongitudeDeg` (the low-precision formula in the Astronomical Almanac): with `n = JD − 2 451 545.0`

```text
L = 280.460 + 0.9856474 · n
g = 357.528 + 0.9856003 · n
λ☉ = L + 1.915 · sin g + 0.020 · sin 2g
```

The direction is converted from the ecliptic to equatorial with the obliquity ε = 23.439° (`Astro.fromEcliptic`) and drawn
via `LocalFrame`.

### 6. The phone's direction (`OrientationProvider`, `PoseMath`)

1. `TYPE_ROTATION_VECTOR` (fallback `TYPE_GEOMAGNETIC_ROTATION_VECTOR`) → `SensorManager.getRotationMatrixFromVector`.
   The matrix R goes from device to world (x east, y magnetic north, z up).
2. Up on the screen = device +y = `(R[1], R[4], R[7])`. Viewing direction = device −z = `−(R[2], R[5], R[8])`.
3. Magnetic → geographic north: rotate by the declination D from `GeomagneticField` (WMM). D > 0 means magnetic north lies
   east of geographic north, so geographic azimuth = magnetic azimuth + D:
   `(x, y) → (x·cos D + y·sin D, −x·sin D + y·cos D)`.
4. Smoothing: `new = 0.75 · old + 0.25 · measurement`, normalised, then Gram–Schmidt so that up ⟂ forward.
5. Right = forward × up.

### 7. Projection (`SkyView`, `SkyLens`)

Four projections, chosen in the side menu's *Projection* (`ui/sky/SkyLens.kt`, saved, *Rectilinear* until chosen). All four are
azimuthal: a direction θ from the crosshair lands `f · g(θ)` from it, in the same direction as on the sky. For a direction `w` in ENU and
the camera's (right, up, forward), with `x = w · right`, `y = w · up`, `z = w · forward` and `n = |w|`:

```text
x_px = cx + s · x
y_px = cy − s · y
Rectilinear (gnomonic)   g(θ) = tan θ        s = f / z               (points with z < 0.02 are not drawn)
Stereographic            g(θ) = 2 tan(θ/2)   s = 2f / (n + z)
Fisheye (equidistant)    g(θ) = θ            s = f · atan2(ρ, z) / ρ,  ρ = √(x² + y²)
Equal area (Lambert)     g(θ) = 2 sin(θ/2)   s = f · √(2 / (n · (n + z)))
f = (min(width, height) / 2) / g(field of view / 2)
```

*Rectilinear* is the geometry of a camera lens: great circles, and so the constellation lines, stay straight, and the edges are
stretched by 1/cos²θ along the radius. *Stereographic* keeps shapes true everywhere and stretches the edges less, by 1/cos²(θ/2).
*Fisheye* gives every degree the same length and *Equal area* every part of the sky its true area, so both squeeze the edges instead.
Near the crosshair all four are the same. Through the three others a great circle is a curve: a line between two directions more than
3° apart is drawn in pieces of at most 2°, and what is drawn is the cap of directions up to 5° past the screen's farthest corner
(`SkyLens.capCos`), where a line is cut; the ground, the CMB mesh and the sizes of the Moon, the Andromeda Galaxy and the landmarks follow
the lens (section 9). A pinch reaches 140°, or less, so that no corner of the screen is more than 140° from the crosshair: on a tall phone
with the crosshair at 60 %, 140° for *Stereographic*, about 98° for *Fisheye* and 77° for *Equal area*. Choosing a lens with a lower
limit pulls the zoom in, and that is saved. The edge arrows, the arrow to a target and what a tap hits are the same through every lens,
as each keeps the direction from the crosshair.

`(cx, cy)` is the crosshair, where the phone points: in the middle across, and 50, 60 or 70 % of the way down (the side menu's
*Horizon*: *Middle*, *Low* or *Lower*, `HorizonPlace`, saved, *Low* until chosen). As the crosshair is where you point, the horizon is
there when you point at it, so a crosshair lower down gives the sky more of the screen, with the sensors and without them alike. A new
choice glides there in about a quarter of a second. The focal length still comes from the shorter side, so the zoom is the same; the
near plane is worked out from the corner farthest from the crosshair, and so are the ground's limits and the edge arrows' rays.

In manual mode the camera is given by azimuth/altitude: `forward = (sin az·cos h, cos az·cos h, sin h)`.

The field of view is 60° across the screen's shorter side at first, and a pinch sets it between 15° and the lens's limit (140° for
*Rectilinear*); the last pinch is saved between starts. It was 90°, which on a tall phone made the long side about 129° wide: a gnomonic projection stretches a direction θ from
the centre by 1/cos²θ along the radius, about five times at 64°. At 60° the long side is about 100° and the edges are stretched 2.4 times.

Marker: a glowing orb whose solid core has the radius `3.2 + 0.9·log10(speed + 1)` dp (see "Markers" in section 8). The *Total* vector is off by default (tick it in the list to show it).

### 8. The Milky Way, planets and labels

- **The band** is drawn along the galactic plane (b = 0°) as soft blobs every three degrees in two layers (widths 17° and 7°).
  The band's *position* is exact (the same galactic matrix as the vectors). Its *brightness* is constructed:
  0.3 + 0.7·exp(−(l/45°)²), that is strongest towards the centre, and is not a photometric model. It is dimmed below the
  horizon. It is always on and is not in the list. The band replaces the dashed purple plane line.
- **The galactic centre**, Sgr A* (RA 266.4168°, Dec −29.0078°, NED), is marked with a warm glow and the label "black hole · ≈ 26,700 ly". It is
  0.072° from l = 0°, b = 0°, the origin of the galactic coordinates; the marker, the card, Aim there and the Space view all use the black hole's own position.
- **Markers.** A vector is a small glowing orb, not a crosshair, so that it cannot be confused with the ring in the middle of the
  screen and so that several vectors in the same direction (Total, CMB, Local Group, Andromeda) do not pile up. The orb is a soft glow
  in the vector's colour, a solid core (3.2 dp plus 0.9 dp per tenfold of speed) and a white centre. Stars are dots, the giants (section 11), the planets and
  most landmarks small pictures (section 11), the ring is the aim. Nothing loops: when a vector is selected a thin ring locks on (0.25 s) and one ring
  fades outwards once (0.6 s).
- **Stars by distance** (a switch in the side menu under Stars, off at first, saved; it only shows with the stars) colours each star by how far away it is, in one hue from
  light blue (4 light-years and nearer) to dark blue (4,000 and farther) on a logarithmic scale, from its Hipparcos parallax; a giant's picture gets a ring in that colour. A key at the
  lower left gives 4, 40, 400 and 4,000 ly, on a backdrop like the info box's so that a star under it does not run into its text, and the
  labels and the info box keep above it. The nearest of the 103 stars is Rigil Kent (Alpha Centauri) at 4.4 light-years, the farthest Alnilam at about
  2,000. The colours are nine steps of a sequential blue scale; the darkest has a contrast of 4.06 : 1 on the night sky and 3.6 : 1 on
  the ground below the horizon (`ui/sky/StarDistanceColour.kt`, unit tested).
- **The selected vector's arc.** A faint arc runs from "where we come from" (a hollow orb, the opposite direction, `−e`) to the marker and
  grows brighter towards it (`ui/TravelArc.kt`, unit tested). The two points are opposite, so infinitely many half circles join them;
  the arc is the one in the plane through the apex and the direction you are looking, so it always shows on screen. It is a symbol for
  "from here to there", not a path that anything travels along.
- **Labels** are pills: a rounded box with a colour dot, the name in white and the second line in the colour, and a thin leader line
  to the marker. They are spread apart, centred on their markers, and never cover a marker or an edge arrow. When an edge is too full the
  optional ones (landmarks, planets) are dropped; the mandatory ones try the other edges that the setting allows, are moved along an edge
  to an arrangement that overlaps nothing (with the gaps closed if need be), and only if even that is impossible are they spread evenly
  along their first edge, overlapping (`GutterLayout`). Along their edge they glide to a new place with a time constant of 90 ms; to
  another edge they fade out where they are and in at the new place, so they never cross the middle of the screen (`LabelMotion`).
- **The Sun's path today** is drawn across the sky: the Sun's real way for your place and for the whole local day, from the same Sun position
  as the marker (not the yearly path along the ecliptic). It is bright from the Sun onwards, with an arrowhead a little ahead of the Sun
  that points the way it goes, dimmer behind it and faint below the horizon. The hours are marked along the path above the horizon, and
  the moments of sunrise (↑) and sunset (↓) are shown where it crosses the horizon (see "Times on paths" below). A switch in the side menu
  ("Sun and Moon paths") turns it off together with the Moon's (saved). Only in the Sky view.
- **The Moon's path** is drawn the same way, in the Moon's pale colour, but over its current pass and not the calendar day: the Moon rises
  some 50 minutes later each day, so midnight would often cut its arc before it sets. The pass runs for 26 hours from the whole hour before
  its last rise or set (`DayPath.moonPass`): with the Moon up you see where it rose and where it will set, tomorrow morning too; with it
  down, where it set and where it will rise. A new pass begins at the next rise or set. Every rise and set comes from one set of samples
  fixed in time (every 10 minutes since the epoch, against the limit for the Moon's distance at each), so a pass is the same whenever it
  is built: an app started at a moment shows what one already running shows. The path is its topocentric position every 10
  minutes, so it passes through the marker and does not close on itself (the Moon moves about 13° a day against the stars). The hours are
  marked along it and moonrise (↑) and moonset (↓) are shown, by the upper limb
  as the USNO defines them: the centre 34′ of refraction plus the Moon's apparent radius below the horizon, seen from your place. Across
  the five tested cases, moonrise and moonset differ from the USNO by at most 3.1 minutes, ranging from 3.06 minutes early to 0.57
  minutes late, mostly because the sky leaves out precession (see "Precession" below). A calendar day without a rise or a set does not
  change the pass: it still runs from the last one. Only where the last rise or set is about a day or more ago (the Moon stays up or down far
  north or south) is the pass centred on now; it moves on each hour and shows the next rise or set if that comes within it. A Moon that
  dips past the horizon and back between two samples, at most about 19″ deep and under 10 minutes long, is not shown. The hours along the
  paths are written where the clocks show a whole hour, also after a clock change of half an hour.
- **The planets' paths today** are drawn the same way for Mercury to Neptune, each in its own colour but fainter and thinner than the Sun's, so
  that seven of them do not drown it (`drawDayPath`, shared with the Sun's path). The path is the planet's real way across your sky for the
  local day: its own position at every 10 minutes (so it passes exactly through the marker, even for a planet that moves a degree in a day),
  bright from the planet onwards, dim behind it, faint below the horizon. When a planet is the object in the crosshair or the one you tapped, its
  path is as bright as the Sun's, with an arrowhead. The hours along it and the moments it rises (↑) and sets (↓), where it crosses the altitude
  −34′ (a point source on the horizon, `DayPath`), are written as on the Sun's path. Checked against JPL Horizons within 2.4 minutes for all
  seven (docs/SOURCES.md).
- **Times on paths** (a switch in the side menu, on at first, saved): the hours and the rises and sets are written on every path that is
  drawn, the Sun's, the Moon's and the planets', wherever you look. With it off they are written only on the chosen body's path: the one in
  the crosshair or tapped, or the Moon while its card is open. The chosen body's times come first and are the brightest; then the Sun's,
  the Moon's and the planets', a little dimmer. A time that would overlap one already written, or lie under the side menu, is left out,
  and its dot or ring is drawn all the same (`SkyDayPaths.drawTimes`, `PathTimeSlots`). The times are written once every path is drawn, and
  what they say is made when the path is, not on every frame.
- **A light pulse runs along each planet's orbit** (`OrbitPulse`): a streak with a glowing ball at its head leaves the planet, runs a quarter of a lap
  the way the planet travels round the Sun, and fades, as the pulse along the ecliptic leaves the Sun. It follows the dotted orbit curve (the real orbit
  seen from Earth now, below), whose samples run in the direction of motion (a test checks that). The planets take turns: each pulses for 3 s every
  12 s, evenly spread, so never more than two at a time. The planets' paths and the pulses are switched on and off together by one switch ("Planets’ paths") in the
  side menu, under Planets (saved). The dotted orbits and their arrowheads are drawn either way.
- **The Andromeda Galaxy (M31)** is drawn as a long exposure: an ellipse of 3.2° × 1.0° (about six full Moons long, RC3's D25 ellipse of
  190.5′ × 61.7′) with a bright core, rotated by the position angle 35°. Size and direction follow the sky and scale with the zoom. A dashed
  circle shows the full Moon (0.52°) alongside for comparison when it becomes visible. The label gives the distance.
  Andromeda is also a vector ("Andromeda approaching") with a marker, an arrow and an info card. The companions M32 and M110 are
  left out on purpose because I have no reliable coordinates and angles for them.
- **The planets** (Mercury–Neptune) are drawn as small pictures with names (section 11), without vectors. The position is computed from
  JPL's Keplerian elements (Standish, Table 1, valid 1800–2050): mean anomaly → Kepler's equation → orbit → ecliptic J2000 →
  geocentric (minus Earth's position) → equatorial J2000, that is the same frame as the stars. The picture is about 14 dp wide, a little
  larger for a bright planet and smaller for a faint one, from a typical magnitude (no phase), and grows with the zoom to at most 24 dp. They are always on and are not in the list. During time-lapse the header shows the date. Their cards (and the
  Earth's) also say how fast the equator turns and how often: 2π times the equatorial radius over the sidereal rotation period, both from
  NASA's planetary fact sheets (`PlanetSpin`; Venus and Uranus turn backwards).
- **Model limits** apply to Sky and Space. At 1 January 2050 00:00 UTC the simulation stops and the time button
  says **Limit**. Tap it to return to now. The lower limit is 1 January 1800 00:00 UTC. Planet day paths require
  the full local day to fit. [Model coverage](docs/SOURCES.md#clock-and-model-coverage) varies by object.
- **The planets' orbits** are drawn as dotted closed curves (the dots are computed by `DotLine`, one every 6.5 dp, only inside the screen, and drawn with one
  `drawPoints` call; a dash path effect made the processor fill a screen-sized mask for each orbit on every frame): the real orbit around the Sun, as it looks from Earth's position
  now (`Planets.orbitSeenFromEarth`). 144 points at evenly spaced mean longitudes are computed from the planet's elements,
  and the direction from Earth to each point is taken. The orbits are therefore seen in perspective: Venus and Mercury
  circle the Sun's direction (Venus never reaches farther than its greatest elongation, about 47°), while the outer planets
  form wide rings close to the ecliptic because Earth is inside them. Small arrowheads show the direction of motion. The
  planet sits on its own curve. This is *not* the path the planet traces among the stars, which also includes Earth's own
  motion and gives retrograde loops. The orbits are recomputed every 15 simulated minutes.
- **Edge arrows** for directions outside the view are a small orb with a chevron pointing the way. They are kept inside the visible
  area, below the top bar and above the list, and slide apart along the edge if several point the same way (`ui/ArrowLayout.kt`, unit tested).
- **The path of the Sun:** every six seconds a streak of light with a glowing ball at its tip leaves the Sun and runs along
  the ecliptic in the direction the Sun moves (increasing ecliptic longitude, eastwards, about 1° per day).
- **Mode switch:** between Sensors and Manual the camera glides smoothly (about 0.7 s) instead of jumping. When you leave
  sensor mode the manual camera continues from the direction you were looking.
- **Unit:** speed is shown in km/s or km/h (the segmented control in the list). The choice is saved.

### 9. Lines, ground and labels (how the drawing stays whole and still)

- **Near-plane clipping** (`NearClip.kt`). The projection divides by the distance along the viewing direction, so points beside or
  behind the camera plane cannot be projected. Every line segment is therefore cut where it crosses the plane
  `z = zNear` *before* it is projected (the gnomonic projection keeps straight lines straight, so cutting the chord is exact).
  `zNear` is chosen from the screen's corner direction, so that the cut never reaches the screen. Through the other lenses a line is cut
  where it leaves the cap round the screen instead, in the 2° piece where it does (`SkyProjection.line`); a line that passes behind the
  camera leaves the cap and comes back, and is drawn as two. Before this, any ground quad with a
  corner behind the plane was skipped: in a numerical simulation of the app's own geometry that left 78 % of the ground undrawn when
  looking straight down at the widest view (140°), 7 % at 90°, and 58 % even when looking at the horizon at 140°. With the clipping
  the simulation leaves no gap. (The ground is no longer made of polygons, see the next point.)
- **The ground is one rotated rectangle** (`GroundFill.kt`). The projection keeps great circles straight, and the horizon is one, so the part of the
  screen below the horizon is a half-plane. A direction d = forward + right·u + up·v seen at the screen point (u, v) is below the horizon when
  `forward.z + right.z·u + up.z·v < 0` (z is up in east-north-up), a straight line in (u, v). So only the three vertical components of the camera's axes are needed:
  the line's distance from the centre is `forward.z · focal / hypot(right.z, up.z)`, and the ground is drawn as a rectangle turned to lie along it (or the whole
  screen, or nothing, when the line is off the screen; looking straight up or down is the same test on `forward.z`). It needs no near-plane clipping and no seams.
  It replaced 181 polygons in one path, which the graphics card could not draw directly and the processor therefore filled on every frame. A test checks it
  against the directions themselves, for 400 random camera orientations. See `docs/PERFORMANCE.md`. Through the other lenses the horizon
  is a curve, so the ground is drawn as the part of the cap below it (`LensGround.kt`): its outline is the horizon inside the cap,
  closed by the cap's rim below the horizon, in steps of 2° and 3°, projected and filled as one path. When the horizon is wholly inside the
  cap, the ground is the disc inside it (the crosshair below the horizon) or the band between it and the rim (above it, filled even-odd).
  A test checks it point by point for the three lenses, for over 100,000 points of views at every altitude, zoom and crosshair height.
- **Labels along the screen edges** (`GutterLayout.kt`). Every label is a pill against an edge of the screen, never in the middle, so that
  the crosshair and the middle of the sky stay free. Where they go is a choice in the settings panel ("Where the labels go", saved, the
  same in the Sky and the Space view):
  - **Sides**: in a column against the left or the right edge, the side its marker is on.
  - **Sides first** (the default): the same, and when a column is full, along the top or the bottom edge, the one nearer the marker,
    instead of being dropped. While every column has room it looks exactly like Sides.
  - **Nearest edge**: at the edge nearest the marker, left, right, top or bottom, and at the next nearest when that one is full. A marker
    above or below the label area (under an open panel) has its label placed as with Sides first, since the row on that side would
    otherwise be nearest for all of them, fill up and take the columns' corners.

  A label changes side, row or nearest edge only when its marker has passed 40 dp beyond the boundary (hysteresis), and so does its second
  choice. A label goes to another edge for room, or back to an earlier choice, only once that edge has had room for 0.4 s; until then it
  stays where it is, as long as it has room there, so it does not flap back and forth. The selected vector's label chooses first, then the other mandatory
  ones, then the optional ones, which go only where they fit as they are and leave every other edge as it was. Within a column the pills are stacked from the
  marker's height: neighbouring ones are merged into a centred stack, then pushed apart, and a pill is pushed past any marker or edge arrow
  it would cover. A row is the same along the other axis, each pill over or under its marker, and it keeps clear of the columns' pills, so
  in a corner the column's pill stays and the row's moves along. The pill is at most a third of the screen wide (long names and second
  lines wrap to two lines), never so wide that a pill in each column does not fit side by side (in a very narrow window; under about
  126 dp there is no room for two readable pills and no labels are drawn), and sits 8 dp from the edge, clear of Android's back gesture. The selected vector comes first, then the other vectors; landmark labels are optional and
  are hidden, not piled up, when there is no room (they return after 0.4 s of free room). The label area ends above the info box at the
  crosshair, from the frame the box appears in, so no pill slides under it. The switch "Labels" above that choice hides all labels in both views (saved); the markers and
  arrows can still be tapped. A thin leader line joins each pill to its orb. The pill glides to its place along its edge, fades out
  and in when it goes to another edge, and fades in when it appears; what is drawn is what can be tapped. A label writes light-years "ly" to stay small (the card spells them out), and says nothing of
  the horizon: the ground already shows what is below it. Stars, planets and the Sun keep their plain text next to the dot. A star's name
  is written after all the stars are drawn, from the brightest star down: to the right of it, or else to the left, above or below,
  wherever it overlaps no star's dot or picture and no name already written, and left out where none is free. The brightest (magnitude below 1.3) are named at any zoom, the others below a field of 50°.

### 10. The object in the crosshair (the info box)

The ring in the middle of the screen (in both Sensors and Manual mode) picks the object nearest to the centre of the screen from the
stars, planets, the Sun, the Moon, the landmarks, the vectors' markers, the Andromeda Galaxy and the galactic centre. A new object is taken when it is within 22 dp of the centre; it is kept until it is
more than 34 dp away or another is 8 dp nearer, and stays for 0.4 s after it has gone, so the box does not flicker. The ring takes the
object's colour, and a box at the bottom (above the list) shows:

| Object | Shown |
| --- | --- |
| Star | name, constellation, magnitude; **distance** (Hipparcos parallax, rounded to its error, "poorly known" for the worst), **size** (the radius in Suns with its error, and how far out it would reach in the Sun's place; "not measured" without a measured diameter), **spectral type** and **mass in solar masses** (20 stars, with publication and method; otherwise "not sourced yet"); where the numbers come from |
| Planet | distance now in AU, light-minutes and million km |
| The Sun | **when it rises, when it sets**, length of the day, the highest point and the altitude now (local time, for your place and date, `SunTimes`; "does not set" / "does not rise" at the poles); distance now (the Earth's orbit is not circular, 0.983–1.017 AU); mass 1 (the unit) |
| The Moon | distance now in km and light-seconds, phase, lit fraction |
| Landmark | the first lines of its card and its source; the galactic centre (Sgr A*) has its landmark's box |
| Vector | its speed in km/s and km/h, what it is relative to and how well it is known, and its source when it has a row of its own (the card has the rest) |
| Andromeda Galaxy | distance (McConnachie et al. 2005), size on the sky (RC3's D25 ellipse, ≈ 6 full Moons long) and how fast it approaches: 301 km/s along our line of sight, 109 km/s relative to the Milky Way (van der Marel & Guhathakurta 2008; van der Marel et al. 2012). Andromeda's vector sits on the galaxy, so its marker gives this box too |

**Where the box goes** (`AimBoxLayout.kt`): just above the list, unless that would cover the crosshair (it is in the middle of the screen
or below it, see *Horizon* in section 7, and can be at the list's top edge). Then it goes to the top, under the top bar. While an info card is open (it uses the top)
the box is not placed there, and above the list only below the card, which on a phone on its side reaches far down the short screen. A
place is only used if the whole box is between the top bar and the list (with a margin) and clear of
the crosshair; if neither place qualifies there is no box (a tapped object is still pinned and ringed). The box can be switched off with
the switch "Object info" in the side menu; the choice is saved. With it off, the ring
is shown only in Sensors mode, as before.

**Tap for info.** You do not have to put an object in the crosshair: tap a star, a planet or the Sun and the same box opens for it
(the nearest object within 30 dp of the tap; a ring marks which one). It stays until you tap the box, or the empty sky, which closes it (the
next tap on the empty sky opens the side menu). Tapping the
box also keeps the crosshair from bringing the same object back until it has left the crosshair. Vectors and landmarks still open their cards
when tapped. Tapping works also when the automatic box is switched off (`TapPick.kt`, unit tested).

Distances and masses come from `StarFacts.kt` and are documented, with every publication, in [docs/SOURCES.md](docs/SOURCES.md).

### 11. Landmarks, the Moon and space probes

Landmarks (`Landmarks.kt`) have a marker, a label (the same system as the vectors, so they never overlap) and an info card
with distance, size, position right now, uncertainty and source. They are always on and cannot be switched off.
Most landmarks are drawn as a picture of their kind (below). An extended object (a galaxy, a nebula, the Pleiades) that is larger on
the sky than its picture also gets a soft blob and a dashed ring at its true angular size, and the orientation (position angle) is not
drawn, so the size is the mean of the long and short axes. Large-scale regions (Virgo Cluster, Great Attractor, Shapley) also have a
muted glow, and a dashed ring where they are large enough. The Great Attractor marker sits on the Norma Cluster, which the literature
identifies as its core; the Shapley marker sits on its core cluster Abell 3558; the Virgo marker on the NED position next to M87.

**Star clusters and nebulae** (`DeepSky.kt`, from `SkyObjectsData.kt`): the ones that can be seen with the naked eye, 85 open
clusters and the Hyades, 8 globular clusters, and the Lagoon and Carina Nebulae. An open cluster is in when Kharchenko et al. 2009 give it
an integrated V of 6.0 or brighter, Hunt & Reffert 2024 count it as a bound, reliable cluster, and it shows as one: either the light left
once its naked-eye members are seen as stars is still magnitude 6.0 or brighter, or it has at least three naked-eye stars at its distance
that the field does not explain. A title is a SIMBAD name and the Messier or catalogue name ("Praesepe · M44"), and the other names are
search words ("beehive", "ngc 2632"). The card of an open cluster has the number of stars bound to it, its brightness, the radius
that holds half of them (the dashed ring is twice that), the distance's span with Gaia's systematic error, and its age as a span; a
globular cluster's has Harris' brightness and size and Baumgardt's distance; a nebula's lists the clusters in it, which have no markers of
their own. Down to magnitude 4.0 they are drawn at any zoom, the fainter ones once zoomed in below 50°, as the stars, and a picture that
would overlap a giant star's, another landmark's or a brighter cluster's is left out (`LandmarkPlacing.kt`); the other landmarks are drawn
as before. The Pleiades (M45) keep their own card, with the ring
of the others: 3.07°. The rule, its sources and the decisions by hand are in [docs/SOURCES.md](docs/SOURCES.md).

**The black holes the Event Horizon Telescope has imaged**: M87* (2019) and Sgr A* (2022) have markers (M87* the picture of a black hole, smaller than the
others, so that the Virgo Cluster's galaxies show round it) and cards
with size of the ring, mass and distance and their papers (EHT Collaboration, arXiv:1906.11238, 1906.11243 and 2311.08680, see
[docs/SOURCES.md](docs/SOURCES.md)). They have no vectors. The Sgr A* marker is the galactic-centre label (tap it for the card); M87* sits
about a degree from the Virgo marker, because it is at the heart of the cluster's dominant galaxy. In the Space view M87* is placed
at the EHT distance of 16.8 Mpc.

**Pictures** (`ui/common/BodyIcon.kt`, `BodyIconAtlas.kt`). Each planet has its own picture, and so does each kind of deep-sky object:
a spiral galaxy (M33, and Andromeda and Triangulum in Space), an irregular galaxy (the Magellanic Clouds), a nebula (M42, the Lagoon
and Carina Nebulae), a star cluster (the open clusters), a globular cluster (a warm ball of stars), a cluster of galaxies (the three regions), a black hole (M87*), a quasar (3C 273) and an X-ray binary (Cygnus
X-1). They are stylised drawings: not to scale, not lit or turned the way the body is now (Saturn's rings are not at their real tilt),
and the same picture for every object of a kind. The poles, Barnard's Star with its trail, the Moon with its phase, the space probes
and Andromeda's image keep their own marks. In the Sky view the deep-sky pictures are 18 dp (the regions 22 dp, the black hole 14 dp)
and grow a little with the zoom; in the Space view the planets are 12 dp (Earth 13 dp, inside its ring), the four large galaxies of
the Local Group 16 dp and the structures 14 to 22 dp, and a planet's arrow starts at the edge of its picture (it is left out when it would
not reach 7 dp past it). Each drawable is drawn
once into a bitmap with mipmaps, at the largest size it is shown, and then scaled, so a frame allocates nothing for them. The 19
drawings are SVG files in `assets/brand/icons/body/`, made into drawables by `tools/svg_to_vector.py` (see
[assets/brand/README.md](assets/brand/README.md)); a test checks that every picture is the drawable made from its SVG.

**Giant stars** (`SkyObjectsData.kt`, written by `tools/make_sky_objects.py`; `StarFacts.kt`). Every star that can be seen with the naked
eye (V magnitude 6.0 or brighter in Hipparcos) and has a measured radius of at least 100 times the Sun's is drawn as a picture of its
colour: red for spectral classes K and M and the carbon and S stars, yellow for F and G, blue-white for O, B and A. They are 84: 10 of the
bright stars (Betelgeuse, Antares, Deneb, Wezen, Atria, Sadr, Enif, Scheat, Menkar and Tarazed) and 74 more, 68 of them red. The radius is
the star's angular diameter, measured directly (JMDC, by interferometry or a lunar occultation), times its distance (the Hipparcos parallax
with the smaller error, as for the bright stars). The name is the IAU's where it has one (Garnet Star, Rasalgethi, La Superba), else its
Bayer or Flamsteed designation written out (Rho Cassiopeiae, 119 Tauri), else its variable-star name (R Doradus, V509 Cassiopeiae), else
its number in the Bright Star Catalogue (HR 2169); the constellation is the one its position lies in by the IAU's boundaries. In the Sky
view the picture is 8 to 20 dp, larger for a brighter star and with the zoom; a star fainter than magnitude 4.0, as 55 of the 74 are,
appears once the field is below 50°; one found with the search has its card open and is drawn at any zoom, and one in the box
stays while it is there. In the Space view the picture is 10 dp. The card
gives the size ("690 times the Sun's radius (± 13 %). In the Sun's place it would reach past Mars's orbit" for Betelgeuse) and the
spectral type, for every star with a measured diameter (75 of the 103 bright stars; Capella's card gives the two radii of its pair
instead). Where the distance is known to worse than 30 %, as for the Garnet Star, the size is the range the parallax allows. How each
value is chosen, and what was left out and why, is in [docs/SOURCES.md](docs/SOURCES.md).

**The Moon** (`Moon.kt`). Schlyter's simplified series: orbital elements with twelve longitude, five latitude and two
distance perturbations. The result is ecliptic of date, which is corrected with the general precession (1.3970° per
century) to J2000 and then converted like the other objects. For the observer, parallax is computed with a spherical
Earth: the Moon's vector (distance in Earth radii) minus one Earth radius upwards in ENU. That moves the Moon down by up to
about 1°. The phase comes from the elongation ψ (ecliptic longitudes of date, the Moon's latitude included): illuminated
fraction = (1 − cos ψ)/2, waxing if the Moon is east of the Sun. The disc is drawn at least 9 dp across, with the lit side
facing the Sun in the image: a half-circle on the Sun side plus a half-ellipse for the terminator, with semi-axis
|cos ψ|·radius. The Moon has no vector.

Check against JPL Horizons (body 301), 2026–2030:

| Quantity | Error |
| --- | --- |
| Geocentric position, J2000 | ≤ 0.05° (2–3 arcminutes) |
| Distance | ≤ 0.1 % |
| Topocentric position, Gothenburg | ≤ 0.03° |
| Illuminated fraction | within 0.6 percentage points |

**The space probes** Voyager 1 and 2 are Sky markers. Their directions approximate the view from Earth's centre,
including light time. Their cards give full speed relative to the Sun, distance and light travel time to the Sun.
The app interpolates annual position and velocity samples from [JPL Horizons](docs/SOURCES.md#voyager-directions-speeds-and-distances)
between 1 January 2025 and 1 January 2030 at 00:00 UTC. Outside this interval the markers disappear, open cards explain
the date range and the simulation continues.

**The heliosphere nose** is a vector, "Heliosphere nose": the Sun's speed relative to the local interstellar gas, 25.4 km/s
towards (255.7°, +5.1°) in ecliptic J2000 coordinates (RA 17.0 h, Dec −17.6°, Ophiuchus). IBEX measurements of neutral helium:
Bzowski et al. 2015 (ApJS 220, 28, arXiv:1510.04835) give an inflow direction of 255.8° ± 0.5°, +5.16° ± 0.10° and
25.8 ± 0.4 km/s. McComas et al. 2015 (ApJS 220, 22) recommend 25.4 km/s. Older analyses give 23.2 km/s (IBEX 2012) and
26.3 km/s (Ulysses). The Sun moves towards the inflow direction, so the marker lies where the gas comes from.
The numbers were checked against the papers' tables: Bzowski "Direct fit, full set" (255.8° ± 0.5°, +5.16° ± 0.10°,
25.8 ± 0.4 km/s) and McComas "Working values" (25.4 km/s, 75.7°, −5.1°). McComas gives the direction the gas flows
*towards*, which is the antipode of Bzowski's inflow direction, so the two agree.

**Barnard's Star** moves from its Gaia DR3 position at J2016.0 with constant space velocity. The Sky marker,
distance and dashed trail follow the displayed date. Its approach increases the angular motion. The next 1,000 years
from J2027.0 span about 3.08° in this [illustrative projection](docs/SOURCES.md#barnards-star).

### 12. The Space view (`SpaceView` and `astro/Space*.kt`)

The first button in the top bar switches views: it shows the view you are in (the *Sky* or the *Space* icon and name), and a tap goes to the
other one. Space is a second custom view, not a mode of the sky view. It does not use the sensors (the Sensors button is dimmed there and
does nothing, so the other buttons stay where they are) and the Sky view is unchanged.

**World.** Light-years, equatorial J2000 axes, the Sun at the origin: the same frame as the directions in `Vec3`, so a direction in
the Sky view and a body in Space line up. Every position is computed in `Double` relative to the camera, and only the pixel
coordinates become `Float`, so the scale from 25,000 km to billions of light-years does not lose precision.

**Camera** (`SpaceCamera`). An orbit camera around a focus point: drag turns it, pinch zooms logarithmically
(`log10 D −= log10(scale)`), a tap on a level of the zoom row (Earth · Planets · Stars · Galaxy · Group · Virgo · Cosmos) glides there. The field
of view is fixed at 50° and "up" is the ecliptic's north pole, so the planetary orbits lie flat and the galactic plane is seen tilted
against them. Lines that cross the camera plane are clipped with `NearClip`. The camera comes no nearer than 0.3 AU to its focus,
unless it follows a body: then it comes to 2.6 times the body's radius, and never nearer than 25,000 km (Jupiter 186,000 km, Mars and
the moons 25,000 km), so that it is never inside a planet. A pinch that starts nearer than the floor can only zoom out.

**Following.** The Earth level, and a card's "Fly there" for a planet, the Moon or a moon, leave the camera following the body: as the
time runs, the focus stays on it, and the readout says "Following Jupiter". A drag still turns the camera round it and a pinch zooms;
another level or another flight ends it, and it is saved with the camera when the activity is re-created. A moon that would go round
faster than once in two seconds on the screen in a time-lapse (Io at a day a second) is not followed: the camera flies to its planet,
no nearer than it was, and the readout says "Following Jupiter (Io too fast to show)"; when the time-lapse slows down it flies back.

**Flights** (`CameraFlight`). One eased progress value (a cosine ease, 0.5–3 s depending on how far the zoom changes) drives the logarithmic
distance linearly. The focus does not move at the same rate: it moves by the *share of the distance travelled* (the fraction
`(D(s) − D0) / (D1 − D0)` of the way), so that the destination keeps the same place relative to the screen centre throughout. A flight that only
pans eases the focus directly. The destination is a function that is asked again at every step: a planet is followed while the simulated time runs
(the camera arrives at where it is when the flight ends), and a card's "Fly there" for a moving body or a vector's anchor does the same. After a
flight to a planet or a moon the camera follows it on (above); after any other it stays where it arrived. A pinch or another flight ends a flight in progress, a drag only turns the
camera, and with the system's animations off a flight is a jump. Sgr A* is a destination (the black hole's position, from 30,000 ly); an
unknown card id leaves the card open and says so in a toast.

**Layers** fade in and out with the viewing distance (`SpaceLod`), so a layer never shows as a smear at the wrong scale:

| Layer | Visible | What it is |
| --- | --- | --- |
| The Sun | out to 300,000 ly, gone by 3 million ly | A disc with a wide glow among the planets, shrinking to the size of a bright star as the rest of the solar system fades, so that it is still there among the stars and where the arrows and the Sun's path start at the Galaxy stop |
| The solar system | fades out between 300 and 3,000 AU | The planets with their real orbits around the Sun (`Planets.orbitHeliocentricEquatorial`, following the time button), the Earth, rings of 1, 10 and 100 AU (fading out as the screen narrows from 0.1 to 0.05 AU across), and near a planet its moons (below). Each planet's label shows its distance from the Sun and **how fast it goes round it** (`Planets.orbitalSpeedKmS`, checked against JPL Horizons), with a thin arrow whose length is that speed × T like the vectors' arrows (left out when it would be shorter than about 9 dp) |
| Stars | from about 3,000 AU to 300,000 ly | The 103 bright stars and the 74 giants in 3D: direction times Hipparcos distance; the giants as their pictures, 10 dp |
| The Milky Way | about 3,000 ly to 30 million ly | A schematic disc and the galactic centre at 26,674 ly, the Sun's orbit as a dashed ring (all marked schematic), and one cycle of the Sun's up and down through the disc, drawn 20 times taller |
| The Local Group | 30,000 to 300 million ly | The 101 galaxies of McConnachie 2012, Andromeda, dotted ring of 1.06 Mpc (the zero-velocity surface) |
| Nearby galaxies | from 300,000 ly | 40 bright galaxies within 12 Mpc |
| Structures | from 3 million ly | The Virgo Cluster, the Great Attractor, the Shapley Supercluster, 3C 273 |
| The galaxy field | from 3 million ly | 41,637 real galaxies as faint dots, coloured by distance |

**Moons** (`MoonLayer`, `MoonRules`, `astro/Moons.kt`). The Moon round the Earth and 21 moons round their planets: Phobos and Deimos, the
four large moons of Jupiter, Saturn's eight from Mimas to Iapetus, Uranus's five and Triton and Nereid. Each orbit is a simple model
fitted to JPL Horizons for 2000–2050 by `tools/make_moons.py`: a moon is within 3° of its real place seen from its planet in those
years (Nereid within 2 % of its orbit), and less and less in step before 2000 (see [docs/SOURCES.md](docs/SOURCES.md)). The Moon is the
app's own lunar series, and the Earth and the Moon go round their barycentre (the Earth 4,671 km from it), which is the point the Earth's
orbit and its elements describe. The Earth level is 1.2 million km across and follows the Earth, with the Moon and its orbit.
What shows comes in a moon at a time as the camera nears: its orbit when it is 16 dp across, the moon as a dot when its orbit is 6 dp
clear of the planet's disc, and its label and a tap target when the orbit is 24 dp across and 8 dp from the next one. At Saturn after
"Fly there" (8.8 million km across) that is Titan, Hyperion and Iapetus with labels, and the inner moons as dots. A moon behind its planet is hidden, and in a
time-lapse a moon that goes round faster than once in two seconds on the screen is not drawn, only its orbit. Near the camera a planet
becomes a disc at its real size, lit from the Sun (the picture fades into it over 4 dp), and a tap anywhere on the disc picks the planet;
Saturn has its rings, from the C ring to the A ring with the Cassini division, in the plane of its equator, the half behind the planet
drawn before it and the near half after it. A planet's own orbit is drawn from extra points near the camera, closer together the nearer
they are (`OrbitPiece`), so that it stays a smooth curve through the planet. A moon's card gives its planet, its mean distance from it,
its period (a moon that goes round against its planet's turning says so), its radius and the source; a planet's card lists the moons
shown. The orbits are recomputed once per simulated day, and the bodies' places on the screen move only when they have moved 0.25 px, so
the recorded pictures of the orbits stay valid while the camera follows a body.

**Arrows.** Each vector is drawn from the body it belongs to. From the Earth stop to the Stars stop its length is *speed × T*, where T
is picked so that the fastest arrow in view is about a fifth of the screen's short side (the ladder `ArrowTime` runs from 15 seconds to 1
billion years; the steps under a day are for the Earth level and the planets' moons). T is written in the view ("Arrows = speed × 10 years of travel"). During a camera flight T follows the zoom instead, so
every arrow keeps its length on the screen and the figure is not shown; after the flight T eases in 300 ms to the step for the new view
(`ArrowWindow`). From the Galaxy stop outwards the arrows only show directions: every arrow is 56 dp long seen from the side, the speeds
are in the labels, and the view says so ("Arrows show directions only"). Seen along its length an arrow is shorter and points to or from
the middle of the picture, as any line in the scene does, so that it keeps its direction as the view turns (drawn 56 dp on the screen
whatever the view, an arrow seen from behind swung round its start). To scale the Sun's motions would be dots next to the Milky Way, and beyond the
Local Group T would have to be longer than the age of the universe. Between 3,000 and 30,000 light-years the lengths go over from the
one to the other, evenly on the log scale (`SpaceLod.directionOnly`); there no arrow is speed × T, and the view says "Arrows are not to
scale here" instead of a figure. Which arrows are drawn is still decided to scale: a motion that
would be a stub there (the Earth's rotation next to the Milky Way) stays out unless it is selected, except the Milky Way's and the
Local Group's motions and the parts of the Local Sheet's. Its length for that is the one seen from the side, so that an arrow the view
looks along, short on the screen but not small, stays in. Near the solar system that has three consequences you should know:

- The lengths are proportional to the speeds and in the world's scale, so the Earth's orbital velocity is a long arrow next to the
  Earth in the inner solar system and a dot next to the Sun's motion in the Milky Way. An arrow under 10 dp seen from the side is replaced by a
  stub 10 dp long seen from the side, along the arrow, marked "not to scale" in its label and crossed by a short break mark, so that it is recognisable even when its label
  is left out; a line under the scale axis explains the mark while one is on the screen (it is no longer drawn dashed). Only the arrows
  that start at the Earth or the Sun get a stub there (`ArrowTime.drawsStub`): those of the Milky Way's centre, the Local Group and
  Andromeda would start 26,000 to 2.5 million light-years behind the scene, so from the Earth stop to the Stars stop they are left out
  unless selected, and the Milky Way's and the Local Group's (with the Local Sheet's parts) come in beyond 3,000 light-years. A stub runs along the
  arrow in the world, so that seen along its length it is shorter, like everything in the scene, and keeps its direction as the view turns.
  A long arrow that is only cut by the screen edge or the camera, or short on the screen because the view looks along it, is not a stub:
  it gets no head where it is cut, and no break mark.
- An arrow is velocity × T, **not a path**. Orbits curve, so over a long T the straight arrow overstates where a body goes.
- Andromeda's arrow points from Andromeda to the Sun, because the velocity (−301 km/s) is the approach. In the Sky view the marker is
  the direction *to* Andromeda.

| Vector | Starts at |
| --- | --- |
| Earth's rotation, Earth around the Sun, Total | Earth |
| Solar apex, Sun around the Milky Way, Solar system vs CMB, Heliosphere nose | the Sun |
| Milky Way vs CMB (derived) | the galactic centre |
| Local Group vs CMB, and the three parts of the Local Sheet's motion | the Local Group's barycentre (the midpoint between the Milky Way and Andromeda, an assumption of McConnachie 2012) |
| Andromeda approaching | Andromeda |

**How an arrow looks: light trails** (style 02 of the design, `ui/space/LightTrail.kt` and `ui/space/LightTrailPainter.kt`). A thin glowing line in the vector's colour, brighter the nearer the head (18 % of the
colour at the origin, 77 % after 39 % of the line, full after 76 %), with small points of light running along it, to a double open
arrowhead whose tip is exactly at the vector's end B. Everything is in logical pixels (dp), and the look depends on the projected length L:

| L | Look |
| --- | --- |
| under 3 dp | a short line, no head, no point of light |
| 3 to under 26 dp | one open head scaled by min(0.83, L / 16), no point of light |
| 26 to under 32 dp | the same, with a point of light |
| 32 to under 48 dp | double head and points of light, scaled by L / 48 |
| 48 dp and up | the full double head and points of light |

The points of light show the direction, **not the speed**: every point takes 2 s from the origin to the head, however fast the body goes, and
the number of points is the length of the line over 16 dp, from 1 to 10 (the design sheet had 29 dp and 5; the app runs denser, and the points cost no measurable time). The number written at the tip is the speed, and changing between
km/s and km/h changes only that number. Each vector has a fixed phase from its id, so the points are at the same place after a reload
of the list. If B is off the screen, the arrow is cut at the screen edge and gets no head there. The arrows are drawn under the discs of
the Sun and the planets, so the discs are clear where the arrows begin; the selected arrow is a little brighter and keeps a thin ring at
its body. The points move only while an arrow of 26 dp or more is in view: the activity's frame loop asks `SpaceView.frameIntervalMs`
for a frame every 15 ms (about 60 a second, the constant `SpaceView.MOVING_FRAME_MS`, which can become a setting; every 33 ms when the
galaxy field or the microwave background is drawn) and otherwise four a second, and it stops when the app is in the background. Whatever
else moves (a flight, a drag, a pinch, a label that glides) is capped at the same 60 a second, although the screen runs at 120 Hz. With the
system's "remove animations" switched on, the points stand still. The planets' own speed arrows (thin, on the same scale) are not light trails.

**What is recomputed when.** An Android view redraws the whole scene whenever anything in it changes, so one moving point of light would
make the view recompute everything 60 times a second. It does not: what depends only on the camera, the time or the data is worked out
when that changes and played back afterwards. (1) The planets' positions and velocities and the list of vectors (`BodyVectors`) are
recomputed every 10 s of simulated time (`SpaceView.WORLD_REFRESH_MS`) and when the unit or the position changes; fast-forward moves the
time by more than that in one frame, so then they are recomputed every frame. (2) The planets' orbits are recomputed once per simulated
day and the three AU rings once. (3) The rings and orbits are recorded in an `android.graphics.Picture` and played back while the camera,
the screen and the orbits are the same. (4) The geometry of each arrow (its two ends on the screen, the clipped end, the time window
that sets its length) is rebuilt only when the camera, the world data, the set of visible vectors, the selection or the unit changes;
only the light itself is drawn on every frame. (5) The text readout and the scale axis are recorded the same way and rebuilt when their
text or the size of the screen changes, and so are the label pills while none of them is gliding. (6) Lines are cut to the screen by
`ScreenPolyline`, which allocates nothing: it makes the near-plane cut and the screen cut in one pass and projects each point once. A test
compares it, line for line, with the version it replaced. Measured on the phone (Pixel 8 Pro, Space view at the Earth level as it was then, about 3 AU across): with the
camera still, one frame costs about 1.2 ms of the UI thread (4.0 ms before) and the app uses about 50 % of one CPU core (80 % before);
with the camera turning by itself, about 2.8 ms and 75 % (141 % at an uncapped 120 frames a second at first).

**What is a drawing.** The Milky Way's disc (a glow with the scale length 2.6 kpc and no edge, after Bland-Hawthorn & Gerhard 2016),
the Sun's orbit ring and the Local Group's barycentre are symbols or assumptions, and the view says "schematic". Spiral arms are not
drawn, because they were not verified. The Sun's up and down through the disc is a sine through measured values: its height of 20.8 pc
above the midplane (Bennett & Bovy 2019), its vertical speed W = 7.25 km/s and a period of 95 million years (Konietzka et al. 2024).
It is drawn 20 times taller than it is, for one cycle from the Sun along the orbit's circle, with thin lines down to the circle so that
the height shows in perspective, and it fades towards the end. Its card gives the figures and what the sine leaves out: the real
motion is not strictly periodic, and the period's uncertainty alone moves the end of the cycle by about ten million years.

**The galaxy field** is real: 41,637 galaxies from the Updated Nearby Galaxy Catalog, the CfA Redshift Catalog (without the entries it marks
as not galaxies) and RC3, with distances from redshifts moved to the CMB frame (as Carr & Davis 2021 describe) and Planck 2018. The Great
Attractor, Shapley and 3C 273 use the same correction, so their markers sit among the field's galaxies. It is drawn in *redshift space*, so clusters are stretched along the line of sight,
and the catalogues cover the sky unevenly, so a gap is not a void. See [docs/SOURCES.md](docs/SOURCES.md), section 4.

**Tapping.** A tap on a body, galaxy, star, planet or arrow opens the same card as in the Sky view (the Earth too: its distance from the Sun and its speed round it, from the same orbital elements as the other planets; a pill is tapped anywhere inside its frame, and a marker wins over an arrow that starts at it); "Aim there" becomes "Fly there".
**Labels** are pills along the screen edges, as in the Sky view and placed by the same setting, with a thin leader line to each marker
(`EdgePills`, which uses the same `GutterLayout`): the vectors' pills have the name and the speed with its unit, and point at the arrow's tip. An arrow that turns more
than half a turn a second in a time-lapse (Earth's rotation, at a day a second and faster) has its pill at its start instead, where the body
is, as one at a tip going round would change places with its neighbours many times a second (`ArrowLabelAnchor`). While the gesture hint
shows at the top, the labels start under it. Where the area is too short for a label against its top and one against its bottom (a short
split-screen window with a panel open), the bottom row's labels keep clear of the top row's. When the edges are full, the labels that do not fit are
dropped, not piled over the list: the vector list below carries the same colours and names. Only the selected vector and the Earth are always labelled. The
labels of planets, stars and galaxies are pills too; a planet's has its distance from the Sun, its speed round it and, on a line of its
own, how fast its equator turns (`PlanetSpin`); each of the two lines wraps on its own, and a number stays with its unit. Single stars are named only up to 30,000 light-years out (fully up to 3,000):
further out they all sit on the Sun, so from the Galaxy stop outwards their names would only fill the columns (`SpaceLod.starNames`).

**The zoom row** (`ZoomRow.kt`, `ZoomScale.kt`) sits under the top bar in the Space view (in a landscape window, in the top bar's own row), one column per level of `SpaceStops.all`: an icon
above, a dot on a thin line shared by all seven, and the name below. The whole column is one tap target (it calls `SpaceView.flyToStop`,
the same code the old stop chips used) and one accessibility element with its name and its selected state; the icons, the dots and the
label are hidden from screen readers. The columns are of equal width, and the centre of column *i* is `W · (i + 0.5) / 7`. The selected
column has a light turquoise icon with a faint glow and a semi-bold label; the other labels do not move when it gets bolder.
The star marker is a separate view in front of the line that lets touches through. **How it follows the zoom:** `SpaceView` has the camera's
own continuous zoom coordinate, `camera.logDist` (log10 of the distance in light-years). Every frame `MainActivity.tick()` hands it to
`ZoomRow.setZoom`, and `ZoomScale.position` turns it into a position between the columns: with the levels at `logDist` *a* and *b*
on either side, `t = clamp((z − a) / (b − a), 0, 1)` and the position is `i + t`, which also works for a falling value, so the marker is on the
centre of a column exactly at its level and moves smoothly between two while you pinch or a flight glides. The levels are not
guessed: they are the same `SpaceStops` the flight uses. The marker only reads the camera and never starts a motion, and the row has no
animation of its own, so there is nothing for "reduce motion" to switch off; the camera's own glide is the only movement. The nine icons
(`ic_zoom_*.xml`, `ic_zoom_marker.xml`, `ic_time_lapse.xml`) are VectorDrawables made from the SVG files in `assets/brand/icons/` by
`tools/svg_to_vector.py`, which compares every result pixel by pixel with the SVG.

**The bottom menus** (the design's measurements: `assets/brand/reference/bottom-menus-layout.svg`). A bar of three buttons, *Vectors*
and *Settings* in two equal parts with *Search*, a magnifying glass without a name, 64 dp wide between them, sits at the bottom of the
screen on the same dark surface as the panel above it. Only one panel is open at a time: touching a button opens its panel and closes
the open one, touching the open one closes it, and with all closed only the bar is left. **Both are closed when the app starts**, so the first thing on the screen is the sky or space. The buttons always have the same names; the arrow turns over and the colour changes (the open one is turquoise, semi-bold)
to show which is open, and a star on a thin line glides under it (180 ms; with the system's animations off it just moves). A panel
that is open when you go to the Sky view is put away and comes back when you return to Space; a panel you open by hand in Sky stays.
The bar stays where it is while a panel scrolls (the scrolling part of a panel is at most 46 % of the screen tall), and the sheet takes touches itself, so
nothing reaches the map behind it.

*Vectors* has "Speed" with the km/s | km/h control on one line (it stays while the list scrolls), then one row per vector from `Motions.all`:
a dot in the vector's colour, its name, its speed in tabular figures and a round mark (filled with the colour and a check when the vector
is shown, a thin ring when it is not). A touch anywhere on the row shows or hides the vector. **Touch and hold opens its details card**
(a plain touch used to open it; the menu design gives the touch to the mark, so the card moved to the long press). The thin line under a
row is its speed on a logarithmic scale, 0.01 km/s (nothing) to 1,000 km/s (the whole width), always computed in km/s, so the lines do
not change with the unit. The folded row "How these speeds add up" holds the old explanation of the reference frames word for word, plus
a sentence about the long press and the lines. Total starts off, the others on, as before.

*Search* has a field and, as you type, a list of what matches, at most 40 rows: the Sun, the Moon and the planets, the landmarks (a star cluster by its other names too, and a catalogue name with or without its space, "m 44" or "m44"), the
vectors, the 103 bright stars and the 74 giants ("Giant star in …"; "giant" with a constellation, as "giant cepheus", lists the giants in it), and the galaxies of the Space view. Each word you type must begin a word of the name, or of what it is (a
star's constellation, so "orion" also lists Rigel and Betelgeuse, after the Orion Nebula); case and accents do not matter ("bootes"
finds Boötes). A name with " · " in it is two names of one thing, and a name that is the whole query comes first, so "andromeda" finds the
Andromeda Galaxy (M31) before the vector "Andromeda approaching" and the dwarf galaxies Andromeda I, II and so on (`ui/search/SearchIndex.kt`,
unit tested). The keyboard comes up when the panel opens; Back first puts the keyboard away, then closes the panel. The last query is kept,
also when the phone turns, and is selected when the panel opens again, so typing replaces it. Choosing a row (or the keyboard's search key,
for the first row) closes the panel and opens the row's card. Then it does what the card's *Fly there* or *Aim there* does: in the Space
view the camera flies there and the card closes, so that it does not cover the destination (what has no place in Space says so, and the
card stays); in the Sky view in manual mode the view turns there and the card stays at the top; in sensor mode the arrow below shows the way.

**Finding it in the sky.** In sensor mode the phone turns the view, so *Aim there* and the search do not turn it (they used to switch the
sensors off). An arrow at the crosshair points the shortest way to turn the phone, with the name and the degrees left on the other side
of the crosshair, and a ring marks the target while it is on the screen; when it is inside the crosshair's ring, one ring spreads from it
and the arrow goes. A message says how high it is and in which direction, or that it is below the horizon (then the arrow points through
the ground). The card closes, as it would cover the crosshair. The direction is worked out every frame, so a planet or the Moon is
followed as the clock runs; Back, manual mode or the Space view take the arrow away, and turning the phone keeps it (`ui/sky/SkyGuide.kt`;
the angle and the way on the screen, `GuideArrow.kt`, unit tested).

*Settings* has one row per choice, each with an icon, a title, a line that says what it does and a switch or a choice: *Labels*, *Where
the labels go* and *Cosmic microwave background* (Auto, On or Off; the side menu has it too, as it is for Space as well, and the two always
show the same choice). What the Sky view draws is in its side menu, below.
Then the links "How to use" and "About & sources", in a debug build the link "Terminal", and the version ("Cosmic Apex v1.0.0 (debug build)"). Every choice is saved under the same key as before.
(The list used to be called "list", and it held both the values and the settings.)

**The side menu of the Sky view** is what is drawn there. A tap on the open sky opens it along the left edge, and another closes it. It is a
column of icons, 48 dp each and without names, between the top bar and the bottom menu (and above the key to the stars' colours); it
slides in over 150 ms, at once with the system's animations off, and scrolls when the window is too short for it. A lit icon is
turquoise with a dot under it, one that is off is dimmed and has none, so the state does not rest on the colour alone. Top to bottom:
*Stars* (a second column with the stars and *By distance*), *Constellations*, *Milky Way* (the band and the glow at the galactic
centre), *Deep sky* (the Andromeda Galaxy's picture, the galaxies, nebulae, clusters, regions, black holes and other objects), *Planets*
(with *Planets' paths*), *Sun and Moon paths*, *Times on paths*, *Grid* (a second column with the grid, the ground and the compass), *Horizon*
(where the crosshair sits: *Middle*, *Low* or *Lower*, always lit, see section 7), *Projection* (*Rectilinear*, *Stereographic*,
*Fisheye* or *Equal area*, always lit, see section 7), *Object info* and the
*Microwave background* (Auto, On, Off). The grid is the altitude circles, the ecliptic with its pulse, the poles, and the galactic plane
while the Milky Way is off; the horizon, the Sun, the Moon and the motions' markers and arrows are always drawn. A tap on a switch in
the first column shows its name and new state beside it for 1.5 s ("Constellations · off"); an icon with a second column has a small
arrow and opens the column beside it, level with the icon (a switch in the first column closes an open second column first).
Every choice is saved (new keys, on at first, for the eight layers and *Times on paths*, `horizon` for where the crosshair sits and
`projection` for the lens; the
four that were in Settings keep their keys). Switching a layer off lets go at once of what the info box, the crosshair or the arrow
to a target had of it; a search for something in a hidden layer shows the layer again, and the message says so. The menu is never
open with a card: a tap on the open sky closes the card first, and a card that opens closes the menu. Nothing behind the menu takes a
touch, and no label is drawn under it: the left column is no choice while it is open, *Sides* uses the right column, and a label with
no room is left out until there is (`ui/sidemenu/`, `ui/sky/SkyTapRule.kt`, `ui/sky/SkyLayer.kt`, unit tested). Back closes its second
column, then the menu; a screen reader has the action "Show what is drawn" on the sky, and reads each icon with its state. The Space
view has no side menu, and a phone on its side has it too, as it has no other menu. The new icons are made from the SVG files in
`assets/brand/icons/menu/` by `tools/svg_to_vector.py`.

**The scale axis** at the bottom is logarithmic from 25,000 km to 6 billion light-years, with a tick for every tenfold step and labelled
ticks at 1 million km, 1 AU, 100 AU, 1 ly, 1,000 ly, 1 million ly and 1 billion ly. A screen narrower than 0.1 AU is given in km
("screen ≈ 253,000 km"). The marker shows how wide the screen is. Where the galaxy field is visible,
a line says that the dots are real galaxies and that a gap is survey coverage, not a void. A note too wide for the screen is broken into lines,
at " · " first (`TextWrap`), and the axis moves up with it; the places of the arrows' line and the galaxy note are kept while they are empty, so
the axis does not jump when they come and go.

**Redrawing.** The sky view is redrawn every frame because it follows the sensors. The Space view is redrawn only when something changes
(a touch, a glide, a fast clock) and otherwise four times a second; it used to redraw every frame, which made the large scales lag. Rings
that never change are computed once, lines are clipped to the screen before they are dashed (a dashed ring millions of pixels long was
very slow), and the Milky Way's disc is one polygon with a radial gradient instead of 22 stacked ones.

**Gestures.** After a pinch, in the Space view the finger that stays down does not turn the view until it is lifted (its last position
was old and it made the view jump). In the Sky view the finger that stays down carries on from where it is (`DragTracker`), whichever finger
was lifted first. In both, a pinch is never a tap.

**The About page** (tap the logo, or "About & sources" in the Settings panel) says in the app what the numbers are, where
they come from and what to be careful about. Its text is `ui/panels/About.kt`, and a test checks that every paper it names is in
[docs/SOURCES.md](docs/SOURCES.md). Its section Contact, before the version at the end, links to this repository on GitHub, where questions, mistakes and ideas are
welcome as issues (only that address is a link). It covers the whole screen, so while it is open the rotation sensor, the clock and the drawing
behind it stop, as they do when the app is in the background (`SceneGate`). It closes with Back or with *Close* at the bottom right,
the same kind of action as the info card's, under a thin line where the text ends (`ActionRow` with `endAligned`).

**The terminal** (debug builds only: "Terminal" in the Settings panel) is a page like About with the app's own figures and lines. At the
top, the CPU that the process has used since the previous reading, in per cent of one core as `top` gives it (two cores in full use make
200 %), the memory it takes in all (PSS), and its Java and native heaps, read once a second while the page is open. Under them are the lines
that the app writes as things happen (a start, a turn of the phone, a change of view, a data file read), the newest last. They are kept in
memory only, the newest 500, and nothing goes to a file or to the system log. Unlike About it does not stop the drawing behind it, so the
CPU figure is what the view under it costs (and a little for the page itself). Back or *Close* closes it; turning the phone keeps it open.
From a computer, `adb shell dumpsys activity com.cosmicapex/.MainActivity terminal` prints the same figures (the CPU since the previous such
dump) and all the lines (`DebugLog.kt`, `ui/panels/TerminalPage.kt`).

**How to use** is a short tour of the screen, twelve steps (eleven on a phone without a rotation sensor), each a box with a few words beside
a ring round the thing it is about: the sky, Sensors or Manual, the time, the crosshair, the coloured markers, *Aim there* on a card, the
side menu (its step opens it, and the next step closes it), the menu, Sky or Space, the zoom row, *Fly there* and Back. Every step goes on with *Next*; *End* or Back stops it, and the last step has
*Finish*. It sets up what a step is about (it opens the card of the marker it showed, or of "Solar system vs CMB", and switches to Space
for the last three), and puts it back when it ends: the card closes and the view is the one it started in. Sensors, zoom and the settings
are left as they were. On the steps about a button or a card the rest of the screen is dimmed a little; while it is open only its box
takes a touch, and a screen reader reads the box and nothing behind it. Its steps in Space end the gesture hint at the top, whose words
the zoom row's step says. On a phone on its side, where the bars are left out, the steps
about them say to turn the phone upright. A new install offers it once, after the intro and the question about the location, with *Show
me how* and *Not now*; either way it is not offered again, and a note says that it is in Settings. A turn of the phone keeps the step
(`ui/howto/`; the steps, the offer and where the box goes are unit tested).

**Back** closes what is on top, one layer at a time: the About page or the terminal, then How to use, then the side menu's second column and the menu, or the info card, then the open panel, then the Sky
view's arrow to a target, then the Space view. With nothing open it leaves the app as usual.

**Opening it from the command line** (used for screenshots without touching the screen; the extras are read in debug builds only, see `DebugIntent.kt`):
`adb shell am start -n com.cosmicapex/.MainActivity --es mode space --ei stop 3` (stops 0–6), optionally with `--ef dist_ly`,
`--ef yaw` and `--ef pitch`. `--ez about true` opens the About page, `--es panel vectors|settings|none` opens a bottom panel, `--ez explain true` unfolds "How these speeds add up" and `--es select lg` opens the info card of that id. `--es labels off|sides|sides_first|nearest_edge` hides the labels or chooses where they go, in both views, without saving it. The Sky view can be aimed in the same way, in manual mode:
`--ef az 137 --ef alt 26 --ef fov 70`. `--ez side_menu true` opens the side menu, and `--es side_column grid` with that second column (`stars`,
`planets`, `grid`, `horizon`, `projection` or `cmb`); neither does anything in Space or with a card open. `--ez path_times false` writes
the times only on the chosen body's path, `--es horizon middle|low|lower` puts the crosshair there and
`--es projection rectilinear|stereographic|fisheye|equal_area` lays the sky out that way, all without saving it. `--ez terminal true` opens the terminal. `--es howto 3` starts How to use at its third step, and
`--es howto offer` shows its offer even when it was answered (the answer is then not saved). A start with any of these extras is for a
screenshot, so the intro and the offer of How to use are left out; `--ez intro true` shows the intro all the same.

### 13. The cosmic microwave background layer

The oldest light there is, as a picture of the whole sky: the tiny differences in temperature (a few hundred microkelvin on 2.7255 K)
of the light from when the universe was about 1,090 times smaller. Blue is colder and red is warmer than the average. The map is the
Planck 2018 SMICA map, reduced by `tools/make_cmb_map.py` to 1440 × 720 cells in J2000 equatorial coordinates and about 1 MB. Our own
motion (the dipole) is not in it: the app draws that as the vectors, so the map shows what is left.

- **When it is drawn.** A three-way choice in the settings panel ("Cosmic microwave background") and in the Sky view's side menu, saved with the other
  settings; the two always show the same choice. **Auto**, the
  default, draws it only in the Space view when it is zoomed far out (the "cosmos" scale), where it fades in between 0.8 and 2.5 billion
  light-years. **On** draws it in every view, Sky and Space at every zoom. **Off** never draws it. The line under the title explains the chosen
  option, and Auto can always be chosen again. Choosing On shows a note about the colours.
- **How it is drawn.** As a mesh of 90 × 45 cells of 4° behind everything: each vertex is a direction in the sky, projected through the view,
  and the picture is stretched between them by `Canvas.drawBitmapMesh`. The mesh is cut into 18 × 9 tiles of 20° × 20°, each with a bitmap of
  its own, and a tile that is entirely behind the camera is not drawn. That is what stops the flicker: a direction behind the camera is pushed
  out along its own direction in the picture plane, which is undefined right behind the camera and swings with every tremor of the phone, so
  in a single mesh the one cell around that point covered the screen with a patch that jumped every frame (the old mesh had such a cell on
  the screen in at least 190 of 200 random views; the tiles that are drawn have none, and about half of all tiles are skipped). A tile that
  is partly in front never comes within 62° of that point. Through the Sky view's other projections every vertex has a place of its own, so
  nothing is pushed: a tile is drawn when a vertex of it is inside the cap the lens draws (at most 145° from the crosshair), and then all of
  it is within 173°, so the point right behind is never in a tile that is drawn. The only seam is half a texel at a tile's border. In the Sky view the ground, the Milky Way and the objects are
  drawn over it, at 62 % opacity so that the labels stay readable. In the Space view it is a backdrop at infinity that turns with the camera,
  and a line at the bottom says what it is and that its real distance is about 45 billion light-years (comoving, from Planck 2018 VI). A true 3D
  picture would shift it by up to about 8° for a camera six billion light-years from the Sun; that parallax is not drawn.
- **What to know.** The SMICA map is *inpainted*: where the foreground of the Galactic plane and bright point sources spoils it, the pipeline
  has filled in a constrained realisation (Planck 2018 IV, Sect. 4.1: "Only SMICA has been inpainted within a Galactic mask"; such maps are
  "primarily intended for publication and presentation purposes"). You see it as a pale, smooth strip along the plane near the galactic
  centre and a few smooth patches. The palette is my own, not Planck's colour table. The numbers behind the map are in
  [docs/SOURCES.md](docs/SOURCES.md), "The CMB map": the orientation was checked with the Cold Spot (−109 µK where it should be, the mirror
  images not cold), the dipole is absent (the script fits 0.00 µK), and the HEALPix routines were checked by a round trip over all pixels.
- **What I have not seen.** The layer itself on the phone (it was locked when I installed it, both times), that the flicker is gone, and the frame times.

### 14. The start screen

While the app starts, Android shows its icon on the night sky: from Android 12 the system's splash screen (`res/values-v31/themes.xml`: the
launcher icon's foreground without a background of its own, so there is no circle behind it), and before that the starting window's
background (`res/drawable/starting_window.xml`), both at the same size (`@dimen/splash_icon`). The activity then changes to the app's own
theme, and the intro (`ui/intro/IntroView.kt`) takes up the icon in the same place and at the same size, so the hand-over does not show. On
an emulator the frames on either side of it differ by at most 3 of 255 grey levels. From Android 12 the system's own fade-out of the splash
screen is left out, because the intro begins with the same picture.

The intro (`IntroTimeline`, unit tested): the icon makes a quarter turn while it shrinks and rises (its four arms are at right angles, so it
ends as it began), the wordmark comes up under it and then the question "Where are we heading now?". After 1.8 s the dark backdrop fades in
half a second, and the sky, which has been running underneath all along, shows through while the icon grows a little and fades. A tap skips
it: what is shown fades out in a quarter of a second. It follows the system's animation speed, and with the animations off the finished
picture stands still for 1.8 s and goes. It is shown only on a start of the app: not when turning the phone makes the activity anew, not
with a screen reader on (for which it is only a picture in the way), and not for a start of the debug build with the extras for
screenshots.

### 15. Notifications

Settings has a switch for each of four kinds, all off until switched on: the Great Attractor, the sunset, the full Moon and the Earth's
year (`notify/`). The plan (`NotifyPlan`, plain Kotlin, unit tested) is worked out on the phone for the last saved place and the phone's
time zone; a place given to a debug build is never used. Nothing is shown between 22:00 and 08:00, and nothing is planned later than
21:45, as the alarm may come late.

- **Great Attractor** (`GaSky`): the marker of the Norma Cluster (RA 243.6°, Dec −60.87°) is lowest at hour angle 180° and highest at 0°,
  from the app's sidereal time, so the moments are found in closed form. *In front of you* is its rise (else its set), and can be had
  only between 29.1° N and 29.1° S, where it rises and sets; *Automatic* takes that there, else *Under your feet* in the north (in
  Stockholm 1.5° from straight down) and *Over your head* in the south. When the moment falls in the night, the other point of the same
  day is told of instead (the highest for the lowest, the set for the rise), even below the horizon. *Once a week*
  keeps the first day of each week, from Monday, that has one. Valid for 20 minutes after the moment, and taken away after an hour.
- **Sunset:** a quarter of an hour before `SunTimes`' sunset, at 21:45 at the latest; none in the polar night or the midnight sun.
- **Full Moon:** the nearest moonrise to the full Moon within a day either side, from `DayPath`, a quarter of an hour before; a rise
  before 08:15 is told of at 21:45 the evening before, and with no rise the Moon may be up all night, which is told of at 18:00.
- **Earth's year:** perihelion and aphelion at their moment (or at 08:00 or 21:45 that day), from the table `EarthYearData` until 2049;
  the fastest and slowest day against the CMB at noon (`EarthYear.speedExtremes`: the orbit plus the CMB dipole, without the Earth's
  turning). None after 2049, where the orbit model ends.

Each event has a stable id ("ga:2027-03-05", "moon:2027-01-22T12:00:00Z"); the ids handled (shown, or too late to be shown) are kept for
40 days, so a late alarm, a restart or a change of place never shows one twice. One run (`NotifyCore.run`) does it all, for every trigger:
the alarm, a restart, a change of clock or zone, an update and the app's start. It shows what is due, if it is still valid, on its own
local day and between 08:00 and 22:00 by the phone's clock at that moment; marks it handled; and sets the next alarm with
`setAndAllowWhileIdle`, which needs no permission. Android may let such an alarm come as late as three quarters of the time until it (on
the emulator, 32 minutes for one 43 minutes ahead), so a far event is reached in steps (`NotifyPlan.wakeAt`): each wake-up is set where
even its latest is 12 minutes before the event, and the alarm for the event itself is set 16 minutes or less ahead, so it comes at most
12 minutes late; from a day ahead that is 8 wake-ups. Switching a kind on lets go of what fell due before, so that nothing comes after the
fact. A tap opens the app with `open_target`, which only takes `ga`, `sun`, `moon`, `vec:orb` and `vec:tot`, is used once and is not
played again when the activity is made anew.

## Sources and uncertainty

The complete list, with the address of every source, how each value was checked and what was found, is in
[docs/SOURCES.md](docs/SOURCES.md). That file is the authoritative one; the table below is a summary. The sizes of
Andromeda, the Magellanic Clouds and M33 are the D25 ellipses of RC3, read from NASA HEASARC's `rc3` table.

| Value | Used | Source | Remark |
| --- | --- | --- | --- |
| Earth's equatorial rotation speed | 0.4651 km/s | Computed: 2π·6378.137 km / 86164.0905 s = 0.46510 km/s | Verified by computation |
| Earth's orbital speed | Time dependent | JPL Table 1, Earth–Moon barycentre relative to the Sun | The orbital vector and Total share this calculation in each snapshot |
| The Sun's peculiar motion (U, V, W) | 11.1, 12.24, 7.25 km/s | Schönrich, Binney & Dehnen 2010, MNRAS 403, 1829, arXiv:0912.3693 | Verified against the paper |
| The galaxy's rotation speed at the Sun | 230 km/s | A round adopted value. Literature: 229.0 ± 0.2 (Eilers 2019), 238 (Bland-Hawthorn & Gerhard 2016), 240 ± 8 (Reid 2014) | The largest uncertainty among the physical values. Sgr A*'s proper motion with R₀ = 8.178 kpc gives 248.5 km/s for the Sun's speed around the centre, against 242.6 here (see SOURCES.md, finding 3) |
| One lap round the centre | about 220 million years | Computed: 2πR₀/v with R₀ = 8.178 kpc and v = 230 km/s gives 218.4 million years (242.2 km/s, the Sun's own speed along the orbit, gives 207.4 million) | A circle for comparison: the Sun's orbit is not closed |
| The Sun's height above the midplane | 20.8 pc | Bennett & Bovy 2019, MNRAS 482, 1417, arXiv:1809.03507: 20.8 ± 0.3 pc above the local midplane | Verified against the paper. Earlier star counts gave 15–25 pc |
| The Sun's vertical period | 95 million years | Konietzka et al. 2024, Nature 628, 62, arXiv:2402.12596: 95 +12/−10 million years, from the oscillation of the Radcliffe Wave | Verified against the paper |
| The Sun's up and down | Top about 370 ly above the midplane in about 21 million years; last crossing about 3 million years ago | Computed: a sine with the period above through today's height and W = 7.25 km/s | A sketch. Drawn 20 times taller |
| CMB dipole | 369.82 km/s towards (l, b) = (264.021°, 48.253°) | Planck 2018 Results I, A&A 641, A1, arXiv:1807.06205 | Verified against the paper. Tested against RA 167.94°, Dec −6.94° |
| The Local Group | 620 km/s towards (l, b) = (271.9°, 29.6°) | Particle Data Group, "Cosmic Microwave Background" review (Scott & Smoot): 620 ± 15 km/s towards (271.9° ± 2.0°, 29.6° ± 1.4°), derived from Planck 2018 I | Verified. Earlier versions wrongly cited Kogut et al. 1993 (627 ± 22 km/s towards (276°, 30°)) |
| Galactic → equatorial matrix | Standard J2000 matrix | Rebuilt from the IAU defining angles (NGP α = 192.85948°, δ = +27.12825°, l_NCP = 122.93192°) | Agrees to 5·10⁻¹¹. Tested against the galactic centre, RA 266.40°, Dec −28.94° |
| Sidereal time (GMST) | The formula above | Meeus / Astronomical Almanac | ~1 s 1950–2050 |
| The Sun's longitude | The formula above | Astronomical Almanac, low precision. USNO "Computing Approximate Solar Coordinates" gives the same formula (about 1′ accuracy) with constants that differ in the last digits | Better than 0.02° 1950–2050 |
| Obliquity of the ecliptic | 23.439° | J2000 value | |
| Stars' RA/Dec and magnitudes | 103 bright stars, J2000 (the giants: see section 11) | The original source was never recorded. Checked afterwards against HYG v4.1 (Hipparcos + Yale BSC + Gliese): all 103 within 0.0046°, magnitudes within 0.12 | Verified a posteriori. Proper motion neglected |
| Distance to the galactic centre | 8.178 kpc (≈ 26,700 light-years) | GRAVITY Collaboration 2019, A&A 625, L10: 8.178 ± 0.013 (stat) ± 0.022 (syst) kpc | Shown in the label, rounded to 100 light-years |
| Brightness of the Milky Way band | 0.3 + 0.7·exp(−(l/45°)²) | My own construction | Schematic, no source. The position (b = 0°) is exact |
| Diameter of the full Moon | 0.52° | Mean value, varies 0.49–0.56° | Only used for the comparison circle |
| The CMB map | Planck 2018 SMICA temperature map (Nside 2048, 2 GB), reduced to 1440 × 720 cells | Planck 2018 results IV, arXiv:1807.06208; the file from NASA/IPAC IRSA (Public Data Release 3) | Inpainted in the Galactic plane and at bright point sources by the pipeline; palette ours; orientation and dipole checked, see SOURCES.md |
| The distance to the CMB | ≈ 13,885 Mpc = 45.3 billion light-years (comoving): r* / θ* = 144.57 Mpc / 0.0104119 | Planck 2018 results VI, arXiv:1807.06209, Table 2 | z* = 1089.80 ± 0.21 |
| Positions of the planets | Keplerian elements for Mercury–Neptune and the Earth–Moon barycentre | E. M. Standish, JPL, "Keplerian Elements for Approximate Positions of the Major Planets", Table 1 (ssd.jpl.nasa.gov/planets/approx_pos.html) | Approximate heliocentric longitude error 1800–2050: Mercury 15″, Venus 20″, Mars 40″, Jupiter 400″, Saturn 600″, Uranus 50″, Neptune 10″. No light time, aberration or nutation |
| Magnetic declination | WMM via `GeomagneticField` | World Magnetic Model | Computed on the phone |
| The Moon's position and phase | Schlyter's simplified series | P. Schlyter, "How to compute planetary positions" | Checked against JPL Horizons: ≤ 0.05°, distance ≤ 0.1 %. No ΔT (0.01°) |
| The heliosphere nose | 25.4 km/s towards (255.7°, +5.1°) | Bzowski et al. 2015 (arXiv:1510.04835), McComas et al. 2015 | See section 9. Numbers not read from tables. 23–26 km/s in different analyses |
| Andromeda, the Voyagers, the landmarks, Barnard's Star | Positions, distances, sizes | NED, Gaia DR3, papers and Planck 2018 cosmology. **See [docs/SOURCES.md](docs/SOURCES.md) for every value** | No encyclopedia is used as a source |
| Galactic and ecliptic poles | `fromGalactic(0, ±90)`, `fromEcliptic(0, ±90)` | The IAU matrix, obliquity 23.439° | Tested against the NGP RA 192.859°, Dec +27.128° |

Known simplifications:

- **Precession:** the vectors and the stars are in J2000, but sidereal time and the Sun's longitude are computed for the
  current date. That gives an error against the horizon of up to 0.38° at the end of 2026, growing by 0.014° a year (up to 0.15° for Polaris). The Moon is the exception: it is corrected
  to J2000 and so is consistent with the stars and planets, but not with the Sun marker.
- **The compass** is the largest source of error: 2–10° uncalibrated, up to 30° near metal. Model errors vary with the body, date and reference frame.
- **The app turns with the phone** when the phone's auto-rotate is on. On a phone on its side the view gets the whole screen: the top bar
  (with the Space view's levels) and the menu bar at the bottom (Vectors, Search and Settings) are left out; the Sky view's side menu is still
  opened by a tap on the open sky. To change another setting or a level, turn the phone upright again, and an open panel is back as it was; in the Space view a pinch still zooms. A tablet on its side, or a window in
  split screen, keeps both bars: in a landscape window the top bar keeps the size it has upright (its sizes follow the shorter side), and
  in the Space view the zoom row sits in the same row, between the wordmark and the buttons. A card keeps to the left of the middle, so the
  crosshair stays in view. In a short window an open panel leaves a strip of the view for a row of labels, and in
  the Space view the readout at the bottom steps aside when there is no room for both it and the labels. A phone on its side has room for
  fewer labels, so more of the optional ones are dropped, and the rows sit closer to the middle of the screen than
  upright. Turning the phone re-creates the activity: the session is kept, but the galaxy field and the CMB map are loaded again, and the
  gesture hint of the Space view shows again.
- **The screen stays on while the app is in front** (`FLAG_KEEP_SCREEN_ON` on the window, set in `MainActivity.onCreate`): it does not dim and
  does not lock by itself, in both the Sky and the Space view. The flag ends when you leave the app or press the power button. There is no
  setting for it, and it needs no permission. It costs battery, since the screen is the largest consumer; a long field test should start
  with a charged phone.
  Checked on the phone: the window has the flag, the system holds a bright-screen wake lock for the app, and after 75 s (the phone's own
  timeout is 60 s) the app was still in front and the phone awake. I did not see the screen itself during that time, so that it did not
  dim rests on the wake lock, not on an observation.
- The Space view (section 12) builds and its mathematics is tested. I have looked at the Galaxy scale on the phone (the disc, the arrows and
  the pills); the other scales, the gestures and the frame times after the redraw change are not verified by me.
- **The two bottom menus** I have seen on the phone (Pixel 8 Pro, 1008 × 2244) in the Space view at the Group level, without touching it:
  closed (the bar only), Vectors open, Vectors with "How these speeds add up" unfolded, and Settings open. They match the design's picture
  (the open button turquoise with the arrow turned over, the star on its line, the unit control, the round marks in the vectors' colours,
  the thin speed lines, the switches). They can be looked at without touching: `--es panel vectors|settings|none` opens a panel and
  `--ez explain true` unfolds the note. **Not tested by anyone:** every touch on the bar and the rows, the long press, the switches, the
  unit control, the marker's glide between the buttons, screen-reader output, large text, a narrow screen and the Sky view with the menus
  (the emulator exited with a segmentation fault a few seconds after the install, every time; `-gpu swangle` later fixed that, see
  "On an emulator").
- The zoom row (section 12) I have seen on an emulator (Android 35, 1080 × 2400, software rendering), not on the phone:
  the Space view opened at each of the seven levels (the marker, the glow and the bold label are right at every one), at a narrow
  (about 270 dp) and a wide (about 690 dp) screen. **Not tested by anyone:** tapping a level and the
  flight that follows, the marker during a pinch, and the switch between Sky and Space with a finger. Injecting a touch made the
  emulator exit every time, so those rest on the unit tests and on the fact that the tap calls the code the old chips called.

- **The light trails (style 02)** I have seen on the phone (Pixel 8 Pro) in the Space view at the Earth level as it was then (about 3 AU across), without touching it: the thin
  glowing shaft, the double open head with its tip at B, the points of light at different places along the shafts in three stills of a
  static camera (so they move), the Sun and planet discs drawn over the arrow origins, the short "not to scale" stub with a single head,
  and edge pills with the speed and its unit.
  **Measured** (Pixel 8 Pro, 120 Hz screen, Space view at the Earth level as it was then, 10 s, nothing touched): with the camera still 60 frames per second
  and about 50 % of one CPU core (a Space view with nothing moving: 18 %); with the camera turning by itself 59 frames per second and about
  75 %. The points of light cost nothing measurable: the same with them off, and with up to 40 on a line. **Not verified:** the battery cost over
  time, the look of the selected arrow, an arrow clipped at the screen edge on the phone, the reduced-motion behaviour
  (`ANIMATOR_DURATION_SCALE` = 0), the other scales and a narrow screen. `node` is not installed here, so the reference test
  `kod/test.cjs` of the design could not be run; its cases are ported to `LightTrailTest`.

- **The moons and following** I have seen on an emulator (Android 35, software rendering): the Earth level with the Moon, Jupiter with its
  four moons, Saturn with its rings behind and in front of it, Mars with Phobos and Deimos, Io followed, and in a time-lapse the fast moons
  as orbits only, with "Following Jupiter (Io too fast to show)" in the readout.
  **Measured** (Pixel 8 Pro, 120 Hz screen, a week per second, following, 10 s, nothing touched): Jupiter about 3.6 ms per frame and
  1.3 CPU cores, Saturn from 430,000 km 3.9 ms and 1.6 cores (1.9 before its moons' orbits were kept between frames, `KeptShape`); the
  old build at the Planets level 3.3 ms and 1.1 cores. The Earth level in real time 1.5–2.3 ms and 0.6 of a core.
  **Seen on the phone** (Pixel 8 Pro): the Earth level, Jupiter, Saturn from 20° and 60° above its rings and Mars with its moons; a tap
  on Ganymede's label opens its card, and its "Fly there" flies to it and follows it; a time-lapse of a week per second, started with
  the time button, follows Jupiter ("Ganymede too fast to show"), and back in real time the camera follows Ganymede again.
  **Not verified:** the screen reader.

## Status

- The JVM suite passes all 946 tests, including astronomy, sensor math, clock and UI helpers.
- The app targets Android 16 (API 36), as Google Play has required for new apps and updates since 31 August 2026, and builds against
  SDK 36 (`assembleDebug`); Android Lint reports no issues (`lintDebug`). The Android Gradle Plugin (8.7.3) was tested up to SDK 35 and
  warns about 36: that one warning is switched off in `gradle.properties`, with the reason, until the plugin is updated.
- A change of dark mode, font size, display size or language re-creates the activity, and so does the system when it ends the app in the
  background. The time-lapse, the view, both cameras and the open card, panel or About page are saved and taken up again
  (`MainActivity.onSaveInstanceState`); the settings that last between sessions are in `Settings`.
- A screen reader reads the buttons, the lists and the cards, and for the two drawn views a text of their own: where the sky looks (eight
  compass points, 5° of altitude) and what the aim box shows, or the Space level and how wide the screen is (`ViewDescription`). The text
  drawn on the canvas (labels, notes) is sized in dp and does not follow the system's font size.
- The app has been installed and run on a Pixel 8 Pro: it starts without crashing, the sensors register, the location is
  fetched and the drawing works. The pointing accuracy itself has not been measured. The field test in
  [docs/DESIGN.md](docs/DESIGN.md) remains (Polaris within 5° is the gate for 1.1).
- The application id changed from `se.rymdvektorer` to `com.cosmicapex`. Android treats that as a different app, so an old
  build with the previous id stays installed until you uninstall it (`adb uninstall se.rymdvektorer`).
- All text in the app, the code, the comments and the documentation is in English.
