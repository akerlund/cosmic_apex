package com.cosmicapex.astro

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Distance and mass of the bright stars, shown in the info box when a star is in the crosshair.
 *
 * Distances are from Hipparcos parallaxes (HIP number, parallax, error, all in mas). Each star has the one of the two reductions with the smaller
 * formal error: the new reduction (van Leeuwen 2007, VizieR I/311, read from the CDS mirror at vizier.cfa.harvard.edu on 2026-12-29) for 90 stars,
 * and the original catalogue (ESA 1997, read from the ESA Gaia archive table `public.hipparcos` on 2026-12-20) for the 13 where the new one is
 * less precise, most of them double stars. The star's own position was matched to the HIP number to within 0.02°. Gaia's own parallaxes are
 * unreliable for stars this bright. Distance is 1000/parallax parsecs, converted with [SpaceUnits.LY_PER_PC].
 *
 * Masses only where a published determination was found and its abstract read (arXiv number given). The method is stated, because a mass from
 * an orbit is solid and one from evolutionary models is an estimate. Every other star has no mass here: the info box says so instead of guessing.
 * Size: the radius is half the measured angular diameter (JMDC, SkyObjectsData.kt) times the distance, with the errors of both. Spectral types
 * are from the Bright Star Catalogue. The giants (V <= 6, at least [GIANT_RSUN] Suns, made by tools/make_sky_objects.py) carry their own
 * parallaxes, chosen by the same rule.
 *
 * See docs/SOURCES.md.
 */
object StarFacts {
    /** Which Hipparcos reduction a parallax is from, as the card names it. */
    enum class Reduction(val citation: String) { VAN_LEEUWEN_2007("van Leeuwen 2007"), ESA_1997("ESA 1997") }

    /** Hipparcos parallax of a star, in milliarcseconds, with its standard error and the reduction it is from. */
    class Parallax(val hip: Int, val mas: Double, val errMas: Double, val reduction: Reduction = Reduction.VAN_LEEUWEN_2007) {
        val distancePc get() = 1000.0 / mas
        val distanceLy get() = distancePc * SpaceUnits.LY_PER_PC
        /** Standard error of the distance in light-years to first order. */
        val errLy get() = distanceLy * errMas / mas
        val relativeError get() = errMas / mas
    }

    /** [value] in solar masses as printed, [method] how it was found, [source] who published it. */
    class Mass(val value: String, val method: String, val source: String)


    fun parallax(star: String): Parallax? = PARALLAX[star] ?: GIANT_PARALLAX[star]
    fun mass(star: String): Mass? = MASS[star]
    fun note(star: String): String? = NOTES[star]

    /** The measured angular diameter used for a star, or null where it has none (or, as for Capella, none that is one star's). */
    fun diameter(star: String): StarDiameter? = parallax(star)?.let { SkyObjectsData.DIAMETERS[it.hip] }

    /** The spectral type as the Bright Star Catalogue gives it, or null. */
    fun spectralType(star: String): String? = parallax(star)?.let { SkyObjectsData.SPECTRAL_TYPES[it.hip] }

    /**
     * A star's radius in solar radii: [rsun], with [relativeError] from the diameter's and the parallax's errors together, and the range
     * that the parallax's error alone allows, [loRsun] to [hiRsun] (infinite when the error is as large as the parallax).
     */
    class Radius(val rsun: Double, val relativeError: Double, val loRsun: Double, val hiRsun: Double, val parallaxRelativeError: Double)

    fun radius(star: String): Radius? {
        val d = diameter(star) ?: return null
        val p = parallax(star) ?: return null
        val k = d.mas / 2 * RSUN_PER_AU
        val hi = if (p.mas > p.errMas) k / (p.mas - p.errMas) else Double.POSITIVE_INFINITY
        return Radius(k / p.mas, hypot(d.errMas / d.mas, p.relativeError), k / (p.mas + p.errMas), hi, p.relativeError)
    }

    /** Whether the star is drawn as a giant: a radius of at least [GIANT_RSUN] Suns (as tools/make_sky_objects.py chose them). */
    fun isGiant(star: String): Boolean = (radius(star)?.rsun ?: 0.0) >= GIANT_RSUN

    /** The colour of a star's class, from its spectral type: O, B and A blue-white; F and G yellow; K, M and the carbon and S stars red. */
    enum class Colour { RED, YELLOW, BLUE_WHITE }

    fun colourOf(spectralType: String): Colour? {
        val t = spectralType.trim().replace(Regex("^(sd|[a-z])+"), "")
        return when (t.firstOrNull()) {
            'O', 'B', 'A' -> Colour.BLUE_WHITE
            'F', 'G' -> Colour.YELLOW
            'K', 'M', 'C', 'N', 'R', 'S' -> Colour.RED
            else -> null
        }
    }

    fun colour(star: String): Colour? = spectralType(star)?.let { colourOf(it) }

    /** Capella's two giants, whose single measured disc is not used (see tools/make_sky_objects.py). */
    private const val CAPELLA_SIZE = "11.87 ± 0.56 and 8.75 ± 0.32 times the Sun's radius: two giants in a 104-day orbit"
    const val CAPELLA_SIZE_SOURCE = "Torres et al. 2009, arXiv:0906.0977"

    /**
     * The card's size: the radius in Suns, to two digits, with its error in percent, and how far it would reach in the Sun's place when
     * that is past Mercury's orbit. With a distance known to worse than 30 % it is given as the range the parallax allows. Null when the
     * star has no measured diameter.
     */
    fun sizeText(star: String): String? {
        if (star == "Capella") return CAPELLA_SIZE
        val r = radius(star) ?: return null
        if (r.parallaxRelativeError > 0.3) {
            val lo = sizeNumber(sig2(r.loRsun))
            val range = if (r.hiRsun.isInfinite()) "at least $lo" else "roughly $lo to ${sizeNumber(sig2(r.hiRsun))}"
            val reach = orbitPassed(r.loRsun)?.let { ". In the Sun's place it would reach at least past $it orbit" } ?: ""
            return "poorly known, as its distance is: $range times the Sun's radius$reach"
        }
        val pct = Math.round(r.relativeError * 100).coerceAtLeast(1)
        val reach = orbitPassed(r.rsun)?.let { ". In the Sun's place it would reach past $it orbit" } ?: ""
        return "${sizeNumber(sig2(r.rsun))} times the Sun's radius (± $pct %)$reach"
    }

    private fun sizeNumber(x: Double) = f(x, if (x < 10) 1 else 0)

    /** The outermost planet's orbit (as "Mars's") that a sphere of [rsun] solar radii round the Sun would reach past, or null. */
    internal fun orbitPassed(rsun: Double): String? {
        val au = rsun / RSUN_PER_AU
        return ORBITS.lastOrNull { it.second < au }?.first
    }

    /** The planets' mean distances from the Sun, the semi-major axes of JPL's elements ([Planets]), in AU. */
    private val ORBITS: List<Pair<String, Double>> by lazy {
        (Planets.all + Planets.earth).sortedBy { it.elements[0] }.map { it.name + "'s" to it.elements[0] }
    }

    /** A giant here: at least this many solar radii (tools/make_sky_objects.py, GIANT_RSUN). */
    const val GIANT_RSUN = 100.0

    /** Solar radii in an AU: the AU (IAU 2012 B2) over the nominal solar radius (IAU 2015 B3), 149,597,870.7 / 695,700 km. */
    const val RSUN_PER_AU = 149597870.7 / 695700.0

    private val GIANT_PARALLAX: Map<String, Parallax> = SkyObjectsData.GIANTS.associate {
        it.name to Parallax(it.hip, it.plxMas, it.errMas, if (it.esa1997) Reduction.ESA_1997 else Reduction.VAN_LEEUWEN_2007)
    }

    /** Where the Hipparcos parallax is known to be off for a particular star. */
    private val NOTES: Map<String, String> = mapOf(
        "Hadar" to "The Hipparcos parallax of this close binary is off. Its orbit gives 102.3 pc, about 334 light-years (Davis et al. 2005, arXiv:astro-ph/0411054).",
    )

    private fun f(x: Double, decimals: Int) = NumberText.format(x, decimals)

    /** Distance as text, rounded to the size of its error. Distances known to worse than 30% are marked as uncertain and given as a range. */
    fun distanceText(p: Parallax): String {
        val d = p.distanceLy
        val e = p.errLy
        if (p.relativeError > 0.3) {
            val lo = 1000.0 / (p.mas + p.errMas) * SpaceUnits.LY_PER_PC
            val hi = if (p.mas > p.errMas) 1000.0 / (p.mas - p.errMas) * SpaceUnits.LY_PER_PC else Double.POSITIVE_INFINITY
            return "poorly known: parallax ${f(p.mas, 2)} ± ${f(p.errMas, 2)} mas, so roughly ${f(sig2(lo), 0)} to ${if (hi.isInfinite()) "far more than that" else f(sig2(hi), 0)} light-years"
        }
        val digits = floor(log10(e)).toInt()
        val value = round(d, -digits)
        val err = round(e, -digits).coerceAtLeast(10.0.pow(digits))
        val dec = (-digits).coerceAtLeast(0)
        val tail = if (p.relativeError > 0.1) " (uncertain)" else ""
        return "${f(value, dec)} ± ${f(err, dec)} light-years$tail"
    }

    /** Rounds [x] to [decimals] decimals; a negative number rounds to tens, hundreds and so on. */
    private fun round(x: Double, decimals: Int): Double { val k = 10.0.pow(decimals); return (x * k).roundToLong() / k }

    /** Two significant digits, for the ends of a range that is only roughly known. */
    private fun sig2(x: Double) = round(x, 1 - floor(log10(x)).toInt())

    private val PARALLAX: Map<String, Parallax> = mapOf(
        "Sirius" to Parallax(32349, 379.21, 1.58),
        "Canopus" to Parallax(30438, 10.43, 0.53, Reduction.ESA_1997),
        "Arcturus" to Parallax(69673, 88.83, 0.54),
        "Rigil Kent" to Parallax(71683, 742.12, 1.4, Reduction.ESA_1997),
        "Vega" to Parallax(91262, 130.23, 0.36),
        "Capella" to Parallax(24608, 76.2, 0.46),
        "Rigel" to Parallax(24436, 3.78, 0.34),
        "Procyon" to Parallax(37279, 285.93, 0.88, Reduction.ESA_1997),
        "Achernar" to Parallax(7588, 23.39, 0.57),
        "Betelgeuse" to Parallax(27989, 6.55, 0.83),
        "Hadar" to Parallax(68702, 8.32, 0.5),
        "Altair" to Parallax(97649, 194.95, 0.57),
        "Acrux" to Parallax(60718, 10.13, 0.5),
        "Aldebaran" to Parallax(21421, 48.94, 0.77),
        "Antares" to Parallax(80763, 5.89, 1.0),
        "Spica" to Parallax(65474, 13.06, 0.7),
        "Pollux" to Parallax(37826, 96.54, 0.27),
        "Fomalhaut" to Parallax(113368, 129.81, 0.47),
        "Deneb" to Parallax(102098, 2.31, 0.32),
        "Mimosa" to Parallax(62434, 9.25, 0.61, Reduction.ESA_1997),
        "Regulus" to Parallax(49669, 41.13, 0.35),
        "Adhara" to Parallax(33579, 8.05, 0.14),
        "Castor" to Parallax(36850, 63.27, 1.23, Reduction.ESA_1997),
        "Gacrux" to Parallax(61084, 36.83, 0.18),
        "Shaula" to Parallax(85927, 5.71, 0.75),
        "Bellatrix" to Parallax(25336, 12.92, 0.52),
        "Elnath" to Parallax(25428, 24.36, 0.34),
        "Miaplacidus" to Parallax(45238, 28.82, 0.11),
        "Alnilam" to Parallax(26311, 1.65, 0.45),
        "Alnair" to Parallax(109268, 32.29, 0.21),
        "Alnitak" to Parallax(26727, 4.43, 0.64),
        "Alioth" to Parallax(62956, 39.51, 0.2),
        "Dubhe" to Parallax(54061, 26.54, 0.48),
        "Mirfak" to Parallax(15863, 6.44, 0.17),
        "Regor" to Parallax(39953, 2.92, 0.3),
        "Wezen" to Parallax(34444, 2.03, 0.38),
        "Kaus Australis" to Parallax(90185, 22.76, 0.24),
        "Avior" to Parallax(41037, 5.39, 0.42),
        "Alkaid" to Parallax(67301, 31.38, 0.24),
        "Sargas" to Parallax(86228, 11.99, 0.84, Reduction.ESA_1997),
        "Menkalinan" to Parallax(28360, 40.21, 0.23),
        "Atria" to Parallax(82273, 8.35, 0.15),
        "Peacock" to Parallax(100751, 18.24, 0.52),
        "Delta Vel" to Parallax(42913, 40.9, 0.38, Reduction.ESA_1997),
        "Mirzam" to Parallax(30324, 6.62, 0.22),
        "Polaris" to Parallax(11767, 7.54, 0.11),
        "Alphard" to Parallax(46390, 18.09, 0.18),
        "Hamal" to Parallax(9884, 49.56, 0.25),
        "Diphda" to Parallax(3419, 33.86, 0.16),
        "Nunki" to Parallax(92855, 14.32, 0.29),
        "Mirach" to Parallax(5447, 16.52, 0.56),
        "Alpheratz" to Parallax(677, 33.62, 0.35),
        "Menkent" to Parallax(68933, 55.45, 0.2),
        "Saiph" to Parallax(27366, 5.04, 0.22),
        "Kochab" to Parallax(72607, 24.91, 0.12),
        "Rasalhague" to Parallax(86032, 69.84, 0.88, Reduction.ESA_1997),
        "Algieba" to Parallax(50583, 25.07, 0.52),
        "Algol" to Parallax(14576, 35.14, 0.9, Reduction.ESA_1997),
        "Almach" to Parallax(9640, 9.19, 0.73, Reduction.ESA_1997),
        "Denebola" to Parallax(57632, 90.91, 0.52),
        "Navi" to Parallax(4427, 5.94, 0.12),
        "Alphecca" to Parallax(76267, 43.46, 0.28),
        "Mizar" to Parallax(65378, 41.73, 0.61, Reduction.ESA_1997),
        "Mintaka" to Parallax(25930, 4.71, 0.58),
        "Sadr" to Parallax(100453, 1.78, 0.27),
        "Eltanin" to Parallax(87833, 21.14, 0.1),
        "Schedar" to Parallax(3179, 14.29, 0.15),
        "Naos" to Parallax(39429, 3.01, 0.1),
        "Caph" to Parallax(746, 59.58, 0.38),
        "Dschubba" to Parallax(78401, 8.12, 0.88, Reduction.ESA_1997),
        "Larawag" to Parallax(82396, 51.19, 0.22),
        "Merak" to Parallax(53910, 40.9, 0.16),
        "Enif" to Parallax(107315, 4.73, 0.17),
        "Scheat" to Parallax(113881, 16.64, 0.15),
        "Phecda" to Parallax(58001, 39.21, 0.4),
        "Gienah Cyg" to Parallax(102488, 44.86, 0.12),
        "Markab" to Parallax(113963, 24.46, 0.19),
        "Menkar" to Parallax(14135, 13.09, 0.44),
        "Zosma" to Parallax(54872, 55.82, 0.25),
        "Gienah Crv" to Parallax(59803, 21.23, 0.2),
        "Kraz" to Parallax(61359, 22.39, 0.18),
        "Ruchbah" to Parallax(6686, 32.81, 0.14),
        "Tarazed" to Parallax(97278, 8.26, 0.17),
        "Kornephoros" to Parallax(80816, 23.44, 0.58),
        "Imai" to Parallax(59747, 9.45, 0.15),
        "Zeta Her" to Parallax(81693, 93.32, 0.47),
        "Algenib" to Parallax(1067, 8.33, 0.53),
        "Delta Cyg" to Parallax(97165, 19.07, 0.45, Reduction.ESA_1997),
        "Alcyone" to Parallax(17702, 8.09, 0.42),
        "Algorab" to Parallax(60965, 37.55, 0.16),
        "Ras Elased" to Parallax(47908, 13.22, 0.15),
        "Minkar" to Parallax(59316, 10.26, 0.16),
        "Albireo" to Parallax(95947, 7.51, 0.33),
        "Pi Her" to Parallax(84380, 8.66, 0.12),
        "Megrez" to Parallax(59774, 40.51, 0.15),
        "Chertan" to Parallax(54879, 19.76, 0.17),
        "Segin" to Parallax(8886, 7.92, 0.43),
        "Adhafera" to Parallax(50335, 11.9, 0.18),
        "Eta Her" to Parallax(81833, 30.02, 0.11),
        "Eta Leo" to Parallax(49583, 2.57, 0.16),
        "Alshain" to Parallax(98036, 73.0, 0.2),
        "Mu Leo" to Parallax(48455, 26.28, 0.16),
        "Eps Her" to Parallax(83207, 21.04, 0.14),
    )

    private val MASS: Map<String, Mass> = mapOf(
        "Sirius" to Mass("2.063 ± 0.023 (Sirius A)", "dynamical, from the orbit with Sirius B", "Bond et al. 2017, arXiv:1703.10625"),
        "Arcturus" to Mass("1.08 ± 0.06", "evolutionary models fitted to spectroscopy", "Ramírez & Allende Prieto 2011, arXiv:1109.4425"),
        "Rigil Kent" to Mass("1.13 (A) + 0.97 (B)", "dynamical, from the orbit", "Pourbaix & Boffin 2016, arXiv:1601.01636"),
        "Vega" to Mass("2.15 +0.10/−0.15", "evolutionary models with rapid rotation, fitted to interferometry", "Monnier et al. 2012, arXiv:1211.6055"),
        "Capella" to Mass("2.466 ± 0.018 + 2.443 ± 0.013 (two giants)", "dynamical, from the orbit; Weber & Strassmeier 2011 (arXiv:1104.0342) get 2.573 + 2.488", "Torres et al. 2009, arXiv:0906.0977"),
        "Procyon" to Mass("1.478 ± 0.012 (Procyon A)", "dynamical, from the orbit with Procyon B", "Bond et al. 2015, arXiv:1510.00485"),
        "Achernar" to Mass("6.0 ± 0.6", "from the orbit with its companion", "Kervella et al. 2022, arXiv:2209.07537"),
        "Betelgeuse" to Mass("16.5–19", "present-day mass from evolution, pulsation and hydrodynamic models", "Joyce et al. 2020, arXiv:2006.09837"),
        "Altair" to Mass("1.86 ± 0.03", "2D rotating models fitted to interferometry and asteroseismology", "Bouchaud et al. 2020, arXiv:1912.03138"),
        "Antares" to Mass("15 ± 5", "from its position in the Hertzsprung–Russell diagram", "Ohnaka et al. 2013, arXiv:1304.4800"),
        "Spica" to Mass("11.43 ± 1.15 + 7.21 ± 0.75", "dynamical, from the orbit of the two stars", "Tkachenko et al. 2016, arXiv:1601.08069"),
        "Pollux" to Mass("1.91 ± 0.09", "from its pulsations (asteroseismology) and angular diameter", "Hatzes et al. 2012, arXiv:1205.5889"),
        "Aldebaran" to Mass("1.16 ± 0.07", "from its pulsations (asteroseismology)", "Farr et al. 2018, arXiv:1802.09812"),
        "Fomalhaut" to Mass("1.92 ± 0.02", "evolutionary tracks fitted to its position in the Hertzsprung–Russell diagram", "Mamajek 2012, arXiv:1206.6353"),
        "Deneb" to Mass("19 ± 3", "from the spectrum (non-LTE analysis)", "Schiller & Przybilla 2008, arXiv:0712.0040"),
        "Polaris" to Mass("3.45 ± 0.75", "dynamical, preliminary", "Evans et al. 2018, arXiv:1807.06115"),
        "Hadar" to Mass("9.1 + 9.1", "from the orbit of the two stars", "Davis et al. 2005, arXiv:astro-ph/0411054"),
        "Menkalinan" to Mass("2.376 ± 0.027 + 2.291 ± 0.027", "eclipsing binary", "Southworth et al. 2007, arXiv:astro-ph/0703634"),
        "Acrux" to Mass("17.2 ± 1.2 + 6.8 ± 0.3 (Acrux A's two stars)", "dynamical, from the orbit", "Waisberg et al. 2026, arXiv:2603.11194"),
        "Alnitak" to Mass("≈ 40 (Alnitak A)", "model-atmosphere fit to the spectrum, no uncertainty given", "Bouret et al. 2008, arXiv:0806.2162"),
    )
}
