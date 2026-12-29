"""tools/make_sky_objects.py, offline: the choices it makes from the catalogues and the names it writes. The downloads are not touched."""
import math
import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import make_sky_objects as so  # noqa: E402

GENITIVES = {"Ori": "Orionis", "Tau": "Tauri", "Aur": "Aurigae", "Dor": "Doradus", "Cyg": "Cygni", "Car": "Carinae",
             "Cas": "Cassiopeiae", "TrA": "Trianguli Australis", "Cep": "Cephei"}


def row(ld=None, ud=None, err=0.1, band=8, sinpe=False):
    return {"ld": ld, "ud": ud, "err": err, "band_code": band, "sinpe": sinpe}


class VizierRowsTest(unittest.TestCase):
    def test_reads_the_rows_under_the_dashed_line(self):
        text = "#RESOURCE\n#INFO ok\nHIP\tVmag\n\t\n---\t----\n27989\t 0.45\n32349\t-1.44\n"
        self.assertEqual(so.vizier_rows(text, ["HIP", "Vmag"]), [{"HIP": "27989", "Vmag": "0.45"}, {"HIP": "32349", "Vmag": "-1.44"}])

    def test_an_error_other_columns_or_no_table_is_refused(self):
        with self.assertRaises(so.SourceError):
            so.vizier_rows("#INFO Error: no such table\n", ["HIP"])
        with self.assertRaises(so.SourceError):
            so.vizier_rows("HIP\tV\n\t\n---\t--\n1\t2\n", ["HIP", "Vmag"])
        with self.assertRaises(so.SourceError):
            so.vizier_rows("HIP\n", ["HIP"])
        with self.assertRaises(so.SourceError):
            so.vizier_rows("HIP\tVmag\n\t\n---\t--\n1\n", ["HIP", "Vmag"])

    def test_a_changed_row_count_stops_the_run_unless_accepted(self):
        with self.assertRaises(so.SourceError):
            so.check_count("vi42", [{}] * 10, accept=False)
        so.check_count("vi42", [{}] * so.EXPECTED_ROWS["vi42"], accept=False)


class AstrometryTest(unittest.TestCase):
    def test_proper_motion_moves_a_star_from_1991_25_to_2000(self):
        # 1000 mas/yr north for 8.75 years is 8.75 arcseconds
        ra, dec = so.j2000(10.0, 0.0, 0.0, 1000.0)
        self.assertAlmostEqual(dec * 3600.0, 8.75, places=6)
        self.assertAlmostEqual(ra, 10.0, places=9)

    def test_precession_to_1875_and_back_to_the_constellation(self):
        # A J2000 position near Betelgeuse lies in Orion, in a table whose first row that fits is Orion's.
        bounds = [(5.0, 6.5, -10.0, "Ori"), (0.0, 24.0, -90.0, "Oct")]
        self.assertEqual(so.constellation_at(88.79, 7.41, bounds), "Ori")
        ra, dec = so.precess(88.79, 7.41, so.B1875_JD)
        # 125 years of precession at RA 5.9 h, Dec +7: (3.075 + 1.336 sin(RA) tan(Dec)) s/yr × 125 yr = 406 s of RA, 1.69 degrees
        self.assertAlmostEqual(88.79 - ra, 1.69, delta=0.01)
        with self.assertRaises(so.SourceError):
            so.constellation_at(88.79, 7.41, [(0.0, 1.0, 80.0, "UMi")])

    def test_separation(self):
        self.assertAlmostEqual(so.separation_arcsec(10.0, 20.0, 10.0, 20.0 + 30 / 3600.0), 30.0, places=6)


class ChoiceTest(unittest.TestCase):
    def test_the_parallax_with_the_smaller_error_is_used(self):
        self.assertEqual(so.parallax_choice(6.55, 0.83, 6.55, 0.83), (6.55, 0.83, False))     # a tie: the new reduction
        self.assertEqual(so.parallax_choice(742.12, 1.40, 754.81, 4.11), (742.12, 1.40, True))
        self.assertEqual(so.parallax_choice(1.01, 0.57, 2.31, 0.32), (2.31, 0.32, False))
        self.assertEqual(so.parallax_choice(5.0, 1.0, None, None), (5.0, 1.0, True))
        self.assertIsNone(so.parallax_choice(None, None, None, None))

    def test_the_radius_is_half_the_angle_times_the_distance(self):
        self.assertAlmostEqual(so.RSUN_PER_AU, 215.032, places=3)
        # Betelgeuse: 42.28 mas at 6.55 mas
        self.assertAlmostEqual(so.radius_rsun(42.28, 6.55), 694.0, delta=0.5)
        # the Sun seen from 1 pc (1000 mas) is 2 / 215.032 × 1000 mas across
        self.assertAlmostEqual(so.radius_rsun(2000.0 / so.RSUN_PER_AU, 1000.0), 1.0, places=9)

    def test_a_conversion_factor_in_the_limb_darkened_column_is_not_a_diameter(self):
        self.assertFalse(so.ld_plausible(1.017, 2.285))           # Deneb's row in van Belle et al. 2009
        self.assertFalse(so.ld_plausible(12.21, 19.689))          # Aldebaran's 1991 row
        self.assertTrue(so.ld_plausible(20.58, 19.689))
        self.assertTrue(so.ld_plausible(None, 3.0))
        self.assertTrue(so.ld_plausible(3.0, None))

    def test_the_diameter_used_prefers_limb_darkened_in_h_or_k_then_the_smallest_error(self):
        k = row(ld=42.28, err=0.41, band=8)
        better_but_visible = row(ld=43.0, err=0.10, band=3)
        self.assertIs(so.choose_diameter([better_but_visible, k]), k)
        ud_small = row(ud=40.0, err=0.05, band=3)
        ld_v = row(ld=41.0, err=0.50, band=3)
        self.assertIs(so.choose_diameter([ud_small, ld_v]), ld_v)
        self.assertIs(so.choose_diameter([ud_small]), ud_small)
        # no error, the imprecise-identifier flag, or a band past K (a dust shell in N): not used at all
        self.assertIsNone(so.choose_diameter([row(ld=50.0, err=None), row(ld=50.0, sinpe=True), row(ld=50.0, band=11)]))

    def test_band_text_and_colour(self):
        self.assertEqual(so.band_text(8), "the K band")
        self.assertEqual(so.band_text(1), "the U band")
        self.assertIsNone(so.band_text(None))
        with self.assertRaises(ValueError):
            so.band_text(13)
        self.assertEqual(so.colour_group("M1-2Ia-Iab"), "red")
        self.assertEqual(so.colour_group("C6,3e"), "red")
        self.assertEqual(so.colour_group("G20e"), "yellow")     # Rho Cassiopeiae in the BSC: G2, luminosity class 0
        self.assertEqual(so.colour_group("A2Ia"), "blue-white")
        self.assertEqual(so.colour_group("kA2hA5mA7V"), "blue-white")
        with self.assertRaises(ValueError):
            so.colour_group("")
        with self.assertRaises(ValueError):
            so.colour_group("DA2")


class SpectralTypeTest(unittest.TestCase):
    def test_luminosity_class_0_is_set_apart_and_nothing_else_changes(self):
        self.assertEqual(so.bsc_spectral_type("G20e"), "G2 0e")
        self.assertEqual(so.bsc_spectral_type("G40"), "G4 0")
        for t in ("B0Ia", "A0V", "M1-2Ia-Iab", "B0.5Ia", "K0III", "O9.5II", "C7I", "M8eIII:", "F0Iae+B"):
            self.assertEqual(so.bsc_spectral_type(t), t)
        self.assertIsNone(so.bsc_spectral_type("  "))


class BibcodeTest(unittest.TestCase):
    def test_a_misspelt_bibcode_is_mended_and_an_unknown_one_stops_the_run(self):
        self.assertEqual(so.bibcode("2014A&A...572A..17M"), "2014A&A...572A..17M")
        self.assertEqual(so.bibcode("1997AJ....112.294D "), "1996AJ....112..294D")
        self.assertIsNone(so.bibcode("..................."))
        self.assertIsNone(so.bibcode(""))
        with self.assertRaises(so.SourceError):
            so.bibcode("1999AJ....11.294D")


class NameTest(unittest.TestCase):
    def test_bsc_names_are_written_out(self):
        self.assertEqual(so.bsc_designation("58Alp Ori", GENITIVES), "Alpha Orionis")
        self.assertEqual(so.bsc_designation("35Pi  Aur", GENITIVES), "Pi Aurigae")
        self.assertEqual(so.bsc_designation("119    Tau", GENITIVES), "119 Tauri")
        self.assertEqual(so.bsc_designation("4Omi1Ori", GENITIVES), "Omicron¹ Orionis")
        self.assertIsNone(so.bsc_designation("   ", GENITIVES))
        with self.assertRaises(ValueError):
            so.bsc_designation("12Alp Xyz", GENITIVES)

    def test_gcvs_names_lose_the_padding_of_their_v_number(self):
        self.assertEqual(so.gcvs_designation("R Dor", GENITIVES), "R Doradus")
        self.assertEqual(so.gcvs_designation("UU Aur", GENITIVES), "UU Aurigae")
        self.assertEqual(so.gcvs_designation("l Car", GENITIVES), "l Carinae")
        self.assertEqual(so.gcvs_designation("V0460 Cyg", GENITIVES), "V460 Cygni")
        self.assertEqual(so.gcvs_designation("V0509 Cas", GENITIVES), "V509 Cassiopeiae")
        self.assertEqual(so.gcvs_designation("X TrA", GENITIVES), "X Trianguli Australis")
        self.assertIsNone(so.gcvs_designation("mu. Cep", GENITIVES))   # a Greek letter: the BSC's name is used

    def test_two_iau_names_for_one_hipparcos_star_are_settled_by_the_hr_number(self):
        names = {72105: [("Izar", "HR 5506"), ("Pulcherrima", "HR 5505")], 27989: [("Betelgeuse", "HR 2061")]}
        self.assertEqual(so.iau_name(names, 72105, 5506), "Izar")
        self.assertEqual(so.iau_name(names, 72105, 5505), "Pulcherrima")
        self.assertEqual(so.iau_name(names, 27989, 2061), "Betelgeuse")
        self.assertIsNone(so.iau_name(names, 1, 1))
        with self.assertRaises(so.SourceError):
            so.iau_name(names, 72105, None)

    def test_the_wgsn_table_with_hip_numbers_is_read_and_the_other_skipped(self):
        page = ("<table><tr><th>proper names</th><th>Designation</th><th>HIP</th></tr>"
                "<tr><td>Garnet Star</td><td>mu Cep</td><td>107259</td></tr>"
                "<tr><td>Izar</td><td>HR 5506</td><td>72105</td></tr><tr><td>Pulcherrima</td><td>HR 5505</td><td>72105</td></tr></table>"
                "<table><tr><th>proper names</th><th>Constellation</th></tr><tr><td>Nameless</td><td>Ori</td></tr></table>")
        out = so.wgsn_names(page)
        self.assertEqual(out[107259], [("Garnet Star", "mu Cep")])
        self.assertEqual(len(out[72105]), 2)
        self.assertNotIn("Nameless", str(out))
        with self.assertRaises(so.SourceError):
            so.wgsn_names("<table><tr><td>nothing</td></tr></table>")

    def test_sexagesimal(self):
        self.assertAlmostEqual(so.sexagesimal("05 55 10.30", hours=True), 88.792917, places=5)
        self.assertAlmostEqual(so.sexagesimal("-00 30 00", hours=False), -0.5, places=9)
        self.assertTrue(math.isclose(so.sexagesimal("+07 24 25.4", hours=False), 7.407056, abs_tol=1e-5))


if __name__ == "__main__":
    unittest.main()
