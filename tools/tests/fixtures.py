"""Builders for the offline test inputs: VOTables in the form HEASARC's TAP service sends, FITS headers and LaTeX tables."""
import base64, struct

VOT_NS = "http://www.ivoa.net/xml/VOTable/v1.3"

# (name, datatype, arraysize, null) for the columns the tests use; the layout follows a real HEASARC answer of 2026-12-22
ZCAT_FIELDS = [("name", "char", "*", None), ("ra", "double", None, None), ("dec", "double", None, None),
               ("radial_velocity", "int", None, -2147483648), ("morph_type", "short", None, -32768)]
ZCAT_ROWS = [["N2573", 25.40676, -89.33515, 2294, 4], ["A2241-8932", 348.22, -89.5, 18497, None], ["A0031-5653", 8.33129168, -56.60758079, 7500, 32]]


def binary_stream(fields, rows):
    """The bytes of a VOTable BINARY stream for [rows] (None becomes the column's null value)."""
    out = []
    for r in rows:
        for (name, dt, arr, null), v in zip(fields, r):
            if dt == "char":
                b = v.encode("latin-1")
                fixed = arr is None or arr.isdigit()               # no arraysize: one character; a number: that many
                out.append(b if fixed else struct.pack(">i", len(b)) + b)
            else:
                fmt = {"short": ">h", "int": ">i", "long": ">q", "float": ">f", "double": ">d"}[dt]
                out.append(struct.pack(fmt, null if v is None else v))
    return b"".join(out)


def votable(fields=ZCAT_FIELDS, rows=ZCAT_ROWS, lead="OK", trail=None, trail_text="", stream=None, data=None, resource_type="results"):
    """A VOTable document. [lead] is the QUERY_STATUS before the table (None: none), [trail] the one after it (None: none). [stream]
    replaces the base64 text, [data] the whole DATA element."""
    fx = []
    for name, dt, arr, null in fields:
        a = ' arraysize="%s"' % arr if arr else ""
        v = '<VALUES null="%d"/>' % null if null is not None else ""
        fx.append('<FIELD name="%s" datatype="%s"%s>%s</FIELD>' % (name, dt, a, v))
    if data is None:
        text = base64.b64encode(binary_stream(fields, rows)).decode() if stream is None else stream
        # wrapped at 60 characters as HEASARC does
        text = "\n".join(text[i:i + 60] for i in range(0, len(text), 60))
        data = '<DATA><BINARY><STREAM encoding="base64">\n%s\n</STREAM></BINARY></DATA>' % text
    parts = ['<?xml version="1.0"?>', '<VOTABLE xmlns="%s" version="1.4">' % VOT_NS, '<RESOURCE type="%s">' % resource_type]
    if lead:
        parts.append('<INFO name="QUERY_STATUS" value="%s">No errors detected in query preprocessing</INFO>' % lead)
    parts.append("<TABLE>" + "".join(fx) + data + "</TABLE>")
    if trail:
        parts.append('<INFO name="QUERY_STATUS" value="%s">%s</INFO>' % (trail, trail_text))
    parts += ["</RESOURCE>", "</VOTABLE>"]
    return "\n".join(parts).encode()


def card(key, value=None, comment=None):
    """One 80-character FITS keyword record."""
    if key == "END":
        return "END".ljust(80)
    s = key.ljust(8) + "= " + str(value).rjust(20) if not str(value).startswith("'") else key.ljust(8) + "= " + str(value)
    if comment:
        s += " / " + comment
    return s.ljust(80)[:80]


def header(cards, end=True, blocks=None):
    """A FITS header of the given records, filled with spaces to whole 2880-byte blocks ([blocks] forces a number of blocks)."""
    text = "".join(cards) + (card("END") if end else "")
    n = blocks if blocks is not None else -(-len(text) // 2880)
    return text.ljust(n * 2880).encode("ascii")


PRIMARY = [card("SIMPLE", "T"), card("BITPIX", 8), card("NAXIS", 0), card("EXTEND", "T")]


def bintable(nrows=4, rowlen=8, extra=()):
    return [card("XTENSION", "'BINTABLE'"), card("BITPIX", 8), card("NAXIS", 2), card("NAXIS1", rowlen), card("NAXIS2", nrows),
            card("PCOUNT", 0), card("GCOUNT", 1), card("TFIELDS", 1), card("TTYPE1", "'I_STOKES'"), card("TFORM1", "'1E      '"),
            card("TUNIT1", "'K_CMB   '")] + list(extra)


TABLE2 = r"""
\begin{deluxetable}{lrrr}
\tablecaption{Positions and velocities}
\tablehead{
\colhead{(1)} & \colhead{(2)} & \colhead{(3)} & \colhead{(4)} & \colhead{(5)} & \colhead{(6)} & \colhead{(7)} & \colhead{(8)} & \colhead{(9)}
}
\startdata
The Galaxy            &\\
Canis Major           & 240.0 & -8.0 & 0.31 & 14.29 & 0.3 & 7 & 1 & 87 \\
Pisces II             & 79.2 & -47.1 & 0.06 & 21.3 & 0.18 & 182 & & -226 \\
Andromeda XI          & 121.7 & -29.1 & 0.08 & 24.4 & 0.2 & 759 & $^{+70}_{-175}$ & -419 \\
Leo T\tablenotemark{a} & 214.9 & 43.7 & 0.03 & 23.1 & 0.1 & 417: & 19: & 38 \\
~\\
\enddata
\end{deluxetable}
"""


# A small input for the galaxy field with every branch of the pipeline: a Nearby Galaxy Catalog entry inside the Local Group (dropped), one
# without a distance (dropped), zcat entries below, inside and above the velocity window, a zcat entry at the place of a Nearby Galaxy
# Catalog galaxy and an RC3 entry at the place of a zcat galaxy (both removed by the 30" match), and one zcat entry without a type.
GOLDEN_RAW = {
    "neargalcat": [["NGA", 10.0, 41.0, 0.8, 300], ["NGB", 150.0, 69.0, 3.6, 40], ["NGC", 201.4, -43.0, 3.7, 550],
                   ["NGD", 40.0, -30.0, float("nan"), None], ["NGE", 250.0, 10.0, 8.5, 700]],
    "zcat": [["Z1", 150.0002, 69.0001, 1000, 3], ["Z2", 194.9, 27.9, 6900, -5], ["Z3", 187.7, 12.4, 1100, 1], ["Z4", 30.0, 5.0, 300, 5],
             ["Z5", 300.0, -60.0, 45000, 4], ["Z6", 120.0, 30.0, 15000, None], ["Z7", 60.0, -10.0, 9000, 10]],
    "rc3": [["R1", 194.90005, 27.90005, 6890], ["R2", 10.0, -80.0, 4000], ["R3", 330.0, 20.0, 12000], ["R4", 100.0, 0.0, 25000]],
}

NEARGALCAT_FIELDS = [("name", "char", "*", None), ("ra", "double", None, None), ("dec", "double", None, None), ("distance", "double", None, None),
                     ("distance_method", "char", "*", None), ("abs_bmag", "double", None, None), ("major_axis", "double", None, None)]
NEARGALCAT_ROWS_FIXTURE = [["MESSIER081", 148.888, 69.065, 3.63, "TRGB", -21.1, 26.92], ["NGC0253", 11.888, -25.288, 3.94, "TRGB", -21.0, 27.5],
                           ["UGC00001", 0.1, 0.1, 9.0, "TF", -18.0, 1.0], ["Maffei1", 39.148, 59.655, 3.01, "BS", -20.8, 3.4],
                           ["KKH037", 101.9, 80.1, 0.9, "TRGB", -12.0, 0.5]]
