"""
Independent check of the galaxy field (app/src/main/res/raw/galaxy_field.bin).

Takes random galaxies (NGC, IC and UGC numbers) from the CfA Redshift Catalog rows that are in the field, asks NASA/IPAC NED for the same
galaxy, and compares (1) the position, (2) the velocity, (3) the distance recomputed from NED's redshift, and (4) the file's point for that
galaxy with where it should be. Which rows are in the field, and which point is theirs, comes from the generator (make_galaxy_field.build):
a row it drops (not a galaxy, outside the velocity window, or the same galaxy as a Nearby Galaxy Catalog entry) is never sampled, and the
file must be the one this cache gives, point for point, or nothing is checked.
A galaxy whose catalogue velocity disagrees with NED is a bad catalogue entry, not a fault in the pipeline.
The move to the CMB frame is the generator's own (make_galaxy_field.cmb_frame_z, the one correction both scripts must share); the apex
direction and the distance integral are computed here separately.

Usage: python3 tools/verify_galaxy_field.py --cache raw.json   (the same cache file that make_galaxy_field.py wrote with --cache)
Needs numpy, scipy (for the generator's module) and a network connection to ned.ipac.caltech.edu. The result of the last run is in
docs/SOURCES.md.
"""
import argparse, json, math, os, random, re, struct, sys, urllib.request, urllib.parse
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_galaxy_field import build, cmb_frame_z
C = 299792.458
MLY_PER_MPC = 3.261563777
NED_NAME = re.compile(r"[NIU]\d{1,5}")        # zcat's NGC, IC and UGC names, which NED knows as "NGC n", "IC n", "UGC n"
def gal2eq(l, b):
    l, b = math.radians(l), math.radians(b)
    x = (math.cos(b)*math.cos(l), math.cos(b)*math.sin(l), math.sin(b))
    M = [[-0.0548755604162154, -0.8734370902348850, -0.4838350155487132],
         [ 0.4941094278755837, -0.4448296299600112,  0.7469822444972189],
         [-0.8676661490190047, -0.1980763734312015,  0.4559837761750669]]
    return tuple(sum(M[j][i]*x[j] for j in range(3)) for i in range(3))   # galactic -> equatorial = M^T x
APEX = gal2eq(264.021, 48.253)
def unit(ra, dec):
    ra, dec = math.radians(ra), math.radians(dec)
    return (math.cos(dec)*math.cos(ra), math.cos(dec)*math.sin(ra), math.sin(dec))
def comoving_mpc(z, H0=67.66, Om=0.3111):
    n = 2000; dz = z / n; s = 0.0
    f = lambda x: 1.0 / math.sqrt(Om*(1+x)**3 + (1-Om))
    for i in range(n+1):
        w = 1 if i in (0, n) else (4 if i % 2 else 2)
        s += w * f(i*dz)
    return C / H0 * s * dz / 3
def ned(name):
    u = "https://ned.ipac.caltech.edu/srs/ObjectLookup?name=" + urllib.parse.quote(name) + "&of=ascii_bar"
    try:
        d = json.load(urllib.request.urlopen(u, timeout=40))
        p = d.get("Preferred") or {}
        pos = p.get("Position") or {}; z = p.get("Redshift") or {}
        return p.get("Name"), pos.get("RA"), pos.get("Dec"), z.get("Value")
    except Exception as e:
        return None


def candidates(stats):
    """The zcat galaxies in the field that NED can be asked about by name, between 1,500 and 25,000 km/s: (index of the point in the file, row)."""
    first = stats["neargalcat"]
    return [(first + i, r) for i, r in enumerate(stats["zcat_rows"])
            if NED_NAME.fullmatch(r[0] or "") and r[3] is not None and 1500 < r[3] < 25000]


def read_field(data):
    """The points (million light-years, one row each) and source codes of a galaxy_field.bin."""
    if data[:4] != b"GFLD" or len(data) < 12:
        raise ValueError("not a galaxy field file")
    n = struct.unpack(">I", data[8:12])[0]
    if len(data) != 12 + 13 * n:
        raise ValueError("the file has %d bytes, %d points need %d" % (len(data), n, 12 + 13 * n))
    xyz = np.frombuffer(data[12:12 + 12 * n], dtype=">f4").reshape(3, n).T.astype(float)
    return xyz, np.frombuffer(data[12 + 12 * n:], dtype=np.uint8)


def file_offset_mpc(xyz, index, ra, dec, d_mpc):
    """How far the file's point [index] is from the place at [ra], [dec] and the distance [d_mpc], in Mpc."""
    p = np.array(unit(ra, dec)) * d_mpc * MLY_PER_MPC
    return float(np.linalg.norm(xyz[index] - p)) / MLY_PER_MPC


def summary(results):
    """The comparison of the galaxies NED answered for, or None if it answered for none (a run without a network, or NED down)."""
    ok = [o for o in results if len(o) == 7]
    if not ok:
        return None
    sep = np.array([o[1] for o in ok]); dv = np.array([o[2] - o[3] for o in ok])
    dd = np.array([abs(o[4] - o[5]) for o in ok]); off = np.array([o[6] for o in ok])
    return {
        "answers": len(ok),
        "sep_arcsec": (float(np.median(sep)), float(np.percentile(sep, 90)), float(sep.max())),
        "dv_kms": (float(np.median(dv)), float(np.percentile(np.abs(dv), 90)), float(np.abs(dv).max())),
        "dd_mpc": (float(np.median(dd)), float(dd.max())),
        "off_mpc": (float(np.median(off)), float(off.max())),
        "check": [o for o in ok if o[1] > 30 or abs(o[2] - o[3]) > 300 or o[6] > 0.5],
    }


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", required=True, help="JSON file with the raw HEASARC rows (from make_galaxy_field.py --cache)")
    ap.add_argument("--bin", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res", "raw", "galaxy_field.bin"))
    ap.add_argument("--n", type=int, default=60)
    args = ap.parse_args(argv)
    with open(args.cache, encoding="utf-8") as f:
        raw = json.load(f)
    with open(args.bin, "rb") as f:
        xyz, src = read_field(f.read())
    _, _, built_src, stats = build(raw)
    if not np.array_equal(src, built_src):
        print("error: the file was not made from this cache (it has %d points, the cache gives %d, or their sources differ). Nothing was checked."
              % (len(src), len(built_src)), file=sys.stderr)
        return 1
    pool = candidates(stats)
    rows = random.Random(7).sample(pool, min(args.n, len(pool)))
    out = []
    for index, r in rows:
        nm = {"N": "NGC ", "I": "IC ", "U": "UGC "}[r[0][0]] + r[0][1:]
        res = ned(nm)
        if not res or res[1] is None or res[3] is None: out.append((nm, "no NED answer")); continue
        _, ra, dec, zned = res
        sep = math.degrees(math.acos(max(-1, min(1, sum(a*b_ for a, b_ in zip(unit(r[1], r[2]), unit(ra, dec))))))) * 3600
        vh = r[3]; vn = zned * C
        d_mine = comoving_mpc(cmb_frame_z(vh / C, sum(a*b_ for a, b_ in zip(unit(r[1], r[2]), APEX))))
        d_ned = comoving_mpc(cmb_frame_z(zned, sum(a*b_ for a, b_ in zip(unit(ra, dec), APEX))))
        out.append((nm, sep, vh, vn, d_mine, d_ned, file_offset_mpc(xyz, index, r[1], r[2], d_mine)))
    s = summary(out)
    print("asked NED about", len(out), "of the", len(pool), "named zcat galaxies in the field, answers for", s["answers"] if s else 0)
    if s is None:
        print("error: NED answered for none of them, so nothing was compared", file=sys.stderr)
        return 1
    print("position difference HEASARC vs NED, arcsec: median %.1f, 90%% %.1f, max %.1f" % s["sep_arcsec"])
    print("velocity difference zcat - NED, km/s: median %.0f, 90%% |%.0f|, max |%.0f|" % s["dv_kms"])
    print("distance difference between zcat velocity and NED redshift, Mpc: median %.2f, max %.2f" % s["dd_mpc"])
    print("distance from the galaxy's point in the file to where it should be, Mpc: median %.3f, max %.3f" % s["off_mpc"])
    for o in s["check"]:
        print("  CHECK", o[0], "sep %.0f arcsec, dv %.0f km/s, off %.2f Mpc" % (o[1], o[2]-o[3], o[6]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
