#!/usr/bin/env python3
"""
Writes app/src/main/java/com/cosmicapex/astro/MoonsData.kt and app/src/test/resources/moons_check.csv: the orbits of the 21 major moons
of Mars, Jupiter, Saturn, Uranus and Neptune that the Space view draws (the Earth's Moon comes from the app's Moon.kt and is only checked).

The moons are something to look at, not to navigate by: each orbit is a simple model fitted to JPL's positions for 2000-2050, and it is
required to be within 3 degrees, seen from the planet, over those years. Before 2000 the moons keep going round with the same elements,
less and less in step with the real ones; the tool prints how far off they are, but does not stop on it.

Sources (each answer is kept in --data DIR and read from there on the next run; --refresh downloads it again):
  * JPL Solar System Dynamics, "Planetary Satellite Mean Elements" (https://ssd.jpl.nasa.gov/sats/elem/): each moon's reference plane
    (its Laplace plane with the pole given there, the ecliptic, or the planet's equator) and the start values of its elements.
  * JPL Solar System Dynamics, "Planetary Satellite Physical Parameters" (https://ssd.jpl.nasa.gov/sats/phys_par/): the mean radii.
  * JPL Horizons API (https://ssd.jpl.nasa.gov/api/horizons.api): each moon's position from its planet's centre, ICRF, in UT (the time
    scale of the app's clock, which has no Delta T), every 572 minutes 2000-2050 for the fit, and every 30 days 1800-2050 for the check.
  * The planets' poles of Uranus and Neptune: IAU WGCCRE 2015 (Archinal et al. 2018, Celest. Mech. Dyn. Astr. 130:22), as NAIF's
    pck00011.tpc gives them. The moons of Uranus go round the way the planet turns, so the reference pole is the IAU north pole turned
    round. Neptune's pole moves with N = 357.85 + 52.316 T; Triton's node follows it.

The model of one moon, in its reference plane (days t from J2000 in UTC, as the app's Astro.julianDay counts):
  e-vector (k, h) = e (cos varpi, sin varpi), turning at varpi_dot; plane (p, q) = sin i (sin Omega, cos Omega), turning at Omega_dot;
  lambda = lambda0 + n t + sum A_j sin(2 pi f_j t) + B_j cos(2 pi f_j t). Hyperion adds a forced e-vector (kf, hf) turning at wf_dot (its
  resonance with Titan). Triton's node is Omega0 + 52.316 T (T in Julian centuries). The vectors are fitted instead of e, varpi, i and
  Omega, which are undefined when e or i is near zero.

The fit starts from the table's values with the signs of the physics (prograde: apsides advance, nodes regress; Io's and Europa's
apsides regress at their resonance's rate, 0.7395 deg/day; Hyperion's apsides regress), fits all elements to the positions in km with
scipy's least_squares, and fits again from the apsidal rate that best matches the positions, when that is better (the table gives
Phobos's apsidal period as 1.1 years, too few digits to keep its periapsis in step). It then adds at most two terms in lambda, with periods
from 10 days to twice the span, from the residual's spectrum, only while the largest error is over 1.5 degrees (1 % of a for Nereid,
whose orbit is very eccentric) and only when a term makes it smaller.

Nothing is written unless every check passes: the answers are what was asked for (target, centre, frame, time scale, row count, step),
every value is there, each moon is within the limit on the fit's points and on the check's points from 2000 on, its a, e and i are close to
the table's (with the exceptions in TABLE_EXCEPTIONS and their reasons), and the Kotlin file, read back, gives the same positions.

Needs numpy and scipy (this is a development tool, not part of the app).

Usage: tools/make_moons.py --data DIR [--refresh] [--out path] [--check-out path]
"""
import argparse, html, math, os, re, sys, time, urllib.error, urllib.parse, urllib.request

import numpy as np
from scipy.optimize import least_squares

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from atomic import write_atomic  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
APP = os.path.join(HERE, "..", "app", "src", "main", "java", "com", "cosmicapex", "astro")
TEST_RESOURCES = os.path.join(HERE, "..", "app", "src", "test", "resources")
ELEMENTS_URL = "https://ssd.jpl.nasa.gov/sats/elem/"
PHYSICAL_URL = "https://ssd.jpl.nasa.gov/sats/phys_par/"
HORIZONS_URL = "https://ssd.jpl.nasa.gov/api/horizons.api"
USER_AGENT = "cosmic-apex-tools/1.0 (catalogue download)"

# (Horizons code, app id, name, planet's app id, planet's Horizons code), in the order the app lists them
MOONS = [
    ("401", "phobos", "Phobos", "mars", "499"), ("402", "deimos", "Deimos", "mars", "499"),
    ("501", "io", "Io", "jupiter", "599"), ("502", "europa", "Europa", "jupiter", "599"),
    ("503", "ganymede", "Ganymede", "jupiter", "599"), ("504", "callisto", "Callisto", "jupiter", "599"),
    ("601", "mimas", "Mimas", "saturn", "699"), ("602", "enceladus", "Enceladus", "saturn", "699"),
    ("603", "tethys", "Tethys", "saturn", "699"), ("604", "dione", "Dione", "saturn", "699"),
    ("605", "rhea", "Rhea", "saturn", "699"), ("606", "titan", "Titan", "saturn", "699"),
    ("607", "hyperion", "Hyperion", "saturn", "699"), ("608", "iapetus", "Iapetus", "saturn", "699"),
    ("705", "miranda", "Miranda", "uranus", "799"), ("701", "ariel", "Ariel", "uranus", "799"),
    ("702", "umbriel", "Umbriel", "uranus", "799"), ("703", "titania", "Titania", "uranus", "799"),
    ("704", "oberon", "Oberon", "uranus", "799"),
    ("801", "triton", "Triton", "neptune", "899"), ("802", "nereid", "Nereid", "neptune", "899"),
]
EARTH_MOON = ("301", "moon", "Moon", "earth", "399")

J2000 = 2451545.0
# the fit: every 572 minutes from 2000-01-01 to 2050-01-01 UT. 572 minutes does not divide a day, and is shorter than every period but
# Phobos's (459 minutes), whose start value for n is close enough for the fit to find the right n
FIT = ("2000-01-01", "2050-01-01", 2451544.5, 2469807.5, 572)
# the check: every 30 days from 1800-01-03 (Horizons has Triton and Nereid from 1800-01-02 TDB) to 2050-01-01
CHECK = ("1800-01-03", "2050-01-01", 2378498.5, 2469807.5, 30 * 1440)
SPAN_DAYS = FIT[3] - FIT[2]

LIMIT_DEG = 3.0                 # the largest error, seen from the planet, 2000-2050
NEREID_LIMIT = 0.02             # Nereid (e = 0.75): the largest position error as a fraction of a
TERM_TRIGGER_DEG = 1.5          # terms are added only while the largest error is over this ...
NEREID_TERM_TRIGGER = 0.01      # ... or, for Nereid, over this fraction of a
MAX_TERMS = 2
# a term's period lies between 10 days and twice the span. Below 10 days a sinusoid can match the fit's points without being real:
# Phobos's orbit (459 minutes), sampled every 572 minutes, shows up at 1.6 days. Above: Mimas's and Tethys's libration in their
# resonances takes about 70 years
TERM_PERIODS = (10.0, 2 * SPAN_DAYS)
LOCK_E = 0.002                  # below this e, varpi_dot is held at the table's value (varpi is undefined at e = 0)
LOCK_SIN_I = math.sin(math.radians(0.05))   # below this inclination, Omega_dot is held at the table's value
# the table gives some apsidal periods with two digits (Phobos: 1.1 years), too few to keep the e-vector in step for 50 years: varpi_dot
# is searched in the positions, within this fraction of the table's rate (at least APSIS_MIN_WIDTH deg/day), in steps of APSIS_STEP
APSIS_WIDTH, APSIS_MIN_WIDTH, APSIS_STEP = 0.25, 0.01, 0.0004
APSIS_MAX_E = 0.1               # the search assumes the equation of centre is 2 e sin M: not for Nereid (e = 0.75)
# largest difference from the table: a (fraction), e, i (degrees). The table gives a with three or four digits for some moons (Mimas
# 186000, Tethys 295000 km), so a may differ by half a per cent
TABLE_A, TABLE_E, TABLE_I = 0.005, 0.01, 0.3
TABLE_EXCEPTIONS = {
    # Hyperion's e swings with its resonance with Titan: the table gives one value, the model a free and a forced e-vector
    "607": {"e"},
}
TRITON_NODE_RATE = 52.316 / 36525.0          # deg/day: Neptune's N, which Triton's node follows (IAU 2015)
RESONANCE_VARPI_DOT = -0.7395                # deg/day: Io's and Europa's forced apsides (2 n_Europa - n_Io, regressing)
EPS = math.radians(84381.448 / 3600)         # the obliquity of J2000 (IAU 1976), for the ecliptic's pole in ICRF


class SourceError(Exception):
    pass


# ---------------------------------------------------------------------------------------------------------------------------------------
# downloading


def download(url, timeout=120):
    try:
        req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.read()
    except (OSError, urllib.error.URLError, ValueError) as e:
        raise SourceError("%s: %s" % (url.split("?")[0], getattr(e, "reason", None) or e))


def horizons_url(code, center, series):
    start, stop, _, _, step_min = series
    step = "%d m" % step_min if step_min < 1440 else "%d d" % (step_min // 1440)
    q = {"format": "text", "COMMAND": "'%s'" % code, "OBJ_DATA": "'NO'", "MAKE_EPHEM": "'YES'", "EPHEM_TYPE": "'VECTORS'",
         "CENTER": "'500@%s'" % center, "START_TIME": "'%s'" % start, "STOP_TIME": "'%s'" % stop, "STEP_SIZE": "'%s'" % step,
         "REF_SYSTEM": "'ICRF'", "REF_PLANE": "'FRAME'", "VEC_TABLE": "'1'", "OUT_UNITS": "'KM-S'", "CSV_FORMAT": "'YES'",
         "TIME_TYPE": "'UT'"}
    return HORIZONS_URL + "?" + urllib.parse.urlencode(q)


def cached(data_dir, name, url, refresh, pause=0.0):
    """The text at [url], from [data_dir]/[name], downloaded first when it is missing or [refresh] is set."""
    path = os.path.join(data_dir, name)
    if refresh or not os.path.exists(path):
        raw = download(url)
        write_atomic(path, raw)
        print("downloaded %s (%d bytes) from %s" % (name, len(raw), url.split("?")[0]))
        if pause:
            time.sleep(pause)
    with open(path, "rb") as f:
        return f.read().decode("utf-8", errors="replace")


# ---------------------------------------------------------------------------------------------------------------------------------------
# parsing


def _cells(row_html):
    clean = lambda x: re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", x))).strip()
    return [clean(x) for x in re.findall(r"<t[hd][^>]*>(.*?)</t[hd]>", row_html, re.S)]


ELEMENT_COLUMNS = ["ID", "Planet", "Satellite", "Code", "Ephemeris", "Frame", "Epoch (TDB)", "a (km)", "e", "ω (deg)", "M (deg)",
                   "i (deg)", "node (deg)", "P (days)", "P apsis (yr)", "P node (yr)", "R.A. (deg)", "Dec. (deg)", "Tilt (deg)", "Ref."]


def _number(text, what):
    try:
        return float(text)
    except ValueError:
        raise SourceError("%s: %r is not a number" % (what, text))


def parse_elements(text):
    """The mean elements of each moon in MOONS from JPL's table: {code: dict}. The first row of a moon is the one used (the table lists
    some moons once per ephemeris; the first is the current one)."""
    rows = re.findall(r"<tr[^>]*>(.*?)</tr>", text, re.S)
    if not rows or _cells(rows[0]) != ELEMENT_COLUMNS:
        raise SourceError("the mean elements table does not have the expected columns")
    out = {}
    for r in rows[1:]:
        c = _cells(r)
        if len(c) != len(ELEMENT_COLUMNS) or c[3] in out:
            continue
        code = c[3]
        if code not in [m[0] for m in MOONS]:
            continue
        what = "mean elements of %s" % c[2]
        epoch = {"2000-01-01.5": 2451545.0, "2020-01-01.0": 2458849.5}.get(c[6])
        if epoch is None:
            raise SourceError("%s: unknown epoch %r" % (what, c[6]))
        if c[5] not in ("Laplace", "ecliptic", "equatorial"):
            raise SourceError("%s: unknown frame %r" % (what, c[5]))
        d = dict(name=c[2], frame=c[5], epoch=epoch)
        for key, col in (("a", 7), ("e", 8), ("w", 9), ("M", 10), ("i", 11), ("node", 12), ("P", 13), ("Papsis", 14), ("Pnode", 15)):
            d[key] = _number(c[col], what)
        if c[5] == "Laplace":
            d["pole"] = (_number(c[16], what), _number(c[17], what))
        out[code] = d
    missing = [m[2] for m in MOONS if m[0] not in out]
    if missing:
        raise SourceError("the mean elements table has no row for " + ", ".join(missing))
    return out


def parse_radii(text):
    """The mean radius (km) of each moon in MOONS and the Moon from JPL's physical parameters table: {code: km}."""
    out = {}
    for r in re.findall(r"<tr[^>]*>(.*?)</tr>", text, re.S):
        c = [x for x in re.findall(r"<td[^>]*>(.*?)</td>", r, re.S)]
        c = [re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", x))).strip() for x in c]
        if len(c) >= 5 and c[2].isdigit() and c[2] not in out:
            out[c[2]] = _number(c[4].split(" ")[0], "radius of %s" % c[1])
    want = [m for m in MOONS + [EARTH_MOON] if m[0] not in out]
    if want:
        raise SourceError("the physical parameters table has no radius for " + ", ".join(m[2] for m in want))
    return out


def expected_rows(series):
    _, _, j0, j1, step_min = series
    return int(math.floor((j1 - j0) * 1440 / step_min + 1e-9)) + 1


def parse_horizons(text, code, center, series):
    """The (jd, xyz km) of a Horizons vector answer, after checking that it is what was asked for."""
    head = text.split("$$SOE")[0]
    if "$$SOE" not in text or "$$EOE" not in text:
        first = " ".join(text.strip().splitlines()[:3])[:200]
        raise SourceError("Horizons %s: the answer has no table (%s)" % (code, first))
    if not re.search(r"Target body name:.*\(%s\)" % code, head):
        raise SourceError("Horizons %s: the answer is for another body" % code)
    if not re.search(r"Center body name:.*\(%s\)" % center, head) or "Center-site name: BODY CENTER" not in head:
        raise SourceError("Horizons %s: the answer is not from the centre of %s" % (code, center))
    if not re.search(r"Reference frame\s*:\s*ICRF", head):
        raise SourceError("Horizons %s: the answer is not in ICRF" % code)
    columns = [l for l in head.splitlines() if "Calendar Date" in l]
    if not columns or not columns[-1].strip().startswith("JDUT"):
        raise SourceError("Horizons %s: the times are not in UT (no JDUT column)" % code)
    body = text.split("$$SOE", 1)[1].split("$$EOE", 1)[0]
    jd, xyz = [], []
    for line in body.strip().splitlines():
        f = [x.strip() for x in line.split(",")]
        if len(f) < 5:
            raise SourceError("Horizons %s: a row with %d fields" % (code, len(f)))
        try:
            jd.append(float(f[0])); xyz.append([float(f[2]), float(f[3]), float(f[4])])
        except ValueError:
            raise SourceError("Horizons %s: a row that is not numbers: %r" % (code, line[:80]))
    jd = np.array(jd); xyz = np.array(xyz)
    n = expected_rows(series)
    if len(jd) != n:
        raise SourceError("Horizons %s: %d rows where %d were asked for" % (code, len(jd), n))
    step = series[4] / 1440.0
    if abs(jd[0] - series[2]) > 1e-6 or np.max(np.abs(np.diff(jd) - step)) > 1e-6:
        raise SourceError("Horizons %s: the times are not the ones asked for" % code)
    return jd, xyz


# ---------------------------------------------------------------------------------------------------------------------------------------
# the model


def pole_vector(ra, dec):
    ra, dec = math.radians(ra), math.radians(dec)
    return np.array([math.cos(dec) * math.cos(ra), math.cos(dec) * math.sin(ra), math.sin(dec)])


def frame_of(code, el):
    """The reference frame as written for the app: (kind, pole RA, pole Dec)."""
    if el["frame"] == "Laplace":
        return "LAPLACE", el["pole"][0], el["pole"][1]
    if el["frame"] == "ecliptic":
        return "ECLIPTIC", 0.0, 0.0
    if code.startswith("7"):
        return "URANUS", 0.0, 0.0
    if code.startswith("8"):
        return "NEPTUNE", 0.0, 0.0
    raise SourceError("%s: an equatorial frame for a planet the tool does not know" % el["name"])


def reference_poles(frame, t):
    """The reference plane's pole at each t (days from J2000), (n, 3)."""
    kind, ra, dec = frame
    if kind == "LAPLACE":
        return np.tile(pole_vector(ra, dec), (len(t), 1))
    if kind == "ECLIPTIC":
        return np.tile(np.array([0.0, -math.sin(EPS), math.cos(EPS)]), (len(t), 1))
    if kind == "URANUS":                                  # IAU 2015 north pole (257.311, -15.175) turned round
        return np.tile(pole_vector(257.311 - 180.0, 15.175), (len(t), 1))
    N = np.radians(357.85 + 52.316 * t / 36525.0)         # Neptune, IAU 2015
    ra, dec = np.radians(299.36 + 0.70 * np.sin(N)), np.radians(43.46 - 0.51 * np.cos(N))
    return np.stack([np.cos(dec) * np.cos(ra), np.cos(dec) * np.sin(ra), np.sin(dec)], axis=1)


def plane_basis(P):
    """The reference plane's axes in ICRF: x towards its ascending node on the ICRF equator (z cross P), y = P cross x, z = P."""
    z = np.zeros_like(P); z[:, 2] = 1.0
    x = np.cross(z, P); x /= np.linalg.norm(x, axis=1, keepdims=True)
    return x, np.cross(P, x), P


def kepler(M, e):
    E = M + e * np.sin(M)
    for _ in range(50):
        E = E - (E - e * np.sin(E) - M) / (1 - e * np.cos(E))
    return E


class Model:
    """One moon's model: which parameters it has, and its position for a parameter vector."""

    def __init__(self, code, frame, retrograde, nterms, forced, triton, lock_wdot=None, lock_odot=None):
        self.code, self.frame, self.retrograde, self.nterms = code, frame, retrograde, nterms
        self.forced, self.triton, self.lock_wdot, self.lock_odot = forced, triton, lock_wdot, lock_odot
        names = ["a", "k", "h", "wdot", "p", "q", "odot", "l0", "n"]
        if forced:
            names += ["kf", "hf", "wfdot"]
        for j in range(nterms):
            names += ["A%d" % j, "B%d" % j, "f%d" % j]
        self.names = names
        held = set()
        if lock_wdot is not None: held.add("wdot")
        if lock_odot is not None or triton: held.add("odot")
        self.free = [x for x in names if x not in held]

    def full(self, free_values):
        d = dict(zip(self.free, free_values))
        if "wdot" not in d: d["wdot"] = self.lock_wdot
        if "odot" not in d: d["odot"] = TRITON_NODE_RATE if self.triton else self.lock_odot
        return d

    def position(self, d, t):
        """Position (km, ICRF) and the orbit's normal at days [t] from J2000, for the full parameter dict [d]."""
        w1 = np.radians(d["wdot"] * t)
        k = d["k"] * np.cos(w1) - d["h"] * np.sin(w1)
        h = d["k"] * np.sin(w1) + d["h"] * np.cos(w1)
        if self.forced:
            w2 = np.radians(d["wfdot"] * t)
            k = k + d["kf"] * np.cos(w2) - d["hf"] * np.sin(w2)
            h = h + d["kf"] * np.sin(w2) + d["hf"] * np.cos(w2)
        e = np.hypot(k, h); pw = np.arctan2(h, k)
        s = math.hypot(d["p"], d["q"])
        if s >= 1:
            s = 1 - 1e-12
        ci = math.sqrt(1 - s * s) * (-1 if self.retrograde else 1)
        O = math.atan2(d["p"], d["q"]) + np.radians(d["odot"] * t)
        lam = d["l0"] + d["n"] * t
        for j in range(self.nterms):
            ph = 2 * math.pi * d["f%d" % j] * t
            lam = lam + d["A%d" % j] * np.sin(ph) + d["B%d" % j] * np.cos(ph)
        M = np.radians(lam) - pw
        M = np.mod(M + math.pi, 2 * math.pi) - math.pi
        E = kepler(M, e)
        x = d["a"] * (np.cos(E) - e); y = d["a"] * np.sqrt(1 - e * e) * np.sin(E)
        w = pw - O
        cw, sw, cO, sO = np.cos(w), np.sin(w), np.cos(O), np.sin(O)
        X = (cw * cO - sw * sO * ci) * x + (-sw * cO - cw * sO * ci) * y
        Y = (cw * sO + sw * cO * ci) * x + (-sw * sO + cw * cO * ci) * y
        Z = (sw * s) * x + (cw * s) * y
        bx, by, bz = plane_basis(reference_poles(self.frame, t))
        v = X[:, None] * bx + Y[:, None] * by + Z[:, None] * bz
        nrm = (s * sO)[:, None] * bx + (-s * cO)[:, None] * by + ci * bz
        return v, nrm


def angles_deg(u, v):
    c = np.sum(u * v, axis=1) / np.linalg.norm(u, axis=1) / np.linalg.norm(v, axis=1)
    return np.degrees(np.arccos(np.clip(c, -1, 1)))


def along_deg(u, v, nrm):
    """The signed angle from u to v about the orbit's normal, degrees, unwrapped in time."""
    s = np.sum(np.cross(u, v) * nrm, axis=1); c = np.sum(u * v, axis=1)
    return np.degrees(np.unwrap(np.arctan2(s, c)))


def errors(model, d, t, H):
    v, _ = model.position(d, t)
    return angles_deg(v, H), np.linalg.norm(v - H, axis=1)


def stats(x):
    s = np.sort(x)
    return float(s[len(s) // 2]), float(s[int(0.95 * (len(s) - 1))]), float(s[-1])


def physical_rates(code, el):
    """The table's rates with the signs of the physics, deg/day: (varpi_dot, Omega_dot)."""
    wd = 360.0 / (el["Papsis"] * 365.25) if el["Papsis"] else 0.0
    od = -360.0 / (el["Pnode"] * 365.25) if el["Pnode"] else 0.0
    if code == "607":                  # Hyperion: its apsides regress in the 4:3 resonance with Titan
        wd = -wd
    if code == "801":                  # Triton: e is zero, and the node follows Neptune's pole
        return 0.0, TRITON_NODE_RATE
    varpi_dot = wd + od
    if code in ("501", "502"):         # Io and Europa: the Laplace resonance's forced apsides
        varpi_dot = RESONANCE_VARPI_DOT
    return varpi_dot, od


def start_values(code, el, model, t, H, titan=None):
    """The start of the fit: the table's a, e, i and node, the physical rates, and lambda0 and n from the positions."""
    wdot, odot = physical_rates(code, el)
    dt0 = J2000 - el["epoch"]
    pw0 = math.radians(el["w"] + el["node"] + wdot * dt0)
    O0 = math.radians(el["node"] + odot * dt0)
    s = math.sin(math.radians(el["i"]))
    d = dict(a=el["a"], k=el["e"] * math.cos(pw0), h=el["e"] * math.sin(pw0), wdot=wdot, p=s * math.sin(O0), q=s * math.cos(O0),
             odot=odot, l0=0.0, n=360.0 / el["P"])
    if model.forced:                   # Hyperion's forced e-vector lies along Titan's periapsis and turns with it
        tk, th, twd = titan
        tw = math.atan2(th, tk)
        d.update(kf=0.02 * math.cos(tw), hf=0.02 * math.sin(tw), wfdot=twd)
    for j in range(model.nterms):
        d.update({"A%d" % j: 0.0, "B%d" % j: 0.0, "f%d" % j: 0.0})
    # lambda0 and n from the positions first: the angle of each position in the reference plane, against n t
    bx, by, _ = plane_basis(reference_poles(model.frame, t))
    u = np.arctan2(np.sum(H * by, axis=1), np.sum(H * bx, axis=1))
    if model.retrograde:
        u = -u + 2 * O0
    d["l0"] = math.degrees(np.angle(np.mean(np.exp(1j * (u - np.radians(d["n"] * t))))))
    for _ in range(3):
        v, nrm = model.position(d, t)
        c = np.polyfit(t, along_deg(v, H, nrm), 1)
        d["l0"] += c[1]; d["n"] += c[0]
    return d


def fit(model, d0, t, H):
    """Least squares on the positions in km: the full parameter dict at the minimum."""
    x0 = np.array([d0[k] for k in model.free], dtype=float)
    f = lambda x: (model.position(model.full(x), t)[0] - H).ravel()
    r = least_squares(f, x0, x_scale="jac", method="lm", max_nfev=4000)
    return model.full(r.x)


def strongest_term(model, d, t, H):
    """The period (days) of the strongest sinusoid in the along-track residual within TERM_PERIODS, and its sin and cos amplitudes (deg).
    The times are evenly spaced (parse_horizons checks the step), so the spectrum is an FFT, padded to four times the length; the five
    strongest peaks in the band are then refined by least squares, and the largest amplitude wins."""
    v, nrm = model.position(d, t)
    r = along_deg(v, H, nrm)
    r = r - np.polyval(np.polyfit(t, r, 1), t)
    lo, hi = 1.0 / TERM_PERIODS[1], 1.0 / TERM_PERIODS[0]
    dt = t[1] - t[0]
    npad = 4 * len(r)
    F = np.abs(np.fft.rfft(r, n=npad))
    freqs = np.fft.rfftfreq(npad, d=dt)
    idx = np.where((freqs >= lo) & (freqs <= hi))[0]
    if len(idx) == 0:
        raise SourceError("no frequency of the allowed periods fits the series")
    top = idx[np.argsort(F[idx])[-5:]]
    df = freqs[1] - freqs[0]
    best = None
    for k in top:
        for f in np.linspace(freqs[k] - df, freqs[k] + df, 21):
            if lo <= f <= hi:
                amp, sa, ca = _amplitude(f, t, r)
                if best is None or amp > best[0]:
                    best = (amp, f, sa, ca)
    return 1.0 / best[1], best[2], best[3]


def apsis_search(model, d, t, H, w0):
    """varpi_dot (deg/day) and the e-vector (k, h) at J2000 that best match the positions: the along-track residual of the circular orbit
    is 2 e sin(lambda - varpi0 - varpi_dot t), so for each rate on a grid round [w0] a linear fit gives its amplitude, and the largest
    wins. It does not depend on how the positions sample the orbit, since lambda is known at each of them."""
    v, nrm = model.position(dict(d, k=0.0, h=0.0), t)
    r = np.radians(along_deg(v, H, nrm))
    r = r - np.polyval(np.polyfit(t, r, 1), t)
    lam = np.radians(d["l0"] + d["n"] * t)
    width = max(APSIS_WIDTH * abs(w0), APSIS_MIN_WIDTH)
    best = None
    for w in np.arange(w0 - width, w0 + width + APSIS_STEP / 2, APSIS_STEP):
        ph = lam - np.radians(w * t)
        c, *_ = np.linalg.lstsq(np.stack([np.sin(ph), np.cos(ph)], axis=1), r, rcond=None)
        if best is None or math.hypot(c[0], c[1]) > best[0]:
            best = (math.hypot(c[0], c[1]), float(w), c)
    _, w, c = best
    return w, c[0] / 2, -c[1] / 2           # 2 e (sin ph cos varpi0 - cos ph sin varpi0)


def _amplitude(f, t, r):
    A = np.stack([np.sin(2 * math.pi * f * t), np.cos(2 * math.pi * f * t), np.ones_like(t), t], axis=1)
    c, *_ = np.linalg.lstsq(A, r, rcond=None)
    return math.hypot(c[0], c[1]), c[0], c[1]


def too_far(code, ang, km, a):
    """Whether the errors break the limit."""
    if code == "802":
        return km.max() > NEREID_LIMIT * a
    return ang.max() > LIMIT_DEG


def needs_term(code, ang, km, a):
    if code == "802":
        return km.max() > NEREID_TERM_TRIGGER * a
    return ang.max() > TERM_TRIGGER_DEG


def worst(code, ang, km, a):
    return km.max() / a if code == "802" else ang.max()


def fit_moon(code, el, t, H, titan=None, log=print):
    """The fitted model and parameters of one moon on the fit's positions [H] at days [t] from J2000."""
    frame = frame_of(code, el)
    retro = el["i"] > 90
    model = Model(code, frame, retro, 0, code == "607", code == "801")
    d = fit(model, start_values(code, el, model, t, H, titan), t, H)
    if not model.forced and LOCK_E <= el["e"] < APSIS_MAX_E:
        w, k, h = apsis_search(model, d, t, H, physical_rates(code, el)[0])
        d2 = fit(model, dict(d, k=k, h=h, wdot=w), t, H)
        if worst(code, *errors(model, d2, t, H), d2["a"]) < worst(code, *errors(model, d, t, H), d["a"]):
            log("  %-9s varpi_dot %.5f deg/day from the positions (the table's %.5f)" % (el["name"], d2["wdot"], physical_rates(code, el)[0]))
            d = d2
    # varpi and Omega are undefined at e = 0 or i = 0: hold their rates at the table's there, and fit again
    e = math.hypot(d["k"], d["h"]); s = math.hypot(d["p"], d["q"])
    if (e < LOCK_E or s < LOCK_SIN_I) and not model.forced:
        wd, od = physical_rates(code, el)
        model = Model(code, frame, retro, 0, model.forced, model.triton, wd if e < LOCK_E else None,
                      od if (s < LOCK_SIN_I and not model.triton) else None)
        d = fit(model, d, t, H)
    ang, km = errors(model, d, t, H)
    log("  %-9s 0 terms: %s" % (el["name"], describe(code, ang, km, d["a"])))
    while model.nterms < MAX_TERMS and needs_term(code, ang, km, d["a"]):
        period, sa, ca = strongest_term(model, d, t, H)
        m2 = Model(code, frame, retro, model.nterms + 1, model.forced, model.triton, model.lock_wdot, model.lock_odot)
        d2 = dict(d); j = model.nterms
        d2.update({"A%d" % j: sa, "B%d" % j: ca, "f%d" % j: 1.0 / period})
        d2 = fit(m2, d2, t, H)
        f2 = d2["f%d" % j]
        if not (TERM_PERIODS[0] <= 1.0 / f2 <= TERM_PERIODS[1]):
            log("  %-9s a term at %.1f d left the allowed periods, not used" % (el["name"], 1.0 / f2))
            break
        a2, k2 = errors(m2, d2, t, H)
        if worst(code, a2, k2, d2["a"]) >= worst(code, ang, km, d["a"]):
            log("  %-9s a term at %.1f d makes it no better, not used" % (el["name"], 1.0 / f2))
            break
        model, d, ang, km = m2, d2, a2, k2
        log("  %-9s %d term%s: %s (%s)" % (el["name"], model.nterms, "" if model.nterms == 1 else "s", describe(code, ang, km, d["a"]),
                                           terms_text(model, d)))
    return model, d


def describe(code, ang, km, a):
    s = stats(ang)
    return "median %.3f p95 %.3f max %.3f deg, max %.0f km (%.2f %% of a)" % (s[0], s[1], s[2], km.max(), 100 * km.max() / a)


def terms_text(model, d):
    return ", ".join("%.2f deg at %.1f d" % (math.hypot(d["A%d" % j], d["B%d" % j]), 1.0 / d["f%d" % j]) for j in range(model.nterms))


def table_check(code, el, d):
    """The differences from the table that are too large, and not among TABLE_EXCEPTIONS."""
    e = math.hypot(d["k"], d["h"])
    s = math.hypot(d["p"], d["q"])
    i = math.degrees(math.asin(min(1.0, s)))
    if el["i"] > 90:
        i = 180 - i
    bad = []
    skip = TABLE_EXCEPTIONS.get(code, set())
    if "a" not in skip and abs(d["a"] - el["a"]) > TABLE_A * el["a"]:
        bad.append("a %.1f km (table %.1f)" % (d["a"], el["a"]))
    if "e" not in skip and abs(e - el["e"]) > TABLE_E:
        bad.append("e %.4f (table %.4f)" % (e, el["e"]))
    if "i" not in skip and abs(i - el["i"]) > TABLE_I:
        bad.append("i %.3f deg (table %.3f)" % (i, el["i"]))
    return bad


# ---------------------------------------------------------------------------------------------------------------------------------------
# the Kotlin file and the check file


def _f(x):
    return repr(float(x))


def kotlin(fits, radii, stats_lines):
    """The text of MoonsData.kt for [fits]: a list of (moon tuple, model, params, frame)."""
    blocks = []
    for (code, mid, name, planet, _), model, d in fits:
        kind, ra, dec = model.frame
        terms = []
        for j in range(model.nterms):
            terms += [d["A%d" % j], d["B%d" % j], d["f%d" % j]]
        forced = "doubleArrayOf(%s, %s, %s)" % (_f(d["kf"]), _f(d["hf"]), _f(d["wfdot"])) if model.forced else "null"
        blocks.append(
            '        Elements(\n'
            '            id = "%s", name = "%s", planet = "%s", radiusKm = %s,\n'
            '            frame = Frame.%s, poleRaDeg = %s, poleDecDeg = %s, retrograde = %s, nodeFollowsNeptune = %s,\n'
            '            aKm = %s, k = %s, h = %s, varpiDotDegPerDay = %s,\n'
            '            p = %s, q = %s, nodeDotDegPerDay = %s,\n'
            '            lambda0Deg = %s, nDegPerDay = %s,\n'
            '            terms = doubleArrayOf(%s),\n'
            '            forced = %s,\n'
            '        ),' % (mid, name, planet, _f(radii[code]), kind, _f(ra), _f(dec), str(model.retrograde).lower(),
                           str(model.triton).lower(), _f(d["a"]), _f(d["k"]), _f(d["h"]), _f(d["wdot"]), _f(d["p"]), _f(d["q"]),
                           _f(d["odot"]), _f(d["l0"]), _f(d["n"]), ", ".join(_f(x) for x in terms), forced))
    return KOTLIN_HEAD % ("\n".join("// " + s for s in stats_lines), _f(radii["301"])) + "\n".join(blocks) + "\n    )\n}\n"


KOTLIN_HEAD = """package com.cosmicapex.astro

// GENERATED by tools/make_moons.py. Do not edit by hand: change the script and run it again.
// The orbits of the major moons of Mars, Jupiter, Saturn, Uranus and Neptune: simple models fitted to JPL Horizons' positions (from the
// planet's centre, ICRF, in UT) every 572 minutes from 2000 to 2050, starting from JPL's "Planetary Satellite Mean Elements"
// (https://ssd.jpl.nasa.gov/sats/elem/). The radii are from JPL's "Planetary Satellite Physical Parameters"
// (https://ssd.jpl.nasa.gov/sats/phys_par/). The model and its parameters are described in Moons.kt and in tools/make_moons.py.
// Errors seen from the planet against Horizons, 2000-2050 (median / largest, degrees):
%s

internal object MoonsData {
    /** The Moon's mean radius, km. */
    const val MOON_RADIUS_KM = %s

    /** The plane a moon's elements are measured in. */
    enum class Frame { LAPLACE, ECLIPTIC, URANUS, NEPTUNE }

    /**
     * One moon's fitted elements, in its reference plane, at J2000 (days t from J2000 in UTC): the e-vector (k, h) = e (cos varpi,
     * sin varpi) turning at varpiDot; the plane (p, q) = sin i (sin Omega, cos Omega) turning at nodeDot (Triton: Neptune's N); the mean
     * longitude lambda0 + n t plus the terms, triples (A, B, f): A sin(2 pi f t) + B cos(2 pi f t) degrees, f in cycles per day; Hyperion's
     * forced e-vector (kf, hf, its rate in deg/day).
     */
    class Elements(
        val id: String, val name: String, val planet: String, val radiusKm: Double,
        val frame: Frame, val poleRaDeg: Double, val poleDecDeg: Double, val retrograde: Boolean, val nodeFollowsNeptune: Boolean,
        val aKm: Double, val k: Double, val h: Double, val varpiDotDegPerDay: Double,
        val p: Double, val q: Double, val nodeDotDegPerDay: Double,
        val lambda0Deg: Double, val nDegPerDay: Double,
        val terms: DoubleArray,
        val forced: DoubleArray?,
    )

    val ALL: List<Elements> = listOf(
"""


def read_back(text):
    """The parameters of each moon as written in the Kotlin [text]: {id: dict}."""
    out = {}
    for block in re.findall(r"Elements\(\n(.*?)\n        \),", text, re.S):
        g = lambda key: re.search(r"\b%s = ([^,\n]+)" % key, block).group(1)
        mid = g("id").strip('"')
        d = {k: float(g(n)) for k, n in (("a", "aKm"), ("k", "k"), ("h", "h"), ("wdot", "varpiDotDegPerDay"), ("p", "p"), ("q", "q"),
                                          ("odot", "nodeDotDegPerDay"), ("l0", "lambda0Deg"), ("n", "nDegPerDay"))}
        terms = re.search(r"terms = doubleArrayOf\(([^)]*)\)", block).group(1)
        vals = [float(x) for x in terms.split(",") if x.strip()]
        for j in range(len(vals) // 3):
            d.update({"A%d" % j: vals[3 * j], "B%d" % j: vals[3 * j + 1], "f%d" % j: vals[3 * j + 2]})
        fm = re.search(r"forced = doubleArrayOf\(([^)]*)\)", block)
        if fm:
            kf, hf, wf = (float(x) for x in fm.group(1).split(","))
            d.update(kf=kf, hf=hf, wfdot=wf)
        d["nterms"] = len(vals) // 3
        out[mid] = d
    return out


def check_rows(jd, H, model, d, every=6):
    """Rows of the check file: times of the check series from 2000 on, every [every]th, skipping any that falls on the fit's grid."""
    rows = []
    sel = np.where(jd >= FIT[2])[0][::every]
    for i in sel:
        minutes = (jd[i] - FIT[2]) * 1440
        if abs(minutes / FIT[4] - round(minutes / FIT[4])) < 1e-6:
            continue
        m = model.position(d, np.array([jd[i] - J2000]))[0][0] if model is not None else None
        rows.append((jd[i], H[i], m))
    return rows


def check_file(rows_by_moon, stats_lines):
    out = ["# GENERATED by tools/make_moons.py: positions of the moons from their planet's centre (km, ICRF) at times between the fit's",
           "# points. x, y, z: JPL Horizons. mx, my, mz: the tool's model, which MoonsData.kt must reproduce (empty for the Moon, which",
           "# the app computes with Moon.kt). Errors against Horizons, 2000-2050 (median / largest, degrees):"]
    out += ["# " + s for s in stats_lines]
    out.append("id,jd_ut,x_km,y_km,z_km,mx_km,my_km,mz_km")
    for mid, rows in rows_by_moon:
        for jd, h, m in rows:
            ms = ",".join("%.6f" % x for x in m) if m is not None else ",,"
            out.append("%s,%.6f,%.6f,%.6f,%.6f,%s" % (mid, jd, h[0], h[1], h[2], ms))
    return "\n".join(out) + "\n"


# ---------------------------------------------------------------------------------------------------------------------------------------


def build(elements_text, radii_text, answers, log=print):
    """(Kotlin text, check file text) from the two tables and the Horizons answers {(code, 'fit'|'check'): text}."""
    els = parse_elements(elements_text)
    radii = parse_radii(radii_text)
    fits, stats_lines, rows_by_moon, problems = [], [], [], []
    titan = None
    order = sorted(MOONS, key=lambda m: m[0] == "607")          # Titan before Hyperion, whose forced vector starts on Titan's periapsis
    results = {}
    for moon in order:
        code, mid, name, planet, center = moon
        el = els[code]
        jd, H = parse_horizons(answers[(code, "fit")], code, center, FIT)
        t = jd - J2000
        model, d = fit_moon(code, el, t, H, titan, log)
        if code == "606":
            titan = (d["k"], d["h"], d["wdot"])
        ang, km = errors(model, d, t, H)
        jc, Hc = parse_horizons(answers[(code, "check")], code, center, CHECK)
        late = jc >= FIT[2]
        ac, kc = errors(model, d, jc[late] - J2000, Hc[late])
        log("  %-9s check 2000-2050: %s" % (name, describe(code, ac, kc, d["a"])))
        early = []
        for y0 in range(1800, 2000, 50):
            j0 = 2378496.5 + (y0 - 1800) * 365.2425
            sel = (jc >= j0) & (jc < j0 + 50 * 365.2425)
            a_e, _ = errors(model, d, jc[sel] - J2000, Hc[sel])
            early.append("%d-%d %.0f" % (y0, y0 + 49, a_e.max()))
        log("  %-9s before 2000, largest error (deg): %s" % (name, ", ".join(early)))
        if too_far(code, ang, km, d["a"]) or too_far(code, ac, kc, d["a"]):
            problems.append("%s is outside the limit: %s" % (name, describe(code, np.concatenate([ang, ac]), np.concatenate([km, kc]), d["a"])))
        bad = table_check(code, el, d)
        if bad:
            problems.append("%s differs from JPL's table: %s" % (name, "; ".join(bad)))
        results[code] = (moon, model, d, ang, km, jc, Hc)
    if problems:
        raise SourceError("\n  ".join(["nothing written:"] + problems))
    for moon in MOONS:
        code = moon[0]
        _, model, d, ang, km, jc, Hc = results[code]
        s = stats(ang)
        terms = (" (%s)" % terms_text(model, d)) if model.nterms else ""
        stats_lines.append("%-9s %.3f / %.3f%s" % (moon[2], s[0], s[2], terms))
        fits.append((moon, model, d))
        rows_by_moon.append((moon[1], check_rows(jc, Hc, model, d)))
    # the Moon: only Horizons, against which the app's Moon.kt is checked
    jm, Hm = parse_horizons(answers[("301", "check")], "301", "399", CHECK)
    rows_by_moon.append(("moon", check_rows(jm, Hm, None, None)))
    text = kotlin(fits, radii, stats_lines)
    # read the Kotlin back: the numbers as written must give the same positions
    back = read_back(text)
    for moon, model, d in fits:
        b = back[moon[1]]
        if b["nterms"] != model.nterms:
            raise SourceError("%s: the Kotlin file has %d terms, the fit %d" % (moon[2], b["nterms"], model.nterms))
        jd, H = parse_horizons(answers[(moon[0], "fit")], moon[0], moon[4], FIT)
        v1, _ = model.position(d, jd - J2000)
        v2, _ = model.position({**d, **b}, jd - J2000)
        if np.max(np.linalg.norm(v1 - v2, axis=1)) > 1e-6:
            raise SourceError("%s: the Kotlin file's numbers give other positions" % moon[2])
    return text, check_file(rows_by_moon, stats_lines)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", required=True, help="directory for the downloaded tables and answers, outside the repository")
    ap.add_argument("--refresh", action="store_true", help="download everything again")
    ap.add_argument("--out", default=os.path.join(APP, "MoonsData.kt"))
    ap.add_argument("--check-out", default=os.path.join(TEST_RESOURCES, "moons_check.csv"))
    args = ap.parse_args()
    os.makedirs(args.data, exist_ok=True)
    try:
        elements_text = cached(args.data, "elements.html", ELEMENTS_URL, args.refresh)
        radii_text = cached(args.data, "physical.html", PHYSICAL_URL, args.refresh)
        answers = {}
        for code, _, _, _, center in MOONS:
            answers[(code, "fit")] = cached(args.data, "h%s_fit.txt" % code, horizons_url(code, center, FIT), args.refresh, 1.5)
            answers[(code, "check")] = cached(args.data, "h%s_check.txt" % code, horizons_url(code, center, CHECK), args.refresh, 1.5)
        answers[("301", "check")] = cached(args.data, "h301_check.txt", horizons_url("301", "399", CHECK), args.refresh, 1.5)
        for (code, kind), text in sorted(answers.items()):
            src = re.search(r"Target body name:.*\{source: ([^}]+)\}", text)
            if kind == "fit":
                print("Horizons %s: ephemeris %s" % (code, src.group(1) if src else "?"))
        kt, csv = build(elements_text, radii_text, answers)
    except SourceError as e:
        sys.exit("make_moons: " + str(e))
    write_atomic(args.out, kt)
    write_atomic(args.check_out, csv)
    print("wrote %s and %s" % (args.out, args.check_out))


if __name__ == "__main__":
    main()
