# Cosmic Apex – design specification

2026-12-18 · Fredrik (updated 2026-12-20)  
Live version: https://claude.ai/artifact/SYCuvLrEYcesV5NbrZqmDJ

"Cosmic Apex" is the working name for the release and the name is not decided. The code and the package (`com.cosmicapex`)
use it. The project was previously called "Rymdvektorer" (`se.rymdvektorer`).

## Purpose and vision

Cosmic Apex is an Android app that shows the direction of every motion we have through space directly on the sky when you
hold up the phone, much like Sky Map shows stars.

The app should make something abstract visible: that you, standing still right now, are moving at about 370 km/s relative to
the cosmic microwave background. Every level of motion should be possible to point at: the Earth's rotation, the orbit
around the Sun, the Sun's orbit in the Milky Way and the motion of the Local Group.

Three principles guide the design:

- **Physically correct before pretty.** Every vector has a stated source, an uncertainty interval and a clear reference frame.
- **No hidden additions.** The app shows which speeds can be added together and which are already contained in others.
- **Works offline.** All computation happens locally from time, place and sensors, without a network.

## Use cases and audience

The primary user is a technically curious hobbyist who wants to understand and show the motions, outdoors under the evening
sky or indoors.

| Situation | What the user does | What the app must handle |
| --- | --- | --- |
| Outdoors on a clear evening | Holds up the phone and looks for directions among the stars | Stable orientation, correct north, constellations as a reference |
| Indoors or in daytime | Drags with a finger and explores | Manual mode without sensors |
| Showing someone else | Points out "that's where we're going" and reads out the speed | Clear labels, info cards with an explanation |
| Understanding the yearly cycle | Fast-forwards time and watches the direction of the Earth's orbit move | A time control from real time to one week per second |

## Features

Versions follow Semantic Versioning (`MAJOR.MINOR.PATCH`, see "Versioning" in the [README](../README.md) and the
[CHANGELOG](../CHANGELOG.md)); each roadmap step below is a minor version. Version 1.0 exists as Kotlin source code. Everything below is implemented. It has been installed and started on a Pixel 8
Pro, but the pointing accuracy has not yet been measured in the field.

**Implemented (1.0)**

- [x] Sky view that follows the phone through the rotation vector sensor, corrected to geographic north
- [x] Manual mode ("Manual"): drag to pan, pinch to zoom. Switching between Sensors and Manual glides smoothly
- [x] Vectors with colour-coded markers, speed and arrows at the screen edge when the direction lies outside the view: the six
  main motions, the total, and the comparison vectors Andromeda and the heliosphere nose
- [x] 103 bright stars, lines for the most common constellations, horizon, compass points, the ecliptic and the galactic plane
- [x] The naked-eye giants: every star of magnitude 6 or brighter with a measured radius of at least 100 Suns (84, 74 of them added) is a
  picture in the colour of its spectral class, in Sky and in Space; the faint ones appear once zoomed in below 50°. Every star with a
  measured diameter has its size and spectral type on its card (`tools/make_sky_objects.py`, sources in `docs/SOURCES.md`)
- [x] Star names that do not overlap: written from the brightest star down, to the right, left, above or below, or left out
- [x] The Milky Way as a schematic band along the galactic plane, with the galactic centre and its distance
- [x] The Andromeda Galaxy drawn at its real angular size (about six full Moons long) with a Moon comparison circle
- [x] The Moon with its phase (Schlyter's series, parallax for the observer), no vector
- [x] The planets Mercury–Neptune and their real orbits around the Sun as seen from Earth (dotted curves with direction arrows)
- [x] Landmarks with info cards, mostly without vectors: Virgo Cluster, Great Attractor, Shapley Supercluster, the Magellanic
  Clouds, M33, the Pleiades, the Orion Nebula, Cygnus X-1, 3C 273, Barnard's Star (with a 1,000-year trail), the galactic and
  ecliptic poles
- [x] The star clusters and nebulae seen with the naked eye: 85 open clusters and the Hyades, 8 globular clusters, and the Lagoon and
  Carina Nebulae with the clusters in them on their cards (`tools/deep_sky.py`, sources in `docs/SOURCES.md`). Down to magnitude 4.0
  they are drawn at any zoom, the fainter ones once zoomed in below 50°, as the stars; they are found by their other names too
- [x] A pulse of light that runs along the ecliptic in the direction the Sun moves
- [x] An info box for the object in the crosshair: distance and mass of the stars (Hipparcos parallaxes; masses from published
  papers where one was found), distance now for planets, the Sun and the Moon, the speed of a vector, and the Andromeda Galaxy and the
  galactic centre
- [x] Info card: speed, altitude and direction right now, RA/Dec, the nearest bright star, an explanation and the source
- [x] Antapex ("where we come from") for the selected vector
- [x] Location from GPS or network, saved locally, Stockholm as the default
- [x] Time control: real time, 1 min/s, 1 h/s, 1 day/s and 1 week/s
- [x] Speed in km/s or km/h (a segmented control, saved)
- [x] A warning when the magnetometer needs calibrating
- [x] The Sun's card says when it rises and sets for your place and date (checked against the U.S. Naval Observatory)
- [x] The two black holes the Event Horizon Telescope has imaged (M87*, Sgr A*) are marked, without vectors
- [x] Planets show their speed round the Sun in the Space view
- [x] The Sun's path across the sky for today, with the way it goes (Sky view)
- [x] The Moon's path across the sky over its current pass (from its last rise or set, so midnight does not cut it), with moonrise and moonset by the upper limb when it is selected (Sky view)
- [x] The planets' paths across the sky for today (fainter; the selected one brighter) and a light pulse along each planet's orbit (Sky view)
- [x] Times on paths: the hours, rises and sets on every path that is drawn, or only on the chosen body's (a switch in the side menu)
- [x] Where the crosshair sits: in the middle, 60 % or 70 % down, so that the horizon is lower when you point at it (the side menu's Horizon)
- [x] A choice of projection for the Sky view: rectilinear, stereographic, fisheye or equal area (the side menu's Projection)
- [x] The Planck CMB map as a layer, Auto (the default: only far out in Space), On or Off in every view (built; not yet seen on the phone)
- [x] Android Lint in the build and in CI, every warning an error (the decisions are in `app/lint.xml`)
- [x] Search: find a star, a planet, a landmark, a galaxy or a vector by its name; its card opens and the view turns or flies there, or in
  sensor mode an arrow shows the way to turn the phone
- [x] Stars coloured by their distance, light blue near and dark blue far, with a key (a choice in the side menu, off at first)
- [x] A side menu in the Sky view, opened by a tap on empty sky: a column of icons along the left edge that switch what is drawn (the
  stars, the constellations, the Milky Way, deep sky, the planets, the grid, the ground and the compass points) and hold the Sky view's
  own choices; an icon with more choices opens a second column beside it. Every choice is saved
- [x] A start screen: the icon from Android's splash screen turns and rises above the wordmark and "Where are we heading now?", and then
  fades into the sky that is already running under it; a tap skips it, and it is left out when the phone is turned
- [x] In debug builds, a terminal (Settings → Terminal) with the process's CPU and memory and the lines the app writes, also readable with
  `adb shell dumpsys activity com.cosmicapex/.MainActivity terminal`
- [x] How to use: a short tour in eleven steps, a box and a ring round each thing on the screen, offered once to a new install and in
  Settings after that; it only shows and goes on with Next
- [x] Landscape: the app turns with the phone; the top bar keeps its upright size with the zoom row in its row, a card keeps to the left of the middle, a phone on its side leaves out the top bar and the bottom menu, an open panel leaves a strip of the view (checked in the emulator, phone and tablet)
- [x] Notifications, each kind switched on in Settings: the Great Attractor under your feet, over your head or on the horizon (daily or
  weekly, silent), the sunset, the full Moon's rise and the Earth's year; never between 22:00 and 08:00, for the last saved place

**Later versions**

- [ ] Camera mode with the sky over the camera image
- [x] A 3D view that shows how the vectors fit together, with the Earth, the Sun and the Milky Way to scale (the Space view, built; not yet looked at on a phone)
- [ ] More stars and full constellation boundaries
- [ ] A style linter (ktlint or detekt) if the long lines are reflowed first
- [ ] Precession (the app is currently a J2000 model with sidereal time of the date)
- [ ] The companions M32 and M110 next to Andromeda (reliable coordinates and position angles are needed first)
- [ ] A home screen widget with the current total speed

## The Space view

The sky view puts you on the Earth. The Space view takes you out: a second custom view (`SpaceView`) with an orbit camera that
zooms logarithmically from 25,000 km to 6 billion light-years, and draws each vector as an arrow from the body that moves. The two
views share the vector list, the info card and the time button; the Sky view is untouched. It is switched with a button in the top
bar (Sky | Space) and does not use the sensors.

**World.** One 3D model in light-years, equatorial J2000 axes, the Sun at the origin (the frame of the `Vec3` directions in `astro/`).
Positions are `Double` relative to the camera; only pixel coordinates are `Float`.

**Arrows.** Length = speed × a time window T, in the world's scale. T is chosen automatically from a ladder (15 seconds … 1 billion
years; the steps under a day are for the Earth level and the moons) so that the fastest visible arrow is about a fifth of the screen's short side, and is written on the screen. A flight between zoom
stops passes many steps, so during one T follows the zoom and the arrows keep their length on the screen; it eases to the new step
afterwards. The alternatives
considered were a fixed screen length (readable but says nothing about scale) and a logarithmic length (every arrow visible, but
it needs an explanation, and the logarithmic bars in the list already confused). A straight arrow is not a path: over a long T the
curvature of an orbit is lost, and the view says so. An arrow under 10 dp seen from the side is replaced by a stub 10 dp long seen from the side, along the
arrow in the world (so that seen end-on it is foreshortened and keeps its direction),
marked "not to scale" in its label and crossed by a short break mark that stays when the label is dropped; a legend line under the scale axis explains it.
From the Galaxy stop outwards the arrows only show directions (the owner's choice): every arrow is 56 dp seen from the side
(`ArrowTime.DIRECTION_DP`; seen along its length it is foreshortened like any line in the scene, so that it keeps its direction), the
speeds are in the labels, and the readout says "Arrows show directions only" instead of T. To scale, the Sun's motions are dots next to the
Milky Way, and beyond the Local Group T would have to be longer than the age of the universe. The lengths go over between 3,000 and 30,000
light-years, evenly on the log scale (`SpaceLod.directionOnly`, `ArrowTime.lengthPx`); in that blend the readout says "Arrows are not to
scale here" (`ArrowTime.notToScaleNote`), since no arrow there is speed × T. Which arrows are drawn is still decided to scale:
a motion that would be a stub is left out that far out unless it is selected, or is the Milky Way's, the Local Group's or a part of the
Local Sheet's; its length for that is the one seen from the side, so that an arrow seen end-on is not taken for a small one. Nearer in,
from the Earth stop to 3,000 light-years, only the arrows that start at the Earth or the Sun get a stub: those that start at the Milky
Way's centre, the Local Group or Andromeda are left out unless selected (the owner's choice), since they would start 26,000 to 2.5 million
light-years behind the scene (`ArrowTime.drawsStub`, `Anchor.inSolarSystem`).

**Light trails.** The arrows are drawn in style 02 (`ui/space/LightTrail.kt` for the geometry and the timing, pure Kotlin and unit tested;
`ui/space/LightTrailPainter.kt` for the drawing): a thin glowing line, small points of light that run from the origin to a double open arrowhead
whose tip is exactly at the vector's real end B. The numbers of the style sheet (head 8 × 5.6 dp, gap 5.1, line 1.17 dp with a 0.54 dp
core, a pass of 2 s) are constants of `LightTrail` and a test pins them. The points of light are denser than on the sheet, one per 16 dp up to ten instead of one per 29 dp up to five. The look depends on the projected
length alone: under 3 dp a short line, 3–26 one small open head, 26–32 the same with a point of light, 32–48 the double head scaled by
L / 48, from 48 the full one. The points show direction, not speed (every pass takes the same time); the speed is the number at the tip.
A short vector is never lengthened to fit the graphics (the app's own stub of 10 dp, marked "not to scale" and crossed by a break mark, is the only exception near the solar system, and it is
older than this style; from the Galaxy stop outwards all arrows show directions only), and an arrow whose end is off the screen is cut at the edge and gets no head there.
Choices made on the way: (1) the glow is a stack of 14 (line) and 18 (head) strokes of falling strength, as in the reference, with the
widths and strengths worked out once, the gradients built once per colour (the two along the line again only when its length changes; a shader that has been used is never
modified, because on Android 8 and 9 that would change the arrows drawn earlier in the same frame), and the heads as paths that never
change, so a frame with the camera still allocates nothing; a blur filter over the whole screen was avoided. (2) The arrows are drawn
after the orbits and before the discs of the Sun and the planets, so the discs are clear at the origins. (3) The points are driven by the
activity's own frame loop through `SpaceView.frameIntervalMs` (a frame every 15 ms, that is 60 a second at most and the constant
`MOVING_FRAME_MS`, 33 ms on the heavy scales, four a second when no point is moving), not by a timer of their own; the loop stops in the background, and the system's "remove animations" makes the points
stand still. (4) The phase of a vector is a hash of its id, so it is the same after any reload; it is not guaranteed to differ by much
between two vectors, only to be stable. (5) The Sky view has no arrows (its vectors are directions, with no start and no end), so it is
not changed. (6) Nothing that depends only on the camera, the time or the data is recomputed because a point of light moves: the planets and
the vector list are refreshed every 10 s of simulated time, the orbits once per simulated day, the arrows' geometry when the camera or the
data changes, and the rings, orbits, readout and pills are recorded as pictures and played back; lines are cut to the screen without
allocating (`ScreenPolyline`). The numbers are in README, "What is recomputed when".

**Anchors.** Each vector starts at the body it belongs to: Earth (rotation, orbit, total), the Sun (solar apex, galactic motion, CMB,
heliosphere nose), the galactic centre (the derived Milky Way vector), the Local Group's barycentre (the midpoint of the Milky Way and Andromeda, the assumption of McConnachie 2012),
Andromeda (its arrow points at the Sun). A test fails if a new vector has no anchor.

**Layers.** Level of detail by viewing distance, with smooth ramps (`SpaceLod`), so a layer that would be a smear at the wrong scale
is gone: the solar system and its orbits (the Sun outlasts them, as a star, out to the Galaxy stop), the 103 stars in 3D, the Milky
Way (schematic), the Local Group (101 galaxies), nearby galaxies (40), structures (Virgo, the Great Attractor, Shapley, 3C 273) and a
field of 41,637 real galaxies from three catalogues. The Milky Way's disc and the Sun's orbit ring are drawings and say so. The Sun's
up and down through the disc is a sine through measured values, drawn 20 times taller for one cycle, and its card says what it leaves
out. Everything with a number has its source in [SOURCES.md](SOURCES.md), section 4.

**Moons and following.** The Moon and 21 major moons go round their planets, each orbit a simple model fitted to JPL Horizons for
2000–2050 (`tools/make_moons.py`): they are there to be looked at, within 3° of their real places seen from the planet in those years,
and less in step before (the owner's choice: "right around our time"). The Earth and the Moon go round their barycentre. The Earth
level is 1.2 million km across and follows the Earth; "Fly there" for a planet or a moon follows it too, and a drag or a pinch keeps
following, since in Space a drag turns the view; only another level or flight ends it. Without a body to follow the camera comes no
nearer than 0.3 AU, with one to 2.6 times the body's radius and never nearer than 25,000 km, so it is never inside a planet. A moon comes
in by how large its orbit is on the screen: its orbit at 16 dp across, the moon at 6 dp clear of the planet's disc, its label and tap
target at 24 dp and 8 dp from the next orbit. In a time-lapse a moon that goes round faster than once in two seconds on the screen is
shown as its orbit only, and when it is the one followed the camera follows its planet instead, so that the picture does not spin.
Near the camera a planet is a disc at its real size, lit from the Sun, and Saturn has its rings in the plane of its equator, behind and
in front of the planet; the colours of the rings are our own and the planet's shadow on them is not drawn. A planet's own orbit gets
extra points near the camera, closer together the nearer they are (`OrbitPiece`), joined to the coarse orbit as one line.

**Labels and scale.** Labels are pills along the screen edges, placed by the same setting as in the Sky view; when the edges are full,
the labels that do not fit are dropped. A logarithmic axis at the bottom shows how wide the screen is. The view is redrawn only when something changes.

**The About page** (the logo, or the bottom of the list) carries the sources and the caveats inside the app; a test keeps it consistent with SOURCES.md.

**Known limits and open points.**
- Not yet seen on the phone: look, performance with 41,637 points per frame, the gestures.
- The Sky view and the Space view each have their own copy of the pill drawing (`SkyView` and `EdgePills`); they should share one once the Sky view can be checked on a screen after the change.
- The field is in redshift space and uneven in sky coverage; it is a sample, not a map.
- Spiral arms are not drawn (not verified).
- The next step if the view is kept: a decision about merging labels where several vectors lie close together.

## Vector model

All directions are computed as unit vectors in equatorial J2000 coordinates and then rotated to local coordinates (east,
north, up) from time and place.

| Vector | Speed | Direction | Reference frame | Source |
| --- | --- | --- | --- | --- |
| Earth's rotation | 0.4651 × cos(latitude) km/s | The east point on the horizon | The Earth's centre | The Earth's shape and sidereal day |
| Earth around the Sun | ≈29.29–30.29 km/s | Tangent to the modelled orbit | The Sun | JPL Earth–Moon barycentre |
| Sun among nearby stars | 18.0 km/s | (U, V, W) = (11.1, 12.24, 7.25) | LSR | Schönrich, Binney & Dehnen 2010 |
| Sun around the Milky Way | 242.6 km/s | LSR 230 km/s towards l = 90° plus the peculiar motion | The galactic centre | Common value 220–240 km/s |
| Solar system vs CMB | 369.82 km/s | l = 264.02°, b = 48.25° | The background radiation | Planck 2018 |
| Milky Way vs CMB | 557–558 km/s | l ≈ 265.7°, b ≈ 28.8° | The background radiation | **Derived**: the Sun's CMB velocity minus its orbit round the centre; ±10 km/s |
| Towards Virgo | 185 km/s | l = 283.8°, b = +74.5° | Galaxies within 3000 km/s | Tully et al. 2008, Table 3; ±20 km/s |
| Away from the Local Void | 259 km/s | l = 210°, b = −2° | Galaxies within 3000 km/s | Tully et al. 2008, Table 3; ±25 km/s, ±7° and ±6° |
| Large-scale pull | 455 km/s | l = 299°, b = +15° | The CMB minus the motion within 3000 km/s | Tully et al. 2008, Table 3; ±15 km/s, ±3° |
| Local Group vs CMB | 620 km/s | l = 271.9°, b = 29.6° | The background radiation | Particle Data Group CMB review (Scott & Smoot), derived from Planck 2018 I: 620 ± 15 km/s towards (271.9° ± 2.0°, 29.6° ± 1.4°). (Earlier versions wrongly cited Kogut et al. 1993) |
| Andromeda approaching | 301 km/s (line of sight only) | Towards M31 (RA 10.68°, Dec +41.27°) | The Sun | SIMBAD/NED (−301, −300 ± 4 km/s). Relative to the Milky Way: −109.3 ± 4.4 km/s, van der Marel et al. 2012 |
| Heliosphere nose | 25.4 km/s | Ecliptic (255.7°, +5.1°) | The local interstellar gas | Bzowski et al. 2015, McComas et al. 2015 (IBEX), checked against the papers' tables |
| Total | 340–399 km/s over the year | Vector sum | The background radiation | Derived |

The total is a vector sum of three terms:

```latex
\vec v_{\text{tot}} = \vec v_{\text{rot}} + \vec v_{\text{orbit}} + \vec v_{\text{CMB}}
```

The Sun's motion around the galaxy and through the LSR is not added. It is already contained in the CMB dipole, which
measures the solar system's barycentre against the background radiation. The Local Group, Andromeda, the heliosphere nose
are separate comparison vectors and are not included in the sum either. The Voyager probes are markers with a card, not vectors.

Galactic coordinates are converted with the standardised J2000 matrix. The Sun's longitude comes from the Astronomical
Almanac's low-precision formula, which is better than 0.02° between 1950 and 2050.

### Objects without vectors

The planets, the Moon, Andromeda's image and the landmarks (Virgo Cluster, Great Attractor, Shapley Supercluster, the
Magellanic Clouds, M33, the Pleiades, the Orion Nebula, Cygnus X-1, 3C 273, Barnard's Star, the poles, and the star clusters and
nebulae of `DeepSky`) are drawn as places
on the sky only. They have markers, labels and info cards with distance, size, position now and source, but no motion vector
of their own, and the Moon in particular has none. Where a source gives no position angle for an extended object (the
Magellanic Clouds, M33), its true extent is drawn as a circle with the mean diameter.

The planets, and the landmarks of the kinds galaxy, nebula, cluster, globular cluster, region and black hole, with the quasar and the X-ray binary, are
drawn as small pictures (`BodyIcon`), in the Space view too where they have a place there. A picture says what kind of thing is
there, not how it looks now: each is a stylised drawing, the same for every object of a kind, not to scale and not lit or turned the
way the body is. An object larger on the sky than its picture also keeps its true extent, as a soft blob and a dashed ring. The poles,
Barnard's Star, the Moon with its phase and Andromeda's image keep their own marks.

The star clusters and nebulae have magnitudes, so they follow the stars' rule (`ui/sky/LandmarkPlacing.kt`): down to magnitude 4.0 at any
zoom, fainter once zoomed in below 50°, and what is chosen (the open card, what the box shows) always. Their pictures are placed so that
they do not overlap: first the giant stars' pictures, what is chosen and the landmarks without a magnitude, which are drawn as before (the
galaxies, the Pleiades, the Orion Nebula, the regions, black holes, single objects and poles), then the clusters and nebulae from the
brightest down. One whose picture would overlap one placed before it is left out, with its label and tap target. Three are so close to a
brighter picture that they are drawn only when chosen, even at the closest zoom: NGC 1980 (0.5° from the Orion Nebula), NGC 3293 (0.9°
from vdBergh-Hagen 99) and NGC 5281 (0.8° from Platais 12).

The details of the positions, the sources and the checks against JPL Horizons are in the [README](../README.md).

## Sensors and orientation

The orientation comes from Android's `TYPE_ROTATION_VECTOR`, which merges the accelerometer, gyroscope and magnetometer.
If it is missing, `TYPE_GEOMAGNETIC_ROTATION_VECTOR` is used, which works without a gyro but is noisier.

This is how sensor data becomes a camera:

1. `getRotationMatrixFromVector` gives the device's axes in world coordinates, where x points east, y towards magnetic north
   and z up.
2. The viewing direction is the device's −z axis, that is out through the back, and up on the screen is +y.
3. Both are rotated from magnetic to geographic north by the declination from `GeomagneticField` (the World Magnetic Model,
   WMM). In Stockholm the declination is about +6°, which would otherwise give a systematic error of 6°.
4. The viewing direction and the up vector are smoothed exponentially with the factor 0.25 and then made orthogonal again with
   Gram–Schmidt.
5. The right direction is computed as the viewing direction cross the up vector.

The magnetometer's accuracy is monitored. If it drops to LOW or UNRELIABLE, a prompt to calibrate by drawing a figure eight
in the air is shown.

The app turns with the phone. The pose follows the display's rotation (`PoseMath.upAndForward`), so the sky is right in every orientation
and on a tablet whose natural orientation is landscape. In a landscape window with the bars (a tablet, or split screen) the top bar's sizes
follow the shorter side, so it is as large as with the phone upright, and in the Space view the zoom row sits in the bar's row when the
window is wide enough for it (at least 390 dp beside the bar). A card keeps to the left of the middle, at most 560 dp wide, so that the
crosshair stays in view. On a phone on its side (a landscape window, not in split screen, on a screen whose shorter side is under 600 dp)
the top bar and the bottom menu with its panels are left out: the view gets the whole screen, and the buttons, the Space view's levels and
the settings are a turn of the phone away. The Sky view's side menu is the exception: a tap on the open sky opens it there too, from 8 dp
below the top edge. A pinch still zooms, and the Space view's gesture hint leaves out the levels; a card sits at the
top; Back passes over a panel that is open but not shown. Split screen is left out because an upright phone's window there is landscape
too, and turning the phone would not bring the bars back. An open panel is at most 46 % of the screen's height and leaves at least 56 dp of
the view under the top bar, for a row of labels; in the Space view the readout at the bottom is left out when it would leave less than 48
dp for labels above it. Turning the phone, like any change of window size, re-creates the activity, which saves and takes up the session's
state, so a split-screen or resized window is laid out for its own width.

The screen is kept on while the app is in front (a window flag, no permission), so that it neither dims nor locks while you hold the
phone still and look at the sky.

**Why the web page did not work:** the Claude app runs artifacts in a sandbox that blocks motion sensors and location.
Chrome also requires https for `deviceorientation`, so a locally opened html file gets no sensors either. A native app has no
such restrictions.

## Rendering and UI

The sky is drawn through one of four azimuthal projections, chosen in the side menu's *Projection* (`ui/sky/SkyLens.kt`): *Rectilinear*
(gnomonic, the same geometry as a camera lens, so that constellation lines stay straight; the default), *Stereographic* (shapes true
everywhere), *Fisheye* (every degree as long) and *Equal area* (every part of the sky its true area). Each keeps the direction from the
crosshair, so the edge arrows and the taps are the same through all of them. The centre of
the projection is the crosshair, where the phone points: in the middle across and 50, 60 or 70 % down the screen (the side menu's
*Horizon*, *Low* at first), so that pointing at the horizon puts it low and leaves the screen to the sky, with or without the sensors.
The default field of view is 60° across the shorter side (90° made the long side of a tall phone about 129° and stretched its ends about
five times), and you can pinch to zoom between 15° and 140°, or less through a lens that would bring a corner of the screen more than
140° from the crosshair (about 98° for Fisheye and 77° for Equal area on a tall phone); the last pinch is saved.

The layers are drawn in this order:

1. The ground below the horizon, a dark green semi-transparent surface
2. The schematic Milky Way band, altitude circles at 30° and 60°, the horizon line, the ecliptic (yellow, dashed) with the
   Sun's light pulse
3. Constellation lines and the stars themselves, where the size follows the magnitude and names are shown below magnitude 1.3
4. The Andromeda Galaxy, the landmarks, the planets' orbits and planets (the planets and most landmarks as pictures), the Moon
5. Compass points, the zenith and the Sun
6. Vector markers (a glowing orb in the vector's colour, never a crosshair) with a pill-shaped label (name and speed). The labels do not
   sit next to their markers but along the screen edges, never in the middle (`ui/labels/GutterLayout.kt`): in two columns along the
   left and right edges and, as the setting "Where the labels go" allows (Sides, Sides first, the default, or Nearest edge), in a row
   along the top and the bottom. The side, row or nearest edge follows the marker with a 40 dp hysteresis, pills are stacked from the
   marker's height and pushed past markers and edge arrows, at most a third of the screen wide, and a thin leader line joins each pill
   to its marker. A label that goes to another edge fades out and in, so it is never drawn in the middle. Optional labels (landmarks)
   are hidden, not piled up, when there is no room; mandatory ones try every edge the setting allows, with the gaps closed if need be,
   before any overlap, and the selected one chooses first. A switch hides all labels. While the Sky view's side menu is open, its area
   (both columns and the note beside an icon) is a hard obstacle: the left column is not used (with Sides the labels go to the right
   for the time being), the rows only use places clear of it, and a label with no room left is left out, with its tap target, even a
   mandatory or selected one. A label whose drawn box would cross the menu while it moves jumps to its new place instead. The info box
   keeps to the right of the menu; the edge arrows may lie under it. The selected vector gets a locking ring and a faint arc from "where we come
   from" to the marker (`ui/sky/TravelArc.kt`, a symbol, not a path)
7. Arrows at the screen edge for vectors outside the picture (a small orb with a chevron), kept below the top bar and above the list
8. The ring in the middle of the screen and, when an object is in it, an info box with its distance and, for stars, mass (for a vector,
   its speed and what it is relative to)
   (`AimFacts.kt`, `StarFacts.kt`). The box sits above the list, or at the top if that would cover the ring (`AimBoxLayout.kt`);
   a switch in the side menu ("Object info") turns it off. Tapping a star, planet or the Sun opens the same box for it; tapping the box
   or empty sky closes it

Lines are clipped against the camera's near plane before they are projected (`ui/common/NearClip.kt`), so that nothing
vanishes when parts of it lie beside or behind the camera plane; through the other lenses a line is cut where it leaves the cap of
directions round the screen, and one longer than 3° is drawn in pieces of 2°, as a great circle is then a curve. The ground needs no
clipping: through the rectilinear lens it is the half of the screen below the horizon line, drawn as one rotated rectangle
(`ui/sky/GroundFill.kt`), and through the others the part of the cap below the horizon, one outline filled as a path (`ui/sky/LensGround.kt`);
the CMB mesh draws the tiles with a vertex inside the cap. The planets' dotted orbits are dots computed inside the screen (`ui/sky/DotLine.kt`),
because a path the graphics card cannot draw directly is filled on the processor on every frame. The measurements are in `docs/PERFORMANCE.md`.

| Vector | Colour |
| --- | --- |
| Earth's rotation | #7EE0FF cyan |
| Earth around the Sun | #5DFF9E green |
| Sun among nearby stars | #FFD84D yellow |
| Sun around the Milky Way | #FF8A3D orange |
| Solar system vs CMB | #FF5CA8 pink |
| Milky Way vs CMB | #C8FF6B lime |
| Local Group vs CMB | #B98CFF purple |
| Towards Virgo | #E3CCFF lavender |
| Away from the Local Void | #8E9BFF periwinkle |
| Large-scale pull | #D98CFF orchid |
| Andromeda approaching | #BFD2FF pale blue |
| Heliosphere nose | #FFC18A light orange |
| Total | #FFFFFF white |

The orb's solid core has the radius 3.2 + 0.9 × log10(speed + 1) dp, so that both 0.25 and 620 km/s are visible. The *Total* vector is in the list but off by default. The three parts of the Local Sheet's motion are drawn at 55 % strength in the Space view
(the others at 90 %, a selected one at 100 %), so that they read as parts of the Local Group's arrow, not as more motions of their own. The background is #050816.
The brand material (icon, adaptive layers, wordmark and the four top-bar icons) is in `assets/brand/`. The top bar follows
`assets/brand/header.html`: on the left the wordmark with the coordinates under it, on the right three buttons, each an icon with its label under it:
the view (Sky or Space, the label and the icon show where you are), Sensors (or Manual), and the time rate (Real time, or the rate). A button
lights up (cyan label, brighter icon) while a finger is on it, and the rate button stays lit while time is not running in real time. The icon and
label sizes follow the width of the screen as in that file (icon 9.5 %, label 2.65 %); below 355 dp it uses the file's narrower proportions.

Interaction:

- A tap on a marker, an edge arrow or a row in the list opens the info card. The card is built once and only its text is
  updated, so its buttons are always tappable.
- The *Aim there* button turns the view towards the vector in manual mode. In sensor mode the phone turns the view, so instead an arrow at
  the crosshair shows the way to turn the phone, until the target is in the crosshair (`ui/sky/SkyGuide.kt`); the search does the same.
- The card's actions (*Aim there*, or *Fly there* in Space, and *Close*) are one row on the card's own surface (`ui/panels/ActionRow.kt`):
  a thin line above, two equal halves from edge to edge with a short line between, a turquoise sight and a pale cross as icons
  (`res/drawable/ic_aim_there.xml`, `ic_close.xml`). The whole half is the button and gets a faint tone of its text colour while pressed.
  When a label does not fit (large text on a narrow screen) the two are stacked at full width. The card's text scrolls and the card ends
  above the bottom menu, so both actions stay in reach. The About page ends with the same kind of row holding only *Close*, at its own
  width at the bottom right.
- The time button cycles through real time, 1 min/s, 1 h/s, 1 day/s and 1 wk/s. A long press returns to now. Date and time are
  shown only while time is running faster than real time.
- The bottom of the screen is a bar of three buttons, *Vectors* and *Settings* in equal parts with a magnifying glass for *Search*
  between them, and the one panel that is open above it (never two;
  `ui/menu/PanelState.kt`, `ui/menu/BottomMenuBar.kt`, design in `assets/brand/reference/`). The buttons keep their names; the arrow, the colour
  and a star marker under the button show which is open. *Vectors* is for the values: a segmented unit control (km/s | km/h) that stays
  while the list scrolls, and one row per vector with a colour dot, name, speed and a round mark; touching the row shows or hides the
  vector, touching and holding it opens its card. The thin line under a row is the speed on a log scale ((log10(speed in km/s) + 2) / 5
  of the width). A folded row holds the explanation of the reference frames. *Search* finds a star, a planet, a landmark, a galaxy or a
  vector by its name as you type (`ui/search/`); choosing one opens its card, and the Space view flies there while the Sky view turns
  there (in sensor mode an arrow shows the way to turn the phone). A result in a layer that is switched off in the Sky view switches
  that layer on again, in the Sky view only and only once the result has a direction there, and says so in the same message as the
  rest ("Stars shown again."). *Settings* is for what holds in both views, one row each: the switch for the labels, and choices for
  where the labels go (Sides, Sides first or Nearest edge) and the CMB layer (Auto, On or Off, also in the side menu); then How to use,
  About, the terminal in debug builds and the version. A choice whose options do not fit side by side (a narrow
  window, large text) shows them one under the other. Opening one panel closes the
  open one. All are closed when the app starts. Going to the Sky view puts the open panel away and coming back to Space restores it; a panel
  opened by hand in Sky stays.
- The Sky view's side menu (`ui/sidemenu/`) lies along the left edge, between the top bar and the bottom menu (above the key of the
  stars' colours when it is shown), and slides in from the left in 150 ms. Its first column is 56 dp wide, one 48 dp row per icon: Stars,
  Constellations, Milky Way, Deep sky, Planets, Sun and Moon paths, Times on paths, Grid, Horizon, Projection, Object info and the CMB layer. A lit icon is turquoise with a
  dot under it, one that is off is dimmed without the dot, and one with a second column has a chevron. Stars (with By distance), Planets
  (with Planets' paths), Grid (with Ground and Compass), Horizon (Middle, Low, Lower), Projection (Rectilinear, Stereographic, Fisheye,
  Equal area) and the CMB layer (Auto, On, Off) open a second column beside their icon, 170 dp
  wide (wider for large text, up to 260 dp); the others switch at once and say so for 1.5 s in a note beside the icon
  ("Constellations · off"), and an open second column closes first. Both columns scroll when they do not fit. The menu's whole area takes its taps, and so do the top bar, the card
  and the message, so that no tap there reaches the sky.
- A layer that is off is not drawn and cannot be tapped: Stars (the stars and Barnard's Star), Constellations, Milky Way (the band and the
  glow of the galactic centre, Sgr A*), Deep sky (Andromeda's image and the landmarks of the kinds galaxy, nebula, cluster, globular
  cluster, region, object and black hole), Planets, Grid (the altitude circles, the ecliptic with the Sun's pulse, the poles and, with the Milky Way off, the
  galactic plane), Ground and Compass (N, E, S, W and the zenith). The horizon line, the Sun, the Moon and the vectors are always drawn.
  Which layer an object belongs to is one rule (`ui/sky/SkyLayer.kt`) that the search, the box and the guide share. Switching a layer
  off clears at once a box, a target in the ring and a guide that belong to it, and keeps the others. A choice under a layer is kept when
  the layer goes off (By distance is back when the stars are).
- What a tap in the Sky view does is decided in one place (`ui/sky/SkyTapRule.kt`), the first rule that fits: the info box closes; a
  label or a marker opens its card and closes the menu; a star, a planet or the Sun gets its box; a label or glow that opens nothing does
  nothing; a box that is shown closes (one that did not fit on the screen is let go, and the same tap goes on); an open card closes;
  otherwise the side menu opens, or closes, with its second column. The card and the menu are never open together. A finger that moved
  more than 8 dp, a second finger or a cancelled gesture is never a tap, so dragging and pinching work as before with the menu open.
  The Space view has no side menu, and a tap on empty space does nothing.
- Back closes, in this order, About, the terminal, How to use, the side menu's second column and then the menu, the card, the panel, the
  guide, and the Space view. The Sky view also has an accessibility action, "Show what is drawn" or "Hide what is drawn", that opens and
  closes the menu without a place to tap; the icons are read as switches with their state, or as buttons that expand and collapse.

## Architecture and code structure

The app is written in Kotlin and uses only the Android SDK, without AndroidX or third-party libraries. That keeps the build
small and makes the code easy to follow in VS Code.

```mermaid
flowchart TD
  S[Rotation vector<br/>accel + gyro + magnetometer] -->|raw data| OP[sensors/OrientationProvider<br/>magnetic → geographic north, smoothing]
  P[Location<br/>GPS or network] --> MA[MainActivity<br/>lifecycle, permissions, time loop, list, info card]
  K[Clock<br/>real time → 1 wk/s] --> MA
  OP -->|Pose| MA
  MA -->|location| OP
  MA -->|time, place, pose| SV[ui/SkyView<br/>projection, drawing, gestures]
  MA -->|info card| A[astro/<br/>Astro, LocalFrame, Motions, Stars, Planets, Moon, Landmarks]
  SV -->|directions| A
```

The `astro/` package does not depend on Android. It can therefore be unit tested on a plain JVM and moved to another platform,
for example a web version through Kotlin/JS. (`Landmarks.kt` uses `java.time.Instant`, which is also on the plain JVM.)

Each file has one job. The Sky view draws through layers that share one projection and one set of `Paint` objects
(`ui/sky/SkyProjection.kt`, `SkyPaints.kt`; one class per layer: `SkyBackdrop`, `SkyDeepSky`, `SkyPlanets`, `SkyLandmarks`, `SkyVectors`,
`SkyDayPaths`, `SkyPulses`, `SkyAim`), and `SkyView` only decides what to draw and how often. The Space view, the label columns, the CMB layer,
the menus, the Sky view's side menu and the panels have a folder each under `ui/` (`space/`, `labels/`, `cmb/`, `menu/`, `sidemenu/`,
`panels/`, with `common/` for what they share).
`MainActivity` ties together `Settings`, `SimClock`, `location/LocationTracker`, `panels/Cards` and the views. Maths goes in classes
that do not draw, so that it can be tested on a plain JVM. The full table of files is in the [README](../README.md#files).

## Accuracy and uncertainties

Compass errors can dominate near the present day. Model errors depend on the date, body and frame.
See [model coverage and checks](SOURCES.md#time-dependent-models-and-accuracy).

| Source of error | Size | Handling |
| --- | --- | --- |
| Magnetometer near metal, cars or speakers | 5–30° | Calibration prompt, keep your distance |
| Uncalibrated compass | 2–10° | Figure-eight motion, monitoring of the accuracy level |
| Magnetic declination (Stockholm about +6°) | 0° after correction | WMM via GeomagneticField |
| Gyro drift | 1–3° per minute without the magnetometer | The fusion corrects continuously |
| The Sun's longitude and sidereal time | under 0.02° | No action needed |
| Proper motion of the stars since J2000 | under 0.01° for most | No action needed |
| Precession since J2000 (not modelled) | 0.36° at the start of 2026, 0.38° at its end, against the horizon; less near the ecliptic poles, up to 0.15° for Polaris | Can be added later |
| Planet positions (Keplerian elements) | 10–600 arcseconds in heliocentric longitude | Geocentric errors differ |
| The Moon (Schlyter) | up to 0.05° | Checked against JPL Horizons |
| The Great Attractor's position | The marker is the Norma Cluster; the overdensity is spread over many degrees | Drawn as a region |

Every source, how each value was checked and the open findings are in [SOURCES.md](SOURCES.md).

The uncertainty in the physical values is shown in the info card. The largest concerns the galaxy's rotation speed, where
different measurements give 220–240 km/s. The direction of the Local Group is uncertain by about 2–3°. The heliosphere nose gives 23–26 km/s in different analyses. Voyager markers are available from
1 Jan 2025 through 1 Jan 2030 at 00:00 UTC, with a date notice on open cards outside that range. Barnard's Star
and its 1,000-year trail use the displayed date and include perspective from radial motion.

The clock stops at 1 Jan 2050 UTC, with a visible Limit button to return to now. Its lower limit is 1 Jan 1800 UTC.
These are the app's endpoints for JPL Table 1. Total uses the heliocentric Earth–Moon barycentre as a proxy for
barycentric Earth. The residuals and the separate Planck uncertainty are in [SOURCES](SOURCES.md#total-relative-to-the-cmb).

Precession is a deliberate simplification in the MVP. Both the vectors and the stars are in J2000, so they agree exactly
with each other. Only the relationship to the horizon is shifted: by up to 0.38° at the end of 2026, growing by 0.014° a
year, and by up to 0.15° for Polaris (measured against the U.S. Naval Observatory in `AstroTest`). The Moon is corrected to
J2000, but the Sun marker (the Sun's longitude of date) is not.

## Test plan

The astronomy and the pure helper functions have unit tests that run with `./gradlew testDebugUnitTest`. See the README for the current count. The
sensor and UI parts have been installed and started on a Pixel 8 Pro, but have not yet been field-tested for accuracy.

| Test | Expected | Status |
| --- | --- | --- |
| The galactic centre, l = 0°, b = 0° | RA 266.40°, Dec −28.94° | Pass |
| Direction of the CMB dipole | RA 167.94°, Dec −6.94° | Pass |
| The Sun's longitude at the 2026 winter solstice | 270.0° ± 0.05° | Pass |
| Earth's orbital apex | About 90.96° from the model Sun near outward quadrature in April 2027 | Pass |
| The rotation vector | Azimuth 90°, altitude 0° | Pass |
| The celestial pole's altitude | Equal to the latitude, at any time (a property of the local frame) | Pass |
| Polaris's altitude | Within 0.17° of the U.S. Naval Observatory's computed altitude at two moments, Stockholm, December 2026 (measured 0.076° and 0.077°); the bound is the precession the app leaves out | Pass |
| Rise and set of a sampled path | The first rise and the first set of a two-lap test curve, to the second; the planets against JPL Horizons within 4 minutes | Pass |
| Constants | Obliquity = the IAU 2006 value rounded as JPL gives it; the Moon's radius and angular size against the NASA fact sheet; the planets' marker magnitudes inside their Horizons range | Pass |
| The total speed's yearly range | Between 335 and 405 km/s | Pass |
| Direction of the galactic rotation | The nearest bright star is in Cygnus | Pass |
| Declination rotation, up/forward axes | See `PoseMathTest` | Pass |
| The Moon against JPL Horizons | Position ≤ 0.05°, distance ≤ 0.1 %, phase within 0.6 percentage points (`MoonTest`) | Pass |
| Planets against an independent computation, oppositions, Earth's perihelion | `PlanetsTest` | Pass |
| The orbits seen from Earth | Mars between perihelion and aphelion, Venus within 47° of the Sun, curves closed, points in the direction of motion (`PlanetOrbitTest`) | Pass |
| Voyager 1 and 2 against Horizons | Earth direction within 0.00005° and full Sun-relative speed within 0.00016 km/s on the sampled grid (EphemerisTest and SOURCES) | Pass |
| Andromeda: position, size, vector not in the total | `AndromedaTest` and `AndromedaVectorTest` | Pass |
| The galactic centre's distance, the band's brightness | `GalaxyTest` | Pass |
| Edge arrows inside the visible area, number formatting | `ArrowLayoutTest` and `FormatTest` | Pass |
| Light trails: the style sheet, the size steps, the tip exactly at B, the points of light, clipping | `LightTrailTest` (the reference's own 17 × 32 cases among them) | Pass |

Field test on the phone:

- [ ] Aim at Polaris and check that it is in the crosshair within 5°
- [ ] Aim at the Sun or the Moon in daytime and compare with the Sun marker (the Moon marker too)
- [ ] Compare with Sky Map or Stellarium on the same phone, at the same time and in the same place
- [ ] Turn the phone around through 360° and look for jumps, drift or mirroring
- [ ] Fast-forward a year and check that the Earth's orbital apex follows the ecliptic
- [ ] Deny the location permission and check that the app starts with Stockholm
- [ ] Switch back and forth between Sensors and Manual and check that the view glides without jumping
- [ ] Check that the planets' orbit curves and the Moon's phase look right on the phone's screen (not yet seen on the device)

## Roadmap

The next step is to field-test 1.0. The result decides whether 1.1 should focus on sensor stability or on new features.

```mermaid
flowchart LR
  V1[1.0 First release<br/>sky view, vectors, objects, tests] -->|Polaris within 5° in the field| V2[1.1 Stable<br/>precession, more stars, manual place and time]
  V2 -->|no drift in 10 min| V3[1.2 Camera<br/>the sky over the camera, calibration]
  V3 -->|error under 2° with the camera| V4[1.3 Understand<br/>widget, Google Play]
```

The gates are measurable requirements that must be met before the next version is started. The date is set when the field test
for 1.0 is done. The Moon and the planets, which were planned for the camera step, are already in 1.0.
