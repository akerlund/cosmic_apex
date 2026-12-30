"""
The deep-sky objects of the Sky view that can be seen with the naked eye, for tools/make_sky_objects.py: open clusters, globular clusters
and two nebulae. Pure functions on parsed rows, unit tested offline (tools/tests/test_deep_sky.py); the downloads are make_sky_objects'.

Open clusters. Each cluster with an integrated V <= 6.0 in Kharchenko et al. 2009 (I(M.V) + DM(V)) is:
  1. matched to Hunt & Reffert 2024 (whose table also carries the 2023 columns): the cluster of the same main name if its centre lies
     within max(0.5 deg, 2 r50) of Kharchenko's, else the nearest (in units of its r50) of those listing the name among their other names
     and passing the same test. A cluster found only by another name whose distance is outside 0.5-2 times Kharchenko's is a different
     group of stars (Collinder 97); one of the same main name is kept, as Kharchenko's distance is the weaker.
  2. kept when its type is "o" (bound; arXiv:2403.05143, table 3) and it is reliable as Hunt & Reffert 2023 count it (CST >= 5 and
     CMDCl50 >= 0.5), and when it shows as a cluster: either the light left once Kharchenko's own naked-eye members (1 sigma: Pkin >= 0.61,
     Pph >= 0.61, Psp = 1) are seen as stars is at most magnitude 6.0, or at least three naked-eye stars within 2 r50 whose parallax
     agrees with the cluster's, not drawn by the app already, are more than the field gives (Poisson probability below 1 %, the field being
     the band of the same |b| on both hemispheres without the disc of 3 R round the cluster).
  3. then decided by hand (HAND), merged (the Double Cluster) or listed on a nebula's card (CARDS).
The Hyades, which Kharchenko lacks, are added with the summed V of Perryman et al. 1998's members.

Globular clusters: V_t <= 6.0 in Harris (2010 edition), with the distance of Baumgardt's database (version 4). Nebulae: the Lagoon and
the Carina Nebula, with the clusters in them.

Titles: "common name · catalogue name", the catalogue name being the Messier number (MESSIER, checked against SIMBAD) or Kharchenko's
name; the common names are a fixed table (NAMES) of SIMBAD NAME identifiers, checked against SIMBAD for each object.
"""
import csv, io, math, re

LIMIT_V = 6.0                 # the faintest integrated magnitude of a cluster in the Sky view
FIELD_P = 0.01                # how unlikely in the field a group must be
FIELD_FLOOR = 0.25            # the smallest mean count of the field
GAIA_SYS_MAS = 0.010          # Vasiliev & Baumgardt 2021 (MNRAS 505, 5978): a lower limit of 0.01 mas on the uncertainty of average
                              # parallaxes; Maiz Apellaniz et al. 2021 (A&A 649, A13): 10.3 microarcseconds
FIBONACCI_POINTS = 200000     # points on the sphere for the area of a field band
ALIAS = {"Sigma Ori": "Sigma_Orionis"}
HAND = {
    "Collinder 70": "out by hand: its light is Alnilam and Mintaka, which the app draws; Hunt & Reffert split the belt",
    "Melotte 22": "out by hand: the Pleiades are written by hand in Landmarks.kt (M45); their ring and size come from this table",
    "NGC 1746": "out by hand: SIMBAD has no such object (otype err)",
}
KEEP_UNRELIABLE = {"NGC 6530"}  # the Lagoon Nebula's cluster (CMDCl50 below 0.5)
DOUBLE = ("NGC 869", "NGC 884")
# a nebula's id, the SIMBAD identifier of its position, and the Hunt & Reffert cluster at its centre
CARDS = {"m8": ("M 8", "NGC_6530"), "ngc3372": ("NGC 3372", "Trumpler_16")}
CARD_DEG = 1.0
CARD_DIST = 0.25
MESSIER = {"NGC 6405": 6, "NGC 6475": 7, "NGC 6494": 23, "IC 4725": 25, "NGC 1039": 34, "NGC 2168": 35, "NGC 7092": 39, "NGC 2287": 41,
           "NGC 2632": 44, "NGC 2422": 47, "NGC 2548": 48, "NGC 2447": 93, "NGC 6121": 4, "NGC 5904": 5, "NGC 6205": 13, "NGC 6656": 22,
           "M 8": 8}
# the common names: the key's SIMBAD object must have the NAME identifier, the title is it written out (the Double Cluster's by hand)
NAMES = {
    "NGC 2632": ("Praesepe", "Praesepe"),
    "NGC 4755": ("Jewel Box", "Jewel Box"),
    "NGC 869": ("h and \u03c7 Persei", "h and chi Persei"),
    "Melotte 111": ("Coma Star Cluster", "Coma Star Cluster"),
    "Melotte 20": ("Alpha Persei Cluster", "Alpha Persei Cluster"),
    "Collinder 69": ("Lambda Orionis Cluster", "lambda Ori Cluster"),
    "IC 2602": ("Theta Carinae Cluster", "tet Car Cluster"),
    "IC 2391": ("Omicron Velorum Cluster", "omi Vel Cluster"),
    "Blanco 1": ("Zeta Sculptoris Cluster", "zet Scl Cluster"),
    "NGC 2264": ("Christmas Tree Cluster", "Christmas Tree Cluster"),
    "NGC 6405": ("Butterfly Cluster", "Butterfly Cluster"),
    "NGC 6475": ("Ptolemy's Cluster", "Ptolemy's Cluster"),
    "Melotte 25": ("Hyades", "Hyades"),
    "NGC 5139": ("Omega Centauri Cluster", "ome Cen Cluster"),
    "NGC 104": ("47 Tucanae Cluster", "47 Tuc Cluster"),
    "NGC 6205": ("Hercules Globular Cluster", "Hercules Globular Cluster"),
    "M 8": ("Lagoon Nebula", "Lagoon Nebula"),
    "NGC 3372": ("Carina Nebula", "Carina Nebula"),
}
WRITTEN_BY_HAND = {"NGC 869"}
# SIMBAD's Greek letters (lower case, three letters or two and a dot)
GREEK = {"alf": "Alpha", "bet": "Beta", "gam": "Gamma", "del": "Delta", "eps": "Epsilon", "zet": "Zeta", "dze": "Zeta", "eta": "Eta",
         "tet": "Theta", "iot": "Iota", "kap": "Kappa", "lam": "Lambda", "lambda": "Lambda", "mu.": "Mu", "nu.": "Nu", "ksi": "Xi",
         "omi": "Omicron", "pi.": "Pi", "rho": "Rho", "sig": "Sigma", "tau": "Tau", "ups": "Upsilon", "phi": "Phi", "chi": "Chi",
         "khi": "Chi", "psi": "Psi", "ome": "Omega"}
SIMBAD_PREFIX = {"vdBergh-Hagen": "VDBH", "Melotte": "Mel", "ASCC": "[KPR2005]"}
CLUSTER_OTYPES = {"OpC", "Cl*", "MGr", "GlC", "HII", "As*", "SFR", "C?*"}
GLOBULAR_IDS = ("NGC 104", "NGC 5139", "NGC 6121", "NGC 6397", "NGC 6656", "NGC 6752", "NGC 5904", "NGC 6205")

D = math.radians
# Galactic from equatorial (ICRS): the Hipparcos matrix, rows the galactic axes in equatorial coordinates
G = [[-0.0548755604, -0.8734370902, -0.4838350155],
     [0.4941094279, -0.4448296300, 0.7469822445],
     [-0.8676661490, -0.1980763734, 0.4559837762]]


class DeepSkyError(Exception):
    pass


# --------------------------------------------------------------------------------------------------------------------------- geometry

def vec(ra, de):
    return (math.cos(D(de)) * math.cos(D(ra)), math.cos(D(de)) * math.sin(D(ra)), math.sin(D(de)))


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def galactic_b(v):
    return math.degrees(math.asin(max(-1.0, min(1.0, sum(G[2][j] * v[j] for j in range(3))))))


def sep(a1, d1, a2, d2):
    return math.degrees(math.acos(max(-1.0, min(1.0, dot(vec(a1, d1), vec(a2, d2))))))


def pois_ge(n, mu):
    """The Poisson probability of at least [n] when the mean is [mu]."""
    return 1 - sum(math.exp(-mu) * mu ** k / math.factorial(k) for k in range(n))


def mag(flux):
    return -2.5 * math.log10(flux) if flux > 0 else math.inf


def flux(m):
    return 10 ** (-0.4 * m)


def fibonacci(n=FIBONACCI_POINTS):
    """[n] points spread evenly over the sphere, each (unit vector, galactic latitude)."""
    golden = math.pi * (3 - math.sqrt(5))
    out = []
    for i in range(n):
        z = 1 - 2 * (i + 0.5) / n
        lon = (i * golden) % (2 * math.pi)
        v = vec(math.degrees(lon), math.degrees(math.asin(z)))
        out.append((v, galactic_b(v)))
    return out


def field_mean(ra, de, radius, plx, stars, drawn, points):
    """
    The mean count, in a circle of [radius] deg, of the naked-eye [stars] not [drawn] by the app whose parallax agrees with [plx]: their
    density in the band of the same |b| on both hemispheres, |b0| -+ max(5 deg, radius), without the disc of 3 radii round the cluster
    (which the band so never overlaps), floored at FIELD_FLOOR. [points]: fibonacci(), for the band's area.
    """
    c = vec(ra, de)
    b0 = galactic_b(c)
    w = max(5.0, radius)
    lo, hi = max(0.0, abs(b0) - w), min(90.0, abs(b0) + w)
    c3 = math.cos(D(3 * radius))
    area = sum(1 for p, b in points if lo <= abs(b) <= hi and dot(c, p) < c3) / len(points)
    cnt = sum(1 for s in stars if s["hip"] not in drawn and lo <= abs(s["b"]) <= hi and dot(c, s["vec"]) < c3 and agrees(s, plx))
    return max(FIELD_FLOOR, cnt * (1 - math.cos(D(radius))) / 2 / area)


def agrees(star, plx):
    """Whether a star's parallax (the app's choice) agrees with a cluster's within 3 sigma + 0.3 mas."""
    return abs(star["plx"] - plx) <= 3 * star["eplx"] + 0.3


# ----------------------------------------------------------------------------------------------------------------------------- parsing

def f(s):
    s = (s or "").strip()
    return float(s) if s else None


def harris(text):
    """The globular clusters of Harris' mwgc.dat (2010 edition), by ID: J2000 position (deg), V_t and r_h (arcmin), from its fixed columns."""
    lines = text.split("\n")
    heads = [i for i, ln in enumerate(lines) if re.match(r"^\s+ID\s", ln)]
    if len(heads) != 3:
        raise DeepSkyError("mwgc.dat has %d table headers, 3 expected" % len(heads))

    def part(k):
        end = heads[k + 1] if k + 1 < len(heads) else len(lines)
        return [ln for ln in lines[heads[k] + 1:end] if ln.startswith(" ") and ln[1:12].strip() and not set(ln.strip()) <= set("_-")]
    out = {}
    for ln in part(0):
        ra, de = ln[25:36].split(), ln[38:49].split()
        if len(ra) != 3 or len(de) != 3:
            continue
        sign = -1 if de[0].startswith("-") else 1
        out[ln[1:12].strip()] = {"name": ln[12:25].strip(), "ra": 15 * (int(ra[0]) + int(ra[1]) / 60 + float(ra[2]) / 3600),
                                 "dec": sign * (abs(int(de[0])) + int(de[1]) / 60 + float(de[2]) / 3600)}
    for ln in part(1):
        k = ln[1:12].strip()
        if k in out:
            out[k]["vt"] = f(ln[41:47])
    for ln in part(2):
        k = ln[1:12].strip()
        if k in out:
            out[k]["rh"] = f(ln[64:71])
    return out


def baumgardt(text):
    """The distances of Baumgardt's orbits_table.txt by cluster ("NGC 104"): (R_sun, its error), in kpc."""
    out = {}
    for ln in text.split("\n"):
        c = ln.split()
        if len(c) < 7 or ln.startswith("#"):
            continue
        try:
            out[c[0].replace("_", " ")] = (float(c[5]), float(c[6]))
        except ValueError:
            continue
    return out


def simbad_tsv(text):
    """The rows of a SIMBAD TAP answer in TSV (quoted strings), as dicts; raises DeepSkyError for an error answer."""
    if text.lstrip().startswith("<") or "ERROR" in text[:200]:
        raise DeepSkyError("SIMBAD answered with an error: %r" % text[:200])
    rows = list(csv.reader(io.StringIO(text), delimiter="\t"))
    if not rows:
        raise DeepSkyError("SIMBAD's answer is empty")
    head = rows[0]
    return [dict(zip(head, r)) for r in rows[1:] if r]


def spaced(s):
    return " ".join(s.split())


def simbad_variants(name):
    """The spellings of [name] that SIMBAD's identifier table may hold: one to five spaces before the number, with and without "Cl "."""
    m = re.match(r"^(.*?)\s*(\d+[A-Z]?)$", name)
    if not m:
        return {name}
    pre, n = m.group(1), m.group(2)
    out = set()
    for p in {pre, SIMBAD_PREFIX.get(pre, pre)}:
        for k in range(1, 6):
            for cl in ("", "Cl "):
                if p.startswith("["):
                    if cl:
                        continue
                out.add(cl + p + " " * k + n)
    return out


def simbad_queries(names):
    """The two ADQL queries for [names]: each object's main identifier, type and position, and all its NAME and M identifiers."""
    variants = set()
    for n in names:
        variants |= simbad_variants(n)
    variants.add("NAME h and chi Persei")
    lit = ",".join("'%s'" % v.replace("'", "''") for v in sorted(variants))
    ids = "SELECT i.id AS asked, b.main_id, b.otype, b.ra, b.dec FROM ident AS i JOIN basic AS b ON b.oid = i.oidref WHERE i.id IN (%s)" % lit
    nm = ("SELECT b.main_id, j.id FROM ident AS i JOIN basic AS b ON b.oid = i.oidref JOIN ident AS j ON j.oidref = b.oid "
          "WHERE i.id IN (%s) AND (j.id LIKE 'NAME %%' OR j.id LIKE 'M %%')" % lit)
    return ids, nm


def simbad_objects(id_rows, name_rows):
    """
    {asked name (spaces collapsed, without "Cl "): object} from the two answers, an object being {main, otype, ra, dec, names, messier}.
    Stars are left out: an ASCC number is also a star's (the ASCC-2.5 catalogue), and a VDBH number a star's in another catalogue.
    """
    names = {}
    for r in name_rows:
        names.setdefault(r["main_id"], []).append(spaced(r["id"]))
    out = {}
    for r in id_rows:
        if r["otype"] not in CLUSTER_OTYPES:
            continue
        asked = spaced(r["asked"])
        if asked.startswith("Cl "):
            asked = asked[3:]
        nm = names.get(r["main_id"], [])
        o = {"main": spaced(r["main_id"]), "otype": r["otype"], "ra": float(r["ra"]), "dec": float(r["dec"]),
             "names": sorted(x[5:] for x in nm if x.startswith("NAME ")),
             "messier": sorted(int(x[2:]) for x in nm if re.match(r"^M \d+$", x))}
        prev = out.get(asked)
        if prev is not None and prev["main"] != o["main"]:
            raise DeepSkyError("SIMBAD has two objects for %s: %s and %s" % (asked, prev["main"], o["main"]))
        out[asked] = o
    return out


def simbad_key(name):
    """How [name] (Kharchenko's or Harris') is asked of SIMBAD and found in simbad_objects."""
    m = re.match(r"^(.*?)\s*(\d+[A-Z]?)$", name)
    return name if not m else m.group(1) + " " + m.group(2)


def find_simbad(objects, name):
    """The SIMBAD object of [name], under any of its prefixes."""
    m = re.match(r"^(.*?)\s*(\d+[A-Z]?)$", name)
    keys = [simbad_key(name)]
    if m and m.group(1) in SIMBAD_PREFIX:
        keys.append(SIMBAD_PREFIX[m.group(1)] + " " + m.group(2))
    for k in keys:
        if k in objects:
            return objects[k]
    return None


def written_out(name, genitives):
    """A SIMBAD NAME with its Greek letter and constellation written out: "tet Car Cluster" -> "Theta Carinae Cluster"."""
    w = name.split()
    out = []
    i = 0
    while i < len(w):
        t = w[i]
        if t.lower() in GREEK and i + 1 < len(w) and w[i + 1] in genitives:
            out += [GREEK[t.lower()], genitives[w[i + 1]]]
            i += 2
            continue
        if re.match(r"^\d+$", t) and i + 1 < len(w) and w[i + 1] in genitives:
            out += [t, genitives[w[i + 1]]]
            i += 2
            continue
        out.append(t)
        i += 1
    return " ".join(out)


# ------------------------------------------------------------------------------------------------------------------------------- the rule

def match(k, by_main, by_name):
    """The Hunt & Reffert row for the Kharchenko row [k], with flags; None and the reason when there is none."""
    name = k["Name"]
    key = ALIAS.get(name, name)
    if key.startswith("vdBergh-Hagen "):
        key = "BH " + key.split()[-1]
    key = key.replace(" ", "_")
    ra0, de0, dk = float(k["_RA.icrs"]), float(k["_DE.icrs"]), float(k["Dist"])
    flags = []
    m = by_main.get(key)
    if m is not None and sep(ra0, de0, float(m["RA_ICRS"]), float(m["DE_ICRS"])) <= max(0.5, 2 * float(m["r50"])):
        dh = float(m["dist50"])
        if not 0.5 <= dh / dk <= 2.0:
            flags.append("distance %.0f vs %.0f pc" % (dh, dk))
        return m, flags, None
    ok = []
    for c in by_name.get(key, []):
        s = sep(ra0, de0, float(c["RA_ICRS"]), float(c["DE_ICRS"]))
        if s <= max(0.5, 2 * float(c["r50"])):
            ok.append((s / float(c["r50"]), c))
    ok.sort(key=lambda x: x[0])
    if not ok:
        return None, flags, "not in Hunt & Reffert 2024"
    h = ok[0][1]
    if len(ok) > 1 and ok[1][0] <= 1.25 * ok[0][0]:
        raise DeepSkyError("%s matches %s and %s about equally well" % (name, h["Name"], ok[1][1]["Name"]))
    dh = float(h["dist50"])
    if not 0.5 <= dh / dk <= 2.0:
        return None, flags, "%s, found by another name, is at %.0f pc and Kharchenko's at %.0f pc: another group" % (h["Name"], dh, dk)
    return h, flags, None


def reliable(h):
    return f(h["CST"]) is not None and f(h["CST"]) >= 5 and f(h["CMDCl50"]) is not None and f(h["CMDCl50"]) >= 0.5


def select(k09, hr24, members, stars, drawn, points):
    """
    Every Kharchenko cluster with V <= LIMIT_V, decided: a list of dicts with name, v, hunt (the Hunt & Reffert row or None), keep, why,
    restK, group, field, p and branch. [members]: Kharchenko's stars by COCD number, each (V, Pkin, Pph, Psp). [stars]: the naked-eye
    Hipparcos stars (hip, v, vec, b, plx, eplx); [drawn]: the HIP numbers the app draws already.
    """
    by_main, by_name = {}, {}
    for r in hr24:
        by_main[r["Name"]] = r
        for n in r["AllNames"].split(","):
            by_name.setdefault(n.strip(), []).append(r)
    out = []
    for k in k09:
        v = f(k["I(M.V)"]) + f(k["DM(V)"])
        if v > LIMIT_V:
            continue
        name = k["Name"]
        km = [s for s in members.get(int(k["COCD"]), []) if s[1] >= 0.61 and s[2] >= 0.61 and s[3] == 1]
        restk = mag(flux(v) - sum(flux(s[0]) for s in km if s[0] <= LIMIT_V))
        o = {"name": name, "v": v, "restK": restk, "group": 0, "field": None, "p": 1.0, "branch": "-", "keep": False, "why": None,
             "members": km, "k09": k}
        h, flags, why = match(k, by_main, by_name)
        o["hunt"], o["flags"] = h, flags
        if h is None:
            o["why"] = why
            out.append(o)
            continue
        ra, de, r50, plx = float(h["RA_ICRS"]), float(h["DE_ICRS"]), float(h["r50"]), float(h["Plx"])
        c, cr = vec(ra, de), math.cos(D(2 * r50))
        group = [s for s in stars if dot(c, s["vec"]) >= cr and agrees(s, plx) and s["hip"] not in drawn]
        o["group"] = len(group)
        if len(group) >= 3:
            o["field"] = field_mean(ra, de, 2 * r50, plx, stars, drawn, points)
            o["p"] = pois_ge(len(group), o["field"])
        glow, grp = restk <= LIMIT_V, len(group) >= 3 and o["p"] < FIELD_P
        o["branch"] = "+".join(x for x, y in (("glow", glow), ("group", grp)) if y) or "-"
        if name in HAND:
            o["why"] = HAND[name]
        elif not (glow or grp):
            o["why"] = "neither: the light left %s, a group of %d" % ("%.2f" % restk if restk != math.inf else "-", len(group))
        elif h["Type"] != "o":
            o["why"] = "type %s in Hunt & Reffert 2024" % h["Type"]
        elif not reliable(h) and name not in KEEP_UNRELIABLE:
            o["why"] = "not reliable (CST %s, CMDCl50 %s)" % (h["CST"], h["CMDCl50"])
        else:
            o["keep"] = True
        out.append(o)
    return out


def card_clusters(hr24, centre):
    """The clusters listed on a nebula's card: the reliable bound clusters within CARD_DEG and CARD_DIST of [centre]'s distance, and it."""
    c = next(r for r in hr24 if r["Name"] == centre)
    ra, de, d = float(c["RA_ICRS"]), float(c["DE_ICRS"]), float(c["dist50"])
    lst = [r for r in hr24 if r is c or (r["Type"] == "o" and reliable(r) and sep(ra, de, float(r["RA_ICRS"]), float(r["DE_ICRS"])) <= CARD_DEG
                                        and abs(float(r["dist50"]) / d - 1) <= CARD_DIST)]
    return sorted(lst, key=lambda r: sep(ra, de, float(r["RA_ICRS"]), float(r["DE_ICRS"])))


def hyades_v(perryman, vmag):
    """The Hyades' integrated V: the Hipparcos V of Perryman et al. 1998's members (Memb 1) within 10 pc of the centre, summed."""
    total = 0.0
    for r in perryman:
        if r["Memb"] == "1" and f(r["Dist"]) is not None and f(r["Dist"]) <= 10.0:
            v = vmag.get(int(r["HIP"]))
            if v is None:
                raise DeepSkyError("Hyades member HIP %s has no V in Hipparcos" % r["HIP"])
            total += flux(v)
    return mag(total)


def hyades_members(perryman):
    return sorted(int(r["HIP"]) for r in perryman if r["Memb"] == "1" and f(r["Dist"]) is not None and f(r["Dist"]) <= 10.0)


# --------------------------------------------------------------------------------------------------------------------------- the objects

def ident(catalogue):
    """An id from a catalogue name: lower case, letters and digits only ("M44" -> "m44", "vdBergh-Hagen 99" -> "vdberghhagen99")."""
    return re.sub(r"[^a-z0-9]", "", catalogue.lower())


def distance_span(d50, plx, eplx):
    """The distance's span (pc) round Hunt & Reffert's [d50]: the parallax error with Gaia's systematic added in quadrature."""
    s = math.hypot(eplx, GAIA_SYS_MAS)
    lo = d50 * plx / (plx + s)
    hi = d50 * plx / (plx - s) if plx > s else math.inf
    return lo, hi


def aliases_of(title_parts, extra, genitives):
    """The search words of an object: [extra] names and their written-out forms, without the title's parts or repeats."""
    seen = {re.sub(r"[^a-z0-9]", "", t.lower()) for t in title_parts}
    out = []
    for x in extra:
        for y in (x, written_out(x, genitives)):
            k = re.sub(r"[^a-z0-9]", "", y.lower())
            if k and k not in seen:
                seen.add(k)
                out.append(y)
    return out


def catalogue_aliases(o):
    """Other catalogue names of a SIMBAD object: its main identifier without "Cl " (not a bracketed one), and its M number."""
    out = []
    if o is not None:
        main = o["main"][3:] if o["main"].startswith("Cl ") else o["main"]
        if not main.startswith("[") and not main.startswith("NAME "):
            out.append(main)
        out += ["M %d" % m for m in o["messier"]]
        out += o["names"]
    return out


def title_for(key, catalogue, objects, genitives):
    """The title of the object with the name table's [key], its catalogue part [catalogue]; checked against SIMBAD."""
    if key not in NAMES:
        return catalogue
    title, simbad_name = NAMES[key]
    o = objects.get("NAME h and chi Persei") if key == "NGC 869" else find_simbad(objects, key)
    if o is None or simbad_name not in o["names"]:
        raise DeepSkyError("SIMBAD has no NAME %r for %s" % (simbad_name, key))
    if key not in WRITTEN_BY_HAND and written_out(simbad_name, genitives)[:1].upper() + written_out(simbad_name, genitives)[1:] != title:
        raise DeepSkyError("the title %r is not SIMBAD's %r written out" % (title, simbad_name))
    return title + " \u00b7 " + catalogue


def catalogue_of(name, objects):
    """The catalogue part of a title: the Messier number, checked against SIMBAD both ways, else [name]."""
    o = find_simbad(objects, name)
    if o is None:
        raise DeepSkyError("SIMBAD does not know %s as a cluster or nebula" % name)
    want = MESSIER.get(name)
    if (want is None and o["messier"]) or (want is not None and o["messier"] != [want]):
        raise DeepSkyError("%s: the Messier table says %s, SIMBAD %s" % (name, want, o["messier"]))
    return ("M%d" % want) if want else name


def build(src, stars, drawn, genitives, report):
    """
    The deep-sky objects: (open clusters, globular clusters, nebulae, the Pleiades' size), each a dict for kotlin(). [src] has the parsed
    sources (k09, members, hr24, perryman, hyades_v, harris, baumgardt, simbad_ids, simbad_names); [stars] the naked-eye Hipparcos stars.
    """
    points = fibonacci()
    decided = select(src["k09"], src["hr24"], src["members"], stars, drawn, points)
    kept = [o for o in decided if o["keep"]]
    by_main = {r["Name"]: r for r in src["hr24"]}
    cards = {nid: card_clusters(src["hr24"], centre) for nid, (_, centre) in CARDS.items()}
    on_card = {r["Name"]: nid for nid, lst in cards.items() for r in lst}
    objects = src["simbad"]
    if callable(objects):
        objects = objects(sorted({o["name"] for o in kept} | {"Melotte 25", "M 8", "NGC 3372"} | set(GLOBULAR_IDS)))
    for o in decided:
        report.append("cluster %-18s V %5.2f  %-20s %-10s restK %5s  group %d  field %s  P %.3f  %s%s" % (
            o["name"], o["v"], o["hunt"]["Name"] if o["hunt"] else "-", o["branch"], "%.2f" % o["restK"] if o["restK"] != math.inf else "-",
            o["group"], "%.2f" % o["field"] if o["field"] is not None else "-", o["p"], "KEPT" if o["keep"] else "out: " + o["why"],
            ("  {" + "; ".join(o["flags"]) + "}") if o["flags"] else ""))
    opens = []
    for o in sorted(kept, key=lambda o: o["v"]):
        h = o["hunt"]
        if o["name"] == DOUBLE[1]:
            continue
        nid = on_card.get(h["Name"])
        if nid is not None and CARDS[nid][1] != h["Name"]:
            report.append("on the card of %s: %s" % (nid, o["name"]))
            continue
        if nid is not None:
            continue                                        # the nebula's own cluster: the nebula is the marker
        if o["name"] == DOUBLE[0]:
            catalogue = "NGC 869 & NGC 884"
            extra = catalogue_aliases(find_simbad(objects, "NGC 869")) + catalogue_aliases(find_simbad(objects, "NGC 884")) + \
                catalogue_aliases(objects.get("NAME h and chi Persei"))
            cid = "ngc869"
        else:
            catalogue = catalogue_of(o["name"], objects)
            extra = catalogue_aliases(find_simbad(objects, o["name"]))
            cid = ident(catalogue)
        title = title_for(o["name"], catalogue, objects, genitives)
        extra = [o["name"], h["Name"].replace("_", " ")] + extra
        opens.append(open_cluster(cid, title, aliases_of(title.split(" \u00b7 ") + catalogue.split(" & "), extra, genitives), o["v"], h,
                                  hyades=False))
    hy = by_main["Melotte_25"]
    hy_o = find_simbad(objects, "Melotte 25")
    title = title_for("Melotte 25", "Melotte 25", objects, genitives)
    opens.append(open_cluster("melotte25", title, aliases_of(["Hyades", "Melotte 25"], catalogue_aliases(hy_o), genitives),
                              src["hyades_v"], hy, hyades=True))
    globs = []
    for gid in GLOBULAR_IDS:
        hrow = src["harris"].get(gid)
        if hrow is None or hrow.get("vt") is None or hrow.get("rh") is None:
            raise DeepSkyError("Harris has no V_t or r_h for %s" % gid)
        if hrow["vt"] > LIMIT_V:
            raise DeepSkyError("%s has V_t %.2f in Harris, fainter than %.1f" % (gid, hrow["vt"], LIMIT_V))
        dist = src["baumgardt"].get(gid)
        if dist is None:
            raise DeepSkyError("Baumgardt's table has no distance for %s" % gid)
        catalogue = catalogue_of(gid, objects)
        title = title_for(gid, catalogue, objects, genitives)
        extra = [gid, hrow["name"]] + catalogue_aliases(find_simbad(objects, gid))
        globs.append({"id": ident(catalogue), "title": title, "aliases": aliases_of(title.split(" \u00b7 ") + [gid], extra, genitives),
                      "ra": hrow["ra"], "dec": hrow["dec"], "vt": hrow["vt"], "kpc": dist[0], "ekpc": dist[1], "rh": hrow["rh"]})
    faint = sorted(k for k, g in src["harris"].items() if g.get("vt") is not None and g["vt"] <= LIMIT_V and k not in GLOBULAR_IDS)
    if faint:
        raise DeepSkyError("Harris has more globulars with V_t <= %.1f than GLOBULAR_IDS: %s" % (LIMIT_V, faint))
    nebulae = []
    for nid, (sid, centre) in CARDS.items():
        o = find_simbad(objects, sid)
        if o is None:
            raise DeepSkyError("SIMBAD does not know %s" % sid)
        c = by_main[centre]
        lst = cards[nid]
        names = [r["Name"].replace("_", " ") for r in lst]
        bright = [k for k in kept if k["hunt"]["Name"] in {r["Name"] for r in lst}]
        if not bright:
            raise DeepSkyError("no cluster of the %s's card has a Kharchenko magnitude" % nid)
        b = min(bright, key=lambda k: k["v"])
        catalogue = catalogue_of(sid, objects)
        title = title_for(sid, catalogue, objects, genitives)
        lo, hi = distance_span(float(c["dist50"]), float(c["Plx"]), float(c["e_Plx"]))
        nebulae.append({"id": nid, "title": title, "aliases": aliases_of(title.split(" \u00b7 ") + [sid], [sid] + catalogue_aliases(o),
                                                                         genitives),
                        "ra": o["ra"], "dec": o["dec"], "v": b["v"], "brightest": b["name"], "pc": float(c["dist50"]), "lo": lo, "hi": hi,
                        "centre": centre.replace("_", " "), "clusters": names, "hii": o["otype"] == "HII"})
    pl = by_main["Melotte_22"]
    pleiades = {"r50j": float(pl["r50J"]), "nj": int(pl["NJ"])}
    titles = [x["title"] for x in opens + globs + nebulae]
    ids = [x["id"] for x in opens + globs + nebulae]
    for what, lst in (("title", titles), ("id", ids)):
        dup = sorted({x for x in lst if lst.count(x) > 1})
        if dup:
            raise DeepSkyError("%ss used twice: %s" % (what, dup))
    return decided, opens, globs, nebulae, pleiades


def open_cluster(cid, title, aliases, v, h, hyades):
    for col in ("dist50", "Plx", "e_Plx", "r50J", "r50Jpc", "NJ", "logAge16", "logAge84"):
        if f(h[col]) is None:
            raise DeepSkyError("%s has no %s in Hunt & Reffert 2024" % (h["Name"], col))
    lo, hi = distance_span(float(h["dist50"]), float(h["Plx"]), float(h["e_Plx"]))
    return {"id": cid, "title": title, "aliases": aliases, "ra": float(h["_RA.icrs"]), "dec": float(h["_DE.icrs"]), "v": v,
            "hyades": hyades, "pc": float(h["dist50"]), "lo": lo, "hi": hi, "r50j": float(h["r50J"]), "r50jpc": float(h["r50Jpc"]),
            "nj": int(h["NJ"]), "age16": float(h["logAge16"]), "age84": float(h["logAge84"]), "hunt": h["Name"].replace("_", " ")}


def kt(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$") + '"'


def kt_list(xs):
    return "listOf(" + ", ".join(kt(x) for x in xs) + ")"


def kotlin(opens, globs, nebulae, pleiades):
    """The Kotlin lines of the deep-sky lists, for the inside of SkyObjectsData."""
    out = ["", "    /** The open clusters seen with the naked eye (see tools/deep_sky.py), the brightest first; the Hyades last. */",
           "    val OPEN_CLUSTERS: List<OpenCluster> = listOf("]
    for o in opens:
        out.append("        OpenCluster(%s, %s, %s, %.5f, %.5f, %.2f, %s, %.1f, %.1f, %.1f, %.5f, %.4f, %d, %.3f, %.3f, %s)," % (
            kt(o["id"]), kt(o["title"]), kt_list(o["aliases"]), o["ra"], o["dec"], o["v"], "true" if o["hyades"] else "false",
            o["pc"], o["lo"], o["hi"], o["r50j"], o["r50jpc"], o["nj"], o["age16"], o["age84"], kt(o["hunt"])))
    out.append("    )\n")
    out.append("    /** The globular clusters with V_t <= 6 in Harris (2010 edition), distances from Baumgardt's database (version 4). */")
    out.append("    val GLOBULARS: List<GlobularCluster> = listOf(")
    for g in globs:
        out.append("        GlobularCluster(%s, %s, %s, %.5f, %.5f, %.2f, %.2f, %.2f, %.2f)," % (
            kt(g["id"]), kt(g["title"]), kt_list(g["aliases"]), g["ra"], g["dec"], g["vt"], g["kpc"], g["ekpc"], g["rh"]))
    out.append("    )\n")
    out.append("    /** The two nebulae, each with the clusters in it (Hunt & Reffert 2024). */")
    out.append("    val NEBULAE: List<NebulaWithClusters> = listOf(")
    for n in nebulae:
        out.append("        NebulaWithClusters(%s, %s, %s, %.5f, %.5f, %.2f, %s, %.1f, %.1f, %.1f, %s, %s, %s)," % (
            kt(n["id"]), kt(n["title"]), kt_list(n["aliases"]), n["ra"], n["dec"], n["v"], kt(n["brightest"]), n["pc"], n["lo"], n["hi"],
            kt(n["centre"]), kt_list(n["clusters"]), "true" if n["hii"] else "false"))
    out.append("    )\n")
    out.append("    /** The Pleiades in Hunt & Reffert 2024 (Melotte 22): r50J in degrees and the members within the Jacobi radius. */")
    out.append("    const val PLEIADES_R50J_DEG = %.5f" % pleiades["r50j"])
    out.append("    const val PLEIADES_NJ = %d" % pleiades["nj"])
    return out


KOTLIN_CLASSES = [
    "/**",
    " * An open cluster seen with the naked eye: its id, title (\"common name · catalogue name\") and other names for the search; the J2000",
    " * position of its densest point and its integrated V (Kharchenko et al. 2009, or the Hyades' members summed when [hyades]); from Hunt &",
    " * Reffert 2024: the distance in pc with its span (the parallax error with Gaia's systematic 0.010 mas), r50J (degrees and pc: half of",
    " * the [nJ] stars within the Jacobi radius lie inside it), the 16th and 84th percentiles of log10 of its age, and its name there.",
    " */",
    "class OpenCluster(val id: String, val title: String, val aliases: List<String>, val raDeg: Double, val decDeg: Double, val vmag: Double,",
    "                  val hyades: Boolean, val distPc: Double, val distLoPc: Double, val distHiPc: Double, val r50JDeg: Double, val r50JPc: Double,",
    "                  val nJ: Int, val logAge16: Double, val logAge84: Double, val hunt: String)\n",
    "/** A globular cluster: J2000 position, V_t, r_h in arcmin (Harris, 2010 edition) and distance in kpc with its error (Baumgardt). */",
    "class GlobularCluster(val id: String, val title: String, val aliases: List<String>, val raDeg: Double, val decDeg: Double, val vt: Double,",
    "                      val distKpc: Double, val errKpc: Double, val rhArcmin: Double)\n",
    "/**",
    " * A nebula with the clusters in it: its SIMBAD position, the integrated V of its brightest cluster in Kharchenko et al. 2009, the distance",
    " * of the cluster at its centre (Hunt & Reffert 2024) with its span, and the clusters within 1.0° and 25 % of that distance. [hii]: SIMBAD's",
    " * type is HII.",
    " */",
    "class NebulaWithClusters(val id: String, val title: String, val aliases: List<String>, val raDeg: Double, val decDeg: Double, val vmag: Double,",
    "                         val brightest: String, val distPc: Double, val distLoPc: Double, val distHiPc: Double, val centre: String,",
    "                         val clusters: List<String>, val hii: Boolean)\n",
]
