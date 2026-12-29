#!/usr/bin/env python3
"""
Writes app/src/main/java/com/cosmicapex/astro/EarthYearData.kt: the moments of the Earth's perihelion and aphelion, which the
notifications for the Earth's year use.

The source is the US Naval Observatory's Astronomical Applications API v4.0.1, the data service "Earth's Seasons - Equinoxes,
Solstices, Perihelion, and Aphelion" (https://aa.usno.navy.mil/data/api, section "Earth's Seasons"): one query per year,
https://aa.usno.navy.mil/api/seasons?year=YEAR, answered in UTC (tz 0, no daylight saving time) to the minute.

The years are FIRST_YEAR to LAST_YEAR. The app's model of the Earth's orbit (JPL's "Approximate Positions of the Planets", table 1)
holds until 2050-01-01, and the notifications also give the distance from that model, so the table stops at 2049.

The answers are kept in --data DIR (outside the repository) and read from there on the next run; --refresh downloads them again. The
output is written atomically and only when every check has passed.

Usage: tools/make_earth_year.py --data DIR [--refresh] [--out path]
"""
import argparse, calendar, json, os, sys, urllib.error, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from atomic import write_atomic

HERE = os.path.dirname(os.path.abspath(__file__))
APP = os.path.join(HERE, "..", "app", "src", "main", "java", "com", "cosmicapex", "astro")
SEASONS = "https://aa.usno.navy.mil/api/seasons?year=%d"
USER_AGENT = "cosmic-apex-tools/1.0 (catalogue download)"

FIRST_YEAR = 2027
LAST_YEAR = 2049
# USNO's answers for 2027-2049 put the perihelion on 2-5 January and the aphelion on 3-6 July; a date more than a day outside that is a
# broken answer
PERIHELION_DAYS = (1, range(1, 7))
APHELION_DAYS = (7, range(2, 8))
DAY_MS = 86_400_000
# USNO's answers for 2027-2049 have 363.2 to 367.9 days between two perihelia or two aphelia (the Moon moves the Earth's apsides back
# and forth); a gap more than a day outside that means a wrong answer or a skipped year
SPACING_DAYS = (362.0, 369.0)


class SourceError(Exception):
    pass


def download(url, timeout=60):
    try:
        req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.read()
    except (OSError, urllib.error.URLError, ValueError) as e:
        raise SourceError("%s: %s" % (url, getattr(e, "reason", None) or e))


def cached_year(data_dir, year, refresh):
    """The text of USNO's answer for [year], downloaded into [data_dir] first when it is missing or [refresh] is set."""
    path = os.path.join(data_dir, "seasons_%d.json" % year)
    if refresh or not os.path.exists(path):
        raw = download(SEASONS % year)
        write_atomic(path, raw)
        print("downloaded %s (%d bytes)" % (os.path.basename(path), len(raw)))
    with open(path, "rb") as f:
        return f.read().decode("utf-8")


def parse_hhmm(text):
    parts = text.split(":")
    if len(parts) != 2 or not all(p.isdigit() and len(p) == 2 for p in parts):
        raise SourceError("time %r is not HH:MM" % text)
    h, m = int(parts[0]), int(parts[1])
    if h > 23 or m > 59:
        raise SourceError("time %r is out of range" % text)
    return h, m


def apsides(text, year):
    """
    (perihelion, aphelion) of [year] in ms since the epoch, from USNO's answer [text]. Raises SourceError for an answer in another
    time zone or for another year, without exactly one of each, or with one on an impossible date.
    """
    try:
        d = json.loads(text)
    except ValueError as e:
        raise SourceError("%d: not JSON (%s)" % (year, e))
    if d.get("error"):
        raise SourceError("%d: USNO says %r" % (year, d["error"]))
    if d.get("year") != year or d.get("tz") != 0 or d.get("dst") is not False:
        raise SourceError("%d: the answer is for year %r, tz %r, dst %r" % (year, d.get("year"), d.get("tz"), d.get("dst")))
    found = {}
    for e in d.get("data") or []:
        name = e.get("phenom")
        if name not in ("Perihelion", "Aphelion"):
            continue
        if name in found:
            raise SourceError("%d: two %s entries" % (year, name))
        if e.get("year") != year:
            raise SourceError("%d: a %s entry for year %r" % (year, name, e.get("year")))
        month, days = PERIHELION_DAYS if name == "Perihelion" else APHELION_DAYS
        if e.get("month") != month or e.get("day") not in days:
            raise SourceError("%d: %s on %r-%r" % (year, name, e.get("month"), e.get("day")))
        h, m = parse_hhmm(str(e.get("time")))
        found[name] = calendar.timegm((year, month, e["day"], h, m, 0)) * 1000
    for name in ("Perihelion", "Aphelion"):
        if name not in found:
            raise SourceError("%d: no %s entry" % (year, name))
    return found["Perihelion"], found["Aphelion"]


def check_spacing(name, moments):
    """Each moment must follow the last by about a year: a gap outside SPACING_DAYS means a wrong answer or a skipped year."""
    for a, b in zip(moments, moments[1:]):
        gap = (b - a) / DAY_MS
        if not SPACING_DAYS[0] <= gap <= SPACING_DAYS[1]:
            raise SourceError("%s: %.2f days between two years" % (name, gap))


def kotlin(perihelia, aphelia):
    def rows(values):
        lines = []
        for i in range(0, len(values), 6):
            lines.append("        " + ", ".join("%dL" % v for v in values[i:i + 6]) + ",")
        return "\n".join(lines)

    return """package com.cosmicapex.astro

// GENERATED by tools/make_earth_year.py. Do not edit by hand: change the script and run it again.
// The moments of the Earth's perihelion and aphelion, %d to %d, from the US Naval Observatory's Astronomical Applications API v4.0.1,
// data service "Earth's Seasons - Equinoxes, Solstices, Perihelion, and Aphelion" (https://aa.usno.navy.mil/api/seasons?year=YEAR),
// in UTC to the minute.

internal object EarthYearData {
    /** The year of the first entry: entry i is the year FIRST_YEAR + i. */
    const val FIRST_YEAR = %d

    /** The perihelion of each year, ms since the epoch. */
    val PERIHELION_MS: LongArray = longArrayOf(
%s
    )

    /** The aphelion of each year, ms since the epoch. */
    val APHELION_MS: LongArray = longArrayOf(
%s
    )
}
""" % (FIRST_YEAR, FIRST_YEAR + len(perihelia) - 1, FIRST_YEAR, rows(perihelia), rows(aphelia))


def build(texts):
    """The Kotlin file for USNO's answers [texts], one per year from FIRST_YEAR to LAST_YEAR."""
    years = list(range(FIRST_YEAR, LAST_YEAR + 1))
    if len(texts) != len(years):
        raise SourceError("%d answers for %d years" % (len(texts), len(years)))
    pairs = [apsides(t, y) for t, y in zip(texts, years)]
    perihelia = [p for p, _ in pairs]
    aphelia = [a for _, a in pairs]
    check_spacing("perihelion", perihelia)
    check_spacing("aphelion", aphelia)
    return kotlin(perihelia, aphelia)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", required=True, help="directory for USNO's answers, outside the repository")
    ap.add_argument("--refresh", action="store_true", help="download every year again")
    ap.add_argument("--out", default=os.path.join(APP, "EarthYearData.kt"))
    args = ap.parse_args()
    os.makedirs(args.data, exist_ok=True)
    try:
        texts = [cached_year(args.data, y, args.refresh) for y in range(FIRST_YEAR, LAST_YEAR + 1)]
        text = build(texts)
    except SourceError as e:
        sys.exit("make_earth_year: " + str(e))
    write_atomic(args.out, text)
    print("wrote %s: %d years" % (args.out, LAST_YEAR - FIRST_YEAR + 1))


if __name__ == "__main__":
    main()
