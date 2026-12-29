# Cosmic Apex

The white point marks the direction of travel. Four loops surround it at
45°, 135°, 225° and 315°. Their warm trails form an X. In the SVG, editing
the group named `arm` updates all four loops.

| Artwork | Vector |
| --- | --- |
| Full icon (1024 × 1024) | [cosmic-apex-icon.svg](cosmic-apex-icon.svg) |
| Transparent foreground (1024 × 1024) | [cosmic-apex-foreground.svg](cosmic-apex-foreground.svg) |
| Night sky (1024 × 1024) | [cosmic-apex-background.svg](cosmic-apex-background.svg) |
| Wordmark (1321 × 169) | [cosmic-apex-wordmark.svg](cosmic-apex-wordmark.svg) |

There are no PNG copies: render one from the SVG when a store or a page needs it, for example
`rsvg-convert -w 512 -h 512 cosmic-apex-icon.svg -o icon-512.png` (the Play Store wants 512 × 512).

The two layers share the same 1024 × 1024 canvas. Stack them at their original
size with the foreground on top. The entire foreground fits within a radius
of 300 px about (512, 512), inside the central 66% safe zone.

The [Android adaptive icon](../../app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml)
uses the [foreground](../../app/src/main/res/drawable/ic_launcher_foreground.xml)
and [background](../../app/src/main/res/drawable/ic_launcher_background.xml)
vectors. The foreground shares the [orbit](../../app/src/main/res/color/launcher_orbit.xml)
and [trail](../../app/src/main/res/color/launcher_trail.xml) gradients across the
four arms. Android applies the launcher mask.

## Start screen

While the app starts, Android shows the transparent foreground ([ic_launcher_foreground.xml](../../app/src/main/res/drawable/ic_launcher_foreground.xml))
on the night sky #050816, without an icon background, so there is no circle behind it: from Android 12 as the system's splash screen
([values-v31/themes.xml](../../app/src/main/res/values-v31/themes.xml)), and before that as the starting window
([starting_window.xml](../../app/src/main/res/drawable/starting_window.xml)). Android's guide for splash screens gives a 288 × 288 dp
canvas whose artwork keeps within a circle 192 dp across for an icon without a background
(<https://developer.android.com/develop/ui/views/launch/splash-screen>); the foreground's arms reach 300 of its 512 units from the centre,
which is 59 % of the canvas across, within that circle's 67 %. The app's intro then takes up the icon at the same place and size: it
turns a quarter (the four arms are at right angles, so it ends as it began), rises above the wordmark and the line "Where are we heading
now?" in the label colour #C3D2F7, and fades into the sky. Nothing new is drawn for it; it reuses the foreground and the wordmark.

## Top-bar icons and layout

| Icon | SVG | Android |
| --- | --- | --- |
| Sky | [sky.svg](icons/sky.svg) | [ic_sky.xml](../../app/src/main/res/drawable/ic_sky.xml) |
| Space | [space.svg](icons/space.svg) | [ic_space.xml](../../app/src/main/res/drawable/ic_space.xml) |
| Sensors | [sensors.svg](icons/sensors.svg) | [ic_sensors.xml](../../app/src/main/res/drawable/ic_sensors.xml) |
| Real time | [real-time.svg](icons/real-time.svg) | [ic_real_time.xml](../../app/src/main/res/drawable/ic_real_time.xml) |

32 × 32 icons, one stroke colour (#BACEFF, a green point #12EBC8 on the clock). [header.html](header.html) is the reference for the
top bar (open it in a browser): the wordmark and the coordinates on the left, three icon buttons on the right. The app follows its
proportions in `TopBarButton` and `MainActivity.buildTopBar`. The Android vector format has no `<ellipse>`, `<circle>` or `<rect>`, so
those three shapes are written as arcs in the XML; all other paths are copied unchanged. The header file also contains the wordmark
drawn inline as strokes (a 254 × 24 view box); the app keeps using the outlines in [cosmic-apex-wordmark.svg](cosmic-apex-wordmark.svg).

## Zoom-row icons

| Level | SVG | Android |
| --- | --- | --- |
| Earth | [earth.svg](icons/zoom/earth.svg) | [ic_zoom_earth.xml](../../app/src/main/res/drawable/ic_zoom_earth.xml) |
| Planets | [planets.svg](icons/zoom/planets.svg) | [ic_zoom_planets.xml](../../app/src/main/res/drawable/ic_zoom_planets.xml) |
| Stars | [stars.svg](icons/zoom/stars.svg) | [ic_zoom_stars.xml](../../app/src/main/res/drawable/ic_zoom_stars.xml) |
| Galaxy | [galaxy.svg](icons/zoom/galaxy.svg) | [ic_zoom_galaxy.xml](../../app/src/main/res/drawable/ic_zoom_galaxy.xml) |
| Group | [group.svg](icons/zoom/group.svg) | [ic_zoom_group.xml](../../app/src/main/res/drawable/ic_zoom_group.xml) |
| Virgo | [virgo.svg](icons/zoom/virgo.svg) | [ic_zoom_virgo.xml](../../app/src/main/res/drawable/ic_zoom_virgo.xml) |
| Cosmos | [cosmos.svg](icons/zoom/cosmos.svg) | [ic_zoom_cosmos.xml](../../app/src/main/res/drawable/ic_zoom_cosmos.xml) |
| Star marker | [zoom-marker.svg](icons/zoom-marker.svg) | [ic_zoom_marker.xml](../../app/src/main/res/drawable/ic_zoom_marker.xml) |
| Real time, time running fast | [real-time-lapse.svg](icons/real-time-lapse.svg) | [ic_time_lapse.xml](../../app/src/main/res/drawable/ic_time_lapse.xml) |

[reference/](reference/) holds the design's measurements as SVG: the zoom row (`zoom-row.svg`), the bottom menus
(`bottom-menus-layout.svg`) and the info card's row of actions (`card-actions.svg`). They are for looking at and are **not** part of the
app: the build reads nothing in this folder, and the Android drawables are self-contained. `real-time-lapse.svg` is derived from `real-time.svg` (the same clock with the circle closed and no green point): the
design says that any time mode other than real time hides the point and closes the circle.

The Android drawables are made with `python3 tools/svg_to_vector.py <in.svg> <out.xml>`, and `--verify` renders the SVG and the XML
independently and counts the pixels that differ (0 for all nine), and compares their paints shape by shape. The converter accepts only what these icons use and stops at anything
else. Colours: icon `#BACEFF`, label `#C3D2F7`, line `#5887AC`, active icon `#8AFAFF`, selected label `#E0FFFF`; the app sets the icon colours
in code, so the drawables carry the artwork's own colours.

## Bottom-menu icons

| Icon | SVG | Android |
| --- | --- | --- |
| Vectors | [vectors.svg](icons/menu/vectors.svg) | [ic_menu_vectors.xml](../../app/src/main/res/drawable/ic_menu_vectors.xml) |
| Settings | [settings.svg](icons/menu/settings.svg) | [ic_menu_settings.xml](../../app/src/main/res/drawable/ic_menu_settings.xml) |
| Arrow (open and closed) | [chevron-up.svg](icons/menu/chevron-up.svg) | [ic_menu_chevron.xml](../../app/src/main/res/drawable/ic_menu_chevron.xml) |
| Marker star | [star.svg](icons/menu/star.svg) | [ic_menu_star.xml](../../app/src/main/res/drawable/ic_menu_star.xml) |
| Check mark | [check.svg](icons/menu/check.svg) | [ic_menu_check.xml](../../app/src/main/res/drawable/ic_menu_check.xml) |
| Info | [info.svg](icons/menu/info.svg) | [ic_menu_info.xml](../../app/src/main/res/drawable/ic_menu_info.xml) |
| Object info | [object-info.svg](icons/menu/object-info.svg) | [ic_menu_object_info.xml](../../app/src/main/res/drawable/ic_menu_object_info.xml) |
| Sun's path | [sun-path.svg](icons/menu/sun-path.svg) | [ic_menu_sun_path.xml](../../app/src/main/res/drawable/ic_menu_sun_path.xml) |
| Cosmic microwave background | [cmb.svg](icons/menu/cmb.svg) | [ic_menu_cmb.xml](../../app/src/main/res/drawable/ic_menu_cmb.xml) |
| Labels | [labels.svg](icons/menu/labels.svg) | [ic_menu_labels.xml](../../app/src/main/res/drawable/ic_menu_labels.xml) |
| Search | [search.svg](icons/menu/search.svg) | [ic_menu_search.xml](../../app/src/main/res/drawable/ic_menu_search.xml) |
| Terminal (debug build) | [terminal.svg](icons/menu/terminal.svg) | [ic_menu_terminal.xml](../../app/src/main/res/drawable/ic_menu_terminal.xml) |
| How to use | [how-to.svg](icons/menu/how-to.svg) | [ic_menu_how_to.xml](../../app/src/main/res/drawable/ic_menu_how_to.xml) |

[reference/bottom-menus-layout.svg](reference/bottom-menus-layout.svg) holds the measurements of the two menus (a 393-wide screen);
like the other reference files it is for looking at and is not part of the app. All thirteen drawables were checked with
`python3 tools/svg_to_vector.py --verify` (0 differing pixels each). The star on the marker line is drawn at 14 dp, the icons of the bar at
23 dp, the arrow at 15 dp; the colours are in `ui/menu/MenuStyle.kt`.

The wordmark (design 2B, "horizon") has custom letter outlines and a white guide star in the A: a four-pointed core with soft radial
gradients, long rays through both legs of the A, four faint diagonal rays and the longest ray pointing down. The letters take y 18-118 of
the 169 units; the space above is for the apex of the A and the space below for the star's light. In the top bar
(`ui/menu/WordmarkView.kt`) the view takes only the letters' band and lets the light reach past it, so the bar keeps its layout. The
drawable is made with `python3 -I tools/wordmark_to_vector.py cosmic-apex-wordmark.svg ../../app/src/main/res/drawable/wordmark.xml`,
because `svg_to_vector.py` has no gradients; Android draws the gradients, so no PNG fallback is needed.

## Info-card icons

| Icon | SVG | Android |
| --- | --- | --- |
| Aim there (also Fly there) | [aim-there.svg](icons/card/aim-there.svg) | [ic_aim_there.xml](../../app/src/main/res/drawable/ic_aim_there.xml) |
| Close | [close.svg](icons/card/close.svg) | [ic_close.xml](../../app/src/main/res/drawable/ic_close.xml) |

28 × 28 and 22 × 22. The sight is turquoise (#81F8FA) around a white star with a soft halo; it is never tinted as a whole, so the star
keeps its white core. The halo is a radial gradient, so the XML was written by hand (the circles as arcs, the stop opacities in the
colours' alpha). [reference/card-actions.svg](reference/card-actions.svg) is the design's row of actions: normal, Aim there pressed,
Close pressed and a card with Close only. The app follows it in `ui/panels/ActionRow.kt`.

## Pictures of the planets and the deep sky

| Picture | SVG | Android |
| --- | --- | --- |
| Mercury | [mercury.svg](icons/body/mercury.svg) | [ic_body_mercury.xml](../../app/src/main/res/drawable/ic_body_mercury.xml) |
| Venus | [venus.svg](icons/body/venus.svg) | [ic_body_venus.xml](../../app/src/main/res/drawable/ic_body_venus.xml) |
| Earth | [earth.svg](icons/body/earth.svg) | [ic_body_earth.xml](../../app/src/main/res/drawable/ic_body_earth.xml) |
| Mars | [mars.svg](icons/body/mars.svg) | [ic_body_mars.xml](../../app/src/main/res/drawable/ic_body_mars.xml) |
| Jupiter | [jupiter.svg](icons/body/jupiter.svg) | [ic_body_jupiter.xml](../../app/src/main/res/drawable/ic_body_jupiter.xml) |
| Saturn | [saturn.svg](icons/body/saturn.svg) | [ic_body_saturn.xml](../../app/src/main/res/drawable/ic_body_saturn.xml) |
| Uranus | [uranus.svg](icons/body/uranus.svg) | [ic_body_uranus.xml](../../app/src/main/res/drawable/ic_body_uranus.xml) |
| Neptune | [neptune.svg](icons/body/neptune.svg) | [ic_body_neptune.xml](../../app/src/main/res/drawable/ic_body_neptune.xml) |
| Spiral galaxy (M33; Andromeda and Triangulum in Space) | [spiral-galaxy.svg](icons/body/spiral-galaxy.svg) | [ic_body_spiral_galaxy.xml](../../app/src/main/res/drawable/ic_body_spiral_galaxy.xml) |
| Irregular galaxy (the Magellanic Clouds) | [irregular-galaxy.svg](icons/body/irregular-galaxy.svg) | [ic_body_irregular_galaxy.xml](../../app/src/main/res/drawable/ic_body_irregular_galaxy.xml) |
| Nebula (M42) | [nebula.svg](icons/body/nebula.svg) | [ic_body_nebula.xml](../../app/src/main/res/drawable/ic_body_nebula.xml) |
| Star cluster (the Pleiades) | [star-cluster.svg](icons/body/star-cluster.svg) | [ic_body_star_cluster.xml](../../app/src/main/res/drawable/ic_body_star_cluster.xml) |
| Cluster of galaxies (Virgo, Great Attractor, Shapley) | [galaxy-cluster.svg](icons/body/galaxy-cluster.svg) | [ic_body_galaxy_cluster.xml](../../app/src/main/res/drawable/ic_body_galaxy_cluster.xml) |
| Black hole (M87*) | [black-hole.svg](icons/body/black-hole.svg) | [ic_body_black_hole.xml](../../app/src/main/res/drawable/ic_body_black_hole.xml) |
| Quasar (3C 273) | [quasar.svg](icons/body/quasar.svg) | [ic_body_quasar.xml](../../app/src/main/res/drawable/ic_body_quasar.xml) |
| X-ray binary (Cygnus X-1) | [xray-binary.svg](icons/body/xray-binary.svg) | [ic_body_xray_binary.xml](../../app/src/main/res/drawable/ic_body_xray_binary.xml) |

24 × 24 dp on a 48-unit view box, drawn in colour (the app does not tint them) and shown in the Sky and Space views by
`ui/common/BodyIcon.kt` and `BodyIconAtlas.kt`. They are stylised: a planet's disc is lit from the upper left with a translucent night
side, Saturn and Uranus are wider for their rings (the app draws them 1.4 and 1.15 times as wide), and nothing is to scale or turned
the way the body is. The bands of a disc are drawn as the part of the circle between two lines, not clipped, because the converter has
no clip paths, and the soft parts are translucent fills (`fill-opacity`, `stroke-opacity`, which become `fillAlpha` and `strokeAlpha`).
All sixteen were made and checked with `python3 tools/svg_to_vector.py --verify` (0 differing pixels, and the paints agree shape by
shape); the longest path is under Lint's limit of 800 characters.

## Light trails (the vectors' arrows in the Space view)

The design of style 02 came as pictures, which are not kept here: two arrows from the Sun with the speed at the tip, and how short
arrows are simplified (2, 12, 30, 60, 110 and 220 px). The design also came with three white masks for the heads and
the point of light (`double.svg`, `single.svg`, `pulse.svg`); the app does not use them, it draws the same shapes directly
(`ui/space/LightTrailPainter.kt`, with the numbers in `ui/space/LightTrail.kt`), so they are not copied here.
