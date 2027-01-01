"""tools/make_moons.py, offline: how it reads JPL's tables and Horizons' answers, what it refuses, and that the fit finds known orbits.
Nothing is downloaded: the orbits are synthetic, made with the tool's own model."""
import math
import os
import sys
import unittest

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import make_moons as mm  # noqa: E402

J0 = 2451544.5


def element_row(code, name, planet, frame="Laplace", epoch="2000-01-01.5", a="1882700.", e="0.007", i="0.3", P="16.690440",
                pole=("268.7", "64.8")):
    cells = ["1", planet, name, code, "JUP365", frame, epoch, a, e, "52.0", "181.4", i, "298.8", P, "537.5", "577.5",
             pole[0] if frame == "Laplace" else "", pole[1] if frame == "Laplace" else "", "0.0", "29"]
    return "<tr>" + "".join("<td>%s</td>" % c for c in cells) + "</tr>"


def elements_table(skip=None, first=None):
    head = "<tr>" + "".join("<th>%s</th>" % c for c in mm.ELEMENT_COLUMNS).replace("ω", "&omega;") + "</tr>"
    rows = [first] if first else []
    for code, _, name, planet, _ in mm.MOONS:
        if code == skip:
            continue
        if code.startswith("7") or code == "801":
            rows.append(element_row(code, name, planet.title(), frame="equatorial"))
        elif code == "802":
            rows.append(element_row(code, name, planet.title(), frame="ecliptic", epoch="2020-01-01.0"))
        else:
            rows.append(element_row(code, name, planet.title()))
    return "<table>" + head + "".join(rows) + "</table>"


def radii_table(skip=None):
    rows = []
    for code, _, name, planet, _ in mm.MOONS + [mm.EARTH_MOON]:
        if code != skip:
            rows.append("<tr><td>%s</td><td>%s</td><td>%s</td><td>1.0 0.1 X</td><td>%s 0.5 1</td><td>3.0 0.1 *</td></tr>"
                        % (planet.title(), name, code, "1821.49" if code == "501" else "100.0"))
    return "<table>" + "".join(rows) + "</table>"


SMALL = ("2000-01-01", "2000-01-02", J0, J0 + 1, 572)       # three rows: 00:00, 09:32 and 19:04


def horizons_answer(code="501", center="599", series=SMALL, n=None, step_min=None, jd_column="JDUT", target=None):
    _, _, j0, j1, step = series
    step = step_min or step
    n = mm.expected_rows(series) if n is None else n
    lines = ["API VERSION: 1.2", "API SOURCE: NASA/JPL Horizons API", ""]
    lines += ["Calling TDBMUT with LBND,LMJD= 1  51544" for _ in range(n)]
    lines += ["*" * 79, "Target body name: %s (%s)                    {source: jup365_merged}" % ("Io", target or code),
              "Center body name: Jupiter (%s)               {source: jup365_merged}" % center, "Center-site name: BODY CENTER",
              "*" * 79, "Reference frame : ICRF", "*" * 79,
              "            %s ,            Calendar Date (UT ),                      X,                      Y,                      Z," % jd_column,
              "*" * 79, "$$SOE"]
    for k in range(n):
        jd = j0 + k * step / 1440.0
        lines.append("%.9f, A.D. 2000-Jan-01 00:00:00.0000, %.15E, %.15E, %.15E," % (jd, 4.2e5 + k, -1.0e3 * k, 7.0))
    lines += ["$$EOE", "*" * 79]
    return "\n".join(lines) + "\n"


class TablesTest(unittest.TestCase):
    def test_reads_each_moon_and_its_frame(self):
        els = mm.parse_elements(elements_table())
        self.assertEqual(set(els), set(m[0] for m in mm.MOONS))
        self.assertEqual(mm.frame_of("504", els["504"]), ("LAPLACE", 268.7, 64.8))
        self.assertEqual(mm.frame_of("703", els["703"])[0], "URANUS")
        self.assertEqual(mm.frame_of("801", els["801"])[0], "NEPTUNE")
        self.assertEqual(mm.frame_of("802", els["802"])[0], "ECLIPTIC")
        self.assertEqual(els["802"]["epoch"], 2458849.5)
        self.assertAlmostEqual(els["504"]["P"], 16.69044)

    def test_the_first_row_of_a_moon_is_used(self):
        first = element_row("504", "Callisto", "Jupiter", a="1882709.")
        self.assertEqual(mm.parse_elements(elements_table(first=first))["504"]["a"], 1882709.0)

    def test_other_columns_a_missing_moon_or_an_unknown_value_are_refused(self):
        with self.assertRaises(mm.SourceError):
            mm.parse_elements(elements_table().replace("P apsis (yr)", "P peri (yr)"))
        with self.assertRaises(mm.SourceError):
            mm.parse_elements(elements_table(skip="607"))
        with self.assertRaises(mm.SourceError):
            mm.parse_elements(elements_table(first=element_row("504", "Callisto", "Jupiter", frame="invariable")))
        with self.assertRaises(mm.SourceError):
            mm.parse_elements(elements_table(first=element_row("504", "Callisto", "Jupiter", epoch="1950-01-01.0")))
        with self.assertRaises(mm.SourceError):
            mm.parse_elements(elements_table(first=element_row("504", "Callisto", "Jupiter", a="n/a")))

    def test_reads_the_radii_and_refuses_a_missing_one(self):
        r = mm.parse_radii(radii_table())
        self.assertEqual(r["501"], 1821.49)
        self.assertIn("301", r)
        with self.assertRaises(mm.SourceError):
            mm.parse_radii(radii_table(skip="802"))


class HorizonsTest(unittest.TestCase):
    def test_reads_the_rows_between_the_markers(self):
        jd, xyz = mm.parse_horizons(horizons_answer(), "501", "599", SMALL)
        self.assertEqual(len(jd), 3)
        self.assertAlmostEqual(jd[1] - jd[0], 572 / 1440.0, places=9)
        self.assertEqual(list(xyz[2]), [4.2e5 + 2, -2.0e3, 7.0])

    def test_an_answer_that_is_not_the_one_asked_for_is_refused(self):
        cases = [horizons_answer(target="502"), horizons_answer(center="699"), horizons_answer(jd_column="JDTDB"),
                 horizons_answer(n=2), horizons_answer(n=4), horizons_answer(step_min=571), horizons_answer().replace("ICRF", "B1950"),
                 "API VERSION: 1.2\nCannot interpret date. Type \"?!\" for help.\n"]
        for text in cases:
            with self.assertRaises(mm.SourceError):
                mm.parse_horizons(text, "501", "599", SMALL)

    def test_the_row_counts_of_the_two_series(self):
        self.assertEqual(mm.expected_rows(mm.CHECK), 3044)
        self.assertEqual(mm.expected_rows(mm.FIT), 45977)
        self.assertLess(mm.expected_rows(mm.FIT), 90000)    # Horizons answers at most 90,000 times per query

    def test_the_query_asks_for_vectors_from_the_planets_centre_in_ut(self):
        url = mm.horizons_url("601", "699", mm.FIT)
        for part in ("COMMAND=%27601%27", "CENTER=%27500%40699%27", "STEP_SIZE=%27572+m%27", "TIME_TYPE=%27UT%27", "REF_SYSTEM=%27ICRF%27"):
            self.assertIn(part, url)
        self.assertIn("STEP_SIZE=%2730+d%27", mm.horizons_url("601", "699", mm.CHECK))


class FramesTest(unittest.TestCase):
    def test_the_poles(self):
        t = np.array([0.0])
        np.testing.assert_allclose(mm.reference_poles(("LAPLACE", 90.0, 0.0), t)[0], [0, 1, 0], atol=1e-15)
        np.testing.assert_allclose(mm.reference_poles(("ECLIPTIC", 0, 0), t)[0], [0, -math.sin(mm.EPS), math.cos(mm.EPS)])
        # Uranus: the IAU north pole (257.311, -15.175) turned round
        np.testing.assert_allclose(mm.reference_poles(("URANUS", 0, 0), t)[0], -mm.pole_vector(257.311, -15.175), atol=1e-12)
        # Neptune at J2000: N = 357.85 deg
        N = math.radians(357.85)
        np.testing.assert_allclose(mm.reference_poles(("NEPTUNE", 0, 0), t)[0],
                                   mm.pole_vector(299.36 + 0.70 * math.sin(N), 43.46 - 0.51 * math.cos(N)), atol=1e-12)

    def test_the_physical_signs_of_the_rates(self):
        el = dict(Papsis=537.5, Pnode=577.5)
        wd, od = mm.physical_rates("504", el)
        self.assertLess(od, 0)
        self.assertAlmostEqual(wd, 360 / (537.5 * 365.25) - 360 / (577.5 * 365.25))
        self.assertEqual(mm.physical_rates("501", el)[0], mm.RESONANCE_VARPI_DOT)
        self.assertLess(mm.physical_rates("607", dict(Papsis=20.843, Pnode=257.625))[0], 0)    # Hyperion's apsides regress
        self.assertEqual(mm.physical_rates("801", el), (0.0, mm.TRITON_NODE_RATE))


def synthetic(code, truth, frame, retrograde=False, nterms=0, forced=False, triton=False, n=4000, step_min=572):
    """Positions of a model with the parameters [truth], and a table row near them."""
    t = (J0 - mm.J2000) + np.arange(n) * step_min / 1440.0
    model = mm.Model(code, frame, retrograde, nterms, forced, triton)
    H, _ = model.position(truth, t)
    e = math.hypot(truth["k"], truth["h"]); s = math.hypot(truth["p"], truth["q"])
    pw = math.degrees(math.atan2(truth["h"], truth["k"])); O = math.degrees(math.atan2(truth["p"], truth["q"]))
    i = math.degrees(math.asin(s))
    kind = {"LAPLACE": "Laplace", "ECLIPTIC": "ecliptic"}.get(frame[0], "equatorial")
    el = dict(name="Test", frame=kind, epoch=mm.J2000, a=round(truth["a"], -2), e=round(e, 3), w=pw - O, M=0.0,
              i=180 - i if retrograde else i, node=O, P=360.0 / truth["n"] * (1 + 1e-6), Papsis=0.0, Pnode=0.0, pole=frame[1:])
    return t, H, el


CALLISTO = dict(a=1882709.0, k=0.0045, h=-0.0057, wdot=0.00184, p=0.0021, q=-0.0040, odot=-0.00171, l0=54.3, n=21.571071)


class FitTest(unittest.TestCase):
    def setUp(self):
        self.log = []

    def fit(self, code, truth, el_changes=None, titan=None, **kw):
        frame = kw.pop("frame", ("LAPLACE", 268.7, 64.8))
        t, H, el = synthetic(code, truth, frame, **kw)
        wd, od = truth["wdot"], truth["odot"]
        # the table's periods that give the truth's rates with the physical signs
        el["Pnode"] = -360.0 / (od * 365.25) if od else 0.0
        apsis = (od - wd) if code == "607" else (wd - od)          # Hyperion's apsides regress: its table period has the other sign
        el["Papsis"] = 360.0 / (apsis * 365.25) if apsis else 0.0
        el.update(el_changes or {})
        return mm.fit_moon(code, el, t, H, titan, self.log.append), t, H

    def test_finds_a_known_orbit(self):
        (model, d), t, H = self.fit("504", CALLISTO)
        ang, km = mm.errors(model, d, t, H)
        self.assertLess(ang.max(), 1e-4)
        self.assertEqual(model.nterms, 0)
        self.assertAlmostEqual(d["n"], CALLISTO["n"], places=9)
        self.assertAlmostEqual(d["a"], CALLISTO["a"], delta=0.01)

    def test_adds_a_term_only_when_it_is_needed(self):
        truth = dict(CALLISTO, A0=2.4, B0=-1.1, f0=1 / 311.0)
        (model, d), t, H = self.fit("504", truth, nterms=1)
        self.assertEqual(model.nterms, 1)
        self.assertAlmostEqual(1 / d["f0"], 311.0, delta=0.5)
        self.assertLess(mm.errors(model, d, t, H)[0].max(), 1e-3)
        # a term of 1 degree is below the trigger: no term
        small = dict(CALLISTO, A0=1.0, B0=0.0, f0=1 / 311.0)
        (model, d), t, H = self.fit("504", small, nterms=1)
        self.assertEqual(model.nterms, 0)
        self.assertLess(mm.errors(model, d, t, H)[0].max(), mm.TERM_TRIGGER_DEG)

    def test_an_orbit_without_eccentricity_holds_the_table_rate(self):
        truth = dict(CALLISTO, k=0.0, h=0.0)
        (model, d), t, H = self.fit("504", truth)
        self.assertIsNotNone(model.lock_wdot)
        self.assertLess(mm.errors(model, d, t, H)[0].max(), 1e-4)

    def test_triton_follows_neptunes_node(self):
        truth = dict(a=354759.0, k=0.0, h=0.0, wdot=0.0, p=0.1500, q=-0.3557, odot=mm.TRITON_NODE_RATE, l0=312.2, n=61.2572638)
        (model, d), t, H = self.fit("801", truth, frame=("NEPTUNE", 0.0, 0.0), retrograde=True, triton=True)
        self.assertTrue(model.triton)
        self.assertEqual(d["odot"], mm.TRITON_NODE_RATE)
        self.assertLess(mm.errors(model, d, t, H)[0].max(), 1e-4)

    def test_hyperions_forced_vector_starts_on_titans_periapsis(self):
        truth = dict(a=1481010.0, k=-0.0900, h=0.0480, wdot=-0.05113, p=0.0065, q=0.0060, odot=-0.00383, l0=200.1, n=16.91994995,
                     kf=0.0243 * math.cos(math.radians(204.4)), hf=0.0243 * math.sin(math.radians(204.4)), wfdot=0.0013963)
        titan = (0.0287 * math.cos(math.radians(204.0)), 0.0287 * math.sin(math.radians(204.0)), 0.0013963)
        (model, d), t, H = self.fit("607", truth, frame=("LAPLACE", 40.2, 83.6), forced=True, titan=titan, n=8000, step_min=1440)
        self.assertTrue(model.forced)
        self.assertLess(mm.errors(model, d, t, H)[0].max(), 1e-3)
        self.assertAlmostEqual(math.hypot(d["kf"], d["hf"]), 0.0243, places=5)

    def test_the_apsidal_rate_is_found_in_the_positions(self):
        truth = dict(CALLISTO, k=0.015 * math.cos(1.0), h=0.015 * math.sin(1.0), wdot=0.4358)
        frame = ("LAPLACE", 268.7, 64.8)
        t, H, _ = synthetic("504", truth, frame, step_min=4 * 572)         # 17 years: the table's rate is 200 degrees off at the end
        model = mm.Model("504", frame, False, 0, False, False)
        w, k, h = mm.apsis_search(model, dict(truth, k=0.0, h=0.0), t, H, 0.4675)      # 1.1 and 2.3 years in the table
        self.assertAlmostEqual(w, 0.4358, delta=mm.APSIS_STEP)
        self.assertAlmostEqual(math.hypot(k, h), 0.015, delta=0.0005)
        self.assertAlmostEqual(math.atan2(h, k), 1.0, delta=0.05)
        # fit_moon, given the table's rate, finds the periapsis
        table = dict(Papsis=360.0 / ((0.4675 - truth["odot"]) * 365.25))
        (model, d), t, H = self.fit("504", truth, table, step_min=4 * 572)
        self.assertTrue(any("from the positions" in line for line in self.log))
        self.assertAlmostEqual(math.hypot(d["k"], d["h"]), 0.015, places=6)
        self.assertLess(mm.errors(model, d, t, H)[0].max(), 1e-3)

    def test_the_term_search_stays_in_its_band(self):
        t = (J0 - mm.J2000) + np.arange(4000) * 572 / 1440.0
        model = mm.Model("504", ("LAPLACE", 268.7, 64.8), False, 1, False, False)
        # a period far longer than the band allows, and one far shorter: the strongest term found is still inside the band
        truth = dict(CALLISTO, A0=0.0, B0=0.0, f0=0.0)
        H, _ = model.position(dict(truth, A0=5.0, f0=1 / 1.0e6), t)
        H2, _ = model.position(dict(truth, A0=0.5, f0=1 / 0.9), t)
        m0 = mm.Model("504", ("LAPLACE", 268.7, 64.8), False, 0, False, False)
        for h in (H, H2):
            period, _, _ = mm.strongest_term(m0, CALLISTO, t, h)
            self.assertGreaterEqual(period, mm.TERM_PERIODS[0])
            self.assertLessEqual(period, mm.TERM_PERIODS[1])


class ChecksTest(unittest.TestCase):
    def test_the_limits(self):
        self.assertTrue(mm.too_far("501", np.array([0.1, 3.2]), np.array([1.0, 2.0]), 4e5))
        self.assertFalse(mm.too_far("501", np.array([0.1, 2.9]), np.array([1.0, 2.0]), 4e5))
        # Nereid: 2 % of a, whatever the angle
        self.assertFalse(mm.too_far("802", np.array([9.0]), np.array([0.019 * 5.5e6]), 5.5e6))
        self.assertTrue(mm.too_far("802", np.array([0.1]), np.array([0.021 * 5.5e6]), 5.5e6))

    def test_a_fit_far_from_the_table_is_refused_unless_it_is_an_exception(self):
        el = dict(a=294672.0, e=0.001, i=1.1)
        flat = dict(a=294672.0, k=0.0, h=0.0, p=0.0, q=0.0)           # the trap: an orbit with no inclination
        self.assertEqual([b[:2] for b in mm.table_check("603", el, flat)], ["i "])
        hyperion = dict(a=1481500.0, e=0.105, i=0.6)
        fitted = dict(a=1481010.0, k=0.10261, h=0.0, p=0.0, q=math.sin(math.radians(0.6)))
        self.assertEqual(mm.table_check("607", dict(hyperion, e=0.08), fitted), [])     # its e is an exception
        self.assertTrue(mm.table_check("606", dict(hyperion, e=0.08), fitted))
        self.assertTrue(any(b.startswith("a ") for b in mm.table_check("606", dict(hyperion, a=1490000.0), fitted)))
        # the table gives Mimas's a as 186000 km: half a per cent is allowed
        self.assertEqual(mm.table_check("601", dict(a=186000.0, e=0.02, i=1.6),
                                        dict(a=185532.5, k=0.0196, h=0.0, p=0.0, q=math.sin(math.radians(1.57)))), [])


class OutputTest(unittest.TestCase):
    def fits(self):
        callisto = mm.Model("504", ("LAPLACE", 268.7, 64.8), False, 1, False, False)
        d1 = dict(CALLISTO, A0=0.123456789012345678, B0=-2.0e-17, f0=1 / 311.123456789)
        triton = mm.Model("801", ("NEPTUNE", 0.0, 0.0), True, 0, False, True, lock_wdot=0.0)
        d2 = dict(a=354759.0, k=1e-5, h=2e-6, wdot=0.0, p=0.15, q=-0.3557, odot=mm.TRITON_NODE_RATE, l0=312.2, n=61.2572638)
        hyperion = mm.Model("607", ("LAPLACE", 40.2, 83.6), False, 0, True, False)
        d3 = dict(a=1481010.0, k=-0.09, h=0.048, wdot=-0.05113, p=0.0065, q=0.006, odot=-0.00383, l0=200.1, n=16.91994995,
                  kf=-0.022, hf=-0.010, wfdot=0.0013963)
        moon = {m[0]: m for m in mm.MOONS}
        return [(moon["504"], callisto, d1), (moon["801"], triton, d2), (moon["607"], hyperion, d3)]

    def test_the_kotlin_file_gives_back_the_same_numbers(self):
        radii = {"504": 2410.3, "801": 1352.6, "607": 135.0, "301": 1737.4}
        text = mm.kotlin(self.fits(), radii, ["Callisto 0.009 / 0.026"])
        self.assertIn("// GENERATED by tools/make_moons.py", text)
        self.assertIn("frame = Frame.NEPTUNE", text)
        self.assertIn("retrograde = true, nodeFollowsNeptune = true", text)
        back = mm.read_back(text)
        for (code, mid, *_), model, d in self.fits():
            b = back[mid]
            self.assertEqual(b["nterms"], model.nterms)
            for k in ("a", "k", "h", "wdot", "p", "q", "odot", "l0", "n"):
                self.assertEqual(b[k], d[k], "%s %s" % (mid, k))         # exact: 17 digits round-trip a double
        self.assertEqual(back["callisto"]["A0"], 0.123456789012345678)
        self.assertEqual(back["callisto"]["B0"], -2.0e-17)
        self.assertEqual(back["hyperion"]["kf"], -0.022)

    def test_the_check_file_has_its_header_and_skips_the_fits_points(self):
        jd = J0 + 1 + np.arange(0, 1000, 30.0)
        jd[6] = J0 + 572 / 1440.0 * 100             # one time on the fit's grid
        H = np.ones((len(jd), 3))
        model, d = self.fits()[0][1:]
        rows = mm.check_rows(jd, H, model, d)
        self.assertNotIn(jd[6], [r[0] for r in rows])
        self.assertEqual(len(rows), len(jd[::6]) - 1)
        text = mm.check_file([("callisto", rows), ("moon", mm.check_rows(jd, H, None, None))], ["Callisto 0.009 / 0.026"])
        lines = text.splitlines()
        self.assertTrue(lines[0].startswith("# GENERATED by tools/make_moons.py"))
        self.assertIn("id,jd_ut,x_km,y_km,z_km,mx_km,my_km,mz_km", lines)
        self.assertTrue(any(l.startswith("moon,") and l.endswith(",,,") for l in lines))
        self.assertTrue(any(l.startswith("# Callisto") for l in lines))


def truth_of(code, el, titan=None):
    """The orbit the fit should find for a synthetic table row: its start values, with lambda0 = 137 degrees."""
    wdot, odot = mm.physical_rates(code, el)
    dt0 = mm.J2000 - el["epoch"]
    pw0 = math.radians(el["w"] + el["node"] + wdot * dt0)
    O0 = math.radians(el["node"] + odot * dt0)
    s = math.sin(math.radians(el["i"]))
    d = dict(a=el["a"], k=el["e"] * math.cos(pw0), h=el["e"] * math.sin(pw0), wdot=wdot, p=s * math.sin(O0), q=s * math.cos(O0),
             odot=odot, l0=137.0, n=360.0 / el["P"])
    if code == "607":
        tw = math.atan2(titan[1], titan[0])
        d.update(kf=0.02 * math.cos(tw), hf=0.02 * math.sin(tw), wfdot=titan[2])
    return d


def answer_text(code, center, jd, H):
    lines = ["Target body name: Body (%s)    {source: test}" % code, "Center body name: Planet (%s)    {source: test}" % center,
             "Center-site name: BODY CENTER", "Reference frame : ICRF", " JDUT, Calendar Date (UT), X, Y, Z,", "$$SOE"]
    lines += ["%.9f, A.D. x, %.15E, %.15E, %.15E," % (j, x, y, z) for j, (x, y, z) in zip(jd, H)]
    return "\n".join(lines + ["$$EOE"]) + "\n"


class BuildTest(unittest.TestCase):
    """The whole run on 21 synthetic moons, with short series so that it is quick."""
    FIT = ("2000-01-01", "2000-07-19", J0, J0 + 200, 572)
    CHECK = ("1800-01-03", "2050-01-01", 2378498.5, 2469807.5, 3000 * 1440)

    def setUp(self):
        self.saved = mm.FIT, mm.CHECK
        mm.FIT, mm.CHECK = self.FIT, self.CHECK

    def tearDown(self):
        mm.FIT, mm.CHECK = self.saved

    def answers(self, spoil=None):
        els = mm.parse_elements(elements_table())
        out, titan = {}, None
        for code, mid, name, planet, center in sorted(mm.MOONS, key=lambda m: m[0] == "607"):
            el = els[code]
            model = mm.Model(code, mm.frame_of(code, el), el["i"] > 90, 0, code == "607", code == "801")
            d = truth_of(code, el, titan)
            if code == "606":
                titan = (d["k"], d["h"], d["wdot"])
            for kind, series in (("fit", mm.FIT), ("check", mm.CHECK)):
                jd = series[2] + np.arange(mm.expected_rows(series)) * series[4] / 1440.0
                H, _ = model.position(d, jd - mm.J2000)
                if spoil == code and kind == "fit":         # the second half 20 degrees further on
                    H2, _ = model.position(dict(d, l0=d["l0"] + 20.0), jd - mm.J2000)
                    H = np.where((jd > jd[len(jd) // 2])[:, None], H2, H)
                out[(code, kind)] = answer_text(code, center, jd, H)
        jd = mm.CHECK[2] + np.arange(mm.expected_rows(mm.CHECK)) * mm.CHECK[4] / 1440.0
        out[("301", "check")] = answer_text("301", "399", jd, np.ones((len(jd), 3)) * 3.8e5)
        return out

    def test_writes_every_moon_when_every_check_passes(self):
        kt, csv = mm.build(elements_table(), radii_table(), self.answers(), log=lambda line: None)
        back = mm.read_back(kt)
        self.assertEqual(list(back), [m[1] for m in mm.MOONS])
        self.assertTrue(all(b["nterms"] == 0 for b in back.values()))
        self.assertIn("forced = doubleArrayOf(", kt)
        ids = {line.split(",")[0] for line in csv.splitlines() if not line.startswith("#")}
        self.assertEqual(ids, {"id", "moon"} | {m[1] for m in mm.MOONS})

    def test_nothing_is_written_when_a_moon_is_too_far_off(self):
        with self.assertRaises(mm.SourceError) as e:
            mm.build(elements_table(), radii_table(), self.answers(spoil="703"), log=lambda line: None)
        self.assertIn("nothing written", str(e.exception))
        self.assertIn("Titania", str(e.exception))
        self.assertNotIn("Oberon", str(e.exception))

    def test_nothing_is_written_when_a_fit_is_far_from_the_table(self):
        table = elements_table(first=element_row("604", "Dione", "Saturn", a="1901527."))     # 1 % larger than the positions say
        with self.assertRaises(mm.SourceError) as e:
            mm.build(table, radii_table(), self.answers(), log=lambda line: None)
        self.assertIn("Dione differs from JPL's table: a ", str(e.exception))


if __name__ == "__main__":
    unittest.main()
