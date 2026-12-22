"""
Independent check of the galaxy field (app/src/main/res/raw/galaxy_field.bin).

Takes random galaxies (NGC, IC and UGC numbers) from the CfA Redshift Catalog rows that the field was made from, asks NASA/IPAC NED for the same
galaxy, and compares (1) the position, (2) the velocity, (3) the distance recomputed from NED's redshift, and (4) where the file has that galaxy.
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
from make_galaxy_field import cmb_frame_z
C = 299792.458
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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", required=True, help="JSON file with the raw HEASARC rows (from make_galaxy_field.py --cache)")
    ap.add_argument("--bin", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res", "raw", "galaxy_field.bin"))
    ap.add_argument("--n", type=int, default=60)
    args = ap.parse_args()
    with open(args.cache, encoding="utf-8") as f:
        raw = json.load(f)
    with open(args.bin, "rb") as f:
        b = f.read()
    n = struct.unpack(">I", b[8:12])[0]
    xyz = np.frombuffer(b[12:12+12*n], dtype=">f4").reshape(3, n).T.astype(float)     # million ly
    rng = random.Random(7)
    rows = [r for r in raw["zcat"] if re.fullmatch(r"[NIU]\d{1,5}", r[0] or "") and r[3] is not None and 1500 < r[3] < 25000]
    rows = rng.sample(rows, args.n)
    out = []
    for r in rows:
        nm = {"N": "NGC ", "I": "IC ", "U": "UGC "}[r[0][0]] + r[0][1:]
        res = ned(nm)
        if not res or res[1] is None or res[3] is None: out.append((nm, "no NED answer")); continue
        _, ra, dec, zned = res
        sep = math.degrees(math.acos(max(-1, min(1, sum(a*b_ for a, b_ in zip(unit(r[1], r[2]), unit(ra, dec))))))) * 3600
        vh = r[3]; vn = zned * C
        d_mine = comoving_mpc(cmb_frame_z(vh / C, sum(a*b_ for a, b_ in zip(unit(r[1], r[2]), APEX))))
        d_ned = comoving_mpc(cmb_frame_z(zned, sum(a*b_ for a, b_ in zip(unit(ra, dec), APEX))))
        # the point in the file nearest to where this galaxy should be
        p = np.array(unit(r[1], r[2])) * d_mine * 3.261563777
        k = np.argmin(np.linalg.norm(xyz - p, axis=1)); off = np.linalg.norm(xyz[k] - p) / 3.261563777
        out.append((nm, sep, vh, vn, d_mine, d_ned, off))
    ok = [o for o in out if len(o) == 7]
    print("asked NED about", len(out), "galaxies, answers for", len(ok))
    sep = np.array([o[1] for o in ok]); dv = np.array([o[2]-o[3] for o in ok]); dd = np.array([abs(o[4]-o[5]) for o in ok]); off = np.array([o[6] for o in ok])
    print("position difference HEASARC vs NED, arcsec: median %.1f, 90%% %.1f, max %.1f" % (np.median(sep), np.percentile(sep, 90), sep.max()))
    print("velocity difference zcat - NED, km/s: median %.0f, 90%% |%.0f|, max |%.0f|" % (np.median(dv), np.percentile(np.abs(dv), 90), np.abs(dv).max()))
    print("distance difference between zcat velocity and NED redshift, Mpc: median %.2f, max %.2f" % (np.median(dd), dd.max()))
    print("distance from the file's point to where the galaxy should be, Mpc: median %.3f, max %.3f" % (np.median(off), off.max()))
    for o in ok:
        if o[1] > 30 or abs(o[2]-o[3]) > 300 or o[6] > 0.5: print("  CHECK", o[0], "sep %.0f arcsec, dv %.0f km/s, off %.2f Mpc" % (o[1], o[2]-o[3], o[6]))


if __name__ == "__main__":
    main()
