# Changelog

All notable changes to Cosmic Apex are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the version numbers follow [Semantic Versioning](https://semver.org/) (see "Versioning" in [README.md](README.md)).
The version itself is set in [version.properties](version.properties).

## [1.0.0] – 2026-12-21

The first release. The code was reviewed as a whole before it: the main classes were split into small files with one job each, the
per-frame work of the Sky view was cut, and the review's findings were fixed. The findings have short IDs (B for blockers; F, N, SP and R
for the rest), which the headings below and some comments and tests name; the review notes themselves are not published. Pointing
accuracy in the field is still to be measured (the gate for 1.1 is Polaris within 5°, see [docs/DESIGN.md](docs/DESIGN.md)).

### Space: the moons, and following a body

- **Added:** the Moon round the Earth and 21 major moons round their planets: Phobos and Deimos, Io, Europa, Ganymede and Callisto,
  Mimas to Iapetus, Miranda to Oberon, Triton and Nereid (`MoonLayer.kt`, `astro/Moons.kt`). Each comes in by the size of its orbit on
  the screen: the orbit at 16 dp across, the moon at 6 dp clear of the planet's disc, its label and tap target at 24 dp and 8 dp from the
  next orbit (`MoonRules.kt`). A moon behind its planet is hidden, and in a time-lapse a moon that goes round faster than once in two
  seconds on the screen shows only its orbit. A moon has a card with its planet, mean distance, period, radius and source; a planet's card
  lists the moons shown.
- **Added:** near the camera a planet is a disc at its real size, lit from the Sun, and a tap anywhere on it picks the planet; Saturn has
  its rings, from the C ring to the A ring with the Cassini division, in the plane of its equator, behind and in front of the planet.
- **Added:** the camera follows a body: at the Earth level, and after "Fly there" for a planet, the Moon or a moon. A drag or a pinch keeps
  following; another level or flight ends it. The readout says what is followed, and a moon too fast to show is followed through its
  planet. It is saved when the activity is re-created, and the debug extra `--es follow moon:io` sets it.
- **Changed:** the Earth level is 1.2 million km across and follows the Earth, with the Moon and its orbit, instead of about 3 AU of the
  inner solar system. The Earth and the Moon go round their barycentre (DE440's masses), so the Earth is drawn 4,671 km from the point
  its orbit describes.
- **Changed:** the camera comes to 2.6 times the radius of the body it follows, never nearer than 25,000 km, instead of 0.3 AU (which
  stays the limit without a body). Lengths under 0.1 AU are given in km, the scale axis starts at 25,000 km with a tick at 1 million km,
  and the arrows' time ladder starts at 15 seconds.
- **Added:** near the camera a planet's orbit is drawn from extra points, closer together the nearer they are, joined to its 144 coarse
  points as one line, so that it stays a smooth curve through the planet seen from its moons (`OrbitPiece.kt`).
- **Changed:** the rings of 1, 10 and 100 AU fade out as the screen narrows from 0.1 to 0.05 AU across, and the planets' orbits from
  50,000 to 25,000 km; the Sun's label shows only when the Sun is on the screen.
- 42 new JVM tests (946 in all), among them the moons against Horizons' positions at 101 times 2000–2050 (`MoonsTest`).

### Tools: the moons of the planets

- **Added:** `tools/make_moons.py` writes `MoonsData.kt` and the check file `app/src/test/resources/moons_check.csv`. It fits each moon's
  orbit to JPL Horizons' positions every 572 minutes 2000–2050, in UT as the app's clock counts, starting from JPL's mean elements: the
  e-vector and the plane turning at constant rates, the mean longitude with at most two sinusoids, added only while the error is over
  1.5°. Uranus's reference pole is turned round, since its moons go round the way it turns, and Triton's node follows Neptune's pole.
  Nothing is written unless every moon is within 3° seen from its planet (Nereid within 2 % of its orbit), on the fit's points and on a
  separate check series, and the Kotlin file read back gives the same positions. The sources are in `docs/SOURCES.md`.
- 24 new offline tool tests (155 in all).

### Sky: the star clusters and nebulae seen with the naked eye

- **Added:** 85 open clusters and the Hyades, 8 globular clusters, and the Lagoon and Carina Nebulae as landmarks in the Deep sky layer,
  each with its picture (a new one for the globular clusters), a card and its other names for the search (`DeepSky.kt`). An open
  cluster's card has the number of stars bound to it, its brightness, the radius that holds half of them, the distance's span with Gaia's
  systematic error and its age as a span; a globular cluster's has Harris' brightness and size and Baumgardt's distance; a nebula's lists
  the clusters in it, which then have no markers of their own. Titles are SIMBAD's names with the Messier or catalogue name
  ("Praesepe · M44", "h and χ Persei · NGC 869 & NGC 884").
- **Added:** down to magnitude 4.0 the clusters and nebulae are drawn at any zoom, the fainter ones once zoomed in below 50°, as the
  stars; what is chosen always. Their pictures are placed so that they do not overlap: after the giant stars, what is chosen and the
  other landmarks (drawn as before), from the brightest down; one that would overlap is left out with its label and tap target
  (`LandmarkPlacing.kt`). NGC 1980, NGC 3293 and NGC 5281 are so close to a brighter picture that they are drawn only when chosen.
- **Added:** the search finds a cluster by its other names ("beehive", "omega centauri") and a catalogue name with or without its space
  ("m 44" and "m44", "ngc 2632" and "ngc2632").
- **Changed:** the Pleiades' ring is 2 × r50J of Hunt & Reffert 2024, 3.07° instead of 3.1°, as for the other open clusters, and their
  card's size row says so.
- 15 new JVM tests (904 in all).

### Tools: the naked-eye star clusters and nebulae

- **Added:** `tools/make_sky_objects.py` also writes the star clusters and nebulae into `SkyObjectsData.kt`, by the rule in
  `tools/deep_sky.py`: Kharchenko et al. 2009's integrated magnitudes, matched to Hunt & Reffert 2024 for the type, reliability,
  distance, size and age; Kharchenko's members to tell a cluster from its bright stars; Perryman et al. 1998 for the Hyades; Harris
  (2010 edition) and Baumgardt's database for the globular clusters; SIMBAD for the names and the Messier numbers, which are checked
  both ways. It asks CDS first and its mirrors at Harvard (VizieR) and IDIA (SIMBAD) when CDS does not answer, and stops when a table's
  number of rows or the number of clusters kept is not the one it expects. NGC 1746, which SIMBAD marks as not an object (type "err"), Collinder 70
  and Melotte 22 (the Pleiades, written by hand) are left out by hand. The sources are in `docs/SOURCES.md`.
- 21 new offline tool tests (131 in all).

### Space: no far-away arrows near the solar system

- **Changed:** at the Earth, Planets and Stars stops the arrows that start far behind the scene are no longer drawn: "Towards Virgo",
  "Away from the Local Void", "Large-scale pull" and "Local Group vs CMB" at the Local Group's barycentre 1.2 million light-years away,
  "Milky Way vs CMB" at the galactic centre and "Andromeda approaching" at Andromeda. They were stubs, 10 dp and not to scale. Near the
  solar system only the arrows that start at the Earth or the Sun get a stub now, and the Milky Way's and the Local Group's come in
  beyond 3,000 light-years, where the view goes over to directions; a selected one is still always drawn (`ArrowTime.drawsStub`,
  `Anchor.inSolarSystem`). 1 new JVM test.

### Notifications

- **Added:** four kinds of notification, each with its own switch in Settings, all off until switched on, and none between 22:00 and
  08:00. **Great Attractor:** once a day, or once a week ("How often"), when the marker of the Norma Cluster is under your feet, over
  your head or on the horizon ("Where": Automatic chooses what the place allows, and the row says how near it comes there); when that
  falls in the night, it is told of at its highest or lowest point that day, even below the horizon. Its channel is silent. **Sunset:** a
  quarter of an hour before the Sun sets, and which way to look. **Full Moon:** a quarter of an hour before the full Moon rises, the
  evening before for a rise before 08:15, and at 18:00 where it is up all night. **Earth's year:** perihelion, aphelion, and the year's
  fastest and slowest day against the cosmic microwave background. They are worked out on the phone for the last saved place, so the
  app never asks for the location in the background. The alarm is inexact and needs no permission; as Android may let such an alarm come
  three quarters of the time until it late, a far event is reached in steps, so that the last comes at most 12 minutes late, and an
  event that is no longer valid is let go of. It is set again after a restart of the phone, a change of the clock or the time zone, and
  an update. A tap
  opens the Sky view in real time at the Great Attractor, the Sun or the Moon, the way a search does, or the card of the Earth's orbit or
  the total motion. From Android 13 the app asks for permission when one is switched on; when notifications or a channel are off in
  Android's settings, the row says so and links there. 3 new JVM tests (`NotifyDoneTest`).
- **Added:** `notify/NotifyPlan.kt`, `GaSky.kt` and `NotifyText.kt`, in plain Kotlin: when each notification comes and what it says.
  Each event has the moment it is planned for, the moment it tells of, how long it may still be shown and a stable id, so that one is
  shown at most once. The full Moons are where the Moon's apparent longitude is 180° from the Sun's (USNO's definition); `DayPath` gives
  all the Moon's rises and sets in a span. 26 new JVM tests (`NotifyPlanTest`), against USNO's full Moons and moonrises of 2027.
- **Added:** `tools/make_earth_year.py` writes `astro/EarthYearData.kt`, the Earth's perihelion and aphelion for 2027–2049, from USNO's
  seasons API (the app's own orbit follows the Earth–Moon barycentre and gives the wrong day). 9 new tool tests.
- **Changed:** the Great Attractor's card says that it "pulls on the Local Group, and on us" instead of that it drags us in its direction.
- **Fixed:** a tap on a notification that starts the app, or reaches it while it is stopped and Android makes it anew, showed no arrow
  with the sensors on: the target was shown in `onCreate` or `onNewIntent`, before the sensors start in `onResume`, so the Sky was
  turned as in manual mode, the card left open, and the sensors then took the view over. It now waits until the activity is resumed.

### Star names clear of the stars

- **Fixed:** a star's name could be written over another star's dot or picture, as "Caph" under Rho Cassiopeiae's. The stars are now
  all drawn first, and then their names, from the brightest star down, each where it overlaps no star and no name already written
  (to the right, left, above or below); where none is free it is left out. 1 new JVM test.

### Giant stars, and the size of every measured star

- **Added:** every star seen with the naked eye (V 6.0 or brighter in Hipparcos) that has a measured radius of at least 100 times the
  Sun's is drawn as a picture in the colour of its spectral class: red for K, M and the carbon and S stars, yellow for F and G,
  blue-white for O, B and A. They are 84: 10 of the bright stars (Betelgeuse, Antares, Deneb, Wezen, Atria, Sadr, Enif, Scheat, Menkar
  and Tarazed) and 74 that are new to the app, among them the Garnet Star, Rasalgethi, La Superba, Rho Cassiopeiae and R Doradus. In
  the Sky view the picture is 8 to 20 dp, by the star's brightness and the zoom, and dimmed below the horizon; with "Stars by distance"
  it gets a ring in that colour. The 55 giants fainter than magnitude 4.0 appear once the field is below 50°; one found with the search
  has its card open and is drawn at any zoom, and one in the box stays while it is there. In the Space view the giants are among the stars, as 10 dp pictures. Search finds them ("Giant star
  in Cepheus"; "giant" with a constellation, as "giant cepheus", lists the giants in it), and each has a card like the bright stars'.
- **Added:** a star's card has the rows **Size** and **Spectral type**. The size is the radius in Suns with its error, and how far out
  the star would reach in the Sun's place ("690 times the Sun's radius (± 13 %). In the Sun's place it would reach past Mars's orbit"
  for Betelgeuse); with a distance known to worse than 30 % it is the range the parallax allows. It is the angular diameter measured
  directly (JMDC, Duvert 2016: interferometry or lunar occultations) times the Hipparcos distance, for the 149 stars that have one;
  Capella's card gives the two radii of its pair (Torres et al. 2009), and a star without a measured diameter says "not measured".
  The spectral type is the Bright Star Catalogue's.
- **Added:** `tools/make_sky_objects.py` downloads the catalogues (VizieR I/239, I/311, II/345, V/50, B/gcvs and VI/42, CDS or its
  Harvard mirror; the IAU's lists of star names and constellations) to a directory outside the repository and writes
  `astro/SkyObjectsData.kt`. It uses only diameters with an error, in a band from U to K; it does not use a limb-darkened value that
  JMDC gives in error (the conversion factor of van Belle et al. 2009, 46 rows), and it mends a misspelt bibcode (15 rows of Dyck, van
  Belle & Benson 1996). Names come from the IAU, else the Bayer or Flamsteed designation, the variable-star name or the HR number;
  constellations from the IAU boundaries. All of it is in `docs/SOURCES.md`.
- **Changed:** a star's name is written from the brightest star down, to the right of the star, or else to the left, above or below,
  wherever it overlaps no name already written; where none is free it is left out. Before, names were written to the right and could
  run into each other, as Mintaka, Alnilam and Alnitak did.
- 21 new JVM tests and 18 new tool tests.

### Star distances from the new Hipparcos reduction

- **Changed:** each of the 103 stars has the Hipparcos parallax with the smaller formal error: the new reduction (van Leeuwen 2007,
  VizieR I/311) for 90 stars, and the original catalogue (ESA 1997) for the 13 where the new one is less precise, all but Canopus
  double or multiple stars. For Rigil Kent the old value matches the 743 mas of its orbit (Pourbaix & Boffin 2016) and the new one,
  754.81 mas, does not. The median distance moved by 2 %, and 19 stars by more than 10 %; Deneb is now 1,412 light-years instead of
  3,229, Alnilam 1,977 instead of 1,342 and Eta Leonis 1,269 instead of 2,132. No star is "poorly known" any more (before, 5), and
  11 are "uncertain" (before, 21). The card names the reduction, and the colours of "Stars by distance" and the stars' places in the
  Space view follow. 1 new JVM test.

### Pictures of the planets and the deep sky

- **Added:** the planets are drawn as small pictures instead of coloured points: in the Sky view about 14 dp, a little larger for a bright
  planet and smaller for a faint one, growing with the zoom to at most 24 dp; in the Space view 12 dp (Earth 13 dp, inside its ring).
  Saturn and Uranus are drawn wider, for their rings. The galaxies, the Orion Nebula, the Pleiades, the three regions, M87*, the quasar
  3C 273 and Cygnus X-1 have a picture of their kind in the Sky view, and the structures, M87*, the quasar and the four large galaxies of
  the Local Group in the Space view. M87* is drawn smaller than the others, as it sits at the centre of the Virgo Cluster. An object larger
  on the sky than its picture keeps its soft blob and dashed ring at its true angular size. The poles, Barnard's Star, the Moon, the space
  probes and Andromeda's image are as before. The 16 pictures are stylised drawings, not to scale and not lit or turned the way the body
  is (`assets/brand/icons/body/`, `ui/common/BodyIcon.kt`); each is drawn once into a bitmap and then scaled (`BodyIconAtlas`), so a frame
  allocates nothing for them. A planet's arrow in Space starts at the edge of its picture, and is left out when it would not reach 7 dp
  past it (before, 9 dp from the centre).
- **Changed:** `tools/svg_to_vector.py` accepts `fill-opacity` and `stroke-opacity` (written as `fillAlpha` and `strokeAlpha`), and
  `--verify` also compares the paints (colour, opacity, width, cap, join) shape by shape in drawing order, which the pixel check cannot
  see. The 33 drawables made before come out byte for byte the same. A new tool test converts every drawable the tool made again and
  requires the same file and the same paints. 7 new JVM tests and 8 new tool tests.

### A choice of projection

- **Added:** "Projection" in the Sky view's side menu (saved under the new key `projection`, *Rectilinear* until chosen): *Rectilinear*
  (gnomonic, as before), *Stereographic*, *Fisheye* (equidistant) and *Equal area* (Lambert), each with a line saying what it keeps true
  (`ui/sky/SkyLens.kt`, a new icon). All four keep the direction from the crosshair, so the edge arrows, the arrow to a target and the taps
  are unchanged. Through the three new ones a great circle is a curve, so a line longer than 3° is drawn in pieces of 2°, and what is
  drawn is the cap of directions 5° past the screen's farthest corner, where lines are cut (`SkyProjection.line`, `polyline`). The ground
  is the part of that cap below the horizon, one outline filled as a path (`ui/sky/LensGround.kt`); the CMB mesh puts every vertex where
  the lens does and draws the tiles with a vertex inside the cap, so the point right behind is never in one; the Moon, the Andromeda
  Galaxy and the landmarks take their size from the lens. A pinch reaches 140°, or less where a corner of the screen would be more than
  140° from the crosshair (on a tall phone about 98° for Fisheye and 77° for Equal area), and choosing such a lens pulls the zoom in.
  Rectilinear draws as before. `--es projection fisheye` sets it for a start from the command line. 22 new tests, among them the ground
  checked point by point for the three lenses.

### Where the crosshair sits

- **Changed:** the Sky view's crosshair, the centre of the projection and where the phone points, is 60 % of the way down the screen at
  first instead of in the middle, so the horizon is low when you point at it and the sky has more of the screen, with the sensors and
  without. The side menu's new "Horizon" (`ui/sky/HorizonPlace.kt`, saved under the new key `horizon`) chooses *Middle*, *Low* (60 %) or
  *Lower* (70 %), and a new choice glides there in about a quarter of a second. The zoom is unchanged (it still comes from the shorter
  side). What took the crosshair for the middle now takes it from the projection: the near plane and the ground's limits come from the
  corner farthest from it (with the crosshair at 70 % the old half diagonal took a horizon near the top for all ground), the edge arrows'
  rays start at it, and How to use's ring goes round it. `--es horizon lower` sets it for a start from the command line. 10 new tests.

### Times on the paths across the sky

- **Added:** "Times on paths" in the Sky view's side menu (on at first, saved under the new key `path_times`): the hours and the times of
  rise and set are written on every path that is drawn, the Sun's, the Moon's and the planets', wherever you look. Before, they were only
  on the path of the body in the crosshair or tapped, so they went when you looked aside; with the switch off it is still so. The chosen
  body's times come first and brightest, a time that would overlap another or lie under the side menu is left out (its dot or ring is
  drawn), and the words of a rise or set are made with the path, not on every frame (`SkyDayPaths.drawTimes`, `ui/sky/PathTimeSlots.kt`,
  a new icon). `--ez path_times false` turns it off for a start from the command line. 5 new tests.

### The side menu of the Sky view

- **Added:** a side menu in the Sky view, opened and closed by a tap on the open sky: a column of icons along the left edge for what is
  drawn. Stars, Constellations, Milky Way, Deep sky, Planets, Grid, Ground and Compass can now be switched off, each saved under a new key
  that is on at first; the horizon, the Sun, the Moon and the motions are always drawn. Stars (with By distance), Planets (with Planets'
  paths), Grid (with Ground and Compass) and the CMB layer open a second column beside their icon; a switch in the first column says its
  new state beside it for 1.5 s. The menu slides in from the left, scrolls when the window is short, works on a phone on its side and is
  read by a screen reader as switches and buttons that expand, with an action on the sky to open it (`ui/sidemenu/`, 8 new icons made
  from SVG files in `assets/brand/icons/menu/`).
- **Changed:** Object info, Sun and Moon paths, Planets' paths and Stars by distance moved from Settings to the side menu, with their old
  keys, so a choice made before is kept. The CMB layer is in both places, as it also holds in the Space view.
- **Changed:** what a tap in the Sky view does is one rule (`ui/sky/SkyTapRule.kt`): a tap on empty sky closes a box, then a card, and
  only then opens the menu; a label that opens nothing, or the glow of the galactic centre, takes the tap without doing anything. The card
  and the menu are never open together. Back closes the menu's second column and then the menu, after How to use and before the card.
- **Changed:** which layer an object belongs to is one rule (`ui/sky/SkyLayer.kt`). Switching a layer off lets go at once of the box, the
  target in the ring and the guide that belong to it. A search for something in a hidden layer shows the layer again in the Sky view
  ("Stars shown again."), and never changes the Sky view's layers from the Space view.
- **Changed:** while the menu is open no label is drawn under it: the left column is not used (Sides puts the labels on the right for the
  time being), a label with no room is left out together with its tap target, and one whose drawn box would cross the menu while it
  moves jumps to its new place. The info box keeps to the right of the menu.
- **Changed:** How to use has a step for the side menu, which opens a menu of its own for the step: twelve steps, eleven without a
  rotation sensor. The debug start takes `side_menu` and `side_column`.
- **Fixed:** a tap in a gap of the top bar, or on the card or the message, went through to the sky behind it.
- Unit tests for the tap rule, the layers, the menu's state and items, labels beside the menu, passive tap targets and the planets' size
  without the stars (40 new tests; BackStep and How to use tests expect the new step and the new count). Checked on an emulator
  (Android 15): each rule of the tap, Back, a search from both views, rotation with the second column open, How to use, an upgrade from
  the build before with the old choices kept, and frame times with the menu closed, open and with a column, which did not change.

### Arrows seen from behind, and the card's width when the phone is turned

- **Fixed:** from the Galaxy stop outwards an arrow that only shows a direction was drawn 56 dp long on the screen in whatever direction it
  had there. Seen from behind that direction is almost nothing, so the slightest turn of the view swung the arrow round its start. It is
  now 56 dp long seen from the side and foreshortened like any line in the scene: seen along its length it is short and points to or from
  the middle, and it turns with the view (`ArrowGeometry`, 2 new tests). Two tests expected the old lengths and now expect the
  foreshortened ones: an arrow straight at the camera, drawn 80 px long before, and the Local Group's arrow at the Virgo stop, seen at a
  slant, 83 px instead of 147. Which arrows are drawn that far out is decided by the length seen from the side as well: the Sun's arrow
  round the Milky Way, seen from behind at the Galaxy stop, was short on the screen and taken for a motion too small for the scene, so it
  went whenever the view looked along it.
- **Fixed:** the same for the stubs nearer the Sun (from the Earth to the Stars stop). An arrow under 10 dp on the screen was replaced by a
  10 dp stub in the direction it had there, so a stub seen from behind swung round too, and one seen exactly end-on was drawn upwards; a
  long arrow seen from behind, short on the screen, was taken for a stub as well. A stub is now an arrow under 10 dp seen from the side,
  10 dp long seen from the side along the arrow in the world, and a long arrow seen end-on is drawn to scale (`ArrowGeometry`, 1 new
  test). The six tests of the old stubs expected the stub on the screen and now expect this, among them the case of review R02, a long
  arrow seen nearly end-on, which is now drawn to scale 2.1 px to the right instead of as a 10 px stub.
- **Fixed:** on a phone on its side, a card that was open when the screen was first laid out (a start that opens it, or the activity made
  anew with it open, as when the phone is turned) was as wide as the screen instead of keeping to the left of the middle. Its new width was
  set while the views were laid out, and the card, laid out after the view that set it, dropped the request for a new layout.
- Checked on an emulator (Android 15): the Galaxy and Group stops looking along the Sun's and the Milky Way's arrows and 1.5° and 3° to
  either side, and the card at a start on its side and after a turn with it open, against the build before the fix, which showed both
  faults.

### How to use

- **Added:** How to use, a short tour of the screen in eleven steps (ten without a rotation sensor): a box with a few words beside a ring
  round each thing, from the sky and the Sensors button to the zoom row, *Fly there* and Back. Every step goes on with *Next*; *End* or
  Back stops it. It opens the card or switches to Space that a step is about, and puts it back at the end; sensors, zoom and settings are
  left alone. Only its box takes a touch, a screen reader reads only the box, the steps about a button or a card dim the rest a little,
  and on a phone on its side the steps about the bars say to turn it upright. A new install offers it once, after the intro and the
  location question; after that it is in Settings (`HowTo`, 11 new tests; `HowToLayout`, 10 new tests; `BackStep`, `DebugIntent`,
  `HitTargets` and the Space view's gesture hint, 1 new test each).
- Checked on an emulator (Android 15): a new install with the offer after the location question, *Show me how* through all eleven steps
  and *Finish*, *Not now* and no offer at the next start, a start from Settings in the Space view, Back with a card open, a turn on its
  side and back in the middle of the tour, the animations off, and that a screen reader reaches only the box. On a Pixel 8 Pro lying on
  its side: the offer, all eleven steps and *Finish*, and Back with a card open; there the box of the two card steps went over the card at
  the left, and it now goes beside it.

### A start screen, a terminal for the debug build, and the data files kept when the phone is turned

- **Added:** a start screen. While the app starts, Android shows its icon on the night sky (the splash screen from Android 12, the
  starting window before); the intro then takes it up in the same place: the icon makes a quarter turn and rises above the wordmark and
  "Where are we heading now?", and after 1.8 s it all fades into the sky, which has been running underneath. A tap skips it, the system's
  animation speed is followed, and with the animations off the picture stands still and goes. It is left out when turning the phone makes
  the activity anew, with a screen reader on, and for the debug build's screenshot starts (`IntroView`; `IntroTimeline`, 7 new tests;
  `DebugIntent`, 1 new test).
- **Added:** in debug builds, a terminal (Settings → Terminal): the process's CPU and memory, read once a second while it is open, and the
  lines the app writes as things happen, kept in memory only. `adb shell dumpsys activity com.cosmicapex/.MainActivity terminal` prints
  the same (`TerminalPage`; `DebugLog`, 5 new tests; `BackStep`, 1 new test).
- **Fixed:** turning the phone read the CMB map (1 MB) and the galaxy field (0.5 MB) again and rebuilt the map's bitmaps. Both are now
  kept for the whole process, and a view made while one is still being read is told when it is there (`OneShotLoad`, 3 new tests).
- Checked on an emulator (Android 15): the hand-over from the splash screen, a tap, the animations off, a phone on its side, the terminal
  from Settings and through `dumpsys`, and two turns that left the files unread.

### Object info for the vectors and Andromeda

- **Added:** the info box at the crosshair (*Object info*) also shows a vector's marker: its speed in km/s and km/h, what it is relative to
  and how well it is known. The Andromeda Galaxy gets a box with its distance, its size on the sky and how fast it approaches (its vector's
  marker, which sits on it, gives the same box), and the galactic centre its landmark's box (`AimFacts`, 4 new tests). Checked on an
  emulator.

### Finding it in the sky

- **Changed:** in sensor mode *Aim there* no longer switches the sensors off to turn the view. An arrow at the crosshair shows the way to
  turn the phone, with the name and the degrees left, until the target is in the crosshair; a ring marks it on the screen. Back, manual
  mode or the Space view take the arrow away. The search does the same (`SkyGuide`; `GuideArrow`, 3 new tests; `BackStep`, 1 new test).
  Checked on a Pixel 8 Pro lying on a table: the arrow, its label and Back; following it to the target needs a hand.
- **Changed:** the Sky view spans 60° across the screen's shorter side at first, not 90°, which on a tall phone made the long side about
  129° wide and stretched its ends about five times; the last pinch is saved between starts.

### Search

- **Added:** a magnifying glass in the middle of the bottom menu opens *Search*: a field, and as you type a list of what matches by name,
  from the Sun, the Moon, the planets, the landmarks, the vectors, the 103 bright stars and the galaxies of the Space view. A
  constellation's name lists its stars too, case and accents do not matter, and a name that is the whole query comes first ("andromeda"
  finds the Andromeda Galaxy before the dwarf galaxies Andromeda I, II and so on). Choosing a row opens its card and does what its *Fly
  there* or *Aim there* does: the Space view flies there and closes the card, which would cover the destination, and the Sky view turns
  there, or in sensor mode shows the way (see above). The query is kept when the phone turns, and the keyboard makes room for itself. The
  icon is `assets/brand/icons/menu/search.svg`, made into `ic_menu_search.xml` by `tools/svg_to_vector.py` (no pixel differs). Checked on
  an emulator and on a Pixel 8 Pro, in both views and with the sensors on and off (`ui/search/`, `SearchIndex`, 8 new tests; the
  three-part bar, `MenuBarGeometry`, 2 new tests).
- **Fixed:** the cards of the Sun, a planet, a star and a galaxy of the Space view pointed straight up in the Sky view, so their *Aim
  there* would have turned the view to the zenith; they now point at the object (no way led to these cards in the Sky view before the
  search).

### Stars by distance

- **Added:** a switch in the settings panel, *Stars by distance* (off at first, saved), colours the Sky view's stars by how far away they
  are, from light blue at 4 light-years to dark blue at 4,000 on a logarithmic scale, from their Hipparcos parallaxes, with a key at the
  lower left (`StarDistanceColour`, 6 new tests). Checked on an emulator and on a Pixel 8 Pro.

### The Sun's day at the place itself (R15)

- **Fixed:** the Sun's path and the planets' paths in the Sky view were kept while the place stayed within the same tenth of a degree
  (about 11 km), so near a polar circle a move within that could keep a sunrise that the new place does not have. They are now worked
  out again for any new place, which comes at most every 10 minutes (1 new test).

### No menus on a phone on its side

- **Changed:** on a phone on its side the top bar (the buttons and the Space view's levels), the menu bar at the bottom (Vectors and
  Settings) and its panels are left out, so the sky or space gets the whole screen; a pinch still zooms, and a card sits at the top.
  Turning the phone upright brings them back, with an open panel as it was. A tablet (shorter side 600 dp or more) and a window in split
  screen keep them. Checked on an emulator as a phone, as a tablet and in a short wide window of its own (freeform), and on a Pixel 8 Pro
  turned by hand: no bars in the Sky and Space views or with a card open, Back passes over the hidden panel, and the bars and an open
  panel are back when the phone is upright.
- **Fixed:** the info box for the object in the crosshair could sit under an open card's lower part, as the card reaches far down on a
  phone on its side; the box now keeps below the card or is left out (`AimBoxLayout.top` takes the card's lower edge, 1 new test).

### Smaller labels

- **Changed:** a label in the Sky and Space views writes light-years "ly", so its pill is smaller; the cards still spell them out
  (`SpaceFormat.length(short = true)`, `Format.shortUnits`, 2 new tests).
- **Removed:** a label no longer adds "below horizon" for a vector or landmark under the horizon; the ground already shows it.

### Landscape

- **Added:** the app turns with the phone. The portrait lock is gone, and so is the request to stay in portrait on screens 600 dp and
  wider; the pose already followed the display's rotation (F12). In a landscape window the top bar keeps the size it has with the phone
  upright (its sizes follow the shorter side), and in the Space view the zoom row sits in the bar's row, between the wordmark and the
  buttons. A card keeps to the left of the middle, at most 560 dp wide, so that the crosshair stays in view.
- **Added:** an open panel never reaches over the top bar and leaves a strip of the view for a row of labels; in the Space view the
  readout at the bottom steps aside when it would leave less than a row of labels above it.
- **Fixed:** where the label area is too short for a label against its top and one against its bottom (a phone on its side with a panel
  open), labels of the two rows were drawn over each other; the bottom row now keeps clear of the top row's labels, as both rows keep
  clear of the columns' (1 new test).
- **Fixed:** in the Space view a label could cover the gesture hint at the top, upright too; while the hint shows, the labels start under it.
- **Known:** turning the phone re-creates the activity. The session is kept, but the galaxy field and the CMB map are loaded again, and
  the gesture hint shows again. A phone on its side has room for fewer labels, and the rows sit closer to the middle of the screen.

### Labels: an independent review of the edges

An independent review of the labels along every edge, the planets' equator speeds and the link in About found these; each scene of
the review is now a test (`GutterLayoutConflictTest`, `LabelMotionTest`, 28 new tests).

- **Fixed:** a label that went to another edge glided straight across the screen, over the crosshair (from the top row to the bottom
  row, or from one side to the other), and so did its tap target. It now fades out where it is and in at its new place, and glides
  only along its edge (`LabelMotion`, shared by both views); what is drawn is what can be tapped.
- **Fixed:** in the Sky view a label could be drawn over an info box for the frames after the box appeared, as the label area was that
  of the last frame's box and a label glided out of it. The box of this frame is now decided first, and a label is inside the area at once.
- **Fixed:** with its first edge full, a label whose marker shook by a pixel across the middle of the screen changed side every frame;
  its second choice now has the same 40 dp hysteresis as its first.
- **Fixed:** an optional label could move a mandatory one to another edge, over a third; it now goes only where it fits as it is and
  leaves every other edge as it was.
- **Fixed:** a mandatory label tried the other edges only with the gaps between labels kept, and overlapped where closing them would
  have made room; it now closes the gaps on any edge before it overlaps.
- **Fixed:** the 0.4 s wait before a label moves carried over from one edge to another, so a label could go to an edge that had had
  room for a frame; it now starts again for each edge, and the next redraw of a cached Space picture is at its end.
- **Fixed:** the selected vector's label now chooses its place first, as the README said; it had the same turn as the other mandatory
  labels.
- **Fixed:** turning the labels off and on again kept their old places and waits; they are now forgotten, as on a first start.
- **Fixed (N12):** under about 126 dp the text of a label kept a floor of 24 dp, so the two columns were drawn over each other again; a
  window that narrow now shows no labels.
- **Fixed:** in the Space view a planet's equator speed was cut off when its distance and speed round the Sun took two lines (in km/h at
  360 and 412 dp); each of the two lines now wraps on its own, and a number stays with its unit.
- **Fixed:** Mercury turns once in 58.7 days, not 58.6: the fact sheet's 1407.6 h are 58.65 days, which binary arithmetic
  rounded down (1 new test).
- **Fixed:** in a narrow window or with large text, the last option of a choice in the settings panel could be squeezed to no width
  (in the review, "Nearest edge" was 34 px wide at 240 dp and had no width at 200 dp); a choice whose options do not fit side by side
  now shows them one under the other.
- **Fixed:** in a debug build, a start intent that chose the labels did not show that choice in the settings panel.
- **Changed:** a layout with 20 labels allocated 130–160 KB with the rows allowed (about 6 times as much as before them); it now
  allocates about 1 KB, and takes a fifth of the time.

### Labels along every edge, and a switch for them

- **Added:** where the labels go is a choice in the settings panel, saved and the same in both views (asked for by the owner: along the
  top and bottom too, never in the middle). **Sides** is the columns as before; **Sides first**, the default, is the same until a column
  is full, and then the top or bottom edge nearer the marker instead of dropping the label; **Nearest edge** puts each label at the edge
  nearest its marker, and a marker under an open panel as with Sides first. A label that had to take a later choice goes back after
  0.4 s of room, and edges change with the same 40 dp hysteresis as sides (`GutterLayout`, 18 new tests).
- **Added:** a switch, "Labels", hides all labels in both views (saved); markers and arrows can still be tapped.
- **Fixed:** with rows allowed, a mandatory label whose edges were full where its marker is (an edge arrow in its column, say) was
  kept at its first edge and overlapped; it now takes another edge where it fits without overlapping, and an optional label never goes
  into a column's corner on a row that had to overlap. Found in the emulator with the settings panel open, and kept as a test.
- **Fixed (N12):** in a window narrower than about 198 dp the two columns' labels were drawn over each other (at 140 and 152 dp, the
  Great Attractor's and the Virgo Cluster's at the Cosmos stop); a label is now never wider than half of what the margins leave.
- **Fixed:** in the Sky view the labels slid under the info box at the crosshair; the label area now ends at it.
- **Fixed:** in a three-way choice of the settings panel, the selected option lost its side padding when its label was wider than the
  smallest segment (a background with insets takes them over as padding); only the new choice's labels were that wide.
- **Added:** the planets' labels in the Space view and their cards, the Earth's too, say how fast the equator turns, from the radius
  and sidereal rotation period in NASA's planetary fact sheets (`PlanetSpin`, 4 new tests).
- **Added:** About has a section Contact, before the version at the end, with a link to the repository on GitHub, where questions,
  mistakes and ideas are welcome as issues.

### The Sun among the stars

- **Fixed:** the Sun was drawn with the rest of the solar system, which fades out between 300 and 3,000 AU, so at the Stars stop and
  the Galaxy stop it was gone, while the arrows and the Sun's path still started where it should be (seen by the owner). The Sun now
  stays out to 300,000 light-years, shrinking from its disc to the size of a bright star as the planets fade, and is gone by 3 million
  light-years, where the Milky Way is one galaxy among others (`SpaceLod.sun`, 1 new test).

### Labels that flickered in a fast time-lapse

- **Fixed:** in the Space view's Earth stop, at a week a second, the label of Earth's rotation went round with the tip of its arrow
  seven times a second, changed places with Earth's label 14 times a second, and the two glided over each other: a flicker (seen by the
  owner on the Pixel). An arrow whose direction in space turns more than half a turn a second at the clock's rate now has its label at
  its start, by the body; only Earth's rotation does, at a day a second and faster. Turning the camera does not count
  (`ArrowLabelAnchor`, 2 new tests).

### The Moon's path at clock changes and after a short move (review findings R14-A to R14-E)

- **Fixed:** where the clocks jumped by more than an hour or by a day (Casey's three hours forward in 2021, Alaska's day back in
  1867), the whole hour that the Moon's pass begins at could fall after its rise or set: the pass began after now or ended before it,
  and two passes built within the same hour showed different rises. It is now the last whole hour the clocks showed, in the offset
  that held then, less than two hours earlier in every zone of the tz database from 1800 to 2050 (R14-A).
- **Fixed:** the sky kept the Moon's pass for any place within a tenth of a degree but built it for the exact place, so after a short
  move near the polar circle it could show a rise and a set that the new place does not have. The place is now compared exactly
  (`MoonPassCache`, R14-B).
- **Fixed:** the hours along the paths of the Sun, the Moon and the planets were written on every sixth sample, which is half past after
  a half-hour clock change (Lord Howe Island marked 02:30 as 2). They are now written where the clocks show a whole hour (R14-C).
- **Changed:** the Moon's direction and distance at each sample come from one vector, 5–8 % less time per pass.
- **Docs:** across the five tested cases, moonrise and moonset differ from the USNO by at most 3.1 minutes, from 3.06 minutes early to
  0.57 minutes late. A calendar day without a rise or set does not make a pass without one. A Moon that dips past the horizon and back
  between two samples, at most about 19″ deep, is not shown (R14-D). 8 new tests.

### The Sun's up and down through the disc

- **Added:** in the Space view's Milky Way, one cycle of the Sun's up and down through the galaxy's disc, from the Sun along the circle
  of its orbit. It is a sine through measured values: the Sun is 20.8 pc above the midplane (Bennett & Bovy 2019) and moves away from
  it at 7.25 km/s (Schönrich et al. 2010), and a cycle takes 95 million years (Konietzka et al. 2024). It is drawn 20 times taller,
  with thin lines down to the circle so that the height shows in perspective, and fades towards the end. Its label "The Sun's path"
  opens a card with the top (about 370 light-years, in about 21 million years), the last crossing (about 3 million years ago) and what
  the sine leaves out (`SolarOscillation`, 6 new tests).
- **Docs:** SOURCES.md gave Schönrich et al.'s systematic uncertainty as about 1 km/s; the paper gives about (1, 2, 0.5) km/s for
  (U, V, W).

### The Moon's path and the About page's Close

- **Added:** the Moon's path across the sky, drawn like the Sun's in the Moon's colour from its position seen from your place every 10
  minutes, so it passes through the marker. It covers the Moon's current pass, 26 hours from its last rise or set, and not the calendar
  day, which would often cut the arc at midnight before the Moon sets. When the Moon is selected it shows the hours and moonrise and
  moonset by the upper limb (the USNO's rule, `DayPath.moonH0Deg`). Against the USNO's times for Stockholm and Tromsø they are at most 3.1
  minutes off (from 3.06 early to 0.57 late), mostly from the precession the sky leaves out. The switch "Sun's path" is now "Sun and Moon paths" and turns both on
  and off; its saved choice is kept. A new pass begins on the first frame after a rise or set, and a Moon that dips below the horizon
  and comes back within the hour before the pass shows the set still to come. Every rise and set comes from one set of samples fixed in
  time, so a pass is the same whenever it is built and always holds the moment it is built for; a rise or set just ahead no longer
  starts the pass after now, which had the sky build it again every frame (review finding R14). Where the Moon
  stays up or down for a day, the pass around now moves on each hour. 13 new tests.
- **Changed:** the About page's Close is now at the bottom right, the same kind of action as the info card's (a pale cross and
  "Close" under a thin line), instead of a small button at the top. The page is opaque, so the bottom menu no longer shows through it.

### Location replay and the emulator (review findings N04, F10–F12 and N05)

- **Fixed:** Android replays its last known location to a new subscription through the listener, so a fix the start-up lookup had
  rejected as too coarse or too old could still replace the saved position. An update stamped at or before the subscription is now
  judged by the same 24 h and 10 km limits, one stamped in the future is refused, and later updates are taken as they come
  (`FixPolicy.usableUpdate`). Found and checked on an Android 15 emulator. 7 new tests.
- **Verified on an emulator:** the frame schedule after the clock is set back an hour (N04), location fixes with crossed timestamps
  from Android's `LocationManager` (F10), the fall back to manual control when the sensor is refused (F11), and the sensor axes at all
  four rotations on a tablet that is landscape by nature (F12).
- **Docs:** the README says how to start an emulator that runs the app (`-gpu swangle`; other modes crashed the emulator itself).

### Space view and interaction (review findings F14–F16, F30–F32, N07, SP01–SP15 and R01–R03)

- **Fixed:** camera flights keep their destination in view (the focus moves with the zoom, and follows a moving planet); Sgr A* and Earth can be flown to and tapped; hidden vectors cannot be tapped; arrows are cut at the camera's near plane before they are drawn; the arrow scale no longer depends on earlier zooms; short arrows are drawn as a stub with a break mark; the galaxy field loads off the UI thread; the hint starts when Space is first shown; the scale caption survives narrow windows; the projection centre is the same for every layer.
- **Sky:** pinch to drag no longer jumps; Aim there reaches the manual range and can be cancelled; labels stay clear of obstacles and of each other in a full column; the whole label is the tap target; the aim box avoids the crosshair; the CMB map is Auto, On or Off.

### Galaxy source data (review findings F22–F25)

- **Fixed:** six Local Group distance errors were written as 0. The generated catalogue now keeps McConnachie 2012's own error bars: separate upper and lower bounds (Andromeda XI +70/−175 kpc and three others), null where the table gives none (Pisces II, Andromeda XXII), and a cell in any other format stops `tools/make_space_catalog.py`.
- **Fixed:** the optical sizes now come from the RC3 rows at NASA HEASARC: Andromeda 190.5′ × 61.7′ (was 190′ × 60′, and the docs had cited 178′ × 63′, which is not in the catalogue), the SMC 5.27° × 3.10° (was 5.33° × 3.08°), the LMC 10.76° × 9.16°; M33 already matched.
- **Fixed:** Andromeda's card in the Space view credits the sources of what is drawn (NED and McConnachie et al. 2005) and not only the 2012 table. Its velocity card gives ±1 km/s, the error of the −301 km/s it shows, with RC3's −300 ± 4 alongside. The SMC card gives both the statistical and the systematic distance error.

### Galaxy field, redshift frame and catalogue tools (review findings F20, F21, F36, F37, N11)

- **Fixed:** the galaxy field had 74 points that the CfA Redshift Catalog marks as not galaxies (single parts of multiple-nucleus galaxies and HII regions in other galaxies). They are left out, as NASA HEASARC's documentation of the catalogue asks: the field has 41,637 galaxies (was 41,710).
- **Fixed:** redshifts are moved from the Sun's frame to the CMB's by multiplying the factors of 1 + z (Carr & Davis 2021) instead of adding velocities, and the Great Attractor, the Shapley Supercluster and 3C 273 now use the same correction as the galaxy field instead of the heliocentric redshift. Their distances are 238 and 705 million and 2.2 billion light-years (were 234, 691 and 2,202 million), so the markers sit among the field's galaxies; the field's points moved by at most 0.67 Mpc.
- **Fixed:** the catalogue tools refuse an incomplete or failed download (every TAP status, also one after the table), stop at a truncated FITS header with its byte offset, check the row counts and the SHA-256 of the arXiv source, and report rows they cannot read. A failed run leaves the last good files in place. 67 offline tests in `tools/tests`.

### Tests and sources (review findings F38–F40)

- **Fixed:** the rise and set and orbit-direction tests now catch the errors they are meant to catch; Polaris is checked against the U.S. Naval Observatory; the obliquity, the planets' marker magnitudes and the Moon's size are sourced or named as drawing choices.

### Corrections after a second review of the changes below (review findings R04–R13)

- **Fixed:** in the 3,000–30,000 light-year blend the readout said "Arrows = speed × T", though no arrow there is (one was 19 % longer
  in the review's example). It now says "Arrows are not to scale here", and "Arrows show directions only" only where every arrow is one
  length.
- **Fixed:** a pinch, or a vector switched on or off, during the 300 ms ease after a flight left the old T until the scene next changed.
  The ease now settles on the new scene's step.
- **Fixed:** the edge labels in Space ended at a fixed height, so a readout broken into more lines put the axis caption among them. They
  now end above the axis wherever the readout puts it. A CMB map that could not be loaded no longer keeps its legend and its room there.
- **Fixed:** the saved session also keeps the vectors switched on, a selection whose card Aim there or Fly there hid, Space's camera
  while Sky is shown, and the pose turned by hand when the sensors were wanted but could not start. In debug builds the observer given by
  the start intent stays, and no location permission is asked for.
- **Fixed:** a screen reader said "aimed at" for the object whose box a tap had opened. It now says that the box shows it, and names the
  object in the crosshair apart.
- **Fixed:** About now gives the frames of the Local Sheet's three parts (towards Virgo and away from the Local Void relative to the
  galaxies within 3,000 km/s, the large-scale pull relative to the CMB), and says that the sizes of Andromeda, the Magellanic Clouds
  and M33 are RC3's instead of that they were not checked.
- **Fixed:** `tools/verify_galaxy_field.py` drew from all the raw CfA rows, also ones the generator drops, and compared each with the
  nearest point of any catalogue. It now draws only galaxies in the field, compares each with its own point, refuses a file that the
  cache does not give, and stops cleanly when NED answers for none. A new run is in SOURCES.md; 8 new offline tests.

### Android 16 and the saved session (review findings N03, N10)

- **Changed:** the app targets Android 16 (API 36) and is built against it, as Google Play has required for new apps and updates since
  31 August 2026. On screens at least 600 dp wide it asked to stay in portrait (`PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY`) until
  the app was made for landscape (see Landscape above). A switch's and a check box's state reach screen readers through Android 16's new call.
- **Fixed:** a change of dark mode, font size, display size or language, or the system ending the app in the background, lost the
  time-lapse, the Space view and its camera, the manual camera and the open card, panel or About page. They are saved with the activity
  and taken up again. The activity no longer keeps size changes to itself, so a split-screen or resized window lays the top bar out again
  for its own width.
- **Fixed:** Back left the app when it started, or was taken up again, with the About page open: the scene behind About is stopped
  from the start then, and only the frame loop registered Back (a slip in the F35 change below).

### Sky at rest, star names, the Space readout and screen readers (review findings F34, N06, N09 and owner's observation O01)

- **Fixed:** the Sky view drew 30 frames a second whenever a light pulse ran, also off the screen, and with the planets' paths on one
  always runs. It now does so only while a pulse may show, and 4 a second otherwise.
- **Changed:** single stars' names are left out from 30,000 light-years outwards (shown fully up to 3,000). Further out they all sit on the
  Sun and only crowded the edge columns at the Galaxy stop.
- **Fixed:** the notes at the bottom of the Space view ran past the right edge of a narrow screen. A note too wide is broken into lines,
  at " · " first.
- **Fixed:** a screen reader had nothing to say for the Sky and Space views. It now hears where the sky looks and what the aim box shows,
  or the Space level and how wide the screen is.

### Arrows as directions from the Galaxy stop outwards (owner's observations O03 and O06)

- **Changed:** from the Galaxy stop outwards the arrows only show directions: every arrow is 56 dp long, the speeds are in the labels,
  and the readout says "Arrows show directions only" instead of T. To scale the Sun's motions were dots next to the Milky Way, and at the
  Virgo and Cosmos stops no arrow was drawn at all, because T stops at a billion years. Between 3,000 and 30,000 light-years the
  lengths go over from to scale to directions, evenly on the log scale. Which arrows are drawn is still decided to scale.

### Short distances and the About page (review findings F29, F35)

- **Fixed:** a distance between 0.01 and 0.05 light-years was written "0.0 light-years" (1,000 AU is 0.0158 light-years). Distances
  stay in AU up to 0.1 light-years (6,324 AU), and light-years under 1 get two decimals.
- **Fixed:** the About page covers the whole screen, but the rotation sensor and the drawing behind it kept running. They now stop
  while it is open, whether it is opened from the logo or from Settings, and start once when it closes, also across a pause.

### What pulls the Local Group (owner's observation O05)

- **Added:** three vectors from the Local Group, Tully et al. 2008's split (ApJ 676, 184, arXiv:0705.4139, Table 3) of the Local
  Sheet's 631 km/s relative to the CMB: 185 km/s towards Virgo, 259 km/s away from the Local Void and a large-scale pull of 455 km/s
  near the Centaurus Cluster, the Great Attractor region. They show why the Local Group's arrow does not point straight at the Great
  Attractor. They are in the vector list, the Sky view and the Space view (fainter than the motions themselves), with info cards.

### Arrows during camera flights (owner's observation O02)

- **Changed:** a flight between zoom stops passes many steps of the arrows' time window T, and the arrows changed length at each. Now T
  follows the zoom during the flight, so every arrow keeps its length on the screen, and the readout of T is hidden. After the flight T
  eases in 300 ms to the step for the new view, or at once with the system's animations off.

### Sgr A*, the lap round the galaxy and About (review findings F26–F28)

- **Fixed:** the galactic centre's marker stood at l = 0°, b = 0°, the origin of the galactic coordinates, while Sgr A*'s card and Aim there
  used the black hole's own position, 0.072° away. The marker, the card, Aim there and the Space view's centre of the galaxy and its flight
  now all use Sgr A*'s position (NED), and the origin stays a definition for the band of the Milky Way.
- **Fixed:** "one lap takes about 230 million years" had no source. The cards now give about 220 million years, computed as a circle of
  R₀ = 8.178 kpc at the local rotation speed of 230 km/s, and say that the Sun's real orbit is not a closed circle.
- **Fixed:** About said that everything after the galactic orbit is measured against the CMB. Andromeda's approach is relative to the Sun
  and the heliosphere nose to the gas between the stars, and it says so now. It also no longer names the HYG database as the stars' source:
  the original source of the positions was not recorded, and HYG was used only to check them afterwards.

### Back, the CMB map and the glows (review findings N02, N08, F33)

- **Fixed:** Back closes the topmost layer first: the About page, then the info card, then the open panel, then the Space view. Only with
  nothing open does it leave the app. On Android 13 and higher this goes through an `OnBackInvokedCallback` that is registered only while
  something is open, so the system's own Back and its animation are kept otherwise.
- **Fixed:** a failure while the CMB map is read no longer ends the app. The map stays off, a message says so once, and it is not read again
  until the app is restarted.
- **Fixed:** the glows of the light pulses, the landmark regions, the black hole and the Moon's halo were drawn with the shared fill paint
  and took over its last alpha (the ground's 140), so a Sun pulse could show at about 55 % of its strength. They have their own paint now,
  whose alpha is never changed.

### Top bar

- **Changed:** the wordmark is design 2B: bolder letters with a white guide star in the A, its rays reaching through the legs and below the
  letters (`assets/brand/cosmic-apex-wordmark.svg`, made into the drawable by `tools/wordmark_to_vector.py`). It is as wide as before and the
  letters and the coordinates under them stay where they were.

### Info card

- **Changed:** the card's buttons are one row on the card's surface instead of two pill buttons: *Aim there* (or *Fly there*) with a turquoise
  sight on the left and *Close* with a thin cross on the right, each half of the row a button with a faint press tone. They stack at full width
  when large text does not fit, and a tall card scrolls above the bottom menu so that both stay in reach. A screen reader hears one button each.
- **Changed:** a tap or drag on the card no longer reaches the map under it.

### Review before release

- **Fixed:** location updates were never stopped, so the phone went on using the radio and kept the activity alive after the app was left.
  They now start in `onResume` and stop in `onPause`.
- **Fixed:** the Great Attractor card gave two different distances (230 and 234 million light-years); both now come from the redshift.
- **Sky view, less work per frame:** the redraw rate follows what changes (full rate while you touch or turn the phone, 30 a second while a
  light pulse runs, 4 a second otherwise); the ground, the guide lines and the compass points are built once; lines that depend on the time
  are converted every two seconds and not every frame; label texts are made four times a second. On a Pixel 8 Pro with nothing moving:
  about 131 → 27 frames drawn per second, about 160 % → 60 % of a CPU core, Java heap 131 → 23 MB.
- **Structure:** `ui/` is split into `sky/`, `space/`, `labels/`, `menu/`, `panels/`, `cmb/` and `common/`. The 1,500-line `SkyView` is a 340-line
  view that draws through layers (`SkyBackdrop`, `SkyDeepSky`, `SkyPlanets`, `SkyLandmarks`, `SkyVectors`, ...). `MainActivity` no longer owns the
  location (`LocationTracker`), the clock (`SimClock`), the saved settings (`Settings`), the About page or the card texts (`Cards`).
- **Removed:** the older label mode (labels next to their markers) and its setting, the debugging intent extras in the release build
  (`DebugIntent`, debug builds only), dead code, four copies of the number formatter, and duplicated physical constants.
- **Privacy:** cloud backup is off (`allowBackup="false"`), so the saved position stays on the phone. `res/xml/data_extraction_rules.xml` (Android 12 and higher) and
  `backup_rules.xml` (older) say the same for the transfer to a new phone; Lint asks for both files, on a clean build.
- **Build:** the CI token is read-only, the actions are pinned to commits, the Gradle distribution has a checksum, CI refuses debugging leftovers, and it runs the catalogue tools' offline tests.
- 539 JVM tests at release (255 before the review), and 67 offline tests of the catalogue tools in `tools/tests`.

### Added

- **Light trails: the new look of the vectors' arrows in the Space view** (style 02 of the design). Each arrow is a thin glowing line in the vector's colour
  with small points of light that run from the origin to a double open arrowhead, its tip exactly at the vector's real end. Short arrows
  get one smaller head (3–32 dp) or only a line (under 3 dp), and points of light only from 26 dp. The points show the direction and not the
  speed: the speed is the number at the tip. An arrow whose end is off the screen is cut at the edge and gets no false head. The geometry and
  the timing are in `ui/space/LightTrail.kt`, ported from the design's reference code with the same cases as its own test (15 new tests); the
  drawing is in `ui/space/LightTrailPainter.kt`. The points move only while an arrow of 26 dp or more is in view and stand still with the system's
  "remove animations". The Sky view is not changed, because its vectors are directions without a start and an end.
- **The screen stays on while the app is in front.** It no longer dims and locks after the phone's screen timeout, which interrupted a
  long look at the sky. It uses the window flag `FLAG_KEEP_SCREEN_ON`, so it ends by itself when you leave the app, and it needs no
  permission. There is no setting for it. A window flag cannot be unit-tested; it was checked on the phone (see README, "Status").
- **New bottom menus** (the design's measurements are in `assets/brand/reference/bottom-menus-layout.svg`): a bar of two equal buttons, *Vectors* and *Settings*, with an icon, a
  label and an arrow each, and a star on a thin glowing line that glides under the open one. Vectors has the unit control and one row
  per vector (colour dot, name, value, a round mark and a thin speed line); Settings has a switch for each choice (object info, the
  Sun's path, the planets' paths, the cosmic microwave background), the link "About & sources" and the version. A folded row
  "How these speeds add up" holds the old explanation of the reference frames word for word. The ten icons are vector drawables made from
  the SVG files with `tools/svg_to_vector.py` (0 differing pixels each). 3 new tests. Seen on the phone (closed, Vectors,
  Settings, the note unfolded); touches are not tested (see README, "Status"). New start-intent extras for screenshots: `--es panel vectors|settings|none` and `--ez explain true`.
- **The planets' paths across the sky today, and a light pulse along each planet's orbit** (Sky view). Each planet gets the kind of path the Sun
  has: its real way across your sky for the local day, in its own colour, fainter and thinner than the Sun's; the selected planet's is as bright
  as the Sun's, with an arrowhead, the hours and the moments it rises and sets. A streak with a glowing ball at its head leaves each planet and
  runs along its dotted orbit in the direction the planet travels, the planets taking turns (never more than two at once). One checkbox in the
  settings panel switches both off (saved). The rise and set times of all seven planets were checked against JPL Horizons (within 2.4
  minutes). The Moon is not included. 13 new tests.
- The Sky view can be opened aimed at a direction from the command line (`--ef az`, `--ef alt`, `--ef fov`), which makes screenshots possible without touching the screen.
- **A zoom row in the Space view** (the design's measurements are in `assets/brand/reference/zoom-row.svg`): seven columns of equal width under the top
  bar (Earth, Planets, Stars, Galaxy, Group, Virgo, Cosmos), each with an icon, a dot on a thin shared line and a label. A whole column is
  one tap target and one accessibility element (name and selected state), and a tap flies to that level exactly as the old chips did. An
  animated star marker sits on the line and follows the camera's own continuous zoom coordinate (`camera.logDist`) through
  `ZoomScale.position`, so it is on a column's centre exactly at its level and moves smoothly between two during a pinch or a flight. The
  row has no animation of its own and the marker never starts a camera motion. The selected icon is turquoise with a faint glow and a
  semi-bold label, and the other labels do not move. The old stop chips are gone from `SpaceView`. The nine new icons are vector drawables
  made by the new `tools/svg_to_vector.py` (it compares every result with the SVG pixel by pixel, and it caught deliberately damaged
  files). Fast time now shows a closed clock instead of the one with the green dot, which belongs to real time.
- **Two bottom panels, and only one at a time**: *Vectors* (the km/s | km/h control and the list of motions) and *Settings* (the
  checkboxes, About and the version). The old "Hide list" button held both the values and the settings. Going to the Sky view puts the open
  panel away and coming back restores it.
- **The top bar has the new icons** (Sky, Space, Sensors, Real time) and the layout of `assets/brand/header.html`: the wordmark with the
  coordinates under it on the left, and on the right three buttons with the icon above its label, no frame. The first button shows the
  view you are in (Sky or Space) and a tap goes to the other. The icons are vector drawables made from the SVG masters, which now live in
  `assets/brand/icons/`; the three shapes that had no counterpart in Android's vector format (an ellipse, a circle and a rounded rectangle)
  are written as arcs and were measured against their definitions (error below 10⁻¹⁴ px). In Space the Sensors button is dimmed instead of
  hidden, so the buttons do not move. Not yet seen in Space or pressed (the phone was in use).
- **The cosmic microwave background as a layer** (Planck 2018 SMICA map, open data): a three-way choice in the settings (Auto, On, Off). By default (Auto) it is off everywhere except far out in the Space view, where it fades in as a backdrop. It is drawn as a mesh behind
  everything, and a note at the bottom of the Space view says what it is. The map is built by `tools/make_cmb_map.py` (with checks: the
  Cold Spot in the right place, no dipole, a HEALPix round trip over all pixels) and is about 1 MB. See README, section 13, and
  docs/SOURCES.md, "The CMB map". The SMICA map is inpainted by Planck's pipeline in the Galactic plane; the app says so.
- **The Sun's path across the sky today** (Sky view): a curve for the whole local day with an arrowhead that points the way the Sun goes,
  and, when the Sun is selected, the hours and the times of sunrise and sunset on the horizon. A checkbox switches it off.
- **The Sun's card says when it rises and sets**, for your place and date (local time), with the length of the day, the highest point
  and the altitude now. Polar night and midnight sun are said in words instead of times. Checked against the U.S. Naval Observatory
  within 2 minutes (`SunTimes`, `SunTimesTest`).
- **The two black holes the Event Horizon Telescope has imaged**, M87* and Sgr A*, are marked (a ring round a dark centre) in the
  Sky view and the Space view, with a card each: size, mass and distance with their papers. They have no vectors. The galactic-centre
  label is now Sgr A* and can be tapped.
- **Planets in the Space view show how fast they go round the Sun** (km/s or km/h, from the same elements, checked against JPL
  Horizons), and a thin arrow with the same scale as the vectors' arrows (speed × T).
- **Android Lint** is part of the build (`./gradlew lintDebug`, also in CI and in `./gradlew check`). Every warning is an error;
  the three decisions that stay are in `app/lint.xml` and in the manifest, each with its reason.
- A monochrome layer for the launcher icon (Android 13+ themed icons).
- **The Space view.** A button in the top bar switches between *Sky* and *Space*. Space zooms out from 0.3 AU to 6 billion light-years
  (drag to turn, pinch to zoom, tap a scale stop to fly there) and draws each vector as an arrow from the body that moves: the Earth,
  the Sun, the Local Group's barycentre or Andromeda. The arrow length is speed × a time window T, which is picked from the zoom and
  written on the screen. You can see the solar system with the real planetary orbits, the 103 stars in 3D, a schematic Milky Way, the
  101 galaxies of the Local Group, 40 bright nearby galaxies, the Virgo Cluster, the Great Attractor, the Shapley Supercluster, the
  quasar 3C 273 and a field of 41,637 real galaxies. Sources and checks are in [docs/SOURCES.md](docs/SOURCES.md), section 4. It has
  not yet been looked at on a phone.
- `tools/make_galaxy_field.py` and `tools/make_space_catalog.py`, which rebuild the galaxy field and the generated catalogue from the
  published tables.
- A start intent for screenshots: `--es mode space --ei stop N`.
- **Milky Way vs CMB**, a vector for our own galaxy, starting at the galactic centre in the Space view (about 557 km/s towards
  (l, b) ≈ (266°, 29°)). It is derived, not measured: the solar system's CMB velocity minus the Sun's velocity round the centre, ±10 km/s.
- **About page** with the sources and what to be careful about (tap the logo, or the button at the bottom of the list).
- A logarithmic **scale axis** at the bottom of the Space view, with a marker for how wide the screen is, and a note on the galaxy field.
- `tools/verify_galaxy_field.py`: a cross-check of the galaxy field against NED. In the run documented in SOURCES.md, 55 of 59 galaxies
  agreed in velocity and 4 did not (7 %).
- Unit tests for the new code (7 for the zoom scale, 6 for the panels and 13 for the planets' paths and pulses are new).

- When a vector is selected, a thin ring locks on and a faint arc runs from "where we come from" to the marker. The arc is a symbol for
  the direction, not a path (the two points are opposite, so it takes the half circle through the part of the sky you are looking at).
- Tap a star, a planet or the Sun to open its info box (distance, mass) without putting it in the crosshair. Tap the box, or the empty sky,
  to close it; a tap on the box also keeps the crosshair from reopening the same object until it has left the crosshair.
- An info box for the object in the crosshair, in both Sensors and Manual mode. It sits above the list, or at the top under the top
  bar when that would cover the crosshair, and a checkbox at the bottom of the vector list switches it off (saved). For the 103 stars it gives the
  distance (Hipparcos parallax, rounded to its error, marked uncertain or "poorly known" where it is) and, for 20 stars, the
  mass in solar masses with the publication and the method; the other stars say "not sourced yet". Planets, the Sun and the
  Moon show their distance now; landmarks show the start of their card.
- The method and every publication for the star distances and masses are in [docs/SOURCES.md](docs/SOURCES.md) (findings 8–10).

### Changed

- **The Sky view costs about half as much processor time.** The ground (181 polygons in one path) and the planets' dotted orbits (dash-effect strokes with
  no clipping to the screen) could not be drawn by the graphics card and were filled on the processor on every frame. The ground is now one rotated
  rectangle along the horizon line (`GroundFill`), and the orbits are dots worked out inside the screen (`DotLine`). On a Pixel 8 Pro, Sky aimed by hand:
  72–115 % of a core before, 48–63 % after (medians 110 and 51 % in one scene, 94 and 51 % in another; old and new build installed alternately); the two hwui
  worker threads went from 17–53 % to 1–7 %. The look is the same, with the orbit dots a little rounder. 12 new tests. All findings,
  the numbers and the method are in [docs/PERFORMANCE.md](docs/PERFORMANCE.md), together with what is still open (Sky is drawn at about 28 frames a second;
  whether turning the phone redraws it fast enough has not been checked on the phone). New: `tools/measure_cpu.sh`.
- **The Space view does much less work, and is capped at 60 frames a second.** The points of light make the view redraw all the time, and the
  whole scene was recomputed on every frame. Now the planets' positions and the vector list are refreshed every 10 s of simulated time, the
  planets' orbits once per simulated day, and the rings, orbits, arrow geometry, readout, scale axis and label pills are cached and played
  back (README, "What is recomputed when"). Lines are cut to the screen by the new `ScreenPolyline`, which allocates nothing and is
  tested against the version it replaced (3 new tests). Everything that moves is held to 60 frames a second
  (`SpaceView.MOVING_FRAME_MS`; the screen runs at 120 Hz), where a turning camera had been drawn at 120. Measured on a Pixel 8 Pro at the
  Earth level: camera still 80 % → 50 % of one CPU core and 4.0 → 1.2 ms of UI thread per frame; camera turning 141 % → 75 %. The
  points of light cost nothing measurable. The earlier note of a "stuck" redraw flag was this: the flag is true exactly while something
  moves, and the uncapped redraw request made it look pinned.
- **The points of light are denser:** one per 16 dp of line, up to ten (the design sheet had one per 29 dp, up to five). `LightTrail.PULSE_SPACING`
  and `PULSE_LIMIT`, pinned by a test.
- **The arrows of the vectors in the Space view are drawn as light trails** (see Added). They are drawn after the orbits and before the discs
  of the Sun and the planets, so the discs are clear where the arrows begin. A stub of 10 dp for a vector that is too short to see is no
  longer dashed; it is still marked "not to scale" in its label. The selected arrow keeps a thin ring at its body and is a little brighter.
- **The Space view asks for frames more often while light moves on an arrow:** every 15 ms (33 ms when the galaxy field or the microwave
  background is drawn), instead of four a second, and only while an arrow of 26 dp or more is in view. The vectors' labels in the Space view
  are pills with names along the edges, like the labels of the planets,
  stars and galaxies.
- **Both bottom panels are closed when the app starts** (the Vectors panel used to be open). Only the bar with the two buttons is there, so
  the first thing on the screen is the sky or space. A touch on a button opens its panel as before.
- **Touch and hold on a vector row opens its details card**; a plain touch now shows or hides the vector (the round mark is part of the
  row). Before, a touch on the row opened the card and only the checkbox chose the vector. The design gives the touch to the choice.
- **The two buttons of the bottom sheet keep their names** ("Vectors", "Settings"). They used to say "Show …" and "Hide …"; the open
  state is now the arrow and the colour, and a screen reader gets "open" or "closed".
- **The planets' paths have a row of their own in Settings** (the design has four rows; this one is added so that the earlier checkbox is not lost).
- **"Hide list" / "Show list" became two panels.** The list held both the values and the settings; the values are now in *Vectors* and
  every checkbox, the About page and the version are in *Settings*. The checkboxes named in the older entries below ("in the list", "at
  the bottom of the list") are in the settings panel now. Only one panel is open at a time.
- The Space view's hint line and the label pills moved up to make room for the zoom row (the pills start right under the top bar).
- `app/lint.xml` ignores the `VectorPath` warning for two icons only (`ic_zoom_galaxy.xml`, `ic_zoom_group.xml`): their spiral arms are
  the designer's single long paths, and splitting them would change the artwork. The reason is written in the file.
- Labels now sit in two columns along the left and right screen edges, never in the middle, with a leader line to each marker. The side
  follows the marker with a 40 dp hysteresis, pills are pushed past markers and edge arrows, and a pill is at most a third of the screen
  wide.

- Vector markers are glowing orbs instead of crosshair rings, so they no longer look like the aim ring and no longer pile up when several
  vectors point the same way. Labels are pills (colour dot, name, speed) with a thin leader line, and the edge arrows are a small orb with
  a chevron.
- *Total: you vs CMB* is off by default (it is still in the list; tick it to show it).

- Switching to Sky hides the list; going back to Space brings it back if the switch was what hid it.
- In the Space view the arrows that are too short to read (not to scale) and the galactic centre's label are only shown where they
  mean something: close to the solar system, or close to the galaxy, or when selected.
- Planet names in the Sky view have a dark outline, so that they stay readable over the dotted orbit lines.
- The launcher icon is in
  `mipmap-anydpi` (minSdk is 26, so `-v26` was redundant); three unused colours were removed. Lint asked for all three.

### Fixed

- **The pills of the vectors and the planets in the Space view showed the speed without its unit** ("1,331,352"); they now say "km/h" or "km/s"
  as chosen.
- **The readout at the bottom of the Space view ended up under the bottom bar** when the app was started straight in Space (the start
  intent). The sky view, which the safe areas were measured from, is hidden in Space and had never been laid out, so its bounds were
  zero. They are now measured from the view that is shown. It showed on the phone as three lines of text behind the bar.
- **Tapping the Sun in the Sky view** selects it for the highlighting in the same way as tapping any other object (the object you tapped
  or the one in the crosshair), as the Sun's path documentation says.
- **Lag at the Galaxy scale and others:** the Space view redrew every frame, all the time. It now redraws only when something changes. Rings
  that never change are computed once, lines are clipped to the screen before they are dashed, and the Milky Way's disc is one polygon with
  a gradient instead of 22 stacked ones (it is now really exponential, as documented; before it fell off linearly).
- **Another angle after a pinch:** the finger that stays down no longer turns the view when the other lifts, and a pinch is not a tap.
- **Labels in the Space view** are edge-docked pills like in the Sky view, not plain text that was hard to read.
- **The CMB layer flickered, the whole picture.** The map was one mesh, and the cell around the point straight behind the camera became a
  quadrilateral whose corners lay all round the far circle (that direction is undefined and swings with the smallest turn of the phone):
  a patch over the whole screen that jumped every frame. The mesh is now 18 × 9 tiles of 20° and a tile that is entirely behind the camera is
  not drawn. A test over 200 random views finds such a cell on the screen in the old mesh in at least 190 of them and in none of the tiles
  that are drawn. Not yet seen on the phone (it was locked).

- Ground, horizon and other lines no longer vanish in parts when you look straight down or zoom far out: segments and polygons
  are clipped against the camera's near plane before they are projected. (An offline simulation of the app's own geometry left
  78 % of the ground undrawn when looking straight down at 140°; it now leaves none.) The ground has a cap round the nadir.
- Labels no longer hop around. Each label keeps its slot until something collides with it and moves back only after the better
  slot has been free for a while; landmark labels are hidden rather than piled up when there is no room.

### The first working version (what the rest is built on)

- Sky view that follows the phone through the rotation vector sensor, corrected to geographic north, and a manual mode (drag
  to pan, pinch to zoom). Switching between the two glides smoothly.
- Vectors with colour-coded markers, speed, edge arrows and info cards: Earth's rotation, Earth around the Sun, the Sun among
  nearby stars, the Sun around the Milky Way, the solar system and the Local Group against the CMB, and the total. Comparison
  vectors: Andromeda approaching and the heliosphere nose.
- 103 bright stars with constellation lines, horizon, compass points, the ecliptic and the galactic plane.
- The schematic Milky Way band with the galactic centre and its distance, and the Andromeda Galaxy at its true angular size
  with a Moon comparison.
- The Moon with its phase, the planets Mercury–Neptune and their real orbits as seen from Earth, and a pulse of light that runs
  along the ecliptic in the direction the Sun moves.
- Voyager 1 and 2 as markers with an info card (speed, distance, light travel time), not as vectors.
- Landmarks with info cards: the Virgo Cluster, the Great Attractor, the Shapley Supercluster, the Magellanic Clouds, M33, the
  Pleiades, the Orion Nebula, Cygnus X-1, 3C 273, Barnard's Star (with a 1,000-year trail), and the galactic and ecliptic poles.
- A time control from real time to one week per second, speeds in km/s or km/h, and location from GPS or network.
- A warning when the magnetometer needs calibrating.
- The version number at the bottom of the list.
- Sources and verification log: [docs/SOURCES.md](docs/SOURCES.md). Every landmark value is traced to a paper, a catalogue or
  a service; no encyclopedia is used as a source, and a test enforces it.
