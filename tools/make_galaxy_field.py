#!/usr/bin/env python3
"""
Builds app/src/main/res/raw/galaxy_field.bin: the real galaxies that the Space view draws as faint dots.

Sources (all fetched live from NASA HEASARC's TAP service, https://heasarc.gsfc.nasa.gov/xamin/vo/tap/sync):
  neargalcat  Updated Nearby Galaxy Catalog, Karachentsev et al. 2013, AJ 145, 101 (869 galaxies with distances, mostly within 11 Mpc)
  zcat        CfA Redshift Catalog, June 1995 version, Huchra et al. (heliocentric cz)
  rc3         Third Reference Catalogue of Bright Galaxies, de Vaucouleurs et al. 1991 (heliocentric cz, all sky)
The Local Group (closer than 1.1 Mpc) is not in the field: McConnachie 2012 gives it as named galaxies (SpaceCatalog.kt).

Method (documented in docs/SOURCES.md, "The galaxy field"):
  1. Positions are J2000 equatorial (checked against M87, NGC 4874 and NGC 5128).
  2. Nearby Galaxy Catalog: the catalogue's own distance (Mpc). Entries at 1.1 Mpc or more are kept.
  3. zcat and RC3: the heliocentric redshift z_helio = cz / c is moved to the CMB frame (cmb_frame_z) with the Planck 2018 dipole
     (369.82 km/s towards l = 264.021, b = 48.253) by multiplying the factors of (1 + z): (1 + z_helio) = (1 + z_cmb)(1 + z_sun)
     (Carr & Davis 2021, arXiv:2102.06874, eq. 2). Galaxies with c * z_cmb below 600 km/s (peculiar velocities dominate) or above
     40,000 km/s are dropped. The distance is the comoving distance of z_cmb in flat LCDM with H0 = 67.66 km/s/Mpc and
     Omega_m = 0.3111 (Planck 2018 VI, Table 2, TT,TE,EE+lowE+lensing+BAO).
  4. zcat: entries with morph_type above 20 are not galaxies and are dropped before anything else. HEASARC's zcat documentation
     (https://heasarc.gsfc.nasa.gov/W3Browse/galaxy-catalog/zcat.html, "Morph_Type"): "users should filter out objects of morph_type greater
     than 20 before using this catalog as a simple catalog of galaxies in order to avoid getting HII regions in M101, stars, plate flaws, and
     assorted galactic items" (24 open cluster, 25 star or plate flaw, 26 T Tauri star, 27 globular cluster, 30 planetary nebula, 31 dark
     cloud, 32 HII region in another galaxy, 33 reflection nebula, 40 a single component of a multiple-nucleus galaxy). Entries without a
     type (null) are kept: the catalogue gives no reason to drop them.
  5. A galaxy that appears in more than one catalogue is kept once (30 arcsec match; the Nearby Galaxy Catalog wins, then zcat).
  6. Output: big-endian, "GFLD", uint32 version (1), uint32 N, N float32 x, N float32 y, N float32 z (million light-years, equatorial J2000
     axes, origin at the Sun), N uint8 source (0 = Nearby Galaxy Catalog, 1 = zcat, 2 = RC3).

Redshift distances are in redshift space: the galaxies of a cluster are smeared along the line of sight ("fingers of God"). That is
what a real redshift survey looks like, and the app says so.

A download is used only if every table is complete (see tap.py: every QUERY_STATUS must be OK, the stream must decode exactly) and each
table has the number of rows documented in docs/SOURCES.md (EXPECTED_ROWS). The cache and the output are written atomically, and only
after everything before them has succeeded, so a failed run leaves the last good files as they were.

Needs numpy and scipy (this is a development tool, not part of the app).
Usage: tools/make_galaxy_field.py [--cache raw.json] [--refresh] [--accept-changed-source] [--out path]
"""
import argparse, json, math, os, struct, sys
import numpy as np
from scipy.spatial import cKDTree

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tap
from atomic import write_atomic

C_KMS = 299792.458
H0 = 67.66
OMEGA_M = 0.3111
MLY_PER_MPC = 3.261563777          # IAU parsec: 648000/pi AU; 1 AU = 1.495978707e8 km; 1 ly = 9.4607304725808e12 km
CMB_V, CMB_L, CMB_B = 369.82, 264.021, 48.253
V_MIN, V_MAX = 600.0, 40000.0
LG_EDGE_MPC = 1.1                  # zero-velocity surface of the Local Group, 1.06 +/- 0.07 Mpc (McConnachie 2012)
MATCH_ARCSEC = 30.0

MORPH_MAX = 20                     # zcat: morph_type above this is not a galaxy (see step 4 above)

QUERIES = {
    "neargalcat": ('SELECT name, ra, dec, "distance", radial_velocity FROM neargalcat', ["name", "ra", "dec", "distance", "radial_velocity"]),
    "zcat": ("SELECT name, ra, dec, radial_velocity, morph_type FROM zcat WHERE radial_velocity IS NOT NULL",
             ["name", "ra", "dec", "radial_velocity", "morph_type"]),
    "rc3": ("SELECT name, ra, dec, radial_velocity FROM rc3 WHERE radial_velocity IS NOT NULL", ["name", "ra", "dec", "radial_velocity"]),
}
# The row counts of the tables as HEASARC served them on 2026-12-21 and 2026-12-22 (docs/SOURCES.md, "The galaxy field"). A different count
# means the source has changed: the run stops, unless --accept-changed-source says the change is wanted.
EXPECTED_ROWS = {"neargalcat": 869, "zcat": 41600, "rc3": 10663}


class SourceError(RuntimeError):
    pass


def unit(ra_deg, dec_deg):
    a, d = np.radians(ra_deg), np.radians(dec_deg)
    return np.stack([np.cos(d) * np.cos(a), np.cos(d) * np.sin(a), np.sin(d)], axis=-1)


def galactic_to_equatorial(l_deg, b_deg):
    """IAU 1958 galactic system: north galactic pole RA 192.85948, Dec 27.12825, l of the north celestial pole 122.93192."""
    ra_p, dec_p, l_ncp = map(math.radians, (192.85948, 27.12825, 122.93192))
    l, b = math.radians(l_deg), math.radians(b_deg)
    sd = math.sin(b) * math.sin(dec_p) + math.cos(b) * math.cos(dec_p) * math.cos(l_ncp - l)
    dec = math.asin(sd)
    y = math.cos(b) * math.sin(l_ncp - l)
    x = math.sin(b) * math.cos(dec_p) - math.cos(b) * math.sin(dec_p) * math.cos(l_ncp - l)
    ra = ra_p + math.atan2(y, x)
    return np.array([math.cos(dec) * math.cos(ra), math.cos(dec) * math.sin(ra), math.sin(dec)])


def cmb_frame_z(z_helio, cos_alpha):
    """The CMB-frame redshift of a heliocentric redshift [z_helio] seen at an angle alpha from the CMB dipole apex (arrays or numbers).
    Carr & Davis 2021 (arXiv:2102.06874), eq. 2: (1 + z_helio) = (1 + z_cmb)(1 + z_sun). z_sun is the Sun's own contribution, the special-
    relativistic Doppler shift of its velocity towards the apex projected on the line of sight (their section 2.2); it is negative towards
    the apex. The additive form z_cmb = z_helio - z_sun (v_cmb = v_helio + 369.82 cos alpha) is short by exactly z_cmb * z_sun: up to
    1.6e-4 in z at the field's 40,000 km/s, which is 0.7 Mpc."""
    beta = CMB_V / C_KMS * cos_alpha
    z_sun = np.sqrt((1 - beta) / (1 + beta)) - 1
    return (1 + z_helio) / (1 + z_sun) - 1


def comoving_mpc(z):
    """Comoving distance, flat LCDM (radiation neglected), by trapezoidal integration on a fine grid."""
    zg = np.linspace(0.0, 0.25, 5001)
    e = np.sqrt(OMEGA_M * (1 + zg) ** 3 + (1 - OMEGA_M))
    f = 1.0 / e
    cum = np.concatenate([[0.0], np.cumsum(0.5 * (f[1:] + f[:-1]) * np.diff(zg))])
    return (C_KMS / H0) * np.interp(z, zg, cum)


def match(a_units, tree, arcsec):
    r = 2 * math.sin(math.radians(arcsec / 3600.0) / 2)
    d, _ = tree.query(a_units, distance_upper_bound=r)
    return np.isfinite(d)


def check_inputs(raw, accept_changed=False):
    """Raises SourceError unless [raw] has every table, with rows of the queried width and the expected number of them."""
    for k, (_, cols) in QUERIES.items():
        if k not in raw:
            raise SourceError("the input has no table %s" % k)
        wrong = [i for i, r in enumerate(raw[k]) if len(r) != len(cols)]
        if wrong:
            raise SourceError("table %s: row %d has %d columns, the query has %d (%s); a cache written by an older version of this script "
                              "must be fetched again with --refresh" % (k, wrong[0] + 1, len(raw[k][wrong[0]]), len(cols), ", ".join(cols)))
    changed = {k: (len(raw[k]), n) for k, n in EXPECTED_ROWS.items() if len(raw[k]) != n}
    if changed:
        msg = "; ".join("%s has %d rows, %d expected" % (k, got, n) for k, (got, n) in changed.items())
        if not accept_changed:
            raise SourceError(msg + ". The source has changed: check it, then run again with --accept-changed-source and update EXPECTED_ROWS "
                              "and docs/SOURCES.md")
        print("WARNING, accepted: " + msg)


def fetch_inputs(cache=None, refresh=False, accept_changed=False, query=None):
    """The raw rows of every table: read from [cache] if it exists (and not [refresh]), else downloaded; a download is checked completely
    before the cache is written."""
    if cache and os.path.exists(cache) and not refresh:
        try:
            with open(cache, encoding="utf-8") as f:
                raw = json.load(f)
        except ValueError as e:
            raise SourceError("the cache %s cannot be read (%s); fetch it again with --refresh" % (cache, e)) from None
        check_inputs(raw, accept_changed)
        return raw
    query = query or tap.query                  # looked up at call time, so that a test can replace tap.query
    raw = {k: query(q, cols) for k, (q, cols) in QUERIES.items()}
    check_inputs(raw, accept_changed)
    if cache:
        write_atomic(cache, json.dumps(raw))
    return raw


def drop_non_galaxies(zrows):
    """zcat rows without the entries that the catalogue marks as not galaxies (morph_type > MORPH_MAX), and the count of dropped rows per type."""
    kept, dropped = [], {}
    for r in zrows:
        t = r[4]
        if t is not None and t > MORPH_MAX:
            dropped[t] = dropped.get(t, 0) + 1
        else:
            kept.append(r)
    return kept, dropped


def redshift_part(rows, apex):
    """The rows of a redshift catalogue ([name, ra, dec, cz, ...]) inside the velocity window: their unit vectors, comoving distances (Mpc) and
    the rows themselves, in the same order."""
    ra = np.array([r[1] for r in rows], dtype=float); dec = np.array([r[2] for r in rows], dtype=float); v = np.array([r[3] for r in rows], dtype=float)
    u = unit(ra, dec)
    ok = np.isfinite(v) & np.isfinite(ra) & np.isfinite(dec)
    z = cmb_frame_z(v / C_KMS, u @ apex)
    ok &= (C_KMS * z >= V_MIN) & (C_KMS * z <= V_MAX)
    return u[ok], comoving_mpc(z[ok]), [r for r, k in zip(rows, ok) if k]


def build(raw):
    """The galaxy field from the raw rows: unit vectors, distances (Mpc), source codes, and a dict of the counts on the way. The dict also
    holds "zcat_rows", the zcat rows that are in the field, in the file's order: the i-th is point neargalcat + i (tools/verify_galaxy_field.py)."""
    apex = galactic_to_equatorial(CMB_L, CMB_B)
    stats = {}

    # --- Nearby Galaxy Catalog: own distances
    ng = [r for r in raw["neargalcat"] if r[3] == r[3] and r[3] >= LG_EDGE_MPC]
    ng_all = unit(np.array([r[1] for r in raw["neargalcat"]]), np.array([r[2] for r in raw["neargalcat"]]))
    ng_u = unit(np.array([r[1] for r in ng]), np.array([r[2] for r in ng]))
    ng_d = np.array([r[3] for r in ng])
    tree = cKDTree(ng_all)

    zrows, dropped = drop_non_galaxies(raw["zcat"])
    stats["zcat_not_galaxies"] = dropped
    stats["zcat_no_type"] = sum(1 for r in raw["zcat"] if r[4] is None)
    z_u, z_d, z_rows = redshift_part(zrows, apex)
    keep = ~match(z_u, tree, MATCH_ARCSEC)
    z_u, z_d = z_u[keep], z_d[keep]
    stats["zcat_rows"] = [r for r, k in zip(z_rows, keep) if k]
    tree2 = cKDTree(np.concatenate([ng_all, z_u]))

    r_u, r_d, _ = redshift_part(raw["rc3"], apex)
    keep = ~match(r_u, tree2, MATCH_ARCSEC)
    r_u, r_d = r_u[keep], r_d[keep]

    units = np.concatenate([ng_u, z_u, r_u])
    dist = np.concatenate([ng_d, z_d, r_d])
    src = np.concatenate([np.zeros(len(ng_d)), np.ones(len(z_d)), np.full(len(r_d), 2)]).astype(np.uint8)
    stats.update(neargalcat=len(ng_d), zcat=len(z_d), rc3=len(r_d))
    return units, dist, src, stats


def encode(units, dist, src):
    """The bytes of galaxy_field.bin (format in step 6 above)."""
    xyz = (units * (dist * MLY_PER_MPC)[:, None]).astype(">f4")
    out = [b"GFLD", struct.pack(">II", 1, len(src))]
    for k in range(3):
        out.append(np.ascontiguousarray(xyz[:, k]).tobytes())
    out.append(src.tobytes())
    return b"".join(out)


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", help="JSON file for the raw query results (read if it exists, else written after a complete download)")
    ap.add_argument("--refresh", action="store_true", help="download again even if the cache exists; the cache is replaced only on success")
    ap.add_argument("--accept-changed-source", action="store_true", help="go on although a table's row count differs from EXPECTED_ROWS")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res", "raw", "galaxy_field.bin"))
    args = ap.parse_args(argv)
    try:
        raw = fetch_inputs(args.cache, args.refresh, args.accept_changed_source)
    except (tap.TapError, SourceError) as e:
        print("error: %s. Nothing was written." % e, file=sys.stderr)
        return 1
    print({k: len(v) for k, v in raw.items()}, "rows fetched")

    units, dist, src, stats = build(raw)
    n = len(src)
    d = stats["zcat_not_galaxies"]
    print("zcat entries that are not galaxies (morph_type > %d), dropped: %d (%s); zcat entries without a type, kept: %d"
          % (MORPH_MAX, sum(d.values()), ", ".join("type %d: %d" % (t, d[t]) for t in sorted(d)), stats["zcat_no_type"]))
    print("galaxies kept: Nearby Galaxy Catalog %d, zcat %d, RC3 %d, total %d" % (stats["neargalcat"], stats["zcat"], stats["rc3"], n))
    print("distance (Mpc) percentiles 5/50/95/max: %s" % np.round(np.percentile(dist, [5, 50, 95, 100]), 1))

    write_atomic(args.out, encode(units, dist, src))
    print("wrote", os.path.abspath(args.out), os.path.getsize(args.out), "bytes")

    # --- verification: real structures must stand out
    def cone_count(ra, dec, radius_deg, d_lo, d_hi):
        c = unit(np.array([ra]), np.array([dec]))[0]
        inside = (units @ c) > math.cos(math.radians(radius_deg))
        return int(np.sum(inside & (dist >= d_lo) & (dist <= d_hi)))

    rng = np.random.default_rng(1)
    def background(radius_deg, d_lo, d_hi, n_cones=300, dec_range=(10, 50)):
        counts = []
        while len(counts) < n_cones:
            ra = rng.uniform(100, 260); dec = rng.uniform(*dec_range)
            counts.append(cone_count(ra, dec, radius_deg, d_lo, d_hi))
        return float(np.mean(counts))

    # Coma cluster: NGC 4874 at RA 194.8988, Dec +27.9594, about 100 Mpc (z = 0.0231)
    coma = cone_count(194.95, 27.98, 2.0, 85, 115)
    print("Coma cone (2 deg, 85-115 Mpc): %d galaxies; the same cone elsewhere in the northern sky: %.1f on average" % (coma, background(2.0, 85, 115)))
    # Virgo: M87 at RA 187.7059, Dec +12.3911, about 16.5 Mpc
    virgo = cone_count(187.70, 12.39, 6.0, 8, 30)
    print("Virgo cone (6 deg, 8-30 Mpc): %d galaxies; elsewhere: %.1f on average" % (virgo, background(6.0, 8, 30)))

    return 0


if __name__ == "__main__":
    sys.exit(main())
