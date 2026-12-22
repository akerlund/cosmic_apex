#!/usr/bin/env python3
"""
Writes app/src/main/java/com/cosmicapex/astro/SpaceCatalogData.kt: the named galaxies of the Space view.

  Local Group and its neighbours: McConnachie 2012, AJ 144, 4, "The Observed Properties of Dwarf Galaxies in and around the Local Group"
  (arXiv:1204.1562). Table 2 ("Positions and velocities"): galactic l, b and the heliocentric distance D in kpc, read from the LaTeX
  source of version 2 that arXiv serves at https://arxiv.org/e-print/1204.1562v2 (101 rows). The archive is pinned by its SHA-256
  (ARXIV_SHA256): a different archive stops the run. One row of the table is left out on purpose: "The Galaxy" has no entries.
  The distance error (column 6) is kept as the table gives it: one number is written as equal upper and lower bounds, an asymmetric error
  such as $^{+70}_{-175}$ as separate bounds, and an empty cell as null (Pisces II and Andromeda XXII have a distance marked with a colon
  and no error; note l of the table says that Andromeda XXII is assumed to be at the distance of M31 and M33). Any other text in the
  cell stops the run, so an unexpected format cannot become a number. The asymmetric and missing errors are listed when the script runs.
  Bright galaxies between the Local Group and about 12 Mpc: Updated Nearby Galaxy Catalog, Karachentsev et al. 2013, AJ 145, 101,
  through NASA HEASARC's TAP service (table neargalcat): absolute B magnitude -19.5 or brighter, distance 1.1 to 12 Mpc.

The HEASARC answer is checked as in tools/tap.py. The output is written atomically and only when every check has passed.

Usage: tools/make_space_catalog.py [--accept-changed-source] [--out path]
"""
import argparse, hashlib, http.client, io, os, re, sys, tarfile, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tap
from atomic import write_atomic

ARXIV = "https://arxiv.org/e-print/1204.1562v2"
# SHA-256 of the gzipped tar archive served at ARXIV on 2026-12-22 (the same bytes as the unversioned e-print/1204.1562, whose latest
# version is v2). arXiv keeps every version, so the bytes should not change; if they do, the table has to be checked again.
ARXIV_SHA256 = "3410f64ca8cc0dd6c77bc8147f32f048539273f7e1b034a3c9ff5480e2564f58"
LG_ROWS = 101                        # Table 2 of McConnachie 2012 with data, without "The Galaxy"
LG_LEFT_OUT = {"The Galaxy"}         # rows of Table 2 that have no data, left out on purpose
NEARGALCAT_ROWS = 869                # rows of HEASARC neargalcat on 2026-12-21 and 2026-12-22 (as in make_galaxy_field.py)
NEARGALCAT_COLUMNS = ["name", "ra", "dec", "distance", "distance_method", "abs_bmag", "major_axis"]


class SourceError(RuntimeError):
    pass


def fetch_arxiv(accept_changed=False, url=ARXIV, timeout=120):
    """The bytes of the arXiv source archive, checked against ARXIV_SHA256."""
    try:
        with urllib.request.urlopen(url, timeout=timeout) as r:
            raw = r.read()
    except (OSError, http.client.HTTPException, ValueError) as e:
        raise SourceError("downloading %s failed: %s" % (url, getattr(e, "reason", None) or e)) from None
    h = hashlib.sha256(raw).hexdigest()
    if h != ARXIV_SHA256:
        msg = "%s has SHA-256 %s (%d bytes), %s expected" % (url, h, len(raw), ARXIV_SHA256)
        if not accept_changed:
            raise SourceError(msg + ". Check Table 2 by hand, then run again with --accept-changed-source and update ARXIV_SHA256")
        print("WARNING, accepted: " + msg)
    return raw


def table2_text(archive):
    """The LaTeX source of the paper from the gzipped tar [archive]."""
    try:
        tf = tarfile.open(fileobj=io.BytesIO(archive), mode="r:gz")
        tex = [m for m in tf.getmembers() if m.isfile() and m.name.endswith(".tex")]
        if len(tex) != 1:
            raise SourceError("the archive has %d .tex files, one expected: %s" % (len(tex), [m.name for m in tex]))
        return tf.extractfile(tex[0]).read().decode("latin-1")
    except (tarfile.TarError, EOFError, OSError) as e:
        raise SourceError("the arXiv archive cannot be read: %s" % e) from None


NUMBER = r"\d+(?:\.\d+)?"


def distance_error(cell):
    """
    The distance error of a Table 2 cell as (upper, lower) bounds in kpc: "25" gives (25, 25), "$^{+70}_{-175}$" gives (70, 175) and an
    empty cell (None, None). A trailing ':' (an uncertain value) is dropped, as for the distance. Raises ValueError for any other text.
    """
    t = cell.replace(":", "").strip()
    if t == "":
        return None, None
    if re.fullmatch(NUMBER, t):
        return float(t), float(t)
    m = re.fullmatch(r"\$\^\{\+(%s)\}_\{-(%s)\}\$" % (NUMBER, NUMBER), t.replace(" ", ""))
    if m:
        return float(m.group(1)), float(m.group(2))
    raise ValueError("distance error not understood: %r" % cell.strip())


def mcconnachie_table2(text):
    """
    Table 2 of the LaTeX [text]: rows (name, l, b, D kpc, upper error kpc, lower error kpc), the rows left out [(line, name, reason)],
    and the names whose distance error is asymmetric or missing.
    """
    lines = text.split("\n")
    try:
        start = next(i for i, l in enumerate(lines) if "\\tablecaption{Positions and velocities}" in l)
        end = next(i for i in range(start, len(lines)) if "enddata" in lines[i])
    except StopIteration:
        raise SourceError("Table 2 (caption 'Positions and velocities' ... enddata) is not in the LaTeX source") from None
    rows, left_out, unusual = [], [], []
    for k in range(start, end):
        ln = lines[k]
        if "&" not in ln or ln.strip().startswith("\\colhead"):
            continue
        ln = re.sub(r"\\tablenotemark\{[^}]*\}", "", ln).split("%")[0]
        c = [x.strip() for x in ln.replace("\\\\", "").split("&")]
        name = re.sub(r"\s+", " ", c[0]).replace("- G", "-G")
        if len(c) < 9:
            left_out.append((k + 1, name, "%d columns, at least 9 expected" % len(c)))
            continue
        try:
            l, b = float(c[1]), float(c[2])
            d = float(c[6].replace(":", ""))
        except ValueError as e:
            left_out.append((k + 1, name, "not a number: %s" % e))
            continue
        try:
            up, down = distance_error(c[7])
        except ValueError as e:
            left_out.append((k + 1, name, str(e)))
            continue
        if up is None or up != down:
            unusual.append(name)
        rows.append((name, l, b, d, up, down))
    return rows, left_out, unusual


def check_table2(rows, left_out):
    """Raises SourceError unless Table 2 gave LG_ROWS rows and left out exactly the rows of LG_LEFT_OUT."""
    names = {n for _, n, _ in left_out}
    unexpected = [x for x in left_out if x[1] not in LG_LEFT_OUT]
    problems = []
    if unexpected:
        problems.append("rows that could not be read: " + "; ".join("line %d %r (%s)" % x for x in unexpected))
    if names & LG_LEFT_OUT != LG_LEFT_OUT:
        problems.append("the rows %s were expected to be left out but were not seen" % sorted(LG_LEFT_OUT - names))
    if len(rows) != LG_ROWS:
        problems.append("%d rows read, %d expected" % (len(rows), LG_ROWS))
    if problems:
        raise SourceError("Table 2 of McConnachie 2012: " + "; ".join(problems))


def pretty(name):
    n = name.strip()
    m = re.fullmatch(r"MESSIER0*(\d+)", n)
    if m: return "M " + m.group(1)
    m = re.fullmatch(r"(NGC|IC|UGC|UGCA|ESO)0*(\d+)", n)
    if m: return "%s %s" % (m.group(1), m.group(2))
    m = re.fullmatch(r"Maffei(\d)", n)
    if m: return "Maffei " + m.group(1)
    return n.title() if n.isupper() else n


def kotlin_double(x):
    return "null" if x is None else repr(x)


def kt(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--accept-changed-source", action="store_true", help="go on although the arXiv archive or a row count is not the expected one")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "java", "com", "cosmicapex", "astro", "SpaceCatalogData.kt"))
    args = ap.parse_args(argv)
    try:
        lg, left_out, unusual = mcconnachie_table2(table2_text(fetch_arxiv(args.accept_changed_source)))
        check_table2(lg, left_out)
        ung = tap.query('SELECT name, ra, dec, "distance", distance_method, abs_bmag, major_axis FROM neargalcat', NEARGALCAT_COLUMNS, timeout=120)
        if len(ung) != NEARGALCAT_ROWS:
            msg = "neargalcat has %d rows, %d expected" % (len(ung), NEARGALCAT_ROWS)
            if not args.accept_changed_source:
                raise SourceError(msg + ". The source has changed: check it, then run again with --accept-changed-source and update NEARGALCAT_ROWS")
            print("WARNING, accepted: " + msg)
    except (tap.TapError, SourceError) as e:
        print("error: %s. Nothing was written." % e, file=sys.stderr)
        return 1
    print("Table 2: left out on purpose: %s" % "; ".join("line %d %r (%s)" % x for x in left_out))
    print("Table 2: distance errors kept as they are given: %s" % ", ".join(
        "%s (no error)" % r[0] if r[4] is None else "%s (+%g/-%g)" % (r[0], r[4], r[5]) for r in lg if r[0] in unusual))
    near = sorted((r for r in ung if r[3] == r[3] and 1.1 <= r[3] <= 12.0 and r[5] == r[5] and r[5] <= -19.5), key=lambda r: r[3])
    out = []
    out.append("package com.cosmicapex.astro\n")
    out.append("// GENERATED by tools/make_space_catalog.py. Do not edit by hand: change the script and run it again.\n"
               "// Local Group: McConnachie 2012, AJ 144, 4 (arXiv:1204.1562), Table 2: galactic l, b, heliocentric distance in kpc (%d rows).\n"
               "// Nearby galaxies: Karachentsev et al. 2013, AJ 145, 101 (Updated Nearby Galaxy Catalog, NASA HEASARC table neargalcat), M_B <= -19.5, 1.1-12 Mpc (%d rows).\n" % (len(lg), len(near)))
    out.append("/**\n"
               " * A galaxy given by galactic coordinates and a heliocentric distance in kiloparsecs (McConnachie 2012). The distance error is the\n"
               " * table's: [errPlusKpc] above and [errMinusKpc] below the distance, equal when the table gives one number and null when it gives none.\n"
               " */")
    out.append("class LgGalaxy(val name: String, val lDeg: Double, val bDeg: Double, val distanceKpc: Double, val errPlusKpc: Double?, val errMinusKpc: Double?)\n")
    out.append("/** A galaxy given by equatorial J2000 coordinates and a distance in megaparsecs (Karachentsev et al. 2013); [method] is the catalogue's distance method. */")
    out.append("class NearGalaxy(val name: String, val raDeg: Double, val decDeg: Double, val distanceMpc: Double, val method: String, val absMagB: Double, val majorArcmin: Double)\n")
    out.append("internal object SpaceCatalogData {")
    out.append("    val LOCAL_GROUP: List<LgGalaxy> = listOf(")
    for n, l, b, d, up, down in lg:
        out.append("        LgGalaxy(%s, %r, %r, %r, %s, %s)," % (kt(n), l, b, d, kotlin_double(up), kotlin_double(down)))
    out.append("    )\n")
    out.append("    val NEARBY: List<NearGalaxy> = listOf(")
    for r in near:
        out.append("        NearGalaxy(%s, %r, %r, %r, %s, %r, %r)," % (kt(pretty(r[0])), r[1], r[2], r[3], kt(r[4]), r[5], r[6]))
    out.append("    )")
    out.append("}")
    write_atomic(args.out, "\n".join(out) + "\n")
    print("Local Group rows: %d, nearby bright galaxies: %d, wrote %s" % (len(lg), len(near), os.path.abspath(args.out)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
