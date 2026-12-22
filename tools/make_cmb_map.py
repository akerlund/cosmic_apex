#!/usr/bin/env python3
"""
Builds app/src/main/res/raw/cmb_map.bin: the all-sky map of the cosmic microwave background that the app can draw behind everything.

Source: the Planck 2018 (Public Data Release 3) CMB temperature map made with SMICA, the baseline of Planck 2018 results IV,
"Diffuse component separation" (arXiv:1807.06208). Open data, from NASA/IPAC IRSA:
  https://irsa.ipac.caltech.edu/data/Planck/release_3/all-sky-maps/maps/component-maps/cmb/COM_CMB_IQU-smica_2048_R3.00_full.fits
  (2,013,312,960 bytes; HEALPix Nside 2048, NESTED ordering, Galactic coordinates, field I_STOKES in K_CMB, 50,331,648 pixels, none unseen.)
  Planck 2018 IV, Sect. 4.1: "Only SMICA has been inpainted within a Galactic mask": the strong foreground in the Galactic plane (and at
  bright point sources) has been replaced by a constrained realisation, and such maps "are primarily intended for publication and
  presentation purposes, rather than scientific analysis". That is what the app uses it for. In the picture the filled-in strip along the
  Galactic plane near the centre looks paler and smoother, and so do a few patches at point sources.

Method (documented in docs/SOURCES.md, "The CMB map"):
  1. Read the temperature column of the FITS binary table (read-only memory map; the file is not modified).
  2. Nside 2048 -> 256: the mean of 64 consecutive NESTED pixels (that is exactly the parent pixel of the coarser grid).
  3. Fit and subtract a monopole and a dipole (a least-squares fit of a + b.n to the whole sky; the pixels have equal area).
     The dipole is the Sun's motion (369.82 km/s towards l = 264.021, b = 48.253) and the app draws it as vectors, so the map must show
     what is left: the primordial anisotropies, around 100 microkelvin rms on 2.7255 K. The SMICA map comes with the monopole and
     the dipole already removed: the fit finds 0.00 microkelvin of each, so the subtraction changes nothing. It is kept as a check.
  4. Resample onto an equirectangular grid of 1440 x 720 cells in J2000 equatorial coordinates (right ascension 0..360 degrees to the
     right, declination +90 at the top; 0.25 degrees per cell), so that the app needs no rotation at run time: for each cell centre the
     equatorial direction is turned into Galactic coordinates with the same matrix as astro/Astro.kt and looked up in the Nside 256 map.
  5. Quantise to 8 bits: level = round(127.5 + 127.5 * T / 300 microK), clipped to 0..255 (300 microK is the colour range of
     the Planck papers). 127.5 is "average".
  6. Output, big-endian: "CMB1", uint16 width, uint16 height, uint16 range in microkelvin, then width*height uint8 levels, row by row from the top.

It prints the checks that the numbers are right: the dipole that was removed, the RMS, and the Cold Spot at (l, b) = (209, -57).

Needs numpy (a development tool, not part of the app). Usage: tools/make_cmb_map.py path/to/COM_CMB_IQU-smica_2048_R3.00_full.fits [--out path]
"""
import argparse, math, os, struct, sys
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from atomic import write_atomic

NSIDE_OUT = 256
W, H = 1440, 720
RANGE_UK = 300.0
# ICRS (J2000) -> Galactic, the same matrix as Astro.kt (ESA 1997 / Hipparcos definition).
EQ2GAL = np.array([
    [-0.0548755604, -0.8734370902, -0.4838350155],
    [+0.4941094279, -0.4448296300, +0.7469822445],
    [-0.8676661490, -0.1980763734, +0.4559837762],
])


# ---------------------------------------------------------------- HEALPix, NESTED scheme (Gorski et al. 2005, ApJ 622, 759)

def _spread(v):
    """Bits of v moved to the even positions (0, 2, 4, ...)."""
    v = v.astype(np.int64)
    v = (v | (v << 16)) & 0x0000FFFF0000FFFF
    v = (v | (v << 8)) & 0x00FF00FF00FF00FF
    v = (v | (v << 4)) & 0x0F0F0F0F0F0F0F0F
    v = (v | (v << 2)) & 0x3333333333333333
    v = (v | (v << 1)) & 0x5555555555555555
    return v


def _compact(v):
    """The inverse of _spread."""
    v = v.astype(np.int64) & 0x5555555555555555
    v = (v | (v >> 1)) & 0x3333333333333333
    v = (v | (v >> 2)) & 0x0F0F0F0F0F0F0F0F
    v = (v | (v >> 4)) & 0x00FF00FF00FF00FF
    v = (v | (v >> 8)) & 0x0000FFFF0000FFFF
    v = (v | (v >> 16)) & 0x00000000FFFFFFFF
    return v


JRLL = np.array([2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4])
JPLL = np.array([1, 3, 5, 7, 0, 2, 4, 6, 1, 3, 5, 7])


def nest2ang(nside, pix):
    """(z = cos(theta), phi) of the centres of NESTED pixels."""
    pix = np.asarray(pix, dtype=np.int64)
    npface = nside * nside
    face = pix // npface
    ipf = pix % npface
    ix = _compact(ipf)
    iy = _compact(ipf >> 1)
    jr = JRLL[face] * nside - ix - iy - 1
    north = jr < nside
    south = jr > 3 * nside
    nr = np.where(north, jr, np.where(south, 4 * nside - jr, nside))
    z = np.where(north, 1.0 - nr * nr / (3.0 * nside * nside),
                 np.where(south, nr * nr / (3.0 * nside * nside) - 1.0, (2.0 * nside - jr) * 2.0 / (3.0 * nside)))
    kshift = np.where(north | south, 0, (jr - nside) & 1)
    jp = (JPLL[face] * nr + ix - iy + 1 + kshift) // 2
    jp = np.where(jp > 4 * nside, jp - 4 * nside, jp)
    jp = np.where(jp < 1, jp + 4 * nside, jp)
    phi = (jp - (kshift + 1) * 0.5) * (math.pi / 2) / nr
    return z, phi


def ang2nest(nside, z, phi):
    """The NESTED pixel that contains the direction (z = cos(theta), phi)."""
    z = np.asarray(z, dtype=np.float64)
    tt = np.mod(phi, 2 * math.pi) * (2 / math.pi)              # in [0, 4)
    za = np.abs(z)
    # equatorial belt
    t1 = nside * (0.5 + tt)
    t2 = nside * z * 0.75
    jp_e = (t1 - t2).astype(np.int64)
    jm_e = (t1 + t2).astype(np.int64)
    ifp = jp_e // nside
    ifm = jm_e // nside
    face_e = np.where(ifp == ifm, ifp | 4, np.where(ifp < ifm, ifp, ifm + 8))
    ix_e = jm_e & (nside - 1)
    iy_e = nside - (jp_e & (nside - 1)) - 1
    # polar caps
    ntt = np.minimum(3, tt.astype(np.int64))
    tp = tt - ntt
    tmp = nside * np.sqrt(np.maximum(3 * (1 - za), 0.0))
    jp_p = np.minimum((tp * tmp).astype(np.int64), nside - 1)
    jm_p = np.minimum(((1 - tp) * tmp).astype(np.int64), nside - 1)
    north = z >= 0
    ix_p = np.where(north, nside - jm_p - 1, jp_p)
    iy_p = np.where(north, nside - jp_p - 1, jm_p)
    face_p = np.where(north, ntt, ntt + 8)
    eq = za <= 2.0 / 3.0
    ix = np.where(eq, ix_e, ix_p)
    iy = np.where(eq, iy_e, iy_p)
    face = np.where(eq, face_e, face_p)
    return face * nside * nside + _spread(ix) + (_spread(iy) << 1)


def self_test_healpix():
    # Nside 1: the three pixels whose centres are known (Gorski et al. 2005, Fig. 4): face 0 at z = 2/3, phi = 45 deg;
    # face 4 on the equator at phi = 0; face 8 at z = -2/3, phi = 45 deg.
    z, phi = nest2ang(1, np.array([0, 4, 8]))
    assert np.allclose(z, [2 / 3, 0, -2 / 3]) and np.allclose(phi, [math.pi / 4, 0, math.pi / 4]), (z, phi)
    # Round trip over every pixel of Nside 256: the centre of a pixel is in that pixel.
    n = 12 * NSIDE_OUT ** 2
    pix = np.arange(n)
    z, phi = nest2ang(NSIDE_OUT, pix)
    back = ang2nest(NSIDE_OUT, z, phi)
    bad = int(np.count_nonzero(back != pix))
    assert bad == 0, f"{bad} of {n} pixels do not round-trip"
    # Equal areas: every pixel is the nearest one to its own centre among its neighbours is not needed; the count per face is.
    print(f"HEALPix: Nside 1 centres and the round trip over all {n} pixels of Nside {NSIDE_OUT} agree")


# ---------------------------------------------------------------- FITS (FITS Standard 4.0, IAU FITS Working Group 2016)

BLOCK = 2880                         # Sect. 3.1: every FITS structure is a whole number of 2880-byte blocks
CARD = 80                            # Sect. 3.3.1: 36 keyword records of 80 ASCII characters per header block


class FitsError(ValueError):
    pass


def _card_value(card):
    """The value of a keyword record "KEY     = value / comment": a string (Sect. 4.2.1: in single quotes, '' is one quote) or the raw text."""
    v = card[10:].lstrip()
    if v.startswith("'"):
        out, k = [], 1
        while True:
            q = v.find("'", k)
            if q < 0:
                raise FitsError("the string value of %r has no closing quote" % card[:8].strip())
            out.append(v[k:q])
            if v[q + 1:q + 2] == "'":                  # a doubled quote is a quote inside the string
                out.append("'"); k = q + 2
            else:
                return "".join(out).rstrip()
    return v.split("/")[0].strip()


def read_header(f):
    """The keyword values of the header that starts at the current position of [f], which is left at the first byte after the header."""
    cards = {}
    first = f.tell()
    while True:
        at = f.tell()
        block = f.read(BLOCK)
        if len(block) != BLOCK:
            what = "the file ends" if not block else "the file ends %d bytes into a header block" % len(block)
            raise FitsError("%s at byte %d before the END keyword of the header that starts at byte %d" % (what, at, first))
        for i in range(0, BLOCK, CARD):
            raw = block[i:i + CARD]
            if any(c < 32 or c > 126 for c in raw):
                raise FitsError("the keyword record at byte %d is not ASCII text: this is not a FITS header" % (at + i))
            card = raw.decode("ascii")
            key = card[:8].strip()
            if key == "END":
                return cards
            if card[8:10] == "= ":
                cards[key] = _card_value(card)


def data_bytes(hdr):
    """The size of the data that follows a header, without the fill to a whole block (Sect. 4.4.1, Eqs. 1 and 2)."""
    try:
        naxis = int(hdr["NAXIS"])
        n = 1 if naxis > 0 else 0
        for k in range(1, naxis + 1):
            n *= int(hdr["NAXIS%d" % k])
        bits = abs(int(hdr["BITPIX"])) * int(hdr.get("GCOUNT", 1)) * (int(hdr.get("PCOUNT", 0)) + n) if naxis > 0 else 0
    except (KeyError, ValueError) as e:
        raise FitsError("the header does not give the size of its data: %s" % e) from None
    if bits < 0:
        raise FitsError("the header gives a negative data size")
    return bits // 8


def read_fits_column(path):
    """The first binary table of the file: its header values, its fields, where its rows start, the row count and the row length."""
    with open(path, "rb") as f:
        size = os.fstat(f.fileno()).st_size
        primary = read_header(f)
        if primary.get("SIMPLE") != "T":
            raise FitsError("the primary header does not start with SIMPLE = T")
        skip = -(-data_bytes(primary) // BLOCK) * BLOCK                 # the primary data, if any, padded to a whole block
        f.seek(f.tell() + skip)
        hdr = read_header(f)
        data_start = f.tell()
    if hdr.get("XTENSION") != "BINTABLE":
        raise FitsError("the first extension is %r, a BINTABLE expected" % hdr.get("XTENSION"))
    try:
        nrows, rowlen, nfields = int(hdr["NAXIS2"]), int(hdr["NAXIS1"]), int(hdr["TFIELDS"])
        fields = [(hdr["TTYPE%d" % i], hdr["TFORM%d" % i], hdr.get("TUNIT%d" % i, "")) for i in range(1, nfields + 1)]
    except (KeyError, ValueError) as e:
        raise FitsError("the binary table header is incomplete: %s" % e) from None
    need = data_start + data_bytes(hdr)
    if size < need:
        raise FitsError("the file has %d bytes, but the table that starts at byte %d needs %d: it is truncated" % (size, data_start, need))
    return hdr, fields, data_start, nrows, rowlen


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("fits")
    ap.add_argument("--out", default="app/src/main/res/raw/cmb_map.bin")
    args = ap.parse_args()

    self_test_healpix()
    try:
        hdr, fields, start, nrows, rowlen = read_fits_column(args.fits)
    except (OSError, FitsError) as e:
        print("error: %s: %s. Nothing was written." % (args.fits, e), file=sys.stderr)
        return 1
    print("FITS:", {k: hdr.get(k) for k in ("NSIDE", "ORDERING", "COORDSYS", "FIRSTPIX", "LASTPIX", "PIXTYPE", "METHOD", "TTYPE1", "TUNIT1")})
    assert hdr["ORDERING"] == "NESTED" and hdr["COORDSYS"] == "GALACTIC" and fields[0][0].startswith("I_STOKES") and fields[0][2] == "K_CMB", fields[:2]
    assert fields[0][1].strip() in ("E", "1E"), fields[0]
    nside_in = int(hdr["NSIDE"])
    npix = 12 * nside_in ** 2
    # Rows hold several values each (TFORM like '1024E'): the map is a sequence of rows.
    per_row = int(''.join(ch for ch in fields[0][1] if ch.isdigit()) or 1)
    if 4 * per_row > rowlen:
        print("error: the temperature column (%d floats) is longer than a row (%d bytes). Nothing was written." % (per_row, rowlen), file=sys.stderr)
        return 1
    # Layout of one row: all fields back to back; the temperature field is the first.
    raw = np.memmap(args.fits, dtype=np.uint8, mode="r", offset=start, shape=(nrows, rowlen))
    t = np.empty((nrows, per_row), dtype=">f4")
    t[:] = raw[:, :4 * per_row].copy().view(">f4")
    t = t.reshape(-1)
    assert t.size == npix, (t.size, npix)
    assert np.isfinite(t).all() and not (t < -1e20).any(), "the map has unseen pixels"
    print(f"read {t.size} pixels (Nside {nside_in}); mean {t.mean() * 1e6:+.2f} uK, rms {t.std() * 1e6:.1f} uK")

    # 2. Nside 2048 -> 256 by averaging the 64 NESTED children of each parent pixel.
    ratio = (nside_in // NSIDE_OUT) ** 2
    m = t.astype(np.float64).reshape(-1, ratio).mean(axis=1) * 1e6        # microkelvin
    n = m.size
    z, phi = nest2ang(NSIDE_OUT, np.arange(n))
    st = np.sqrt(1 - z * z)
    nx, ny, nz = st * np.cos(phi), st * np.sin(phi), z

    # 3. Monopole and dipole by least squares over the equal-area pixels.
    A = np.stack([np.ones(n), nx, ny, nz], axis=1)
    coef, *_ = np.linalg.lstsq(A, m, rcond=None)
    amp = float(np.linalg.norm(coef[1:]))
    gl = math.degrees(math.atan2(coef[2], coef[1])) % 360
    gb = math.degrees(math.asin(coef[3] / amp))
    print(f"fitted monopole {coef[0]:+.2f} uK and dipole {amp:.2f} uK towards (l, b) = ({gl:.1f}, {gb:+.1f}) before subtraction")
    m = m - A @ coef
    print(f"after the subtraction: rms {m.std():.1f} uK, min {m.min():.0f}, max {m.max():.0f} uK at Nside {NSIDE_OUT}")

    # 4. Equirectangular grid in J2000 equatorial coordinates.
    ra = (np.arange(W) + 0.5) * (360.0 / W)
    dec = 90.0 - (np.arange(H) + 0.5) * (180.0 / H)
    RA, DEC = np.meshgrid(np.radians(ra), np.radians(dec))
    eq = np.stack([np.cos(DEC) * np.cos(RA), np.cos(DEC) * np.sin(RA), np.sin(DEC)], axis=-1)
    gal = eq @ EQ2GAL.T
    # The matrix must put the galactic centre (RA 266.405, Dec -28.936) at l = 0, b = 0.
    gc = np.array([math.cos(math.radians(-28.936)) * math.cos(math.radians(266.405)),
                   math.cos(math.radians(-28.936)) * math.sin(math.radians(266.405)), math.sin(math.radians(-28.936))]) @ EQ2GAL.T
    assert abs(gc[0] - 1) < 1e-3 and abs(gc[1]) < 2e-3 and abs(gc[2]) < 2e-3, gc
    pix = ang2nest(NSIDE_OUT, gal[..., 2], np.arctan2(gal[..., 1], gal[..., 0]))
    grid = m[pix]                                                          # (H, W) microkelvin

    # Checks against the sky. The Cold Spot is at (b, l) = (-57, 209) (Vielva et al. 2004, arXiv:astro-ph/0310273; it is discussed in the
    # Planck data in Planck 2018 VII, Sect. 6.5), and in this map it is cold: -109 uK averaged within 5 degrees. Its mirror images and the
    # opposite point are not.
    def smoothed_at(l, b, radius_deg=5.0):
        lr, br = math.radians(l), math.radians(b)
        v = np.array([math.cos(br) * math.cos(lr), math.cos(br) * math.sin(lr), math.sin(br)])
        d = np.degrees(np.arccos(np.clip(np.stack([nx, ny, nz], axis=1) @ v, -1, 1)))
        return float(m[d < radius_deg].mean())
    cold = smoothed_at(209, -57)
    print(f"Cold Spot (l, b) = (209, -57), mean within 5 deg: {cold:+.0f} uK (mirror images: l -> 151: {smoothed_at(151, -57):+.0f}, b -> +57: {smoothed_at(209, 57):+.0f}, opposite point: {smoothed_at(29, 57):+.0f})")
    assert cold < -60, "the Cold Spot is not where it should be: the orientation of the map is wrong"
    # Smoothness: neighbouring cells of the output grid differ much less than random cells would (a wrong pixel ordering gives noise:
    # the mean absolute difference of two independent values is about 1.13 x the rms, of cells 0.25 deg apart in the real sky about 0.36).
    nb = float(np.abs(np.diff(grid, axis=1)).mean())
    print(f"mean difference between neighbouring cells {nb:.1f} uK (rms of the map {grid.std():.1f} uK; independent noise would give about {1.13 * grid.std():.0f})")
    assert nb < 0.6 * grid.std()

    # 5-6. Quantise and write.
    lev = np.clip(np.rint(127.5 + 127.5 * grid / RANGE_UK), 0, 255).astype(np.uint8)
    clipped = float((np.abs(grid) > RANGE_UK).mean() * 100)
    print(f"{clipped:.2f} % of the cells are beyond +/-{RANGE_UK:.0f} uK and are clipped")
    write_atomic(args.out, b"CMB1" + struct.pack(">HHH", W, H, int(RANGE_UK)) + lev.tobytes())
    print(f"wrote {args.out}: {W}x{H}, {W * H + 10} bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
