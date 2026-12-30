#!/usr/bin/env python3
"""
Writes app/src/main/java/com/cosmicapex/astro/SkyObjectsData.kt: the giant stars that the Sky view adds to its bright stars, the
measured angular diameters and spectral types of all the stars it draws, and the star clusters and nebulae seen with the naked eye (the rule
and its sources are in tools/deep_sky.py).

A giant here is a star that can be seen with the naked eye (V <= 6.0 in the Hipparcos Catalogue) and whose radius is at least 100 times
the Sun's: its measured angular diameter times its distance. The sources, each a catalogue at VizieR (CDS, Strasbourg; when it does not
answer, its mirror at the Harvard-Smithsonian Center for Astrophysics), except the last two:

  I/239   The Hipparcos and Tycho Catalogues (ESA 1997): HIP, V magnitude, HD number, parallax and its error.
  I/311   Hipparcos, the New Reduction (van Leeuwen 2007): position at epoch 1991.25, proper motion, parallax and its error. Each star gets
          the parallax of the two with the smaller formal error, as StarFacts.kt does for the 103 bright stars.
  II/345  JMMC Measured stellar Diameters Catalogue (JMDC, Duvert 2016; Chelli et al. 2016, arXiv:1604.07700): direct measurements
          only (optical and intensity interferometry, lunar occultations). Matched to a Hipparcos star by position (MATCH_ARCSEC).
  V/50    The Bright Star Catalogue, 5th revised edition (Hoffleit & Warren 1991): HR number, Bayer and Flamsteed designation, spectral type.
  B/gcvs  General Catalogue of Variable Stars (Samus et al., GCVS 5.1): variable-star names, matched by position.
  VI/42   Identification of a Constellation From Position (Roman 1987): the IAU boundaries, at equinox B1875.
  The IAU Working Group on Star Names' list of names (https://exopla.net/star-names/modern-iau-star-names/), by HIP number.
  The IAU's list of the 88 constellations, with abbreviations and genitives (https://www.iau.org/IAU/IAU/Astronomy-FAQs/Constellations.aspx).

For the clusters and nebulae (tools/deep_sky.py):

  J/A+A/504/681   Integrated magnitudes of 650 open clusters (Kharchenko et al. 2009): V = I(M.V) + DM(V).
  J/AN/325/740, J/A+A/440/403   The COCD's stars (Kharchenko et al. 2004, 2005): each cluster's members with their probabilities, V < 7.
  J/A+A/686/A42   Improving the open cluster census. III (Hunt & Reffert 2024): the clusters, their type, reliability, distance, ages and
                  radii, among them r50J and the number of stars within the Jacobi radius.
  J/A+A/331/81    The Hyades' members (Perryman et al. 1998), with their Hipparcos V from I/239.
  Harris' catalogue of Milky Way globular clusters, 2010 edition (https://physics.mcmaster.ca/~harris/mwgc.dat): position, V_t, r_h.
  Baumgardt's globular cluster database, version 4 (https://people.smp.uq.edu.au/HolgerBaumgardt/globular/orbits_table.txt): distances.
  SIMBAD (TAP; CDS, else its mirror at IDIA): the clusters' and nebulae's identifiers, for the titles, the Messier numbers and the search.

Which measurement of a star's diameter is used: only one with a published error (JMDC leaves the error out when a measurement is in
doubt) and made in a band from U to K (in the thermal infrared, L to Q, a cool giant's dust shell and molecular layers are measured
instead of its surface; JMDC's band code says which), and of those a limb-darkened diameter in the H or K band if there is one (red giants look larger in visible light, where molecules
absorb, so the near infrared is closest to the photosphere), else the limb-darkened diameter with the smallest error, else the uniform-disc
diameter with the smallest error. A measurement flagged in JMDC as one whose identifier is not precise enough (usually a component of a
close double star) is not used.

A giant's name is its IAU name; else its Bayer or Flamsteed designation written out with the genitive ("Pi Aurigae", "119 Tauri"); else
its variable-star name, written the same way ("R Doradus"); else its HR number. Its constellation is the one its position lies in.

The downloads are kept in --data DIR (outside the repository) and read from there on the next run; --refresh downloads them again. The
output is written atomically and only when every check has passed.

Usage: tools/make_sky_objects.py --data DIR [--refresh] [--accept-changed-source] [--out path]
"""
import argparse, html, math, os, re, sys, urllib.error, urllib.parse, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from atomic import write_atomic
import deep_sky

HERE = os.path.dirname(os.path.abspath(__file__))
APP = os.path.join(HERE, "..", "app", "src", "main", "java", "com", "cosmicapex", "astro")
VIZIER = ["https://vizier.cds.unistra.fr/viz-bin/asu-tsv", "https://vizier.cfa.harvard.edu/viz-bin/asu-tsv"]
WGSN = "https://exopla.net/star-names/modern-iau-star-names/"
IAU_CONSTELLATIONS = "https://www.iau.org/IAU/IAU/Astronomy-FAQs/Constellations.aspx"
USER_AGENT = "cosmic-apex-tools/1.0 (catalogue download)"
SIMBAD_TAP = ["https://simbad.cds.unistra.fr/simbad/sim-tap/sync", "https://simbad.idia.ac.za/simbad/sim-tap/sync"]
HARRIS = "https://physics.mcmaster.ca/~harris/mwgc.dat"
BAUMGARDT = "https://people.smp.uq.edu.au/HolgerBaumgardt/globular/orbits_table.txt"

NAKED_EYE_V = 6.0              # the faintest star the Sky view adds
GIANT_RSUN = 100.0             # the smallest radius, in solar radii, that makes a star a giant here
MATCH_ARCSEC = 30.0            # how close a JMDC position must be to a Hipparcos star
GCVS_ARCSEC = 10.0             # how close a GCVS position must be: closer, as a faint variable can lie near a bright star
RSUN_PER_AU = 149597870.7 / 695700.0   # the AU (IAU 2012 B2) over the nominal solar radius (IAU 2015 B3): 215.032
EPOCH_SHIFT_YEARS = 2000.0 - 1991.25   # Hipparcos positions are at epoch J1991.25; the app's are at J2000
METHODS = {1: "optical interferometry", 2: "lunar occultation", 3: "intensity interferometry"}
BAND_LETTERS = "UBVRIJHKLMNQ"
OPTICAL_TO_K = range(1, 9)     # the band codes from U to K: in L, M, N and Q a cool giant's dust and molecules hide its surface

# rows each source had on 2026-12-29; a different count stops the run unless --accept-changed-source
EXPECTED_ROWS = {"hip97": 8789, "hip07": 23268, "jmdc": 2013, "bsc": 9110, "gcvs": 60894, "vi42": 357,
                 "k09": 650, "csoca": 1248, "k05b": 178, "hr24": 7167, "perryman": 282, "hyades_hip": 134}
# what the deep-sky rule gave on 2026-12-30 (PLAN_DEL2.md, version 3): a different count stops the run unless --accept-changed-source
EXPECTED_DEEP_SKY = {"k09_bright": 137, "matched": 121, "kept": 88, "open": 86, "globular": 8, "nebula": 2}

# JMDC bibcodes that are misspelt, checked by hand. "1997AJ....112.294D" (15 rows, carbon stars, each with a limb-darkened diameter) is
# AJ volume 112, page 294, first author D: volume 112 is 1996's, and that page begins Dyck, van Belle & Benson 1996, "Angular Diameters
# and Effective Temperatures of Carbon Stars" (doi:10.1086/118014, Crossref). The rows with 1996AJ....112..294D are for 12 of the same
# stars, 10 of them with the same uniform disc and error.
BIBCODE_FIXES = {"1997AJ....112.294D": "1996AJ....112..294D"}


def bibcode(s):
    """A JMDC bibcode, with BIBCODE_FIXES applied; None for the catalogue's empty one of dots. Raises SourceError when it is not 19 characters."""
    b = s.strip()
    if not b.strip("."):
        return None
    b = BIBCODE_FIXES.get(b, b)
    if len(b) != 19:
        raise SourceError("JMDC bibcode %r is not the 19 characters of a bibcode: check it and add it to BIBCODE_FIXES" % s)
    return b


# stars whose JMDC diameter is not used, checked by hand, with the reason
NOT_USED = {
    24608: "Capella is two giants of nearly the same luminosity, 79.5 and 72.1 times the Sun's, in a 104-day orbit (Torres et al. 2009, "
           "arXiv:0906.0977): a single disc fitted to both is neither star's size. StarFacts gives the radii from that paper instead.",
}

GREEK = {"Alp": "Alpha", "Bet": "Beta", "Gam": "Gamma", "Del": "Delta", "Eps": "Epsilon", "Zet": "Zeta", "Eta": "Eta", "The": "Theta",
         "Iot": "Iota", "Kap": "Kappa", "Lam": "Lambda", "Mu": "Mu", "Nu": "Nu", "Xi": "Xi", "Omi": "Omicron", "Pi": "Pi", "Rho": "Rho",
         "Sig": "Sigma", "Tau": "Tau", "Ups": "Upsilon", "Phi": "Phi", "Chi": "Chi", "Psi": "Psi", "Ome": "Omega"}
SUPERSCRIPT = str.maketrans("0123456789", "⁰¹²³⁴⁵⁶⁷⁸⁹")


class SourceError(RuntimeError):
    pass


# ---------------------------------------------------------------------------------------------------------------------------- downloads

def vizier_query(source, columns, constraints=()):
    """The query string of an asu-tsv request for [columns] of the VizieR table [source], with [constraints] as (column, condition)."""
    q = [("-source", source), ("-out", ",".join(columns)), ("-out.max", "unlimited")]
    q += list(constraints)
    return urllib.parse.urlencode(q, safe=",/<=>")


def download(urls, timeout=180):
    """The bytes of the first of [urls] that answers; raises SourceError listing every failure."""
    errors = []
    for u in urls:
        try:
            req = urllib.request.Request(u, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return r.read()
        except (OSError, urllib.error.URLError, ValueError) as e:
            errors.append("%s: %s" % (u.split("?")[0], getattr(e, "reason", None) or e))
    raise SourceError("no server answered: " + "; ".join(errors))


def download_post(urls, fields, timeout=180):
    """The bytes of the first of [urls] that answers a POST of the form [fields]; raises SourceError listing every failure."""
    data = urllib.parse.urlencode(fields).encode()
    errors = []
    for u in urls:
        try:
            req = urllib.request.Request(u, data=data, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return r.read(), u
        except (OSError, urllib.error.URLError, ValueError) as e:
            errors.append("%s: %s" % (u, getattr(e, "reason", None) or e))
    raise SourceError("no server answered: " + "; ".join(errors))


def simbad(data_dir, name, adql, refresh):
    """
    SIMBAD's TSV answer to [adql], kept as [name].tsv with the query beside it ([name].adql): asked again when the query has changed (the
    clusters kept by the rule are what is asked) or [refresh] is set. The server that answered is written to [name].from.
    """
    path = os.path.join(data_dir, name)
    old = None
    if os.path.exists(path + ".adql"):
        with open(path + ".adql", encoding="utf-8") as f:
            old = f.read()
    if refresh or old != adql or not os.path.exists(path + ".tsv"):
        raw, url = download_post(SIMBAD_TAP, {"REQUEST": "doQuery", "LANG": "ADQL", "FORMAT": "tsv", "QUERY": adql})
        write_atomic(path + ".tsv", raw)
        write_atomic(path + ".adql", adql.encode("utf-8"))
        write_atomic(path + ".from", url.encode("utf-8"))
        print("asked SIMBAD at %s for %s (%d bytes)" % (url, name, len(raw)))
    with open(path + ".tsv", "rb") as f:
        return f.read().decode("utf-8", errors="replace")


def cached(data_dir, name, urls, refresh):
    """The text of [name] in [data_dir], downloaded from [urls] first when it is missing or [refresh] is set."""
    path = os.path.join(data_dir, name)
    if refresh or not os.path.exists(path):
        raw = download(urls)
        write_atomic(path, raw)
        print("downloaded %s (%d bytes)" % (name, len(raw)))
    with open(path, "rb") as f:
        return f.read().decode("utf-8", errors="replace")


def vizier_rows(text, columns):
    """
    The data rows of a VizieR asu-tsv answer as dicts of stripped strings, for exactly [columns] in that order. Raises SourceError for an
    answer that reports an error, has other columns, or has no data section.
    """
    lines = text.split("\n")
    for ln in lines:
        if ln.startswith("#INFO") and "Error" in ln:
            raise SourceError("VizieR reported: " + ln.strip())
    body = [ln for ln in lines if ln and not ln.startswith("#")]
    if len(body) < 3:
        raise SourceError("the VizieR answer has no table")
    head = body[0].rstrip("\r").split("\t")
    if head != list(columns):
        raise SourceError("the VizieR answer has the columns %s, %s expected" % (head, list(columns)))
    if not set(body[2].strip()) <= set("-\t "):
        raise SourceError("the VizieR answer has no dashed line under its header")
    rows = []
    for ln in body[3:]:
        c = ln.rstrip("\r").split("\t")
        if len(c) != len(columns):
            raise SourceError("a VizieR row has %d fields, %d expected: %r" % (len(c), len(columns), ln[:120]))
        rows.append({k: v.strip() for k, v in zip(columns, c)})
    return rows


def num(s):
    """A float, or None for an empty field."""
    s = s.strip()
    return float(s) if s else None


def check_count(name, rows, accept):
    want = EXPECTED_ROWS[name]
    if len(rows) != want:
        msg = "%s has %d rows, %d expected" % (name, len(rows), want)
        if not accept:
            raise SourceError(msg + ". The source has changed: check it, then run again with --accept-changed-source and update EXPECTED_ROWS")
        print("WARNING, accepted: " + msg)


# ---------------------------------------------------------------------------------------------------------------------------- astronomy

def j2000(ra, dec, pm_ra, pm_dec):
    """A Hipparcos position (degrees, epoch 1991.25) moved to epoch 2000 by its proper motion (mas/yr; pm_ra includes cos dec)."""
    cosd = math.cos(math.radians(dec))
    ra2 = ra + (pm_ra or 0.0) * EPOCH_SHIFT_YEARS / 3.6e6 / max(cosd, 1e-9)
    return ra2 % 360.0, dec + (pm_dec or 0.0) * EPOCH_SHIFT_YEARS / 3.6e6


def separation_arcsec(ra1, dec1, ra2, dec2):
    a1, d1, a2, d2 = map(math.radians, (ra1, dec1, ra2, dec2))
    c = math.sin(d1) * math.sin(d2) + math.cos(d1) * math.cos(d2) * math.cos(a1 - a2)
    return math.degrees(math.acos(max(-1.0, min(1.0, c)))) * 3600.0


def precess(ra, dec, jd):
    """J2000 (degrees) to the mean equator and equinox of Julian date [jd] (IAU 1976 precession, Lieske et al. 1977)."""
    t = (jd - 2451545.0) / 36525.0
    zeta = math.radians((2306.2181 * t + 0.30188 * t * t + 0.017998 * t ** 3) / 3600.0)
    z = math.radians((2306.2181 * t + 1.09468 * t * t + 0.018203 * t ** 3) / 3600.0)
    theta = math.radians((2004.3109 * t - 0.42665 * t * t - 0.041833 * t ** 3) / 3600.0)
    a, d = math.radians(ra), math.radians(dec)
    A = math.cos(d) * math.sin(a + zeta)
    B = math.cos(theta) * math.cos(d) * math.cos(a + zeta) - math.sin(theta) * math.sin(d)
    C = math.sin(theta) * math.cos(d) * math.cos(a + zeta) + math.cos(theta) * math.sin(d)
    return math.degrees(math.atan2(A, B) + z) % 360.0, math.degrees(math.asin(max(-1.0, min(1.0, C))))


B1875_JD = 2405889.258550475    # B1875.0, the equinox of the IAU boundaries (Roman 1987)


def constellation_at(ra, dec, boundaries):
    """
    The abbreviation of the constellation that the J2000 position lies in. [boundaries] are Roman's rows (RA low, RA up in hours, Dec low
    in degrees, abbreviation), in the order of the table: the first row with Dec low below the position and the RA in its range is the one.
    """
    r, d = precess(ra, dec, B1875_JD)
    h = r / 15.0
    for lo, up, dlo, abbr in boundaries:
        if dlo <= d and lo <= h < up:
            return abbr
    raise SourceError("no constellation for RA %.4f Dec %.4f" % (ra, dec))


def parallax_choice(p97, e97, p07, e07):
    """(parallax, error, True if from ESA 1997): the reduction with the smaller formal error, the new one on a tie or when the old is missing."""
    if p07 is None or e07 is None:
        if p97 is None or e97 is None:
            return None
        return p97, e97, True
    if p97 is not None and e97 is not None and e07 > e97:
        return p97, e97, True
    return p07, e07, False


def radius_rsun(theta_mas, plx_mas):
    """The radius in solar radii of a star of angular diameter [theta_mas] at parallax [plx_mas]: half the angle times the distance."""
    return theta_mas / 2.0 / plx_mas * RSUN_PER_AU


LD_OVER_UD = (0.95, 1.25)      # how much larger a limb-darkened diameter can be than the uniform disc of the same measurement


def ld_plausible(ld, ud):
    """
    False when a JMDC row gives both diameters and the limb-darkened one is not LD_OVER_UD times the uniform disc. Limb darkening makes a
    star look smaller as a uniform disc, by a few percent and at most some 15 % for a cool giant in visible light. JMDC holds the
    conversion factor (about 1.02) in place of the limb-darkened diameter for one paper (van Belle et al. 2009, 2009MNRAS.394.1925V: 74
    rows, Deneb's 1.017 next to its uniform disc of 2.285 mas); such a value is not used, and the row's uniform disc is.
    """
    if ld is None or ud is None:
        return True
    return LD_OVER_UD[0] <= ld / ud <= LD_OVER_UD[1]


def choose_diameter(measurements):
    """
    The measurement used for a star, from its JMDC rows (dicts with ld, ud, err, band_code, sinpe): only rows with an error, a band from
    U to K and without the imprecise-identifier flag; a limb-darkened diameter in H or K first, then the limb-darkened one with the smallest error, then the
    uniform disc with the smallest error. None when no row qualifies. Ties go to the row that comes first in the catalogue.
    """
    ok = [m for m in measurements if m["err"] is not None and m["err"] > 0 and not m["sinpe"] and m["band_code"] in OPTICAL_TO_K]
    for pick in (lambda m: m["ld"] is not None and m["band_code"] in (7, 8),
                 lambda m: m["ld"] is not None,
                 lambda m: m["ud"] is not None):
        c = [m for m in ok if pick(m)]
        if c:
            return min(c, key=lambda m: m["err"])
    return None


def band_text(code):
    """
    The band of a JMDC measurement as the card says it ("the K band"), from the catalogue's band code (1 for U up through Q); None when
    the catalogue gives none. The free-text band column ("2.2mu", "550..850nm", "H,K") is not read: its forms are too many to trust.
    """
    if code is None:
        return None
    if not 1 <= code <= len(BAND_LETTERS):
        raise ValueError("band code out of range: %r" % code)
    return "the %s band" % BAND_LETTERS[code - 1]


def colour_group(sptype):
    """"red", "yellow" or "blue-white" from a spectral type: O, B, A blue-white; F, G yellow; K, M and the carbon and S stars red."""
    t = re.sub(r"^(sd|[a-z])+", "", sptype.strip())
    if not t:
        raise ValueError("no spectral class in %r" % sptype)
    c = t[0]
    if c in "OBA":
        return "blue-white"
    if c in "FG":
        return "yellow"
    if c in "KMCNRS":
        return "red"
    raise ValueError("spectral class not understood: %r" % sptype)


BSC_CLASS_0 = re.compile(r"^([OBAFGKM]\d(?:\.\d+)?)0(?=[a-z:+]|$)")


def bsc_spectral_type(s):
    """
    A BSC spectral type as the card shows it, None for an empty one. The BSC writes luminosity class 0 (a hypergiant) straight after the
    subtype, "G20e" for Rho Cassiopeiae and "G40" for V509 Cassiopeiae, which reads as a type G20; a subtype is one digit (with an optional
    fraction), so a 0 after it can only be the class, and a space is put before it: "G2 0e". Nothing else is changed.
    """
    t = s.strip()
    return BSC_CLASS_0.sub(r"\1 0", t) if t else None


# ------------------------------------------------------------------------------------------------------------------------------- names

BSC_NAME = re.compile(r"(\d+)?\s*(%s)?(\d)?\s*([A-Z][A-Za-z]{2})" % "|".join(sorted(GREEK, key=len, reverse=True)))


def bsc_designation(name, genitives):
    """
    A BSC name ("58Alp Ori", "35Pi Aur", "119 Tau", "4Omi1Ori") written out: the Bayer letter if there is one ("Omicron¹ Orionis"), else
    the Flamsteed number ("119 Tauri"). None for an empty name. Raises ValueError for a name it cannot read or an unknown constellation.
    """
    s = name.strip()
    if not s:
        return None
    m = BSC_NAME.fullmatch(s)
    if not m:
        raise ValueError("BSC name not understood: %r" % name)
    flam, greek, sup, con = m.groups()
    if con not in genitives:
        raise ValueError("unknown constellation %r in %r" % (con, name))
    if greek:
        return "%s%s %s" % (GREEK[greek], (sup or "").translate(SUPERSCRIPT), genitives[con])
    if flam:
        return "%s %s" % (flam, genitives[con])
    raise ValueError("BSC name has neither a Bayer letter nor a number: %r" % name)


GCVS_LETTERS = re.compile(r"(V0*(\d{3,4})|[A-Za-z]|[R-Z][R-Z]|[A-HK-Q][A-HK-Z])\s+([A-Z][A-Za-z]{2})")


def gcvs_designation(name, genitives):
    """
    A GCVS name written out with the genitive: a letter name ("R Dor", "UU Aur", "l Car") or a V number, without the zero that GCVS 5.1
    pads it with ("V0460 Cyg" is V460 Cygni). None for a Greek-letter or other designation.
    """
    m = GCVS_LETTERS.fullmatch(name.strip())
    if not m:
        return None
    letters = "V" + m.group(2) if m.group(2) else m.group(1)
    con = m.group(3)
    if con not in genitives:
        raise ValueError("unknown constellation %r in GCVS name %r" % (con, name))
    return "%s %s" % (letters, genitives[con])


def sexagesimal(s, hours):
    """'05 55 10.30' or '+07 24 25.4' to degrees ([hours]: the value is in hours)."""
    p = s.split()
    sign = -1.0 if p[0].startswith("-") else 1.0
    v = abs(float(p[0])) + (float(p[1]) / 60 if len(p) > 1 else 0) + (float(p[2]) / 3600 if len(p) > 2 else 0)
    return sign * v * (15.0 if hours else 1.0)


def wgsn_names(text):
    """
    {HIP: [(IAU name, designation)]} from the WGSN's page: the table's rows with a HIP number. Two names can share a HIP number when they
    are for two stars of a double that Hipparcos did not separate (Izar and Pulcherrima, HR 5506 and HR 5505); [iau_name] tells them apart.
    """
    out = {}
    head, seen = None, False
    for r in re.findall(r"<tr[^>]*>(.*?)</tr>", text, re.S):
        cells = [html.unescape(re.sub(r"<[^>]+>", "", c)).strip() for c in re.findall(r"<t[dh][^>]*>(.*?)</t[dh]>", r, re.S)]
        if not cells:
            continue
        if cells[0] == "proper names":
            # the page's second table (names of stars without a HIP number) has no HIP and Designation columns
            head = cells if "HIP" in cells and "Designation" in cells else None
            seen = seen or head is not None
            continue
        if head is None:
            continue
        hip = cells[head.index("HIP")]
        if hip.isdigit():
            out.setdefault(int(hip), []).append((cells[0], cells[head.index("Designation")]))
    if not seen:
        raise SourceError("the WGSN page has no table headed 'proper names' with HIP numbers")
    return out


def iau_name(names, hip, hr):
    """The IAU name of the star HIP [hip], HR [hr] (None if it has none). Raises SourceError when the HR number cannot settle two names."""
    c = names.get(hip, [])
    if len(c) > 1:
        c = [x for x in c if hr is not None and x[1] == "HR %d" % hr]
        if len(c) != 1:
            raise SourceError("HIP %d has %d IAU names and the HR number %s does not pick one" % (hip, len(names[hip]), hr))
    return c[0][0] if c else None


def iau_constellations(text):
    """{abbreviation: (name, genitive)} from the IAU's page, which must list 88."""
    def first(cell):
        parts = [html.unescape(p).strip() for p in re.split(r"<[^>]+>", cell)]
        parts = [p for p in parts if p]
        return parts[0].split("\n")[0].strip() if parts else ""
    out = {}
    for r in re.findall(r"<tr[^>]*>(.*?)</tr>", text, re.S):
        c = re.findall(r"<td[^>]*>(.*?)</td>", r, re.S)
        if len(c) >= 5:
            out[first(c[2])] = (first(c[1]), first(c[4]))
    if len(out) != 88:
        raise SourceError("the IAU page lists %d constellations, 88 expected" % len(out))
    return out


# ----------------------------------------------------------------------------------------------------------------------------- the app

def app_stars(path):
    """[(name, HIP)] of the bright stars in StarFacts.kt, which must be 103."""
    with open(path, encoding="utf-8") as f:
        s = f.read()
    rows = [(n, int(h)) for n, h in re.findall(r'"([^"]+)" to Parallax\((\d+),', s)]
    if len(rows) != 103:
        raise SourceError("%s has %d parallaxes, 103 expected" % (path, len(rows)))
    return rows


def kt(s):
    if s is None:
        return "null"
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$") + '"'


# -------------------------------------------------------------------------------------------------------------------------------- main

def load(data_dir, refresh, accept):
    """All the sources, parsed and counted."""
    def viz(name, source, columns, constraints=()):
        q = vizier_query(source, columns, constraints)
        urls = [u + "?" + q for u in VIZIER]
        try:
            rows = vizier_rows(cached(data_dir, name + ".tsv", urls, refresh), columns)
        except SourceError as e:
            # a mirror sometimes answers with an empty table: ask once more before giving up
            print("%s: %s; downloading it again" % (name, e))
            rows = vizier_rows(cached(data_dir, name + ".tsv", urls, True), columns)
        check_count(name, rows, accept)
        return rows
    src = {
        "hip97": viz("hip97", "I/239/hip_main", ["HIP", "Vmag", "HD", "RAICRS", "DEICRS", "pmRA", "pmDE", "Plx", "e_Plx"], [("Vmag", "<6.5")]),
        "hip07": viz("hip07", "I/311/hip2", ["HIP", "RArad", "DErad", "pmRA", "pmDE", "Plx", "e_Plx", "Hpmag"], [("Hpmag", "<7.5")]),
        "jmdc": viz("jmdc", "II/345/jmdc", ["ID1", "ID2", "UDdiam", "LDdiam", "e_LDdiam", "Band", "Method", "BandCode", "BibCode", "SINPE", "_RA", "_DE"]),
        "bsc": viz("bsc", "V/50/catalog", ["HR", "Name", "HD", "Vmag", "SpType"]),
        "gcvs": viz("gcvs", "B/gcvs/gcvs_cat", ["GCVS", "RAJ2000", "DEJ2000"]),
        "vi42": viz("vi42", "VI/42/data", ["RA_low", "RA_up", "DE_low", "const"]),
    }
    src["wgsn"] = wgsn_names(cached(data_dir, "wgsn.html", [WGSN], refresh))
    src["iau"] = iau_constellations(cached(data_dir, "iau_constellations.html", [IAU_CONSTELLATIONS], refresh))
    # the clusters and nebulae
    src["k09"] = viz("k09", "J/A+A/504/681/catalog", ["COCD", "Name", "Dist", "DM(V)", "I(M.V)", "_RA.icrs", "_DE.icrs"])
    src["csoca"] = viz("csoca", "J/AN/325/740/csoca", ["Seq", "HIP", "Vmag", "Pkin", "Pph", "Psp"], [("Vmag", "<7")])
    src["k05b"] = viz("k05b", "J/A+A/440/403/stars", ["Cluster", "HIP", "Vmag", "Pkin", "Pph", "Psp"], [("Vmag", "<7")])
    src["hr24"] = viz("hr24", "J/A+A/686/A42/clusters", ["Name", "AllNames", "Type", "CST", "RA_ICRS", "DE_ICRS", "r50", "Plx", "e_Plx",
                                                          "dist50", "CMDCl50", "logAge16", "logAge84", "r50J", "r50Jpc", "NJ",
                                                          "_RA.icrs", "_DE.icrs"])
    src["perryman"] = viz("perryman", "J/A+A/331/81/table2", ["HIP", "Dist", "Memb"])
    hy = deep_sky.hyades_members(src["perryman"])
    src["hyades_hip"] = viz("hyades_hip", "I/239/hip_main", ["HIP", "Vmag"], [("HIP", ",".join(str(h) for h in hy))])
    src["harris"] = cached(data_dir, "mwgc.dat", [HARRIS], refresh)
    src["baumgardt"] = cached(data_dir, "orbits_table.txt", [BAUMGARDT], refresh)
    return src


def deep_sky_sources(src, data_dir, refresh):
    """The parsed sources of the deep-sky objects, SIMBAD's answers apart (deep_sky.build asks for them once it knows the clusters)."""
    members = {}
    for name, key in (("csoca", "Seq"), ("k05b", "Cluster")):
        for r in src[name]:
            if r["Vmag"]:
                members.setdefault(int(r[key]), []).append((float(r["Vmag"]), num(r["Pkin"]) or 0.0, num(r["Pph"]) or 0.0,
                                                            int(r["Psp"]) if r["Psp"] else 0))
    vmag = {int(r["HIP"]): float(r["Vmag"]) for r in src["hyades_hip"] if r["Vmag"]}

    def fetch(names):
        ids, nm = deep_sky.simbad_queries(names)
        return deep_sky.simbad_objects(deep_sky.simbad_tsv(simbad(data_dir, "simbad_ids", ids, refresh)),
                                       deep_sky.simbad_tsv(simbad(data_dir, "simbad_names", nm, refresh)))
    return {"k09": src["k09"], "members": members, "hr24": src["hr24"], "hyades_v": deep_sky.hyades_v(src["perryman"], vmag),
            "harris": deep_sky.harris(src["harris"]), "baumgardt": deep_sky.baumgardt(src["baumgardt"]), "simbad": fetch}


def build(src, app):
    """The giants and the per-star data, with a report of what was checked."""
    report = []
    hip07 = {int(r["HIP"]): r for r in src["hip07"]}
    stars = {}
    for r in src["hip97"]:
        h = int(r["HIP"])
        # a few stars of the 1997 catalogue are not in the new reduction (or are fainter than its cut here): they keep the old values
        n = hip07.get(h) or {"RArad": r["RAICRS"], "DErad": r["DEICRS"], "pmRA": r["pmRA"], "pmDE": r["pmDE"], "Plx": "", "e_Plx": ""}
        if not n["RArad"] or not n["DErad"]:
            continue                                                    # no position in either (the 1997 catalogue has a few)
        ra, dec = j2000(float(n["RArad"]), float(n["DErad"]), num(n["pmRA"]), num(n["pmDE"]))
        stars[h] = {"hip": h, "v": float(r["Vmag"]), "hd": int(r["HD"]) if r["HD"] else None, "ra": ra, "dec": dec,
                    "plx": parallax_choice(num(r["Plx"]), num(r["e_Plx"]), num(n["Plx"]), num(n["e_Plx"])), "in2007": h in hip07}
    # JMDC rows to Hipparcos stars by position (a coarse grid in declination keeps it quick)
    grid = {}
    for s in stars.values():
        grid.setdefault(int(math.floor(s["dec"] * 4)), []).append(s)
    meas, unmatched = {}, 0
    for r in src["jmdc"]:
        ra, dec = num(r["_RA"]), num(r["_DE"])
        if ra is None or dec is None:
            unmatched += 1
            continue
        best = None
        k = int(math.floor(dec * 4))
        for kk in (k - 1, k, k + 1):
            for s in grid.get(kk, ()):
                d = separation_arcsec(ra, dec, s["ra"], s["dec"])
                if d <= MATCH_ARCSEC and (best is None or d < best[0]):
                    best = (d, s)
        if best is None:
            unmatched += 1
            continue
        ld, ud = num(r["LDdiam"]), num(r["UDdiam"])
        if not ld_plausible(ld, ud):
            report.append("JMDC: limb-darkened %s mas not used, as it is not %.2f-%.2f times the uniform disc %s mas (%s, %s)"
                          % (r["LDdiam"], LD_OVER_UD[0], LD_OVER_UD[1], r["UDdiam"], r["ID1"], r["BibCode"]))
            ld = None
        meas.setdefault(best[1]["hip"], []).append({
            "ld": ld, "ud": ud, "err": num(r["e_LDdiam"]), "band": r["Band"],
            "band_code": int(r["BandCode"]) if r["BandCode"] else None, "method": int(r["Method"]), "bibcode": bibcode(r["BibCode"]),
            "sinpe": r["SINPE"] == "1", "id": r["ID2"] or r["ID1"]})
    report.append("JMDC: %d measurements matched to %d stars with V < 6.5; %d not matched (fainter, or no position)"
                  % (sum(len(v) for v in meas.values()), len(meas), unmatched))
    for h, why in NOT_USED.items():
        report.append("JMDC: not used for HIP %d: %s" % (h, why))
    bsc = {}
    for r in src["bsc"]:
        if r["HD"]:
            bsc.setdefault(int(r["HD"]), r)
    genitives = {a: g for a, (n, g) in src["iau"].items()}
    names_of = {a: n for a, (n, g) in src["iau"].items()}
    bounds = [(float(r["RA_low"]), float(r["RA_up"]), float(r["DE_low"]), r["const"]) for r in src["vi42"]]
    gcvs = [(r["GCVS"], sexagesimal(r["RAJ2000"], True), sexagesimal(r["DEJ2000"], False)) for r in src["gcvs"] if r["RAJ2000"] and r["DEJ2000"]]

    def diameter_of(h):
        if h in NOT_USED:
            return None
        m = choose_diameter(meas.get(h, []))
        if m is None:
            return None
        theta = m["ld"] if m["ld"] is not None else m["ud"]
        return {"mas": theta, "err": m["err"], "ld": m["ld"] is not None, "method": METHODS[m["method"]],
                "band": band_text(m["band_code"]), "bibcode": m["bibcode"], "id": m["id"]}

    def spectral(h):
        s = stars.get(h)
        b = bsc.get(s["hd"]) if s and s["hd"] else None
        return bsc_spectral_type(b["SpType"]) if b else None

    def name_of(s):
        b = bsc.get(s["hd"]) if s["hd"] else None
        iau = iau_name(src["wgsn"], s["hip"], int(b["HR"]) if b else None)
        if iau:
            return iau, "IAU"
        if b:
            d = bsc_designation(b["Name"], genitives)
            if d:
                return d, "BSC"
        near = [(separation_arcsec(ra, dec, s["ra"], s["dec"]), g) for g, ra, dec in gcvs if abs(dec - s["dec"]) < 0.1]
        near = [x for x in near if x[0] <= GCVS_ARCSEC]
        if near:
            d = gcvs_designation(min(near)[1], genitives)
            if d:
                return d, "GCVS"
        if b:
            return "HR %d" % int(b["HR"]), "HR"
        return "HIP %d" % s["hip"], "HIP"

    # the 103 bright stars: their constellations must agree with the boundaries (the app's own names), their diameters and types
    app_hips = {h: n for n, h in app}
    per_star = {}
    for n, h in app:
        if h not in stars:
            raise SourceError("%s (HIP %d) is not among the Hipparcos stars brighter than V 6.5" % (n, h))
        per_star[h] = {"diameter": diameter_of(h), "sptype": spectral(h)}
        d, (plx, eplx, old) = per_star[h]["diameter"], stars[h]["plx"]
        report.append("bright star %-12s HIP %6d  %s" % (n, h, "no usable diameter (%d rows)" % len(meas.get(h, [])) if d is None else
                      "R %7.1f  %s %.3f ± %.3f mas, %s, %s, %s, %s (JMDC id %s; %d rows)" % (
                          radius_rsun(d["mas"], plx), "LD" if d["ld"] else "UD", d["mas"], d["err"], d["method"], d["band"], d["bibcode"],
                          per_star[h]["sptype"], d["id"], len(meas.get(h, [])))))
    giants = []
    for h, s in sorted(stars.items(), key=lambda kv: kv[1]["v"]):
        if s["v"] > NAKED_EYE_V or s["plx"] is None:
            continue
        d = diameter_of(h)
        if d is None:
            continue
        plx, eplx, old = s["plx"]
        if plx <= 0:
            continue
        r = radius_rsun(d["mas"], plx)
        if r < GIANT_RSUN:
            continue
        sp = spectral(h)
        if sp is None:
            raise SourceError("giant HIP %d has no spectral type in the BSC" % h)
        if h in app_hips:
            report.append("giant already in the app: %s (HIP %d), %.0f solar radii" % (app_hips[h], h, r))
            continue
        name, how = name_of(s)
        con = constellation_at(s["ra"], s["dec"], bounds)
        giants.append({"hip": h, "name": name, "how": how, "ra": s["ra"], "dec": s["dec"], "v": s["v"], "con": names_of[con],
                       "abbr": con, "plx": plx, "eplx": eplx, "esa1997": old, "radius": r, "sptype": sp, "colour": colour_group(sp),
                       "diameter": d})
        per_star[h] = {"diameter": d, "sptype": sp}
    names = [g["name"] for g in giants] + list(app_hips.values())
    dup = sorted({x for x in names if names.count(x) > 1})
    if dup:
        raise SourceError("names used twice: %s" % dup)
    return giants, per_star, report, (bounds, names_of, stars, genitives)


def naked_eye_stars(stars):
    """The Hipparcos stars with V <= NAKED_EYE_V and a parallax, as tools/deep_sky.py takes them."""
    out = []
    for h, s in stars.items():
        if s["v"] > NAKED_EYE_V or s["plx"] is None:
            continue
        v = deep_sky.vec(s["ra"], s["dec"])
        out.append({"hip": h, "v": s["v"], "vec": v, "b": deep_sky.galactic_b(v), "plx": s["plx"][0], "eplx": s["plx"][1]})
    return out


def kotlin(giants, per_star, app, deep=None):
    out = ["package com.cosmicapex.astro\n",
           "// GENERATED by tools/make_sky_objects.py. Do not edit by hand: change the script and run it again.",
           "// Giants: Hipparcos stars with V <= %.1f (ESA 1997, VizieR I/239) whose radius is at least %.0f solar radii: the angular diameter"
           % (NAKED_EYE_V, GIANT_RSUN),
           "// measured directly (JMDC, Duvert 2016, VizieR II/345) times the distance (the Hipparcos parallax with the smaller error, ESA 1997",
           "// or van Leeuwen 2007, VizieR I/311). Spectral types: the Bright Star Catalogue (Hoffleit & Warren 1991, VizieR V/50). Names: the",
           "// IAU WGSN list, else the BSC's Bayer or Flamsteed designation, else the GCVS (VizieR B/gcvs), else the HR number. Constellations:",
           "// Roman 1987 (VizieR VI/42) and the IAU's list of the 88. %d giants not among the bright stars, diameters for %d stars.\n"
           % (len(giants), sum(1 for v in per_star.values() if v["diameter"])),
           "/**",
           " * A measured angular diameter, [mas] ± [errMas] milliarcseconds: limb-darkened ([limbDarkened]) or a uniform disc, measured by",
           " * [method] in [band] (null: the catalogue does not say), published in [bibcode] (null: JMDC gives none).",
           " */",
           "class StarDiameter(val mas: Double, val errMas: Double, val limbDarkened: Boolean, val method: String, val band: String?, val bibcode: String?)\n",
           "/**",
           " * A naked-eye giant that is not among the bright stars: its Hipparcos number, name, J2000 position (Hipparcos, moved from epoch 1991.25",
           " * by its proper motion), V magnitude, constellation and parallax in mas with its error, from ESA 1997 when [esa1997], else from van",
           " * Leeuwen 2007.",
           " */",
           "class GiantStar(val hip: Int, val name: String, val raDeg: Double, val decDeg: Double, val vmag: Double, val constellation: String,",
           "                val plxMas: Double, val errMas: Double, val esa1997: Boolean)\n"]
    if deep is not None:
        out += deep_sky.KOTLIN_CLASSES
    out += ["internal object SkyObjectsData {",
           "    val GIANTS: List<GiantStar> = listOf("]
    for g in giants:
        out.append("        GiantStar(%d, %s, %.4f, %.4f, %.2f, %s, %r, %r, %s),"
                   % (g["hip"], kt(g["name"]), g["ra"], g["dec"], g["v"], kt(g["con"]), g["plx"], g["eplx"], "true" if g["esa1997"] else "false"))
    out.append("    )\n")
    out.append("    /** Measured angular diameters by HIP number, for the bright stars that have one and for every giant. */")
    out.append("    val DIAMETERS: Map<Int, StarDiameter> = mapOf(")
    for h in sorted(per_star):
        d = per_star[h]["diameter"]
        if d:
            out.append("        %d to StarDiameter(%r, %r, %s, %s, %s, %s)," % (h, d["mas"], d["err"], "true" if d["ld"] else "false",
                                                                           kt(d["method"]), kt(d["band"]), kt(d["bibcode"])))
    out.append("    )\n")
    out.append("    /** Spectral types by HIP number (Bright Star Catalogue), for the bright stars and the giants. */")
    out.append("    val SPECTRAL_TYPES: Map<Int, String> = mapOf(")
    for h in sorted(per_star):
        if per_star[h]["sptype"]:
            out.append("        %d to %s," % (h, kt(per_star[h]["sptype"])))
    out.append("    )")
    if deep is not None:
        out += deep_sky.kotlin(*deep)
    out.append("}")
    return "\n".join(out) + "\n"


def check_deep_sky(decided, opens, globs, nebulae, accept):
    got = {"k09_bright": len(decided), "matched": sum(1 for o in decided if o["hunt"] is not None),
           "kept": sum(1 for o in decided if o["keep"]), "open": len(opens), "globular": len(globs), "nebula": len(nebulae)}
    for k, want in EXPECTED_DEEP_SKY.items():
        if got[k] != want:
            msg = "the deep-sky rule gives %d %s, %d expected" % (got[k], k, want)
            if not accept:
                raise SourceError(msg + ". Check the report, then run again with --accept-changed-source and update EXPECTED_DEEP_SKY")
            print("WARNING, accepted: " + msg)


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", required=True, help="directory for the downloaded catalogues, outside the repository")
    ap.add_argument("--refresh", action="store_true", help="download every source again")
    ap.add_argument("--accept-changed-source", action="store_true", help="go on although a row count is not the expected one")
    ap.add_argument("--out", default=os.path.join(APP, "SkyObjectsData.kt"))
    ap.add_argument("--starfacts", default=os.path.join(APP, "StarFacts.kt"))
    args = ap.parse_args(argv)
    try:
        src = load(args.data, args.refresh, args.accept_changed_source)
        app = app_stars(args.starfacts)
        giants, per_star, report, (_, _, stars, genitives) = build(src, app)
        drawn = {h for _, h in app} | {g["hip"] for g in giants}
        decided, opens, globs, nebulae, pleiades = deep_sky.build(deep_sky_sources(src, args.data, args.refresh),
                                                                  naked_eye_stars(stars), drawn, genitives, report)
        check_deep_sky(decided, opens, globs, nebulae, args.accept_changed_source)
        text = kotlin(giants, per_star, app, (opens, globs, nebulae, pleiades))
    except (SourceError, ValueError, deep_sky.DeepSkyError) as e:
        print("error: %s. Nothing was written." % e, file=sys.stderr)
        return 1
    for line in report:
        print(line)
    print("%d giants added:" % len(giants))
    for g in giants:
        d = g["diameter"]
        print("  %-22s HIP %6d  V %.2f  %-18s %-10s R %5.0f  plx %.2f ± %.2f%s  %s %.2f±%.2f mas %s %s %s  [%s]"
              % (g["name"], g["hip"], g["v"], g["con"], g["colour"], g["radius"], g["plx"], g["eplx"], " (1997)" if g["esa1997"] else "",
                 "LD" if d["ld"] else "UD", d["mas"], d["err"], d["method"], d["band"] or "-", d["bibcode"] or "-", g["how"]))
    print("%d open clusters, %d globular clusters, %d nebulae:" % (len(opens), len(globs), len(nebulae)))
    for o in opens + globs + nebulae:
        print("  %-8s %-48s V %5.2f  search: %s" % (o["id"], o["title"], o.get("v", o.get("vt")), "; ".join(o["aliases"])))
    write_atomic(args.out, text)
    print("wrote %s" % os.path.normpath(args.out))
    return 0


if __name__ == "__main__":
    sys.exit(main())
