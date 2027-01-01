package com.cosmicapex.ui.panels

import com.cosmicapex.astro.Andromeda
import com.cosmicapex.astro.Cosmology
import com.cosmicapex.astro.Galaxy
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Planets
import com.cosmicapex.astro.Probes
import com.cosmicapex.astro.Star
import com.cosmicapex.astro.Stars

/**
 * The text of the About page: what the app shows, where the numbers come from and what you should know before you trust them.
 * Kept as plain data so that a test can check it against docs/SOURCES.md (every paper named here must be documented there).
 */
object About {
    /** The note under the vectors' list, and the message when the cosmic microwave background is switched on. */
    const val FRAMES_NOTE = "The speeds are measured in different reference frames. The chain that can be added is rotation + Earth's orbit + solar system vs CMB = Total. The motion around the galaxy is already included in the CMB value."
    const val CMB_NOTE = "The cosmic microwave background: Planck 2018 (SMICA). Blue is colder and red is warmer than the average, by up to ±300 µK on 2.7255 K. Our own motion (the dipole) is taken out."

    class Section(val title: String, val paragraphs: List<String>)

    /** The project on GitHub: its source code and its issues. The About page makes it a link. */
    const val REPO_URL = "https://github.com/akerlund/cosmic_apex"

    fun sections(version: String): List<Section> = listOf(
        Section("What this shows", listOf(
            "Cosmic Apex shows in which direction you are moving through space, and how fast, as markers on the night sky (Sky) and as arrows from the bodies that move (Space).",
            "The speeds are measured against different things, so they cannot all be added. Earth's rotation is relative to Earth's centre, its orbit to the Sun, " +
                "the Sun's motion among the nearby stars to their local average, its orbit round the galaxy to the galactic centre, the heliosphere nose to the gas between the stars, " +
                "Andromeda's approach to the Sun, and the rest to the cosmic microwave background (CMB). " +
                "Only rotation + orbit + the solar system's CMB motion add up to the Total.",
            "The Local Sheet's motion relative to the CMB is also shown in three parts (Tully et al. 2008), which add up to it. The fall towards Virgo and the motion away from the Local Void " +
                "are relative to the galaxies within 3,000 km/s of recession; the large-scale pull is the motion relative to the CMB with those two taken out.",
        )),
        Section("Reading the Space view", listOf(
            "Near the solar system and among the stars an arrow is the body's speed times a time window T, which is picked from the zoom and written on the screen. It is a straight line, not an orbit: over a long T the straight arrow overstates where the body goes. " +
                "Arrows that would be too short to see are drawn as a short stub with a break mark across it and marked \"not to scale\". " +
                "From the Galaxy level outwards the arrows only show directions, all of one length; the speeds are in the labels.",
            "The axis at the bottom is logarithmic: every tick is ten times the one before. The marker shows how wide the screen is now. " +
                "Labels sit along the screen's edges, never in the middle: in Settings they can be turned off, or set to the side columns only, the side columns first and then the top and bottom edges, or the edge nearest each marker.",
            "Near a planet its major moons come in: each orbit is a simple model fitted to JPL Horizons for 2000–2050, within 3° of the real place seen from the planet in those years and less and less in step before. " +
                "The Earth level, and Fly there for a planet or a moon, follow the body as the time runs, and the readout says what is followed. A moon that would spin round too fast in a time-lapse shows only its orbit.",
        )),
        Section("Sources", listOf(
            "CMB dipole (369.82 km/s towards l = 264.021°, b = 48.253°): Planck 2018 results I, arXiv:1807.06205. Cosmology for distances from redshift (H0 = 67.66, Ωm = 0.3111): Planck 2018 results VI, arXiv:1807.06209. Redshifts are moved from the Sun's frame to the CMB's as Carr & Davis 2021 show, arXiv:2102.06874.",
            "The Sun among the nearby stars: Schönrich, Binney & Dehnen 2010, arXiv:0912.3693. Rotation speed of the galaxy at the Sun (229–240 km/s): Eilers et al. 2019, arXiv:1810.09466; Reid et al. 2014, arXiv:1401.5377; Bland-Hawthorn & Gerhard 2016, arXiv:1602.07702.",
            "Distance to the galactic centre (8.178 kpc): GRAVITY Collaboration 2019, arXiv:1904.05721. The Local Group's velocity (620 km/s): the Particle Data Group's review of the cosmic microwave background. The Local Sheet's motion in three parts (towards Virgo, away from the Local Void, the large-scale pull): Tully et al. 2008, arXiv:0705.4139.",
            "Andromeda's velocity: van der Marel et al. 2012, arXiv:1205.6864; its position from NASA/IPAC NED. The Sun's motion through the interstellar gas: Bzowski et al. 2015, arXiv:1510.04835, and McComas et al. 2015.",
            "Planets: JPL's approximate positions (Keplerian elements), and their speeds round the Sun checked against JPL Horizons. How fast their equators turn: from their equatorial radius and sidereal rotation period in NASA's planetary fact sheets (NSSDCA). Sunrise and sunset: computed here and checked against the U.S. Naval Observatory. The black holes M87* and Sgr A*: the Event Horizon Telescope Collaboration (arXiv:1906.11238, 1906.11243, 2311.08680). The Moon: Paul Schlyter's series. Voyager 1 and 2: JPL Horizons. Stars: where their positions and magnitudes were first taken from was not recorded; they were checked afterwards against the HYG database (nothing was copied from it). Distances from Hipparcos parallaxes, masses from the papers named in the info box. " +
            "The moons: JPL's planetary satellite mean elements and physical parameters, fitted to JPL Horizons for 2000–2050. Saturn's rings: NASA's Saturnian rings fact sheet (NSSDCA). The masses of the Earth and the Moon, which go round their common centre: JPL's DE440.",
                "The 74 naked-eye giants: positions and magnitudes from Hipparcos (ESA 1997). Sizes: the angular diameters measured directly in JMDC (Duvert 2016) times the distance. " +
                "Spectral types: the Bright Star Catalogue (Hoffleit & Warren 1991). Names: the IAU's Working Group on Star Names, the Bright Star Catalogue and the General Catalogue of Variable Stars; " +
                "constellations by the IAU's boundaries (Roman 1987).",
            "The naked-eye star clusters: brightness from Kharchenko et al. 2009, and whether they are bound, their distances, sizes and ages from Hunt & Reffert 2024 (Gaia DR3), arXiv:2403.05143; " +
                "the Hyades' brightness summed from Perryman et al. 1998's members. Globular clusters: Harris' catalogue (2010 edition), with distances from Baumgardt's database (Baumgardt & Vasiliev 2021, arXiv:2105.09526). " +
                "Their names, and the nebulae's positions: SIMBAD.",
            "Local Group galaxies: McConnachie 2012, arXiv:1204.1562. Nearby galaxies: Karachentsev et al. 2013 (Updated Nearby Galaxy Catalog). The field of 41,637 galaxies: that catalogue, the CfA Redshift Catalog (without the entries it marks as not galaxies) and RC3, through NASA HEASARC. Virgo Cluster distance: Mei et al. 2007, arXiv:astro-ph/0702510.",
            "The cosmic microwave background map: Planck 2018 results IV, arXiv:1807.06208, the SMICA map from the Planck Public Data Release 3, served by NASA/IPAC IRSA, with our own motion (the dipole) taken out. " +
                "Its distance (about 45 billion light-years, comoving) from Planck 2018 results VI, arXiv:1807.06209, Table 2. The temperature 2.72548 K: Fixsen 2009, arXiv:0911.1955. " +
                "The Sun's path across the sky: computed here from the same Sun position as the marker. The Moon's: from its position seen from your place, " +
                "with moonrise and moonset by the upper limb and 34′ of refraction, the U.S. Naval Observatory's rule; in five tested cases they differ from the USNO's by at most 3.1 minutes (from 3.06 early to 0.57 late), mostly because the sky leaves out precession.",
            "The full list, with how every value was checked and what could not be: docs/SOURCES.md in the project.",
        )),
        Section("What you should know", listOf(
            "Pointing: how well the sky matches the real one depends on your phone's compass and sensors. The accuracy has not been measured in a field test yet.",
            "The sky uses J2000 axes with sidereal time of date. Ignoring precession shifts pointing by about 0.35° in 2026. Total uses the Earth–Moon barycentre's orbit around the Sun as an approximation.",
            "The planet model limits the clock to 1 Jan 1800 through 1 Jan 2050 UTC. Planet paths need a full local day inside this interval. Tap Limit to return to now. Voyager markers use interpolated JPL positions from Earth for ${Probes.RANGE}.",
            "\"Milky Way vs CMB\" is derived, not measured: the solar system's CMB velocity minus the Sun's velocity round the galactic centre. It rests on the rotation speed and is uncertain by about 10 km/s. " +
                "The Local Group's barycentre is taken as the midpoint between the Milky Way and Andromeda, which is an assumption.",
            "Schematic in the Space view: the Milky Way's disc and the ring for the Sun's orbit are drawings, not models, and spiral arms are left out because they were not verified. " +
                "The Sun's up and down through the disc is a sine through its height (Bennett & Bovy 2019), its vertical speed and a period of 95 million years (Konietzka et al. 2024), drawn 20 times taller.",
            "The galaxy field is real galaxies, but it is drawn in redshift space: clusters are stretched along the line of sight. The catalogues cover the sky unevenly, so a gap is not a void. " +
                "A spot check of 59 of the galaxies against NED found a median difference below 1 km/s in velocity, but 4 of them differed by more than 500 km/s: the old catalogue has a few percent of bad entries.",
            "Star distances from Hipparcos are uncertain by 10–27 % for 11 stars (among them Deneb, Betelgeuse and Alnilam), Hadar's disagrees with its orbit, and only 20 of the 103 stars have a sourced mass. " +
                "A star's size is only as good as its distance: for 8 of the giants the distance is poorly known, and the size is given as a range.",
            "The CMB map is an all-sky picture of the oldest light there is, from when the universe was about 1,090 times smaller (redshift 1090, Planck 2018 VI), in colours that show only the tiny differences, ±300 µK, around 2.7255 K. " +
                "It is drawn as a backdrop at infinity, so no parallax is shown. Planck's SMICA map is filled in where the Galactic plane and bright point sources spoil it (a pale arc near the galactic centre, a few smooth patches): " +
                "that is made-up detail, kept for presentation, and the pipeline's authors say not to analyse it. The colour palette is our own.",
            "The Great Attractor and the Shapley Supercluster have no single centre: their markers are approximations. " +
                "In Sky, the sizes of Andromeda, the Magellanic Clouds and M33 are the RC3 catalogue's D25 diameters, read at NASA HEASARC. Only Andromeda is drawn with its tilt; the others are circles of their mean diameter.",
        )),
        Section("Contact", listOf(
            "Questions, mistakes and ideas are welcome as issues on GitHub, where the source code is too: $REPO_URL",
        )),
        Section("Version", listOf("Cosmic Apex v$version")),
    )
}
