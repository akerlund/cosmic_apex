package com.cosmicapex.astro

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Distance and mass of the bright stars, shown in the info box when a star is in the crosshair.
 *
 * Distances are from the parallaxes in the Hipparcos Catalogue (ESA 1997, the original reduction), read from the ESA Gaia archive table
 * `public.hipparcos` on 2026-12-20 (HIP number, parallax, error, all in mas). The star's own position was matched to the HIP number to within 0.02°. The newer reduction
 * (van Leeuwen 2007) is more accurate for the brightest stars but was not reachable, and Gaia's own parallaxes are unreliable for stars this bright.
 * Distance is 1000/parallax parsecs, converted with [SpaceUnits.LY_PER_PC].
 *
 * Masses only where a published determination was found and its abstract read (arXiv number given). The method is stated, because a mass from
 * an orbit is solid and one from evolutionary models is an estimate. Every other star has no mass here: the info box says so instead of guessing.
 * See docs/SOURCES.md.
 */
object StarFacts {
    /** Hipparcos parallax of a star, in milliarcseconds, with its standard error. */
    class Parallax(val hip: Int, val mas: Double, val errMas: Double) {
        val distancePc get() = 1000.0 / mas
        val distanceLy get() = distancePc * SpaceUnits.LY_PER_PC
        /** Standard error of the distance in light-years to first order. */
        val errLy get() = distanceLy * errMas / mas
        val relativeError get() = errMas / mas
    }

    /** [value] in solar masses as printed, [method] how it was found, [source] who published it. */
    class Mass(val value: String, val method: String, val source: String)


    fun parallax(star: String): Parallax? = PARALLAX[star]
    fun mass(star: String): Mass? = MASS[star]
    fun note(star: String): String? = NOTES[star]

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
        "Canopus" to Parallax(30438, 10.43, 0.53),
        "Arcturus" to Parallax(69673, 88.85, 0.74),
        "Rigil Kent" to Parallax(71683, 742.12, 1.4),
        "Vega" to Parallax(91262, 128.93, 0.55),
        "Capella" to Parallax(24608, 77.29, 0.89),
        "Rigel" to Parallax(24436, 4.22, 0.81),
        "Procyon" to Parallax(37279, 285.93, 0.88),
        "Achernar" to Parallax(7588, 22.68, 0.57),
        "Betelgeuse" to Parallax(27989, 7.63, 1.64),
        "Hadar" to Parallax(68702, 6.21, 0.56),
        "Altair" to Parallax(97649, 194.44, 0.94),
        "Acrux" to Parallax(60718, 10.17, 0.67),
        "Aldebaran" to Parallax(21421, 50.09, 0.95),
        "Antares" to Parallax(80763, 5.4, 1.68),
        "Spica" to Parallax(65474, 12.44, 0.86),
        "Pollux" to Parallax(37826, 96.74, 0.87),
        "Fomalhaut" to Parallax(113368, 130.08, 0.92),
        "Deneb" to Parallax(102098, 1.01, 0.57),
        "Mimosa" to Parallax(62434, 9.25, 0.61),
        "Regulus" to Parallax(49669, 42.09, 0.79),
        "Adhara" to Parallax(33579, 7.57, 0.57),
        "Castor" to Parallax(36850, 63.27, 1.23),
        "Gacrux" to Parallax(61084, 37.09, 0.67),
        "Shaula" to Parallax(85927, 4.64, 0.9),
        "Bellatrix" to Parallax(25336, 13.42, 0.98),
        "Elnath" to Parallax(25428, 24.89, 0.88),
        "Miaplacidus" to Parallax(45238, 29.34, 0.47),
        "Alnilam" to Parallax(26311, 2.43, 0.91),
        "Alnair" to Parallax(109268, 32.16, 0.82),
        "Alnitak" to Parallax(26727, 3.99, 0.79),
        "Alioth" to Parallax(62956, 40.3, 0.62),
        "Dubhe" to Parallax(54061, 26.38, 0.53),
        "Mirfak" to Parallax(15863, 5.51, 0.66),
        "Regor" to Parallax(39953, 3.88, 0.53),
        "Wezen" to Parallax(34444, 1.82, 0.56),
        "Kaus Australis" to Parallax(90185, 22.55, 1.02),
        "Avior" to Parallax(41037, 5.16, 0.49),
        "Alkaid" to Parallax(67301, 32.39, 0.74),
        "Sargas" to Parallax(86228, 11.99, 0.84),
        "Menkalinan" to Parallax(28360, 39.72, 0.78),
        "Atria" to Parallax(82273, 7.85, 0.63),
        "Peacock" to Parallax(100751, 17.8, 0.7),
        "Delta Vel" to Parallax(42913, 40.9, 0.38),
        "Mirzam" to Parallax(30324, 6.53, 0.66),
        "Polaris" to Parallax(11767, 7.56, 0.48),
        "Alphard" to Parallax(46390, 18.4, 0.78),
        "Hamal" to Parallax(9884, 49.48, 0.99),
        "Diphda" to Parallax(3419, 34.04, 0.82),
        "Nunki" to Parallax(92855, 14.54, 0.88),
        "Mirach" to Parallax(5447, 16.36, 0.76),
        "Alpheratz" to Parallax(677, 33.6, 0.73),
        "Menkent" to Parallax(68933, 53.52, 0.79),
        "Saiph" to Parallax(27366, 4.52, 0.77),
        "Kochab" to Parallax(72607, 25.79, 0.52),
        "Rasalhague" to Parallax(86032, 69.84, 0.88),
        "Algieba" to Parallax(50583, 25.96, 0.83),
        "Algol" to Parallax(14576, 35.14, 0.9),
        "Almach" to Parallax(9640, 9.19, 0.73),
        "Denebola" to Parallax(57632, 90.16, 0.89),
        "Navi" to Parallax(4427, 5.32, 0.56),
        "Alphecca" to Parallax(76267, 43.65, 0.79),
        "Mizar" to Parallax(65378, 41.73, 0.61),
        "Mintaka" to Parallax(25930, 3.56, 0.83),
        "Sadr" to Parallax(100453, 2.14, 0.51),
        "Eltanin" to Parallax(87833, 22.1, 0.46),
        "Schedar" to Parallax(3179, 14.27, 0.57),
        "Naos" to Parallax(39429, 2.33, 0.51),
        "Caph" to Parallax(746, 59.89, 0.56),
        "Dschubba" to Parallax(78401, 8.12, 0.88),
        "Larawag" to Parallax(82396, 49.85, 0.81),
        "Merak" to Parallax(53910, 41.07, 0.6),
        "Enif" to Parallax(107315, 4.85, 0.84),
        "Scheat" to Parallax(113881, 16.37, 0.72),
        "Phecda" to Parallax(58001, 38.99, 0.68),
        "Gienah Cyg" to Parallax(102488, 45.26, 0.53),
        "Markab" to Parallax(113963, 23.36, 0.76),
        "Menkar" to Parallax(14135, 14.82, 0.83),
        "Zosma" to Parallax(54872, 56.52, 0.83),
        "Gienah Crv" to Parallax(59803, 19.78, 0.81),
        "Kraz" to Parallax(61359, 23.34, 0.8),
        "Ruchbah" to Parallax(6686, 32.81, 0.62),
        "Tarazed" to Parallax(97278, 7.08, 0.75),
        "Kornephoros" to Parallax(80816, 22.07, 1.0),
        "Imai" to Parallax(59747, 8.96, 0.6),
        "Zeta Her" to Parallax(81693, 92.63, 0.6),
        "Algenib" to Parallax(1067, 9.79, 0.81),
        "Delta Cyg" to Parallax(97165, 19.07, 0.45),
        "Alcyone" to Parallax(17702, 8.87, 0.99),
        "Algorab" to Parallax(60965, 37.11, 0.69),
        "Ras Elased" to Parallax(47908, 13.01, 0.88),
        "Minkar" to Parallax(59316, 10.75, 0.71),
        "Albireo" to Parallax(95947, 8.46, 0.58),
        "Pi Her" to Parallax(84380, 8.89, 0.52),
        "Megrez" to Parallax(59774, 40.05, 0.6),
        "Chertan" to Parallax(54879, 18.36, 0.77),
        "Segin" to Parallax(8886, 7.38, 0.57),
        "Adhafera" to Parallax(50335, 12.56, 0.78),
        "Eta Her" to Parallax(81833, 29.11, 0.52),
        "Eta Leo" to Parallax(49583, 1.53, 0.77),
        "Alshain" to Parallax(98036, 72.95, 0.83),
        "Mu Leo" to Parallax(48455, 24.52, 0.87),
        "Eps Her" to Parallax(83207, 20.04, 0.65),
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
