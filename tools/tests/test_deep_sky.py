"""tools/deep_sky.py, offline: the rule that chooses the naked-eye star clusters, the parsing of Harris and Baumgardt, SIMBAD's answers and
the names. The rows are made up, but for the Harris and Baumgardt lines, which are the real ones of NGC 104 and NGC 288 (mwgc.dat, 2010
edition) and NGC 104 and NGC 5139 (orbits_table.txt, version 4)."""
import math
import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import deep_sky as ds  # noqa: E402

GENITIVES = {"Car": "Carinae", "Vel": "Velorum", "Scl": "Sculptoris", "Ori": "Orionis", "Cen": "Centauri", "Tuc": "Tucanae",
             "Per": "Persei"}

HARRIS = (
    '\n'
    '   ID        Name           RA   (2000)   DEC         L       B     R_Sun  R_gc    X     Y     Z\n'
    '\n'
    ' NGC 104    47 Tuc       00 24 05.67  -72 04 52.6   305.89  -44.89    4.5   7.4   1.9  -2.6  -3.1\n'
    ' NGC 288                 00 52 45.24  -26 34 57.4   152.30  -89.38    8.9  12.0  -0.1   0.0  -8.9\n'
    '\n'
    '   ID       [Fe/H] wt  E(B-V) V_HB (m-M)V V_t   M_V,t   U-B   B-V   V-R   V-I  spt   ellip\n'
    '\n'
    ' NGC 104     -0.72 10   0.04 14.06 13.37  3.95  -9.42   0.37  0.88  0.53  1.14  G4    0.09\n'
    ' NGC 288     -1.32  3   0.03 15.44 14.84  8.09  -6.75   0.08  0.65  0.45  0.94\n'
    '\n'
    '    ID         v_r   +/-    v_LSR    sig_v  +/-    c        r_c   r_h    mu_V   rho_0 lg(tc) lg(th)\n'
    '\n'
    ' NGC 104      -18.0   0.1   -26.7    11.0   0.3   2.07      0.36  3.17   14.38   4.88   7.84  9.55\n'
    ' NGC 288      -45.4   0.2   -51.9     2.9   0.3   0.99      1.35  2.23   20.05   1.78   8.99  9.32\n'
)
BAUMGARDT = (
    '#Cluster             RA        DEC       l       b       Rsun  Delta_R  R_GC   <RV>   ERV    mualpha Del_mu  mu_delta Del_mu corr     X   Delta_X    Y    Delta_Y   Z    Delta_Z    U     Delta_U     V     Delta_V     W    Delta_W  R_Per Delta_R  R_Apo  Delta_R\n'
    '# Name            [degree]  [degree] [degree] [degree]  [kpc]  [kpc]   [kpc] [km/s] [km/s]  [mas/yr][mas/yr][mas/yr] [mas/yr] --    [kpc]  [kpc]   [kpc]  [kpc]   [kpc]   [kpc]  [km/s]   [km/s]   [km/s]   [km/s]   [km/s]   [km/s]  [kpc] [kpc]    [kpc]  [kpc]\n'
    'NGC_104           6.023792 -72.081306 305.895 -44.889    4.52   0.03    7.52  -17.45  0.16    5.253  0.008   -2.557  0.008  -0.03    6.30   0.01   -2.59   0.02   -3.19   0.02    77.52    0.17    170.83    0.17     46.02    0.17    5.47  0.01     7.51   0.00\n'
    'NGC_5139        201.696991 -47.479473 309.102  14.968    5.43   0.05    6.50  232.78  0.21   -3.236  0.011   -6.731  0.011  -0.12    4.87   0.03   -4.07   0.04    1.40   0.01   -95.98    0.25    -21.69    0.24    -86.82    0.27    1.47  0.04     6.95   0.03\n'
)

HARRIS = "".join(HARRIS)
BAUMGARDT = "".join(BAUMGARDT)


def k09(name, v=4.0, ra=10.0, de=20.0, dist=100.0, cocd=1):
    return {"Name": name, "COCD": str(cocd), "Dist": str(dist), "DM(V)": "5.0", "I(M.V)": str(v - 5.0), "_RA.icrs": str(ra), "_DE.icrs": str(de)}


def hr(name, ra=10.0, de=20.0, r50=0.2, dist=100.0, kind="o", cst=20.0, cmd=0.9, names=None, plx=None):
    plx = 1000.0 / dist if plx is None else plx
    return {"Name": name, "AllNames": names if names is not None else name, "Type": kind, "CST": str(cst), "CMDCl50": str(cmd),
            "RA_ICRS": str(ra), "DE_ICRS": str(de), "r50": str(r50), "Plx": str(plx), "e_Plx": "0.02", "dist50": str(dist)}


def star(hip, ra, de, plx=10.0, v=5.0):
    w = ds.vec(ra, de)
    return {"hip": hip, "v": v, "vec": w, "b": ds.galactic_b(w), "plx": plx, "eplx": 0.5}


class ParsingTest(unittest.TestCase):
    def test_harris_reads_its_three_parts_by_their_fixed_columns(self):
        h = ds.harris(HARRIS)
        tuc = h["NGC 104"]
        self.assertEqual(tuc["name"], "47 Tuc")
        self.assertAlmostEqual(tuc["ra"], 15 * (24 / 60 + 5.67 / 3600), places=9)
        self.assertAlmostEqual(tuc["dec"], -(72 + 4 / 60 + 52.6 / 3600), places=9)
        self.assertEqual((tuc["vt"], tuc["rh"]), (3.95, 3.17))
        self.assertEqual((h["NGC 288"]["name"], h["NGC 288"]["vt"], h["NGC 288"]["rh"]), ("", 8.09, 2.23))

    def test_harris_with_another_number_of_parts_is_refused(self):
        with self.assertRaises(ds.DeepSkyError):
            ds.harris(HARRIS.split("[Fe/H]")[0])

    def test_baumgardt_gives_the_distance_and_its_error_and_skips_the_comments(self):
        b = ds.baumgardt(BAUMGARDT)
        self.assertEqual(b, {"NGC 104": (4.52, 0.03), "NGC 5139": (5.43, 0.05)})

    def test_simbad_answers(self):
        rows = ds.simbad_tsv('asked\tmain_id\totype\n"Cl NGC  2632"\t"NGC  2632"\t"OpC"\n')
        self.assertEqual(rows, [{"asked": "Cl NGC  2632", "main_id": "NGC  2632", "otype": "OpC"}])
        with self.assertRaises(ds.DeepSkyError):
            ds.simbad_tsv("<VOTABLE>ERROR</VOTABLE>")


class SimbadTest(unittest.TestCase):
    def test_the_spellings_asked_cover_spaces_cl_and_simbads_prefixes(self):
        v = ds.simbad_variants("NGC 2632")
        self.assertTrue({"NGC 2632", "NGC  2632", "NGC     2632", "Cl NGC 2632"} <= v)
        self.assertIn("VDBH 99", ds.simbad_variants("vdBergh-Hagen 99"))
        a = ds.simbad_variants("ASCC 79")
        self.assertIn("[KPR2005] 79", a)
        self.assertFalse(any(x.startswith("Cl [") for x in a))

    def test_objects_leave_out_stars_and_collect_names_and_messier_numbers(self):
        ids = [{"asked": "Cl NGC  2632", "main_id": "NGC  2632", "otype": "OpC", "ra": "130.1", "dec": "19.7"},
               {"asked": "ASCC 79", "main_id": "ASCC 79", "otype": "*", "ra": "1", "dec": "2"}]
        names = [{"main_id": "NGC  2632", "id": "NAME Praesepe"}, {"main_id": "NGC  2632", "id": "M  44"},
                 {"main_id": "NGC  2632", "id": "NAME Beehive"}]
        o = ds.simbad_objects(ids, names)
        self.assertEqual(list(o), ["NGC 2632"])
        self.assertEqual((o["NGC 2632"]["names"], o["NGC 2632"]["messier"]), (["Beehive", "Praesepe"], [44]))
        with self.assertRaises(ds.DeepSkyError):
            ds.simbad_objects(ids + [{"asked": "NGC 2632", "main_id": "NGC  9999", "otype": "OpC", "ra": "0", "dec": "0"}], names)

    def test_a_messier_number_is_checked_both_ways(self):
        obj = {"NGC 2632": {"main": "NGC 2632", "messier": [44], "names": ["Praesepe"]}, "NGC 1": {"main": "NGC 1", "messier": [99], "names": []},
               "NGC 2168": {"main": "NGC 2168", "messier": [], "names": []}}
        self.assertEqual(ds.catalogue_of("NGC 2632", obj), "M44")
        with self.assertRaises(ds.DeepSkyError):
            ds.catalogue_of("NGC 1", obj)              # SIMBAD has a number the table lacks
        with self.assertRaises(ds.DeepSkyError):
            ds.catalogue_of("NGC 2168", obj)           # the table has M35, SIMBAD none
        with self.assertRaises(ds.DeepSkyError):
            ds.catalogue_of("NGC 3", obj)              # not known

    def test_a_common_name_must_be_simbads(self):
        obj = {"NGC 2632": {"main": "NGC 2632", "messier": [44], "names": ["Praesepe"]}}
        self.assertEqual(ds.title_for("NGC 2632", "M44", obj, GENITIVES), "Praesepe \u00b7 M44")
        self.assertEqual(ds.title_for("NGC 3532", "NGC 3532", obj, GENITIVES), "NGC 3532")
        obj["NGC 2632"]["names"] = ["Beehive"]
        with self.assertRaises(ds.DeepSkyError):
            ds.title_for("NGC 2632", "M44", obj, GENITIVES)

    def test_the_name_table_is_simbads_names_written_out(self):
        for key, (title, simbad) in ds.NAMES.items():
            if key in ds.WRITTEN_BY_HAND:
                continue
            w = ds.written_out(simbad, GENITIVES)
            self.assertEqual(w[:1].upper() + w[1:], title, key)
        self.assertEqual(ds.written_out("tet Car Cluster", GENITIVES), "Theta Carinae Cluster")
        self.assertEqual(ds.written_out("47 Tuc Cluster", GENITIVES), "47 Tucanae Cluster")
        self.assertEqual(ds.written_out("Car Nebula", GENITIVES), "Car Nebula")

    def test_aliases_leave_out_the_titles_parts_and_repeats(self):
        a = ds.aliases_of(["Praesepe", "M44"], ["NGC 2632", "M 44", "Praesepe", "Beehive", "NGC 2632"], GENITIVES)
        self.assertEqual(a, ["NGC 2632", "Beehive"])
        self.assertEqual(ds.ident("vdBergh-Hagen 99"), "vdberghhagen99")


class MatchTest(unittest.TestCase):
    def index(self, rows):
        by_main, by_name = {}, {}
        for r in rows:
            by_main[r["Name"]] = r
            for n in r["AllNames"].split(","):
                by_name.setdefault(n.strip(), []).append(r)
        return by_main, by_name

    def test_the_main_name_first_then_the_nearest_other_name(self):
        main, other = hr("NGC_2632", 10.0, 20.0), hr("Theia_1", 10.0, 20.1, r50=0.3, names="Theia_1,NGC_2632")
        h, flags, why = ds.match(k09("NGC 2632"), *self.index([main, other]))
        self.assertIs(h, main)
        h, _, _ = ds.match(k09("NGC 2632", ra=10.0, de=21.0), *self.index([hr("NGC_2632", 10.0, 22.0), other]))
        self.assertIsNone(h)                           # neither within max(0.5°, 2 r50)
        h, _, _ = ds.match(k09("Blanco 1"), *self.index([hr("Theia_9", names="Theia_9,Blanco_1")]))
        self.assertEqual(h["Name"], "Theia_9")
        h, _, _ = ds.match(k09("vdBergh-Hagen 23"), *self.index([hr("BH_23")]))
        self.assertEqual(h["Name"], "BH_23")

    def test_another_name_at_another_distance_is_another_group_but_the_main_name_is_kept(self):
        h, _, why = ds.match(k09("Collinder 97", dist=100.0), *self.index([hr("Teutsch_137", dist=400.0, names="Teutsch_137,Collinder_97")]))
        self.assertIsNone(h)
        self.assertIn("another group", why)
        h, flags, _ = ds.match(k09("Turner 9", dist=100.0), *self.index([hr("Turner_9", dist=400.0)]))
        self.assertEqual(h["Name"], "Turner_9")
        self.assertTrue(flags and flags[0].startswith("distance"))

    def test_two_clusters_about_as_near_are_refused(self):
        rows = [hr("A_1", 10.0, 20.05, names="A_1,X_9"), hr("B_1", 10.0, 19.945, names="B_1,X_9")]
        with self.assertRaises(ds.DeepSkyError):
            ds.match(k09("X 9"), *self.index(rows))


class RuleTest(unittest.TestCase):
    points = ds.fibonacci(2000)

    def decide(self, k, h, members=None, stars=(), drawn=()):
        return ds.select([k], [h], members or {}, list(stars), set(drawn), self.points)[0]

    def test_the_light_left_after_the_naked_eye_members(self):
        # V 4.0 in all; a 1 sigma member of 5.5 leaves -2.5 log10(10^-1.6 - 10^-2.2) = 4.31; the member below Pkin 0.61 is not one
        o = self.decide(k09("NGC 1"), hr("NGC_1"), {1: [(5.5, 0.9, 0.9, 1), (4.2, 0.3, 0.9, 1)]})
        self.assertAlmostEqual(o["restK"], -2.5 * math.log10(10 ** -1.6 - 10 ** -2.2), places=9)
        self.assertEqual((o["branch"], o["keep"]), ("glow", True))
        o = self.decide(k09("NGC 1"), hr("NGC_1"), {1: [(4.2, 0.9, 0.9, 1), (5.5, 0.9, 0.9, 1)]})
        self.assertEqual(o["restK"], math.inf)          # its light is all in its stars
        self.assertFalse(o["keep"])

    def test_a_group_of_stars_beyond_the_field(self):
        members = {1: [(4.2, 0.9, 0.9, 1), (5.5, 0.9, 0.9, 1)]}
        group = [star(1, 10.0, 20.0), star(2, 10.1, 20.05), star(3, 9.9, 19.95)]
        o = self.decide(k09("NGC 1"), hr("NGC_1"), members, group)
        self.assertEqual(o["group"], 3)
        self.assertEqual(o["field"], ds.FIELD_FLOOR)    # no other stars: the floor
        self.assertAlmostEqual(o["p"], 1 - math.exp(-0.25) * (1 + 0.25 + 0.25 ** 2 / 2), places=12)
        self.assertEqual((o["branch"], o["keep"]), ("group", True))
        o = self.decide(k09("NGC 1"), hr("NGC_1"), members, group, drawn={1})
        self.assertEqual((o["group"], o["keep"]), (2, False))     # a star the app draws is not the cluster's
        far = [dict(s, plx=2.0) for s in group]
        self.assertEqual(self.decide(k09("NGC 1"), hr("NGC_1"), members, far)["group"], 0)

    def test_type_reliability_and_the_hand_decide_after_the_light(self):
        self.assertIn("type m", self.decide(k09("NGC 1"), hr("NGC_1", kind="m"))["why"])
        self.assertIn("not reliable", self.decide(k09("NGC 1"), hr("NGC_1", cst=4.0))["why"])
        self.assertIn("not reliable", self.decide(k09("NGC 1"), hr("NGC_1", cmd=0.4))["why"])
        self.assertTrue(self.decide(k09("NGC 6530"), hr("NGC_6530", cmd=0.43))["keep"])
        self.assertIn("SIMBAD", self.decide(k09("NGC 1746"), hr("NGC_1746"))["why"])
        self.assertIsNone(next((o for o in ds.select([k09("NGC 1", v=6.2)], [hr("NGC_1")], {}, [], set(), self.points)), None))

    def test_the_field_is_the_band_of_the_same_latitude_without_the_disc_round_the_cluster(self):
        # stars spread evenly over the sky: the band's density is the sky's, so a circle of 5 deg holds N (1 - cos 5 deg) / 2 of them. At
        # the galactic pole the disc of 15 deg covers the northern band, and the southern cap is left: 50,000 points measure it to 1 %
        sky = [{"hip": i, "v": 5.0, "vec": w, "b": b, "plx": 10.0, "eplx": 0.5} for i, (w, b) in enumerate(ds.fibonacci(20000))]
        points = ds.fibonacci(50000)
        want = 20000 * (1 - math.cos(math.radians(5.0))) / 2
        for ra, de in ((100.0, 10.0), (266.4, -28.9), (192.9, 27.1)):          # near the galactic plane, the centre and the pole
            self.assertAlmostEqual(ds.field_mean(ra, de, 5.0, 10.0, sky, set(), points), want, delta=0.03 * want)
        c = ds.vec(100.0, 10.0)
        near = [s for s in sky if ds.dot(c, s["vec"]) >= math.cos(math.radians(15.0))]
        self.assertEqual(ds.field_mean(100.0, 10.0, 5.0, 10.0, near, set(), self.points), ds.FIELD_FLOOR)   # within 3 radii: not field
        self.assertEqual(ds.field_mean(100.0, 10.0, 5.0, 3.0, sky, set(), self.points), ds.FIELD_FLOOR)     # another parallax
        self.assertEqual(ds.field_mean(100.0, 10.0, 5.0, 10.0, sky, {s["hip"] for s in sky}, self.points), ds.FIELD_FLOOR)


class ObjectsTest(unittest.TestCase):
    def test_a_nebulas_card_lists_the_reliable_bound_clusters_near_its_centre(self):
        rows = [hr("C_0", 100.0, 0.0, dist=1000.0, cmd=0.4), hr("C_1", 100.5, 0.0, dist=1200.0), hr("C_2", 100.2, 0.0, dist=1300.0),
                hr("C_3", 101.5, 0.0, dist=1000.0), hr("C_4", 100.1, 0.0, dist=1000.0, kind="m"), hr("C_5", 100.3, 0.0, dist=900.0, cst=3)]
        self.assertEqual([r["Name"] for r in ds.card_clusters(rows, "C_0")], ["C_0", "C_1"])

    def test_the_hyades_light_is_their_members_within_10_pc_summed(self):
        per = [{"HIP": "1", "Memb": "1", "Dist": "2.0"}, {"HIP": "2", "Memb": "1", "Dist": "9.9"}, {"HIP": "3", "Memb": "1", "Dist": "12"},
               {"HIP": "4", "Memb": "0", "Dist": "1.0"}]
        v = {1: 3.0, 2: 3.0, 3: 0.0, 4: 0.0}
        self.assertAlmostEqual(ds.hyades_v(per, v), 3.0 - 2.5 * math.log10(2), places=12)
        self.assertEqual(ds.hyades_members(per), [1, 2])
        with self.assertRaises(ds.DeepSkyError):
            ds.hyades_v(per, {1: 3.0})

    def test_the_distance_span_has_gaias_systematic(self):
        lo, hi = ds.distance_span(100.0, 10.0, 0.0)
        self.assertAlmostEqual(lo, 1000.0 / 10.01, places=9)
        self.assertAlmostEqual(hi, 1000.0 / 9.99, places=9)
        lo, hi = ds.distance_span(100.0, 10.0, 0.02)
        s = math.hypot(0.02, 0.010)
        self.assertAlmostEqual(hi - lo, 1000.0 / (10 - s) - 1000.0 / (10 + s), places=9)
        self.assertEqual(ds.distance_span(5000.0, 0.005, 0.02)[1], math.inf)

    def test_the_kotlin_strings_are_escaped(self):
        self.assertEqual(ds.kt('Ptolemy\'s "$1"'), '"Ptolemy\'s \\"\\$1\\""')
        self.assertEqual(ds.kt_list(["a", "b"]), 'listOf("a", "b")')


if __name__ == "__main__":
    unittest.main()
