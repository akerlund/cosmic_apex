"""F36, F20 and N11 for make_galaxy_field.py and make_space_catalog.py, offline: the downloads are replaced by fixtures."""
import contextlib, hashlib, io, json, os, shutil, sys, tarfile, tempfile, unittest
import numpy as np
from unittest import mock

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import atomic, make_galaxy_field as gf, make_space_catalog as sc, tap, verify_galaxy_field as vg
from fixtures import GOLDEN_RAW, NEARGALCAT_FIELDS, NEARGALCAT_ROWS_FIXTURE, TABLE2, votable


def rows_for(counts, zcat_types=None):
    """Raw input with the given row counts; zcat rows get the types in [zcat_types] (cycled), else none."""
    raw = {"neargalcat": [["N%d" % i, 10.0 + i * 1e-3, 5.0, 3.0, 300] for i in range(counts["neargalcat"])],
           "zcat": [["Z%d" % i, 100.0 + i * 1e-3, 20.0, 5000 + i, None] for i in range(counts["zcat"])],
           "rc3": [["R%d" % i, 200.0 + i * 1e-3, -20.0, 6000 + i] for i in range(counts["rc3"])]}
    if zcat_types:
        for i, r in enumerate(raw["zcat"]):
            r[4] = zcat_types[i % len(zcat_types)]
    return raw


class TempDir(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.mkdtemp()
        self.addCleanup(shutil.rmtree, self.dir)

    def path(self, name):
        return os.path.join(self.dir, name)

    def put(self, name, data):
        with open(self.path(name), "wb") as f:
            f.write(data)
        return self.path(name)

    def get(self, name):
        with open(self.path(name), "rb") as f:
            return f.read()


class AtomicWriteTest(TempDir):
    def test_a_failed_write_leaves_the_old_file_and_no_temporary_file(self):
        p = self.put("out.bin", b"last good")
        with mock.patch("os.replace", side_effect=OSError("disk full")), self.assertRaises(OSError):
            atomic.write_atomic(p, b"new")
        self.assertEqual(self.get("out.bin"), b"last good")
        self.assertEqual(os.listdir(self.dir), ["out.bin"])

    def test_a_write_replaces_the_file_with_the_usual_permissions(self):
        p = self.put("out.bin", b"old")
        atomic.write_atomic(p, "new text")
        self.assertEqual(self.get("out.bin"), b"new text")
        umask = os.umask(0); os.umask(umask)
        self.assertEqual(os.stat(p).st_mode & 0o777, 0o666 & ~umask)


class GalaxyInputTest(TempDir):
    def test_the_documented_counts_pass(self):
        gf.check_inputs(rows_for(gf.EXPECTED_ROWS))

    def test_a_changed_count_stops_the_run_unless_accepted(self):
        counts = dict(gf.EXPECTED_ROWS, zcat=gf.EXPECTED_ROWS["zcat"] - 1)
        with self.assertRaisesRegex(gf.SourceError, "zcat has 41599 rows, 41600 expected"):
            gf.check_inputs(rows_for(counts))
        with contextlib.redirect_stdout(io.StringIO()) as out:
            gf.check_inputs(rows_for(counts), accept_changed=True)
        self.assertIn("WARNING, accepted", out.getvalue())

    def test_a_cache_from_before_morph_type_is_refused(self):
        raw = rows_for(gf.EXPECTED_ROWS)
        raw["zcat"] = [r[:4] for r in raw["zcat"]]
        with self.assertRaisesRegex(gf.SourceError, "zcat: row 1 has 4 columns, the query has 5.*--refresh"):
            gf.check_inputs(raw)

    def test_a_missing_table_is_refused(self):
        raw = rows_for(gf.EXPECTED_ROWS); del raw["rc3"]
        with self.assertRaisesRegex(gf.SourceError, "no table rc3"):
            gf.check_inputs(raw)

    def test_a_failed_download_writes_no_cache(self):
        def query(adql, cols):
            if "FROM rc3" in adql:
                raise tap.TapError("QUERY_STATUS OVERFLOW: the result was cut at the service's row limit (MAXREC)")
            return rows_for(gf.EXPECTED_ROWS)["zcat" if "zcat" in adql else "neargalcat"]
        with self.assertRaises(tap.TapError):
            gf.fetch_inputs(self.path("raw.json"), query=query)
        self.assertFalse(os.path.exists(self.path("raw.json")))

    def test_a_failed_refresh_keeps_the_last_good_cache(self):
        good = json.dumps(rows_for(gf.EXPECTED_ROWS)).encode()
        self.put("raw.json", good)
        short = dict(gf.EXPECTED_ROWS, neargalcat=500)
        with self.assertRaisesRegex(gf.SourceError, "neargalcat has 500 rows"):
            gf.fetch_inputs(self.path("raw.json"), refresh=True, query=lambda adql, cols: rows_for(short)[
                "rc3" if "FROM rc3" in adql else "zcat" if "FROM zcat" in adql else "neargalcat"])
        self.assertEqual(self.get("raw.json"), good)

    def test_a_good_download_is_cached_and_read_back(self):
        full = rows_for(gf.EXPECTED_ROWS)
        q = lambda adql, cols: full["rc3" if "FROM rc3" in adql else "zcat" if "FROM zcat" in adql else "neargalcat"]
        self.assertEqual(gf.fetch_inputs(self.path("raw.json"), query=q), full)
        self.assertEqual(gf.fetch_inputs(self.path("raw.json"), query=lambda *a: self.fail("downloaded again")), full)

    def test_main_leaves_the_output_alone_when_the_download_fails(self):
        self.put("galaxy_field.bin", b"last good")
        err = io.StringIO()
        with mock.patch.object(tap, "query", side_effect=tap.TapError("QUERY_STATUS ERROR: the service reported a failure")), \
                contextlib.redirect_stderr(err):
            code = gf.main(["--cache", self.path("raw.json"), "--out", self.path("galaxy_field.bin")])
        self.assertEqual(code, 1)
        self.assertIn("Nothing was written", err.getvalue())
        self.assertEqual(self.get("galaxy_field.bin"), b"last good")
        self.assertFalse(os.path.exists(self.path("raw.json")))

    def test_the_queries_ask_for_the_morphological_type(self):
        q, cols = gf.QUERIES["zcat"]
        self.assertIn("morph_type", q)
        self.assertEqual(cols[4], "morph_type")


class MorphFilterTest(unittest.TestCase):
    # HEASARC zcat documentation, Morph_Type: "filter out objects of morph_type greater than 20"
    def test_types_above_20_are_dropped_and_counted(self):
        rows = [["a", 0, 0, 1000, t] for t in (-9, -5, 0, 10, 11, 15, 16, 20, 24, 25, 26, 27, 30, 31, 32, 33, 40, 40, None)]
        kept, dropped = gf.drop_non_galaxies(rows)
        self.assertEqual([r[4] for r in kept], [-9, -5, 0, 10, 11, 15, 16, 20, None])
        self.assertEqual(dropped, {24: 1, 25: 1, 26: 1, 27: 1, 30: 1, 31: 1, 32: 1, 33: 1, 40: 2})

    def test_an_hii_region_is_not_in_the_field_but_its_neighbour_is(self):
        # the review's example: A0031-5653, RA 8.33129, Dec -56.60758, 7,500 km/s, type 32 (an HII region in another galaxy)
        raw = {"neargalcat": [["far", 300.0, 60.0, 5.0, 400]],
               "zcat": [["A0031-5653", 8.33129168, -56.60758079, 7500, 32], ["G", 8.4, -56.7, 7520, 5]], "rc3": []}
        units, dist, src, stats = gf.build(raw)
        self.assertEqual(stats["zcat"], 1)
        self.assertEqual(stats["zcat_not_galaxies"], {32: 1})
        # the remaining zcat point is the type-5 galaxy, at RA 8.4
        import numpy as np
        i = int(np.nonzero(src == 1)[0][0])
        self.assertAlmostEqual(float(np.degrees(np.arctan2(units[i, 1], units[i, 0]))), 8.4, places=6)

    def test_a_dropped_entry_cannot_hide_an_rc3_galaxy_any_more(self):
        # the filter runs before the 30 arcsec match: an RC3 galaxy at the place of a dropped zcat entry is kept from RC3
        raw = {"neargalcat": [["far", 300.0, 60.0, 5.0, 400]],
               "zcat": [["N7468A", 345.74710231, 16.60277845, 2086, 40]], "rc3": [["NGC 7468", 345.7472, 16.6029, 2080]]}
        _, _, src, stats = gf.build(raw)
        self.assertEqual((stats["zcat"], stats["rc3"]), (0, 1))


class SpaceCatalogTest(TempDir):
    def archive(self, tex=TABLE2, names=("paper.tex",)):
        b = io.BytesIO()
        with tarfile.open(fileobj=b, mode="w:gz") as tf:
            for n in names:
                data = tex.encode("latin-1")
                ti = tarfile.TarInfo(n); ti.size = len(data); tf.addfile(ti, io.BytesIO(data))
        return b.getvalue()

    def test_table2_keeps_the_distance_errors_as_the_table_gives_them(self):
        rows, left_out, unusual = sc.mcconnachie_table2(TABLE2)
        self.assertEqual([r[0] for r in rows], ["Canis Major", "Pisces II", "Andromeda XI", "Leo T"])
        self.assertEqual(rows[0], ("Canis Major", 240.0, -8.0, 7.0, 1.0, 1.0))
        self.assertEqual(rows[1], ("Pisces II", 79.2, -47.1, 182.0, None, None))     # an empty cell: no error, not 0
        self.assertEqual(rows[2], ("Andromeda XI", 121.7, -29.1, 759.0, 70.0, 175.0))  # $^{+70}_{-175}$, as in the paper
        self.assertEqual(rows[3], ("Leo T", 214.9, 43.7, 417.0, 19.0, 19.0))     # the ':' of an uncertain value is dropped, as before
        self.assertEqual([x[1] for x in left_out], ["The Galaxy"])
        self.assertEqual(unusual, ["Pisces II", "Andromeda XI"])

    def test_distance_error_cells(self):
        self.assertEqual(sc.distance_error(" 25 "), (25.0, 25.0))
        self.assertEqual(sc.distance_error("2.5"), (2.5, 2.5))
        self.assertEqual(sc.distance_error("19:"), (19.0, 19.0))
        self.assertEqual(sc.distance_error(""), (None, None))
        self.assertEqual(sc.distance_error("   "), (None, None))
        self.assertEqual(sc.distance_error("$^{+273}_{-89}$"), (273.0, 89.0))
        self.assertEqual(sc.distance_error(" $^{+0.5}_{-0.2}$ "), (0.5, 0.2))
        for cell in ["---", "N/A", "$\\pm 5$", "$^{+70}$", "$_{-175}$", "$^{-70}_{+175}$", "~10", "10-20", "1e2", "0x10", "+5"]:
            with self.subTest(cell=cell), self.assertRaisesRegex(ValueError, "distance error not understood"):
                sc.distance_error(cell)

    def test_an_unknown_error_format_stops_the_run_and_never_becomes_zero(self):
        bad = TABLE2.replace("& 759 & $^{+70}_{-175}$ &", "& 759 & $\\pm 70$ &")
        rows, left_out, _ = sc.mcconnachie_table2(bad)
        self.assertNotIn("Andromeda XI", [r[0] for r in rows])
        self.assertEqual(left_out[1][1:], ("Andromeda XI", "distance error not understood: '$\\\\pm 70$'"))
        with mock.patch.object(sc, "LG_ROWS", 3), self.assertRaisesRegex(sc.SourceError, r"could not be read: line \d+ 'Andromeda XI'"):
            sc.check_table2(rows, left_out)

    def test_an_unreadable_row_is_reported_and_stops_the_run(self):
        bad = TABLE2.replace("Canis Major           & 240.0", "Canis Major           & 24O.0")
        rows, left_out, _ = sc.mcconnachie_table2(bad)
        self.assertEqual(left_out[1][1:], ("Canis Major", "not a number: could not convert string to float: '24O.0'"))
        with mock.patch.object(sc, "LG_ROWS", 3), self.assertRaisesRegex(sc.SourceError, r"could not be read: line \d+ 'Canis Major'"):
            sc.check_table2(rows, left_out)

    def test_the_row_count_is_checked(self):
        rows, left_out, _ = sc.mcconnachie_table2(TABLE2)
        with self.assertRaisesRegex(sc.SourceError, "4 rows read, 101 expected"):
            sc.check_table2(rows, left_out)
        with mock.patch.object(sc, "LG_ROWS", 4):
            sc.check_table2(rows, left_out)

    def test_a_missing_table_is_an_error(self):
        with self.assertRaisesRegex(sc.SourceError, "not in the LaTeX source"):
            sc.mcconnachie_table2(TABLE2.replace("Positions and velocities", "Structural parameters"))

    def test_an_archive_with_another_hash_is_refused_unless_accepted(self):
        data = self.archive()
        class Answer(io.BytesIO):
            def __enter__(self): return self
            def __exit__(self, *a): pass
        with mock.patch("urllib.request.urlopen", return_value=Answer(data)):
            with self.assertRaisesRegex(sc.SourceError, "SHA-256 %s .* expected" % hashlib.sha256(data).hexdigest()):
                sc.fetch_arxiv()
        with mock.patch("urllib.request.urlopen", return_value=Answer(data)), contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(sc.fetch_arxiv(accept_changed=True), data)
        with mock.patch("urllib.request.urlopen", return_value=Answer(data)), mock.patch.object(sc, "ARXIV_SHA256", hashlib.sha256(data).hexdigest()):
            self.assertEqual(sc.fetch_arxiv(), data)

    def test_a_download_cut_short_is_an_error(self):
        import http.client
        with mock.patch("urllib.request.urlopen", side_effect=http.client.IncompleteRead(b"x", 209810)):
            with self.assertRaisesRegex(sc.SourceError, "downloading .* failed"):
                sc.fetch_arxiv()

    def test_a_damaged_or_ambiguous_archive_is_an_error(self):
        with self.assertRaisesRegex(sc.SourceError, "cannot be read"):
            sc.table2_text(self.archive()[:200])
        with self.assertRaisesRegex(sc.SourceError, "2 .tex files"):
            sc.table2_text(self.archive(names=("a.tex", "b.tex")))
        self.assertIn("Positions and velocities", sc.table2_text(self.archive()))

    def test_main_leaves_the_output_alone_on_a_failure(self):
        self.put("SpaceCatalogData.kt", b"last good")
        with mock.patch.object(sc, "fetch_arxiv", side_effect=sc.SourceError("downloading failed: timed out")), \
                contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(sc.main(["--out", self.path("SpaceCatalogData.kt")]), 1)
        self.assertEqual(self.get("SpaceCatalogData.kt"), b"last good")


class GoldenOutputTest(TempDir):
    """Valid input must give the same output as before. ORIGINAL_GALAXY and the NearGalaxy lines below were made by running the ORIGINAL
    tools (as they were before F36 and F37 made them refuse incomplete downloads) on these fixtures, so they do not come from the code under
    test.
    The Local Group lines changed on purpose for F22 (separate upper and lower errors, null for none): they are written here by hand from
    the fixture's Table 2. The galaxy field changed on purpose for F21 (the CMB-frame correction multiplies factors of 1 + z): with the old
    additive formula put back the output is ORIGINAL_GALAXY byte for byte, and the new distances are checked against REFERENCE_MPC, which
    comes from NED and scipy, not from this code. GALAXY pins the whole new output (positions, order, sources) to that checked version."""
    ORIGINAL_GALAXY = "4ba00f59967e7a2ac4ac65a5d630cfb7bf8d429fc2a94790f9e9b09ed7178a08"
    GALAXY = "453655dd0cccaecd852781812b9f2c86acf30eb8e8cf05a555f7f9bd340a35ce"
    # The comoving distance (Mpc) of each fixture galaxy that stays in the field, made without this code (docs/SOURCES.md, "The galaxy field"): the angle to
    # the apex from NED's Velocity Correction Calculator (Planck apex, 22 December 2026: output minus input velocity = 369.82 cos alpha),
    # Carr & Davis eq. 2 with the special-relativistic z_sun, and the distance integral by scipy.integrate.quad. NED's and this code's
    # galactic-to-equatorial conversions differ by up to 2e-6 in cos alpha, which moves a distance by at most 1.1e-5 Mpc; the additive
    # formula would be off by 0.003 Mpc (R2) to 0.2 Mpc (R3).
    REFERENCE_MPC = {"Z2": 105.443547, "Z3": 21.099997, "Z6": 221.973004, "Z7": 130.526092, "R2": 58.710634, "R3": 170.509746, "R4": 364.318291}
    LOCAL_GROUP = [
        '        LgGalaxy("Canis Major", 240.0, -8.0, 7.0, 1.0, 1.0),',
        '        LgGalaxy("Pisces II", 79.2, -47.1, 182.0, null, null),',
        '        LgGalaxy("Andromeda XI", 121.7, -29.1, 759.0, 70.0, 175.0),',
        '        LgGalaxy("Leo T", 214.9, 43.7, 417.0, 19.0, 19.0),',
    ]
    NEARBY = [                                                                  # from the original tool, unchanged
        '        NearGalaxy("Maffei 1", 39.148, 59.655, 3.01, "BS", -20.8, 3.4),',
        '        NearGalaxy("M 81", 148.888, 69.065, 3.63, "TRGB", -21.1, 26.92),',
        '        NearGalaxy("NGC 253", 11.888, -25.288, 3.94, "TRGB", -21.0, 27.5),',
    ]

    def test_the_galaxy_field_is_unchanged_for_valid_input(self):
        units, dist, src, stats = gf.build(GOLDEN_RAW)
        self.assertEqual(hashlib.sha256(gf.encode(units, dist, src)).hexdigest(), self.GALAXY)
        # by hand: NGA (0.8 Mpc) and NGD (no distance) go; Z1 is NGB again, Z4 (300 km/s) and Z5 (45,000 km/s) are outside the window;
        # R1 is Z2 again
        self.assertEqual((stats["neargalcat"], stats["zcat"], stats["rc3"]), (3, 4, 3))

    def test_the_redshift_distances_match_the_independent_reference(self):
        units, dist, src, _ = gf.build(GOLDEN_RAW)
        rows = {r[0]: r for r in GOLDEN_RAW["zcat"] + GOLDEN_RAW["rc3"]}
        for name, expected in self.REFERENCE_MPC.items():
            u = gf.unit(rows[name][1], rows[name][2])
            k = [i for i in range(len(src)) if src[i] in (1, 2) and abs(units[i] @ u - 1) < 1e-12]
            self.assertEqual(len(k), 1, name)
            self.assertAlmostEqual(dist[k[0]], expected, delta=3e-5, msg=name)

    def test_only_the_cmb_correction_changed_the_galaxy_field(self):
        additive = lambda z_helio, cos_alpha: z_helio + gf.CMB_V * cos_alpha / gf.C_KMS
        with mock.patch.object(gf, "cmb_frame_z", additive):
            units, dist, src, _ = gf.build(GOLDEN_RAW)
        self.assertEqual(hashlib.sha256(gf.encode(units, dist, src)).hexdigest(), self.ORIGINAL_GALAXY)

    def test_main_writes_the_same_galaxy_field(self):
        self.put("raw.json", json.dumps(GOLDEN_RAW).encode())
        counts = {k: len(v) for k, v in GOLDEN_RAW.items()}
        with mock.patch.object(gf, "EXPECTED_ROWS", counts), contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(gf.main(["--cache", self.path("raw.json"), "--out", self.path("g.bin")]), 0)
        self.assertEqual(hashlib.sha256(self.get("g.bin")).hexdigest(), self.GALAXY)

    def test_the_space_catalogue_for_valid_input(self):
        b = io.BytesIO()
        with tarfile.open(fileobj=b, mode="w:gz") as tf:
            data = TABLE2.encode("latin-1"); ti = tarfile.TarInfo("paper.tex"); ti.size = len(data); tf.addfile(ti, io.BytesIO(data))
        archive = b.getvalue()
        class Answer(io.BytesIO):
            def __enter__(self): return self
            def __exit__(self, *a): pass
        def urlopen(req, timeout=None):
            return Answer(archive) if isinstance(req, str) else Answer(votable(NEARGALCAT_FIELDS, NEARGALCAT_ROWS_FIXTURE))
        with mock.patch("urllib.request.urlopen", side_effect=urlopen), mock.patch.object(sc, "ARXIV_SHA256", hashlib.sha256(archive).hexdigest()), \
                mock.patch.object(sc, "LG_ROWS", 4), mock.patch.object(sc, "NEARGALCAT_ROWS", len(NEARGALCAT_ROWS_FIXTURE)), \
                contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(sc.main(["--out", self.path("s.kt")]), 0)
        lines = self.get("s.kt").decode().split("\n")
        self.assertEqual([l for l in lines if l.lstrip().startswith("LgGalaxy(")], self.LOCAL_GROUP)
        self.assertEqual([l for l in lines if l.lstrip().startswith("NearGalaxy(")], self.NEARBY)
        self.assertIn("class LgGalaxy(val name: String, val lDeg: Double, val bDeg: Double, val distanceKpc: Double, "
                      "val errPlusKpc: Double?, val errMinusKpc: Double?)", lines)


class CmbFrameTest(unittest.TestCase):
    """F21: the move from heliocentric redshifts to the CMB frame, against NED and Carr & Davis 2021 (arXiv:2102.06874)."""
    # NED Velocity Correction Calculator, 22 December 2026, heliocentric to "3K" with the apex vector given as Planck's (galactic 264.021,
    # 48.253, 369.82 km/s): (RA, Dec, input velocity, output velocity) in degrees and km/s. NED adds 369.82 cos alpha, so the output minus
    # the input gives NED's own angle to the apex.
    NED = {"norma": (243.60320, -60.86691, 4871.027858, 4954.344974), "shapley": (201.98958, -31.5025, 14500.001858, 14782.710389),
           "3c273": (187.27792, 2.05239, 47468.838007, 47813.414316), "Z7": (60.0, -10.0, 9000.0, 8896.393837),
           "R2": (10.0, -80.0, 4000.0, 3984.952008), "R3": (330.0, 20.0, 12000.0, 11656.515786)}
    # z_CMB for the three structures from the independent reference (NED's angle, Carr & Davis eq. 2): docs/SOURCES.md, "The galaxy field"
    Z_CMB = {"norma": 0.0165304708, "shapley": 0.0493558913, "3c273": 0.1596711410}

    def cos_alpha(self, ra, dec):
        return float(gf.unit(ra, dec) @ gf.galactic_to_equatorial(gf.CMB_L, gf.CMB_B))

    def test_the_angle_to_the_apex_is_the_one_ned_uses(self):
        for name, (ra, dec, v_in, v_out) in self.NED.items():
            self.assertAlmostEqual(self.cos_alpha(ra, dec), (v_out - v_in) / 369.82, delta=3e-6, msg=name)

    def test_the_structures_get_the_reference_redshift_and_not_the_additive_one(self):
        for name, z in self.Z_CMB.items():
            ra, dec, v_in, v_out = self.NED[name]
            got = gf.cmb_frame_z(v_in / gf.C_KMS, self.cos_alpha(ra, dec))
            self.assertAlmostEqual(got, z, delta=1e-8, msg=name)
            # Carr & Davis: the additive form (NED's output) differs by z_CMB * z_sun, 4.6e-6 for Norma and 1.8e-4 for 3C 273
            self.assertGreater(abs(got - v_out / gf.C_KMS), 4e-6, name)

    def test_the_sun_alone_gives_the_papers_redshift_at_the_apex(self):
        # Carr & Davis section 2: our motion gives |z_sun| = 0.0012336 at the apex (to first order, 369.82 / c). A source at rest in the
        # CMB frame towards the apex is blueshifted for us, so its CMB-frame redshift is positive; the second-order term is 7.6e-7.
        self.assertAlmostEqual(gf.cmb_frame_z(0.0, 1.0), 0.0012336, delta=1e-6)
        self.assertAlmostEqual(gf.cmb_frame_z(0.0, -1.0), -0.0012336, delta=1e-6)
        self.assertAlmostEqual(gf.cmb_frame_z(0.05, 0.0), 0.05, delta=1e-15)      # at right angles to the apex nothing changes


class CacheTest(TempDir):
    def test_a_damaged_cache_is_an_error_with_advice(self):
        self.put("raw.json", b'{"zcat": [[1, 2')
        with self.assertRaisesRegex(gf.SourceError, "cannot be read.*--refresh"):
            gf.fetch_inputs(self.path("raw.json"))


if __name__ == "__main__":
    unittest.main()


class VerifierTest(TempDir):
    """tools/verify_galaxy_field.py samples only zcat galaxies that are in the field and compares each with its own point (review: it sampled raw
    rows, also the ones the generator drops, and took the nearest point of any catalogue)."""

    @staticmethod
    def named(raw):
        """GOLDEN_RAW with NED-style zcat names (renaming changes nothing in the field)."""
        raw = json.loads(json.dumps(raw))
        for i, r in enumerate(raw["zcat"]):
            r[0] = "N%d" % (1001 + i)
        return raw

    def test_the_kept_zcat_rows_are_the_files_zcat_points_in_order(self):
        units, _, src, stats = gf.build(GOLDEN_RAW)
        # by hand, as in GoldenOutputTest: Z1 is NGB again, Z4 and Z5 are outside the velocity window
        self.assertEqual([r[0] for r in stats["zcat_rows"]], ["Z2", "Z3", "Z6", "Z7"])
        for i, r in enumerate(stats["zcat_rows"]):
            k = stats["neargalcat"] + i
            self.assertEqual(src[k], 1)
            self.assertAlmostEqual(float(units[k] @ gf.unit(r[1], r[2])), 1.0, places=12)

    def test_the_sample_is_taken_only_from_galaxies_in_the_field(self):
        raw = {"neargalcat": [["NGB", 150.0, 69.0, 3.6, 40]],
               "zcat": [["I3589", 150.0002, 69.0001, 2000, 3],     # the same galaxy as NGB: not in the field
                        ["U7", 120.0, 30.0, 9000, 40],            # a component of a multiple-nucleus galaxy: dropped
                        ["N4874", 194.9, 27.9, 6900, -5],         # in the field
                        ["N100", 60.0, -10.0, 1200, 10],          # in the field, but below the verifier's 1,500 km/s
                        ["A1234+56", 70.0, 10.0, 8000, 5]],       # in the field, but NED is not asked about such names
               "rc3": []}
        _, _, _, stats = gf.build(raw)
        self.assertEqual([(i, r[0]) for i, r in vg.candidates(stats)], [(1, "N4874")])

    def test_the_offset_is_to_the_galaxys_own_point_and_not_the_nearest(self):
        d = 100.0
        p = gf.unit(194.9, 27.9) * d * vg.MLY_PER_MPC
        xyz = np.array([p * 1.01, p + 0.3])             # its own point is 1 Mpc out; another point is nearer
        self.assertAlmostEqual(vg.file_offset_mpc(xyz, 0, 194.9, 27.9, d), 1.0, places=6)

    def test_no_answer_from_ned_gives_no_summary(self):
        self.assertIsNone(vg.summary([]))
        self.assertIsNone(vg.summary([("NGC 1", "no NED answer"), ("NGC 2", "no NED answer")]))

    def test_the_summary_of_the_answers(self):
        s = vg.summary([("NGC 1", 2.0, 5000.0, 4990.0, 70.0, 70.1, 0.01), ("NGC 2", "no NED answer"),
                        ("NGC 3", 40.0, 6000.0, 6600.0, 85.0, 93.0, 0.03)])
        self.assertEqual(s["answers"], 2)
        self.assertEqual(s["sep_arcsec"][0], 21.0)
        self.assertEqual(s["dv_kms"][2], 600.0)
        self.assertEqual([o[0] for o in s["check"]], ["NGC 3"])

    def run_main(self, raw, field_raw, answer):
        self.put("raw.json", json.dumps(raw).encode())
        units, dist, src, _ = gf.build(field_raw)
        self.put("g.bin", gf.encode(units, dist, src))
        out, err = io.StringIO(), io.StringIO()
        with mock.patch.object(vg, "ned", answer), contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = vg.main(["--cache", self.path("raw.json"), "--bin", self.path("g.bin")])
        return code, out.getvalue(), err.getvalue()

    def test_main_compares_each_galaxy_with_its_point(self):
        raw = self.named(GOLDEN_RAW)
        rows = {"NGC " + r[0][1:]: r for r in raw["zcat"]}
        answer = lambda name: (name, rows[name][1], rows[name][2], rows[name][3] / vg.C)    # NED agrees exactly
        code, out, _ = self.run_main(raw, raw, answer)
        self.assertEqual(code, 0)
        # Z2, Z6 and Z7 (renamed) are in the field and inside 1,500-25,000 km/s; Z3 at 1,100 km/s is not asked about
        self.assertIn("asked NED about 3 of the 3 named zcat galaxies in the field, answers for 3", out)
        self.assertIn("in the file to where it should be, Mpc: median 0.000, max 0.000", out)
        self.assertNotIn("CHECK", out)

    def test_main_stops_when_ned_answers_for_none(self):
        raw = self.named(GOLDEN_RAW)
        code, out, err = self.run_main(raw, raw, lambda name: None)
        self.assertEqual(code, 1)
        self.assertIn("answers for 0", out)
        self.assertIn("NED answered for none", err)

    def test_main_refuses_a_file_from_another_cache(self):
        raw = self.named(GOLDEN_RAW)
        other = json.loads(json.dumps(raw)); other["rc3"] = other["rc3"][:2]
        def never(name):
            raise AssertionError("NED must not be asked")
        code, _, err = self.run_main(raw, other, never)
        self.assertEqual(code, 1)
        self.assertIn("not made from this cache", err)
