# Performance: what was measured, what was found, what was changed

Everything the performance work of 21 December 2026 found and did, in one place. The numbers are from a Pixel 8 Pro (120 Hz screen,
Android 17) running the **debug** build, 10 seconds per run, one CPU core = 100 %. How to repeat a measurement is at the end.

## Summary

| View and situation | Before | After | What did it |
|---|---|---|---|
| Space, camera still, Earth level, pulses on | 80 % of a core, 4.0 ms of UI thread per frame | **50 %**, 1.2 ms | the scene is no longer recomputed on every frame (caches, below) |
| Space, camera turning | 141 % at 120 frames a second | **74–78 %** at 60 | a frame cap, and a polyline that allocates nothing |
| Space, nothing moving | 18 % | not measured again | the idle cost of the frame loop; measured before the caches |
| Sky, aimed by hand | **72–115 %** (median 110 in one scene, 94 in another) | **48–63 %** (median 51 in both) | the ground and the dotted orbits no longer drawn on the processor |

In Sky the two hwui worker threads went from 17–53 % (the two together) to 1–7 %, and the RenderThread from 21–37 % to 16–23 %. The Sky frame
rate is unchanged, about 28 frames a second (see "Open" for why that is not 60).

## Method, and what can spoil it

- **Same scene, same time, one change at a time.** Each fix was measured by switching parts of the scene off one at a time (temporary
  switches, removed again), and the final result by installing the old and the new APK alternately (A, B, B, A, A, B) on the same phone.
- **The debug build overstates the UI thread.** A debuggable app runs more of its code in ART's interpreter and through slower JNI bridges:
  a profile of the Sky view's UI thread had 31 % of its samples inside the runtime (interpreter, JNI trampolines) and 36 % in compiled app
  code. A release build is lighter, by an amount that has not been measured. The *differences* below are not affected.
- **The absolute level drifts.** The same old build measured 72 % early in the evening and 108–115 % later, with the same scene. Heat and
  the phone's clock speed are the likely reasons, but that was not proved. Only compare runs made close together, interleaved.
- **A finger spoils a run.** Touching or dragging puts the Sky view in its full-rate mode (about 125 frames a second, 160 % and more). Such
  runs show up as more than 40 frames a second and are discarded. The touch screen's own event device does not show touches that come
  through a screen-mirroring tool, so the frame count is the check to trust, not an event counter.
- **gfxinfo "janky frames" is not usable**: the same scene gave 4.7 % and 36.6 % in two runs.
- Temporary instrumentation (per-part CPU timers with `Debug.threadCpuTimeNanos`, a skip mask, per-second logging) was used and is not in the code. CI refuses
  such leftovers (`CAperf`, `TEMP-PERF-LOG`, `Log.d(` and `println(` in `app/src/main`).

## Findings

### Space view

1. **The whole scene was recomputed on every frame.** An Android view redraws everything when anything in it changes, and the points of light
   on the arrows made it redraw all the time. Each frame solved the planets' Kepler equations, rebuilt the orbits, the vector list, the
   arrows' geometry, the label layout and the text readout. Skipping the rings and orbits alone saved 24 points of CPU.
2. **The points of light cost nothing.** The same cost with the pulses off, and with up to 40 on a line (an earlier guess that the glow
   dominated was wrong).
3. **The "stuck" redraw flag was not stuck.** `EdgePills.animating` is true exactly while something moves. A moving view asked for the next
   frame directly, so it ran at the screen's 120 Hz; with a turning camera that was 120 frames a second and 141 %. In ten hands-off runs
   the flag was never true while nothing moved.
4. **The polyline code allocated thousands of objects a frame** (10.4 MB a second while the camera moved).
5. **The text readout, the scale axis and the label pills** were rebuilt every frame although they only change with the text or the screen size.

### Sky view

1. **It is not the sensors.** Sensors on and sensors off (the view aimed by hand) both gave 25 frames a second and 87–98 %.
2. **The cost is the processor drawing paths for the graphics card.** Two hwui worker threads took 13–18 % each and their samples were almost
   all Skia's scan converter (`aaa_fill_path`, `blitAntiH`, `SkPixmap::erase`, `memset`): paths that the graphics card cannot draw
   directly are filled on the processor into a mask, on every frame, and the mask is as big as the part of the screen the path covers.
3. **The ground** (181 small polygons in one path, over half the screen, translucent) was one such path: switching it off took 11 points.
4. **The planets' dotted orbits** (seven dash-effect strokes, not clipped to the screen, so each had a screen-sized mask) were the other:
   switching them off took 9 points. This is the same mistake that had been found in Space, where a dashed ring is millions of pixels long.
5. **Everything else is small.** Switching off, one at a time, the Milky Way, the guide lines, the Sun's pulse, the constellations, the
   stars, the planets' pulses, their day paths or their dots changed the total by 0 to 2 points.
6. **What remains** (about 51 %): the UI thread at 29 % (`onDraw` takes 4.9 ms a frame: the labels and vectors 2.1, the planets 1.0, the
   ground 0.44, the stars 0.40, the Sun's pulse 0.36, the Milky Way 0.34; the activity's tick 1.4 %; the rest is the runtime and
   inter-process calls) and the RenderThread at 17 %.

## What was changed

### Space view (`ui/space/`, `ui/labels/`)

| Change | Where |
|---|---|
| The planets' positions and the vector list are refreshed every 10 s of simulated time (and when the unit or the place changes), not every frame | `SpaceView.refreshWorld`, `WORLD_REFRESH_MS` |
| The planets' orbits are recomputed once per simulated day, the AU rings once | `SpaceView.refreshOrbits` |
| The rings and orbits are recorded as an `android.graphics.Picture` and played back while the camera, the screen and the orbits are the same | `SpaceView.drawSolarCached` |
| The geometry of each arrow is rebuilt only when the camera, the world data, the visible vectors, the selection or the unit changes; only the light is drawn every frame | `SpaceView.refreshArrows`, `ArrowRec` |
| The readout and the scale axis are recorded as a picture; so are the label pills while none is gliding | `SpaceView.drawHud`, `EdgePills.flush` |
| Whatever moves is held to 60 frames a second (the screen runs at 120 Hz): all redraw requests go through the activity's frame loop | `SpaceView.MOVING_FRAME_MS`, `requestFrame` |
| Lines are cut to the near plane and the screen, and projected, in one pass that allocates nothing | `ScreenPolyline.kt` (tested line for line against the code it replaced) |
| A label that was dropped is reconsidered when its 400 ms delay ends even if nothing moves: the layout reports the earliest such deadline and the view shortens its idle interval to it (once, not by polling); a recorded picture is not replayed past it | `GutterLayout.nextDeadlineMs`, `PillCache`, `SpaceView.onDraw` |
| The galaxy field (a 0.5 MB resource and its buffers) is read on a background thread when the view is attached, and published as one object; there is no retry after a failure | `GalaxyLayer`, `SpaceView.onAttachedToWindow` |
| The CMB map's bitmaps and the galaxy field are kept for the whole process, so turning the phone (which makes a new activity and new views) does not read the two files again. On an emulator they took 129 ms and 17 ms of a background thread at each turn before | `CmbLayer`, `GalaxyLayer.shared`, `OneShotLoad` |
| An arrow's geometry is cut at the camera's near plane in 3D before it is projected, then at the screen; the hit target is the visible shaft | `ArrowGeometry` |

Measurements after the Space view's review fixes (SP01–SP15), 10 s each on the same phone and debug build as above, Space still: Earth level 54 % of a core (63 frames a second, pulses on),
Galaxy level 59 % (54 frames, pulses on), Cosmos level 32 % (4 frames a second: nothing animates, so the 250 ms idle interval holds). The
Earth figure compares with the 50 % above. There is no older APK of this version to run beside the new one (the project had no commits yet), so this
is not an interleaved before-and-after, and the level of the absolute numbers drifts (see the method). Camera flights and the time-lapse were not
measured.

The 60 a second is a constant. It can become a setting later; nothing else depends on it.

### Sky view (`ui/sky/`)

| Change | Where |
|---|---|
| **The ground is one rotated rectangle.** The projection is gnomonic, so the horizon is a straight line on the screen and the ground is a half-plane, known from three numbers (how the camera's right, up and forward axes point up and down). The rectangle is drawn by the graphics card. | `GroundFill.kt`, `SkyBackdrop.drawGround` |
| **The planets' orbits are dots computed by hand**, one every 6.5 dp, only those inside the screen, drawn with one `drawPoints` call. The distance is counted along the whole orbit, so a dot stays on its place on the curve. | `DotLine.kt`, `SkyProjection.dottedPolyline`, `SkyPlanets` |

The dots are round, 2.2 dp across, where the old dashes were 1.5 dp long with round ends (3.1 × 1.6 dp): a very slightly rounder dot. The ground's
edge is drawn with the same anti-aliasing as before. Both were compared on the phone.

Tests: `GroundFillTest` projects 60,000 random screen points for 400 random camera orientations and checks that the rectangle covers exactly
the ones whose direction is below the horizon. `DotLineTest` checks the spacing, the distance round a corner, that a new piece starts at 0,
that cutting to a rectangle gives the same dots as cutting afterwards (300 random curves), a segment two thousand million pixels long, and
points that are not numbers.

### Model updates

A Ctx computes orbital velocity on demand and shares it between the Earth body, orbit arrow and Total.
The two Voyager markers share the Earth position in the same snapshot. Each trajectory interpolates
between two of six in-memory samples. No network or file reads occur in the draw loop.
At the clock limit the app returns to the ordinary redraw schedule. A change of probe coverage bypasses
the panel throttle and the fact cache. Time-zone changes also invalidate an open Sun card at a fixed epoch.
These are code-level observations. The device timings above predate these updates.

## Tried and not kept

- **Pulses at 30 frames a second** instead of 60: 36 % instead of 51 % in Space, but the pulses were not the cost, and the caches did more.
- **A cache of the arrows' glow** (the bodies of the arrows): the arrows cost about 6 points of CPU in all, so a cache saves about 3 and
  brings ordering problems with the light drawn on top.
- **Drawing the label pills straight to the canvas while they glide** instead of recording a picture: 0.08 ms a frame, not worth the code.
- **A profile by simpleperf of the UI thread** was flat (no function over 4 %), which is why the UI thread was measured by parts instead.

## Open

- **Sky is drawn at about 28 frames a second, not 60.** The ambient interval is 33 ms while a light pulse may show on the screen and 250 ms
  otherwise. (It used to be 33 ms whenever a pulse ran, on screen or not, which with the planets' paths on was always; each pulse now reports
  whether a segment's bounding box or its head is on the screen, review finding F34.) By reading the code, a new sensor value does not mark the view active (`MainActivity.onPose` only sets
  `sensorPose`), so turning the phone is drawn at that rate too, although a comment in `MainActivity.tick` says the sky follows the sensors
  every frame. **Not verified on the phone**, because it needs the phone to be turned. A naive fix would keep the view at the screen's full
  rate for as long as the sensor jitters; it should mark the view active only when the pose has changed by more than a small angle.
- **The labels and vectors of Sky cost 2.1 ms of UI thread a frame**, the largest part of `onDraw`. Space got a cache for the same kind of
  work; Sky has not, because its markers move with every turn of the phone.
- **The info box and card rebuild their facts on every frame in a fast time-lapse.** In Sky the pinned and the aimed box (`FactsCache`, `FactsFreshness`) are rebuilt after
  500 ms of real time or 10 s of simulated time, so at 1 min/s about six times a second and from about 10 min/s on once per frame; real time and a stopped clock cost what they did.
  A rebuild of the Sun's facts (a search of the whole day for rise and set) took about 40 µs on a JVM on the development machine, warm, and a planet's 2 µs. **Not timed on the phone.**
  Each freshness check also turns the simulated time into a local date (a few small objects per box and frame). If the Sun's box is both pinned and aimed it is built twice. A cheaper way if it shows: keep the day's rise, set and highest point per local day and place, and compute only the "Now" row each frame.
- **The throttles in `MainActivity.tick` use the uptime clock** (`TickScheduler` and `Throttle`, since the wall clock can be set back). The panel refresh (250 ms) and the Space draw interval are unchanged.
- **A release build has not been measured.** It should be lighter on the UI thread, by an unknown amount.

## How to measure

1. Install the debug build, unlock the phone and leave it alone: a touch spoils the run.
2. `tools/measure_cpu.sh --ef az 120 --ef alt 30 --ef fov 100` (Sky, aimed by hand) or `tools/measure_cpu.sh --es mode space --ei stop 0` (Space).
   It restarts the app, checks that it has the screen, and prints CPU per thread and frames a second. Set `ADB="adb -s <serial>"` if
   several devices are connected. Run it with extras: a start without them, on an install that has not answered How to use, shows its
   offer over the view.
3. To compare two builds, keep both APKs and install them alternately (`adb install -r`), at least three runs each, and compare the pairs.
4. For a profile of the app's own processes: `adb shell run-as com.cosmicapex /system/bin/simpleperf record -p <pid> --duration 8 -f 3000
   -e cpu-clock --call-graph fp -o /data/data/com.cosmicapex/cache/x.data`, then `simpleperf report` the same way (and delete the file).
   Running simpleperf directly from the shell is refused on this phone.
