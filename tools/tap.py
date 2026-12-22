"""
A small client for synchronous IVOA TAP queries that return a VOTable with the BINARY serialisation (what NASA HEASARC's TAP service
sends). Used by make_galaxy_field.py and make_space_catalog.py.

A result is only accepted when it is complete:
  * The document must be well-formed XML with a RESOURCE of type "results" that holds a TABLE.
  * Every INFO named QUERY_STATUS must say OK, and there must be at least one. IVOA DALI 1.1 (REC-DALI-1.1-20170517), sect. 4.4: a
    service that has started a result with OK and then runs into MAXREC or an error must append a second QUERY_STATUS, with value
    OVERFLOW (4.4.1) or ERROR (4.4.2), after the table. A table followed by OVERFLOW has exactly MAXREC rows and is cut short.
  * The rows must decode exactly: a stream that ends inside a row, or base64 that is not valid, is an error.
  * An integer column with a VALUES null="..." value gives None for that value (VOTable 1.4, sect. 6), not the sentinel number.
Anything else raises TapError with a message that says what was wrong; nothing is returned in part.

Only the datatypes that the queries of this project use are supported: char, short, int, long, float, double. Another datatype, or
another serialisation (TABLEDATA, BINARY2, FITS), raises TapError instead of being misread.
"""
import base64, binascii, http.client, struct, urllib.error, urllib.parse, urllib.request, xml.etree.ElementTree as ET

HEASARC = "https://heasarc.gsfc.nasa.gov/xamin/vo/tap/sync"

_NUMERIC = {"short": (">h", 2), "int": (">i", 4), "long": (">q", 8), "float": (">f", 4), "double": (">d", 8)}
_INTEGER = ("short", "int", "long")


class TapError(RuntimeError):
    pass


def _local(tag):
    return tag.rsplit("}", 1)[-1]


def _children(el, name):
    return [c for c in el if _local(c.tag) == name]


def parse(raw, expect_columns=None):
    """The rows of a TAP result (a list of lists, in column order). [expect_columns]: the column names the query asked for, checked in order."""
    try:
        root = ET.fromstring(raw)
    except ET.ParseError as e:
        raise TapError("the answer is not well-formed XML (%s); it may have been cut off in transit" % e) from None
    if _local(root.tag) != "VOTABLE":
        raise TapError("the answer is not a VOTable (root element <%s>)" % _local(root.tag))

    statuses = [(el.get("value"), (el.text or "").strip()) for el in root.iter() if _local(el.tag) == "INFO" and el.get("name") == "QUERY_STATUS"]
    if not statuses:
        raise TapError("the answer has no QUERY_STATUS, so it cannot be known to be complete")
    bad = [(v, t) for v, t in statuses if v != "OK"]
    if bad:
        v, t = bad[0]
        what = "the result was cut at the service's row limit (MAXREC)" if v == "OVERFLOW" else "the service reported a failure"
        raise TapError("QUERY_STATUS %s: %s%s" % (v, what, (": " + t) if t else ""))

    results = [r for r in root.iter() if _local(r.tag) == "RESOURCE" and r.get("type") == "results"]
    if not results:
        raise TapError('the answer has no RESOURCE of type "results"')
    tables = _children(results[0], "TABLE")
    if not tables:
        raise TapError("the results resource holds no TABLE")
    table = tables[0]

    fields = []
    for f in _children(table, "FIELD"):
        dt = f.get("datatype")
        if dt != "char" and dt not in _NUMERIC:
            raise TapError("column %s has the unsupported datatype %s" % (f.get("name"), dt))
        if dt != "char" and f.get("arraysize") not in (None, "1"):
            raise TapError("column %s is an array (arraysize %s), which is not supported" % (f.get("name"), f.get("arraysize")))
        null = None
        for v in _children(f, "VALUES"):
            if v.get("null") is not None and dt in _INTEGER:
                null = int(v.get("null"))
        fields.append((f.get("name"), dt, f.get("arraysize"), null))
    if not fields:
        raise TapError("the table has no FIELD")
    names = [f[0] for f in fields]
    if expect_columns is not None and names != list(expect_columns):
        raise TapError("the table has the columns %s, the query asked for %s" % (names, list(expect_columns)))

    data = _children(table, "DATA")
    ser = _children(data[0], "BINARY") if data else []
    if not ser:
        got = [_local(c.tag) for c in data[0]] if data else []
        raise TapError("the table has no BINARY data (found %s); only the BINARY serialisation is supported" % (got or "no DATA"))
    streams = _children(ser[0], "STREAM")
    if not streams or streams[0].get("encoding") != "base64":
        raise TapError("the BINARY data is not an inline base64 STREAM")
    try:
        b = base64.b64decode("".join((streams[0].text or "").split()), validate=True)
    except binascii.Error as e:
        raise TapError("the base64 stream is damaged (%s)" % e) from None
    return _rows(b, fields)


def _rows(b, fields):
    rows, p, n = [], 0, len(b)

    def take(k, row_no, col):
        nonlocal p
        if p + k > n:
            raise TapError("the data stream ends inside row %d (column %s, byte %d of %d)" % (row_no + 1, col, p, n))
        s = b[p:p + k]; p += k
        return s

    while p < n:
        row = []
        for name, dt, arr, null in fields:
            if dt == "char":
                if arr is None:
                    k = 1
                elif arr.isdigit():
                    k = int(arr)
                else:                                        # "*" or "10*": a variable length, given first as a 4-byte count
                    k = struct.unpack(">i", take(4, len(rows), name))[0]
                    if k < 0:
                        raise TapError("row %d, column %s has a negative length" % (len(rows) + 1, name))
                row.append(take(k, len(rows), name).decode("latin-1"))
            else:
                fmt, k = _NUMERIC[dt]
                v = struct.unpack(fmt, take(k, len(rows), name))[0]
                row.append(None if null is not None and v == null else v)
        rows.append(row)
    return rows


def query(adql, expect_columns=None, url=HEASARC, timeout=280):
    """Runs [adql] on the synchronous TAP endpoint [url] and returns the rows (see parse). Every failure is a TapError."""
    data = urllib.parse.urlencode({"REQUEST": "doQuery", "LANG": "ADQL", "QUERY": adql}).encode()
    try:
        with urllib.request.urlopen(urllib.request.Request(url, data=data), timeout=timeout) as r:
            raw = r.read()
    except urllib.error.HTTPError as e:
        # DALI: an error may come with an HTTP error code and a VOTable body that says why
        detail = ""
        try:
            parse(e.read())
        except TapError as inner:
            detail = "; " + str(inner)
        except Exception:
            pass
        raise TapError("HTTP %d from %s%s" % (e.code, url, detail)) from None
    except (OSError, http.client.HTTPException) as e:          # URLError, timeouts, resets and SSL errors are all OSError
        raise TapError("the query to %s failed: %s" % (url, getattr(e, "reason", None) or e)) from None
    return parse(raw, expect_columns)
