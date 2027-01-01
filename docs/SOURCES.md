# Sources and verification log

Every number in `astro/` that comes from the literature, where it comes from, and how it was checked. Written 2026-12-20,
after a systematic re-check of the values against the primary sources (papers, JPL, NED, Gaia). Keep this file up to date
when a value changes: a value without a row here has no documented source.

## How to read this

| Status | Meaning |
| --- | --- |
| **Verified** | Compared with the primary source (paper, catalogue or service) on the date above, and it matches. |
| **Computed** | Recomputed from defining constants or definitions, and it matches. |
| **Cited, not re-checked** | The value comes from a named primary catalogue or paper, but the service or document could not be opened from the machine used for the check, so the number was not compared. |
| **Own** | Our own construction or computation. No external source, and the card or README says so. For computations the method is given. |
| **Finding** | The check found a discrepancy or a wrong citation. See [Findings](#findings). Nothing was changed silently. |

**Rule: no encyclopedia is a source** (a test, `noLandmarkCitesAnEncyclopedia`, enforces it for the landmark cards). Every number is traced to a paper, a catalogue or a service. In an earlier version several landmark values were taken from Wikipedia; they were replaced on 2026-12-20, and the changes are listed in [Findings](#findings).

Tools used for the checks: `curl` + `pdftotext` on arXiv PDFs; the arXiv API; the JPL Horizons API; the JPL SSD page; the NED
`ObjectLookup` service; the ESA Gaia archive TAP service (DR3); the IRSA TAP service (2MASS Large Galaxy Atlas); the HYG star
database v4.1 from GitHub; Paul Schlyter's page; the USNO page. Exact addresses are in [Where to look it up again](#where-to-look-it-up-again).

## 1. Motions (the vectors)

| Value | In code | Source | Status |
| --- | --- | --- | --- |
| Earth's equatorial rotation speed | 0.4651 km/s | 2π·a/T with a = 6378.137 km (WGS-84) and the sidereal day 86164.0905 s gives 0.46510 km/s | Computed |
| Earth's orbital speed | About 29.29–30.29 km/s | JPL Table 1, derivative of the Earth–Moon barycentre position relative to the Sun | Computed |
| The Sun's peculiar motion (U, V, W) | 11.1, 12.24, 7.25 km/s | Schönrich, Binney & Dehnen 2010, MNRAS 403, 1829, arXiv:0912.3693: (11.1 +0.69/−0.75, 12.24 +0.47/−0.47, 7.25 +0.37/−0.36) km/s plus systematic uncertainties of about (1, 2, 0.5) km/s | Verified |
| Circular speed of the LSR | 230 km/s (so the Sun's speed around the galaxy is 242.6 km/s) | A round adopted value, not one measurement. Literature: Eilers et al. 2019, ApJ 871, 120, arXiv:1810.09466: v_c(R☉) = 229.0 ± 0.2 km/s (statistical), systematic 2–5 %. Reid et al. 2014, ApJ 783, 130, arXiv:1401.5377: Θ₀ = 240 ± 8 km/s. Bland-Hawthorn & Gerhard 2016, ARA&A 54, 529, arXiv:1602.07702: adopts Θ₀ = 238 km/s. Cross-check from Sgr A*'s apparent motion: Reid & Brunthaler 2020, ApJ 892, 39, arXiv:2001.04386, −6.411 ± 0.008 mas/yr along galactic longitude, with R₀ = 8.178 kpc (GRAVITY) gives 4.74047 × 6.411 × 8.178 = 248.5 km/s for the Sun's speed around the centre | Verified (literature range) / Finding 3 |
| One lap round the galactic centre | About 220 million years, in the cards of "Sun around the Milky Way" and Sgr A* | Computed, not quoted: 2πR₀/v with R₀ = 8.178 kpc (GRAVITY 2019) and v = 230 km/s (the row above) is 218.4 million Julian years, rounded to ten. With the Sun's own 242.2 km/s along the orbit it is 207.4 million. A circle for comparison only: the Sun's orbit is not closed, and the cards say so. The earlier text gave 230 million years without a source | Computed |
| CMB dipole speed and direction | 369.82 km/s towards (l, b) = (264.021°, 48.253°) | Planck Collaboration 2018 Results I, A&A 641, A1, arXiv:1807.06205: v = 369.82 ± 0.11 km/s, (264.021° ± 0.011°, 48.253° ± 0.005°) | Verified |
| Milky Way vs CMB (**derived**) | 557–558 km/s towards (l, b) ≈ (265.7°, 28.8°) | Not a measurement. The velocity of the galactic centre relative to the CMB is the Sun's CMB velocity minus the Sun's velocity around the centre, in one frame: (369.82 km/s towards (264.021°, 48.253°)) − (11.1, 12.24 + 230, 7.25) km/s in galactic axes = (−36.8, −487.0, +268.7) km/s. It uses only values that are in this table, so it is as good as they are: the rotation speed is 229–240 km/s in the literature, which moves the result by about ±10 km/s. Two checks (`MilkyWayVectorTest`): a hand calculation in galactic axes agrees to 0.5 km/s, and the result is 6° from the Local Group's direction, with a difference to the Local Group's velocity of 85 km/s pointing 12° from Andromeda, as expected if the Milky Way falls towards Andromeda relative to the Local Group's barycentre (van der Marel et al. 2012 give −109 km/s for the pair) | Derived, flagged as derived in the app |
| Local Group vs CMB | 620 km/s towards (271.9°, 29.6°) | Particle Data Group, "Cosmic Microwave Background" review (Scott & Smoot), 2020, 2022 and 2024 editions: v_LG = 620 ± 15 km/s towards (l, b) = (271.9° ± 2.0°, 29.6° ± 1.4°), derived from Planck 2018 I. **Not** Kogut et al. 1993, who give 627 ± 22 km/s towards (276° ± 3°, 30° ± 3°) | Verified (citation corrected, Finding 1) |
| The Local Sheet's motion in three parts | Towards Virgo 185 ± 20 km/s (l, b) = (283.8°, +74.5°); away from the Local Void 259 ± 25 km/s (210° ± 7°, −2° ± 6°); large scale 455 ± 15 km/s (299° ± 3°, +15° ± 3°) | Tully, Shaya, Karachentsev, Courtois, Kocevski, Rizzi & Peel 2008, ApJ 676, 184, arXiv:0705.4139, Table 3 "Reference Frame Transformations" (read in the arXiv v2 HTML). The parts are the rows V_LSC;V, V_LSC;LV and V_CMB;LSS of the Local Sheet; the table's V_CMB^LS, 631 ± 20 km/s towards (270° ± 3°, +27° ± 3°), is their sum (a test adds them: 630.9 km/s towards (270.1°, 27.1°)). The large-scale part is "centered near the direction of the Centaurus Cluster" (abstract). Drawn from the Local Group's barycentre: the table gives the Local Group 66 ± 24 km/s relative to the Local Sheet. Published three-dimensional velocities of other clusters were looked for and not found: Courtois et al. 2023 (arXiv:2211.16390) give bulk flows only, and Valade et al. 2024 (arXiv:2409.17261) give their velocity field on request |
| Andromeda radial velocity | −301 km/s relative to the Sun | van der Marel & Guhathakurta 2008, as quoted by van der Marel et al. 2012: −301 ± 1 km/s. NED lists z = −0.000991 (−297 km/s, UZC 2000), so different sources give −297 to −301. The card's error is the ±1 of the value shown. It used to say ±4 without a source: that is the error of RC3's 21 cm velocity, −300 ± 4 km/s (HEASARC `rc3`, NGC 224, queried 2026-12-22; RC3's optical value is −295 ± 7), which McConnachie 2012, Table 2 adopts as −300.0 ± 4.0. The card names both RC3 values | Verified |
| Andromeda relative to the Milky Way | −109.3 ± 4.4 km/s radial, 17.0 km/s tangential (1σ upper limit 34.3) | van der Marel et al. 2012, ApJ 753, 8, arXiv:1205.6864 | Verified |
| Heliosphere nose speed and direction | 25.4 km/s towards ecliptic J2000 (255.7°, +5.1°) | Bzowski et al. 2015, ApJS 220, 28, arXiv:1510.04835, Table of fits, "Direct fit, full set": λ = 255.8° ± 0.5°, β = 5.16° ± 0.10°, v = 25.8 ± 0.4 km/s. McComas et al. 2015, ApJS 220, 22, doi:10.1088/0067-0049/220/2/22, Table, "Working values": 25.4 km/s, ecliptic longitude 75.7°, latitude −5.1° | Verified (Finding 2) |
| Voyager 1 and 2 | Geocentric marker, heliocentric speed and range | JPL Horizons, geometric states and astrometric checks. See [daily validation](#voyager-directions-speeds-and-distances) | Verified |
| Total | Local rotation + modelled orbit + SSB/CMB | [Planck and DE441 comparison](#total-relative-to-the-cmb) | Computed |

## Time-dependent models and accuracy

Rechecked on 22 December 2026 for F06 and F17–F19. A sample maximum describes the tested grid.
It gives no confidence interval for the physical measurement, spacecraft trajectory or sensor pointing.

### Clock and model coverage

| Model | Evidence and limits | Behaviour |
| --- | --- | --- |
| Planets, Earth orbit, solar distance, Space and Total | [JPL Table 1](https://ssd.jpl.nasa.gov/planets/approx_pos.html) covers 1800–2050. Its quoted errors describe heliocentric coordinates. The table gives no error bound for derived velocities or geocentric angles. | The app takes 1 January of each endpoint year at 00:00 UTC as its operating limits. Both views stop there with a persistent **Limit** label and UTC date. Tap or long-press for now. A wall clock outside this interval also shows the limit and recovers when in range. |
| Solar longitude, events and day paths | The [USNO solar approximation](https://aa.usno.navy.mil/faq/sun_approx) gives about 1′ within 200 years of 2000, with slightly different coefficients. Rise/set tests in §3 cover specific sites and dates. Refraction, terrain and time-zone rules limit event predictions. | Use the planet clock interval. Solar events use the whole local calendar day. Planet paths are omitted if any part of that day falls outside Table 1. |
| Sidereal time, rotation, local frame | Linear GMST with UTC substituted for UT1. [USNO](https://aa.usno.navy.mil/faq/GAST) distinguishes mean and apparent time and uses UT1. Its GAST accuracy does not apply to this simpler implementation. | No nutation or general precession of the sky. Mixing date-based east/horizon with J2000 axes gives a characteristic drift of about 1.4° per century, about 0.35° in 2026 and 2.8° by 1800. Sensor orientation uses the actual device, independent of simulation date. |
| Moon, phase, parallax | [Schlyter](https://stjarnhimlen.se/comp/ppcomp.html) gives a low-precision series. The code corrects lunar longitude to J2000 and neglects ΔT. At 0.55°/h, 69 s alone corresponds to about 0.011°.  Moonrise and moonset in the Moon's day path follow the USNO's rule ([Rise, Set, and Twilight Definitions](https://aa.usno.navy.mil/faq/RST_defs)): upper limb, 34′ of refraction, parallax included; seen from the observer that is the centre at −(34′ + apparent radius), the radius at each 10-minute sample. Against the USNO's one-day data (`https://aa.usno.navy.mil/api/rstt/oneday`) for Stockholm and Tromsø (2026-12-24 to 2027-03-16, read 2026-12-22): across the five tested cases, moonrise and moonset differ from the USNO by at most 3.1 minutes, ranging from 3.06 minutes early to 0.57 minutes late. JPL Horizons' topocentric elevation crosses the same limit within 0.4 minutes of the USNO, so the difference is the app's, mostly the precession it leaves out. The samples are 10 minutes apart: a dip past the limit and back between two of them is not seen. It lasts under 10 minutes, so it goes at most about 19″ past the limit (the altitude's curvature over 5 minutes, largest near 62° N or S); a scan over 2026–2027 from 60° to 90° N and S found none deeper than 13″, the independent review one of 18″ at 62.17° N. | Within the planet clock interval, illustrative only. The Horizons checks in MoonTest sample 2026–2030. No whole-interval bound or eclipse prediction. |
| Voyager 1 and 2 | Six state vectors per probe spanning 1 Jan 2025 through 1 Jan 2030 at 00:00 UTC, inclusive. | Only these markers disappear beyond coverage. A notice explains the transition. Open cards show the date limit and omit coordinates, speed and distance. Aim there refuses an unavailable position. |
| Barnard's Star | Gaia DR3 epoch J2016.0 with uniform space motion. No guaranteed 1,000-year prediction accuracy. | Propagate through the clock interval. Project the illustrative trail alone a further 1,000 Julian years. |
| Other stars, galaxies, comparison vectors and CMB | Fixed catalogue directions, constants and map. The schematic Space arrows use instantaneous velocities over the shown time window. | No evolving stellar catalogue, cosmological evolution or orbit integration along a straight arrow. |

### Total relative to the CMB

[Planck 2018 I](https://arxiv.org/pdf/1807.06205), §2.1 and Tables 2–3, defines the Solar dipole for the
solar-system barycentre (SSB). Interpreted kinematically, its speed is 369.82 ± 0.11 km/s toward Galactic
(264.021° ± 0.011°, 48.253° ± 0.005°). The central vector in the app's equatorial axes is
(−359.00734536, 76.68988946, −44.71262945) km/s. The comparison holds this vector fixed in both sums.
The Planck errors are separate from the model residuals below.

The nonrelativistic reference adds observer/Earth + Earth/SSB + SSB/CMB. The app uses east × 0.4651 cos(latitude)
for the first term and the Earth–Moon barycentre (EMB) relative to the Sun for the second. It differentiates
the JPL elliptical position in equatorial J2000 axes over ±1 hour, using a second-order one-sided difference
within an hour of either limit. JPL specifies TDB. The app uses UTC-like Unix days directly, neglecting the
time-scale offset and leap seconds. The following comparisons include that approximation.

To reproduce, use the [Horizons API](https://ssd.jpl.nasa.gov/api/horizons.api) with
`EPHEM_TYPE=VECTORS TIME_TYPE=UT REF_PLANE=FRAME VEC_TABLE=2 OUT_UNITS=KM-S CSV_FORMAT=YES`, geometric
ICRF states, one day per step, 2027-01-01 12:00 to 2028-01-01 12:00, dropping the last row.
Use DE441 target 399 relative to 500@0 for the pole (zero spin), and **negate** target 0 relative to
coord@399 for three sea-level geodetic sites (east longitude, latitude) of (0°, 0°), (12°, 60°), (−70°, −45°).
Add the CMB vector. For each of the 1,460 cases compare norms and compute the angle by
`atan2(length(a × b), a · b)`. EphemerisTest retains 16 cases offline.

| Absolute error, median / maximum | Previous circular orbit | Elliptical orbit |
| --- | ---: | ---: |
| Total speed (km/s) | 0.44214 / 0.65846 | 0.00745 / 0.02397 |
| Total direction (degrees) | 0.02977 / 0.06577 | 0.00126 / 0.00408 |
| Norm of vector difference (km/s) | 0.53167 / 0.69605 | 0.01561 / 0.02656 |

On 14 March 2027 at 12:00 UTC the polar comparison is 369.99519 before, 370.65517 after and
370.63485 km/s from DE441 plus Planck. Separate daily Horizons queries show why a residual remains.
Earth/SSB = Earth/EMB + EMB/Sun + Sun/SSB. The omitted terms have magnitudes 0.01174–0.01338 km/s
(399 relative to 500@3) and 0.00988–0.01126 km/s (10 relative to 500@0). The EMB/Sun model itself
differs from 3 relative to 500@10 by at most 0.00111 km/s in vector norm on this grid.
These are vectors with changing directions. The card gives the Planck speed uncertainty and flags
additional model error. A single combined ± value would require further assumptions.

### Voyager directions, speeds and distances

The [Horizons manual](https://ssd.jpl.nasa.gov/horizons/manual.html) distinguishes astrometric ICRF
coordinates (quantity 1, light time included) from apparent coordinates and separates range-rate from speed.
Use targets −31 and −32 (Voyager_1_ST+refit2022_m and Voyager_2_ST+refit2022_m), with the vector settings
above relative to 500@10, daily at 00:00 UT from 2025-01-01 through 2030-01-01. Use the same dates with
`EPHEM_TYPE=OBSERVER ANG_FORMAT=DEG EXTRA_PREC=YES QUANTITIES='1,20' CSV_FORMAT=YES` at both 500@10
and 500@399. Horizons uses UTC for this interval and holds the last known leap second into the future.

Probes.kt stores only each 1 January geometric heliocentric position (km) and velocity (km/s).
A cubic Hermite polynomial per component matches position and velocity at both ends of each actual
year. The speed is the length of its derivative at the displayed epoch. For a reception-time observer
at O, use r = probe − O, then r − v · |r|/c for first-order light time. O is the modelled EMB for
the sky marker and zero for the Sun range and light-hours on the card. This omits acceleration during
flight, solar barycentric displacement during flight, terrestrial site offset and apparent-place effects.
On 20 Dec 2026 the full speeds are 16.918 and 15.263 km/s. The former 16.8815 and 15.0472 were radial rates.

| Daily sample maxima | V1, 2027 | V2, 2027 | V1, full interval | V2, full interval |
| --- | ---: | ---: | ---: | ---: |
| Horizons Sun vs Earth separation (°) | 0.32937 | 0.39400 | 0.34333 | 0.41190 |
| Old heliocentric error (°) | 0.001001 | 0.005206 | 0.010701 | 0.040991 |
| New heliocentric error (°) | 0.00000174 | 0.00000229 | 0.00000372 | 0.00000511 |
| Old marker vs Earth (°) | 0.32976 | 0.39387 | 0.34631 | 0.41086 |
| New marker vs Earth (°) | 0.00001495 | 0.00001647 | 0.00003751 | 0.00004383 |
| Old Sun range error (AU) | 0.000313 | 0.000505 | 0.004091 | 0.003005 |
| New Sun range error (AU) | 0.00000656 | 0.00000446 | 0.00001367 | 0.00001190 |
| Old displayed rate vs speed (km/s) | 0.03597 | 0.21536 | 0.03959 | 0.22556 |
| New speed error (km/s) | 0.000064 | 0.000067 | 0.000148 | 0.000128 |

The full grid has 1,827 instants per probe, including six interpolation knots. The 2027 subset has 365.
On 20 March 2027 the old V2 coordinates (303.24694°, −59.66730°) were 0.000371° from the Sun-based
reference but 0.374026° from Earth-based (303.882204°, −59.476552°). The new Earth-based error is
0.0000142°. These checks measure reproduction of the specified trajectories. Actual future navigation
uncertainty and the local frame error are separate. Refresh the state vectors and validation together
before extending coverage.

### Barnard's Star

The [Gaia DR3 catalogue](https://gea.esac.esa.int/archive/documentation/GDR3/Gaia_archive/chap_datamodel/sec_dm_main_source_catalogue/ssec_dm_gaia_source.html)
and its [epoch propagation equations](https://gea.esac.esa.int/archive/documentation/GDR3/Data_processing/chap_cu3ast/sec_cu3ast_intro/ssec_cu3ast_intro_tansforms.html)
define the tangent-plane components and uniform barycentric motion. The TAP query used was

```sql
SELECT TOP 1 source_id,ref_epoch,ra,dec,pmra,pmdec,parallax,radial_velocity
FROM gaiadr3.gaia_source WHERE source_id = 4472832130942575872
```

The returned ICRS coordinates at J2016.0 were 269.448502525°, +4.739420051°, μα* = −801.550978
and μδ = +10362.394207 mas/yr, parallax 546.97594 mas and radial velocity −110.46822 km/s.
Gaia's μα* already includes cos δ. Use the reciprocal parallax distance d and velocity
d(μα* east + μδ north) + vr unitDirection in consistent units. Advance the position in Julian years
from J2016.0, then take its norm and normalize for direction. The epoch conversion neglects the
difference between the catalogue time scale and Unix days. No annual parallax, light-time evolution,
Galactic acceleration or uncertainty propagation is included. This is a linear illustration.

The radial displacement alone is −6.180% of d per millennium. Independently, the angular advance follows
`atan2(t μ, 1 + t vr/d)` along the great circle with initial bearing `atan2(μα*, μδ)`. At J2027.0 the old
fixed marker lagged by 0.07797°. The projected next 1,000 years span 3.07847° from J2027.0 and 3.08731°
from J2050.0. These are Sky landmarks only. [ESO](https://eso.org/public/news/eso2414/) places the system
second after Alpha Centauri.


## 2. Conventions and formulas

| Item | In code | Source | Status |
| --- | --- | --- | --- |
| Galactic → equatorial matrix | The 3 × 3 matrix in `Astro.kt` | Rebuilt from the IAU/Hipparcos defining angles: north galactic pole at α = 192.85948°, δ = +27.12825°, and l = 122.93192° at the north celestial pole (ESA 1997, *The Hipparcos and Tycho Catalogues*, vol. 1, §1.5.3). The code's matrix agrees with the rebuilt one to 5·10⁻¹¹ in every element | Computed. The angles themselves were entered from memory; the ESA volume was not re-fetched |
| Greenwich mean sidereal time | 280.46061837 + 360.98564736629 · (JD − 2451545.0) degrees | The standard linear part of the IAU 1982 formula (Meeus, *Astronomical Algorithms*, eq. 12.4). The dropped T² term is 3·10⁻⁵° | Not re-fetched. Exercised by the Moon test against Horizons (topocentric RA within 0.03°) |
| The Sun's ecliptic longitude | L = 280.460 + 0.9856474 n; g = 357.528 + 0.9856003 n; λ = L + 1.915 sin g + 0.020 sin 2g | Astronomical Almanac low-precision formula. The USNO page, "Computing Approximate Solar Coordinates", gives 280.459 + 0.98564736 D and 357.529 + 0.98560028 D (same 1.915 and 0.020 terms) and states about 1 arcminute accuracy within two centuries of 2000. The two constant sets differ by at most about 0.002° over 1950–2050 | Verified (rounding differs in the last digits) |
| Obliquity of the ecliptic | 23.43928° (`Astro.OBLIQUITY_J2000_DEG`, also used by Planets.kt; SunTimes.kt subtracts 0.0000004° per day for the obliquity of date) | JPL "Approximate Positions of the Planets": ε = 23.43928° at J2000. That is the IAU 2006 mean obliquity, 84,381.406″ = 23.4392794° (Hilton et al. 2006, as implemented in ERFA `eraObl06`), rounded to five decimals (0.0000006°). The IAU 1976 value, 84,381.448″ = 23.4392911°, is not used | Verified (`AstroTest`) |
| Precession of the Moon to J2000 | 1.396971° · T + 0.0003086° · T² | General precession in longitude, IAU 1976 (5029.0966″ per Julian century) | Not re-fetched. Validated through the Moon tests against Horizons |
| Precession of the sky model | None (a J2000 model with mean sidereal time of the date) | A known simplification. The general precession in longitude is p_A = 5,028.796″ per century (IAU 2006, ERFA `eraP06e`): 0.36° at the start of 2026 and 0.38° at its end, growing by 0.014° a year. A star is off by up to that against the horizon, least near the ecliptic poles. Near the celestial pole the shift of the pole dominates, θA = 2,004.31″ per century (Lieske 1979, ERFA `eraPrec76`) = 0.15°: Polaris's altitude is off by up to 0.153° in December 2026 | Computed; measured for Polaris against USNO (section 3) |

## 3. Sky objects

### Stars, planets, the Moon

| Item | Source | Status |
| --- | --- | --- |
| 103 bright stars (RA, Dec, magnitude) | The code does not say where the values came from. Checked afterwards against the HYG database v4.1 (a compilation of Hipparcos, the Yale Bright Star Catalog and Gliese, J2000 epoch 2000.0; licence CC BY-SA 4.0, used only for comparison, nothing was copied). All 103 stars match a catalogue star within 0.0046° (median 0.0004°, that is 1.4″). Magnitudes agree within 0.12 mag, except Rigil Kent, where the code gives the combined magnitude of α Centauri A + B (−0.27) and HYG lists the component Toliman (1.35) | Verified (a posteriori). The original source is still unknown. Proper motion since J2000 is neglected |
| Polaris's altitude (a check of the whole chain: star list, sidereal time, local frame) | The star list's J2000 position, RA 37.955°, Dec 89.264° | Hipparcos (NASA HEASARC `hipparcos`, HIP 11767): RA 37.94615°, Dec +89.26414° at ICRS epoch J1991.25, proper motion +44.22 and −11.74 mas/yr, so 37.9545°, 89.26411° at J2000. U.S. Naval Observatory celestial navigation service, computed geocentric altitude Hc in Stockholm (59.33° N, 18.07° E): 59.931987° at 2026-12-18 21:00 and 58.728681° at 2026-12-19 09:00 UT1. The app gives 60.0083° and 58.6518°, that is +0.076° and −0.077°, inside the 0.17° bound of the precession it leaves out (plus 0.011° for nutation, aberration, UT1 and proper motion). Rotated to the mean equator of date, 0.005° remains | Verified (`AstroTest`) |
| Planet marker sizes | `typicalMag`: Mercury 0.0, Venus −4.0, Mars 0.5, Jupiter −2.2, Saturn 0.7, Uranus 5.7, Neptune 7.8 | **A drawing choice**, not a measurement: one round magnitude per planet that only sets the marker size. JPL Horizons APmag (geocentric, every 5 days from 2026-01-01 to 2050-01-01) gives, as minimum / median / maximum: Mercury −2.47 / −0.25 / +6.89, Venus −4.91 / −3.97 / −3.70, Mars −2.83 / +1.16 / +1.85, Jupiter −2.94 / −2.14 / −1.66, Saturn −0.55 / +0.42 / +1.09, Uranus 5.38 / 5.59 / 5.83, Neptune 7.67 / 7.76 / 7.83. Every value lies inside its range | Checked (`PlanetMarkerTest`) |
| How fast the planets' equators turn | `PlanetSpin`: 2π · equatorial radius / \|sidereal rotation period\|, in km/s. Radius (km) and period (hours, negative = backwards): Mercury 2,440.5 and 1,407.6; Venus 6,051.8 and −5,832.6; Earth 6,378.137 and 23.9345; Mars 3,396.2 and 24.6229; Jupiter 71,492 and 9.9250; Saturn 60,268 and 10.656; Uranus 25,559 and −17.24; Neptune 24,764 and 16.11. That gives Mercury 0.0030, Venus 0.0018, Earth 0.4651, Mars 0.2407, Jupiter 12.572, Saturn 9.871, Uranus 2.588 and Neptune 2.683 km/s | NASA NSSDCA planetary fact sheets, one per planet, read 2026-12-23 (each page's "last updated" date: Mercury and Venus 11 Jan 2024, Earth 15 Nov 2024, Mars 19 May 2025, Jupiter and Uranus 2 Oct 2024, Saturn 18 Mar 2025, Neptune 3 Oct 2024); the notes page defines the diameter as equatorial and the period as relative to the stars, negative meaning retrograde. The giants' radii are at the 1-bar level; their periods are in "System III (1965.0) coordinates" (Jupiter), "Saturnian System III coordinates" (Saturn) and "Magnetic coordinates (as determined by the Voyager 2 Radio Science experiment)" (Uranus, Neptune), as the sheets' footnotes say. Earth's value agrees with `Motions.EARTH_EQ_ROT` (0.4651) to 1·10⁻⁵ km/s (`PlanetSpinTest`) | Verified |
| The Moon's radius and the comparison Moon | `Moon.RADIUS_KM` = 1,737.4 km; `Andromeda.MOON_DEG` = 0.52° | NASA NSSDC Moon Fact Sheet: volumetric mean radius 1,737.4 km, semimajor axis 384,400 km, distance about 357,000–407,000 km over the year, apparent diameter 1,896″ at opposition seen from the equator (378,000 km). The real Moon is sized from its computed distance: 0.489–0.558°. 0.52° is **an adopted round value** for the dashed comparison Moon beside Andromeda and the "Moons across" counts (0.518° at the mean distance). The IAU WGCCRE 2015 report, which the code used to cite, could not be opened | Verified (radius); 0.52° a drawing choice (`MoonTest`, `AndromedaTest`) |
| Mercury–Neptune | Standish, "Keplerian Elements for Approximate Positions of the Major Planets", JPL SSD, Table 1 (1800–2050): all 96 numbers (8 bodies × 12) are identical to the page. Accuracy figures (heliocentric longitude error, arcseconds, 1800–2050): Mercury 15, Venus 20, Earth–Moon 20, Mars 40, Jupiter 400, Saturn 600, Uranus 50, Neptune 10 | Verified |
| Planets' speeds round the Sun | `Planets.orbitalSpeedKmS`: the central difference (± 1 h, one-sided at the limits) of the heliocentric position from the same elements | JPL Horizons, heliocentric, 2026-12-21 12:00 UTC (km/s): Mercury 38.9763, Venus 35.2556, Earth–Moon barycentre 30.2719, Mars 22.3562, Jupiter 12.7405, Saturn 9.7738, Uranus 6.7280, Neptune 5.4658. `PlanetsTest` requires the code to agree within 1.2 % (the Keplerian elements are approximate) and the velocity to be perpendicular to the Sun's direction within 1.5° | Verified |
| The Sun's rise and set | `SunTimes`: the Sun's centre at −50′ (−0.8333°: the upper edge with standard refraction), found by stepping through the local day and bisecting to 1 s | The U.S. Naval Observatory's API (`aa.usno.navy.mil/api/rstt/oneday`), local time: Gothenburg 2026-12-21 08:54 / 15:27 and 2026-06-21 04:12 / 22:17; Quito 2026-03-20 06:18 / 18:25; Sydney 2026-12-21 05:41 / 20:05; New York 2026-09-23 06:45 / 18:51; Tromsø: polar night in December, midnight sun in June. `SunTimesTest` requires agreement within 2 minutes (the Sun's position here is the low-precision one) | Verified |
| The Moon: elements and perturbation terms | Schlyter, "How to compute planetary positions", sections on the Moon and "Perturbations of the Moon": all orbital elements, the 12 longitude, 5 latitude and 2 distance terms are identical to the page | Verified |
| The planets' rise and set (the paths across the sky today) | Each planet's own position at every 10 minutes of the local day (`Planets.directionEquatorial`), the moment the altitude crosses −34′ (`DayPath.POINT_SOURCE_H0_DEG`: standard refraction at the horizon lifts a point source by about 34′) | JPL Horizons API, the observer at 57.68° N, 11.89° E, sea level, a 1-minute table of the refracted elevation for 2026-12-21 (CET), the moments it crosses 0°: all seven planets rise and set within **2.4 minutes** of Horizons (Mercury −1.7/−1.5, Venus −2.2/−0.7, Mars −2.4/−0.5, Jupiter −2.2/−0.5, Saturn −0.3/−1.9, Uranus −0.9/−2.3, Neptune −0.4/−2.4 min, rise/set, mine minus Horizons; `DayPathTest`). The same helper with the Sun's −50′ agrees with `SunTimes` within 3 minutes | Verified for one date and place |
| The Moon: end result | JPL Horizons body 301: geocentric ≤ 0.05°, distance ≤ 0.1 %, topocentric ≤ 0.03°, illuminated fraction within 0.6 percentage points (9 epochs, `MoonTest`) | Verified |
| The full Moon (the notifications for the full Moon) | `EarthYear.fullMoons`: the moment the Moon's apparent ecliptic longitude exceeds the Sun's by 180°, the U.S. Naval Observatory's definition ([Phases of the Moon and Percent of the Moon Illuminated](https://aa.usno.navy.mil/faq/moon_phases)), with the app's own Moon and Sun; found on 6-hour steps and narrowed by halving | USNO's Astronomical Applications API (`aa.usno.navy.mil/api/moon/phases/year?year=2027`, UTC): the 12 full Moons of 2027 within **8 minutes** (`NotifyPlanTest`). The moonrises the notification is planned from are `DayPath`'s (above); USNO's rise and set (`api/rstt/oneday`) for Stockholm on 13–14 November and 18–19 June 2027, for 68° N on 18–19 July and for Tromsø on 21–23 January 2027 are the cases in the same test | Verified for 2027, fetched 2026-12-29 |
| The Earth's perihelion and aphelion, 2027–2049 (the notifications for the Earth's year) | `EarthYearData`, written by `tools/make_earth_year.py` from the U.S. Naval Observatory's Astronomical Applications API v4.0.1, data service "Earth's Seasons - Equinoxes, Solstices, Perihelion, and Aphelion" (`aa.usno.navy.mil/api/seasons?year=YEAR`, UTC to the minute; the service covers 1700–2100). The table stops at 2049 because the app's orbit (JPL Table 1) holds until 2050-01-01. The app's own orbit is not used for the moments: it follows the Earth–Moon barycentre, whose perihelion falls on another day (4 January 2027, where USNO gives 3 January 02:33 UTC) | Copied by the tool from the 23 answers, fetched 2026-12-29. It checks each answer's year, time zone and dates, and the gap between years (363.2–367.9 days in these answers) |

### Star distances and masses (the info box)

When a star is in the crosshair the info box shows its distance and mass (`StarFacts.kt`, `AimFacts.kt`).

**Distances.** Parallax (mas) and its error for all 103 stars come from Hipparcos, in two reductions, and each star has the one
with the smaller formal error:

- **The new reduction** (van Leeuwen 2007, A&A 474, 653, VizieR I/311, table `hip2`, columns `Plx` and `e_Plx`) for 90 stars. It was
  read on 2026-12-29 from the CDS mirror at the Harvard–Smithsonian Center for Astrophysics (`https://vizier.cfa.harvard.edu`), because
  the CDS servers in Strasbourg were down. The catalogue's ReadMe and the abstract of van Leeuwen's validation paper (arXiv:0708.1752)
  were read: the new reduction gains a factor 2.2 in total weight, and its formal errors are confirmed.
- **The original catalogue** (ESA 1997), read on 2026-12-20 from the table `public.hipparcos` in the ESA Gaia archive
  (`https://gea.esac.esa.int/tap-server/tap/sync`, ADQL, one query on the 103 HIP numbers), for the 13 stars where the new reduction
  has the larger error: Canopus, Rigil Kent, Procyon, Mimosa, Castor, Sargas, Delta Vel, Rasalhague, Algol, Almach, Mizar, Dschubba
  and Delta Cyg. All but Canopus have a double-star entry (CCDM number and a C, O or G solution) in the 1997 catalogue (VizieR I/239,
  columns `CCDM` and `MultFlag`). For Rigil Kent the new reduction gives 754.81 ± 4.11 mas against 742.12 ± 1.40 mas in the old one
  and 743 mas from the orbit (Pourbaix & Boffin 2016).

The card names the reduction. The switch moved the median star by 2 % and 19 stars by more than 10 %; Deneb went from 1.01 ± 0.57 mas (3,229 light-years, "poorly
known") to 2.31 ± 0.32 mas (1,412 light-years), and no star is now known to worse than 30 %. The HIP number of each star was found by
matching its position and magnitude in the HYG database; all 103 matched within 0.02° and 0.5 mag. Distance = 1000 / parallax parsecs × 3.2615638 light-years per parsec (the
parsec is 648000/π AU, the AU is 149,597,870,700 m, the light-year is 9,460,730,472,580,800 m). The error is propagated to
first order. The result is shown rounded to the size of its error, marked "(uncertain)" above 10 % and given only as a range
("poorly known") above 30 %. Status: **read from the catalogues; cross-checked on Rigil Kent (742.12 mas here, 743 mas in Pourbaix &
Boffin 2016) and Capella (13.12 pc here, 13.042 ± 0.028 pc from its orbit, Torres et al. 2009)**. Gaia's own parallaxes are
unreliable for stars this bright, so they are not used.

**Masses.** Only where a published determination was found. Each was found with the arXiv API and its **abstract was read**; the
number is as printed there. The method is stated on the card, because an orbit gives a solid mass and a model fit gives an
estimate. The other 83 stars show "not sourced yet". Masses of multiple stars are for the components named.

| Star | Mass (solar masses) | Method | Publication |
| --- | --- | --- | --- |
| Sirius | 2.063 ± 0.023 (Sirius A) | dynamical, from the orbit with Sirius B | Bond et al. 2017, arXiv:1703.10625 |
| Arcturus | 1.08 ± 0.06 | evolutionary models fitted to spectroscopy | Ramírez & Allende Prieto 2011, arXiv:1109.4425 |
| Rigil Kent | 1.13 (A) + 0.97 (B) | dynamical, from the orbit | Pourbaix & Boffin 2016, arXiv:1601.01636 |
| Vega | 2.15 +0.10/−0.15 | evolutionary models with rapid rotation, fitted to interferometry | Monnier et al. 2012, arXiv:1211.6055 |
| Capella | 2.466 ± 0.018 + 2.443 ± 0.013 (two giants) | dynamical, from the orbit; Weber & Strassmeier 2011 (arXiv:1104.0342) get 2.573 + 2.488 | Torres et al. 2009, arXiv:0906.0977 |
| Procyon | 1.478 ± 0.012 (Procyon A) | dynamical, from the orbit with Procyon B | Bond et al. 2015, arXiv:1510.00485 |
| Achernar | 6.0 ± 0.6 | from the orbit with its companion | Kervella et al. 2022, arXiv:2209.07537 |
| Betelgeuse | 16.5–19 | present-day mass from evolution, pulsation and hydrodynamic models | Joyce et al. 2020, arXiv:2006.09837 |
| Altair | 1.86 ± 0.03 | 2D rotating models fitted to interferometry and asteroseismology | Bouchaud et al. 2020, arXiv:1912.03138 |
| Antares | 15 ± 5 | from its position in the Hertzsprung–Russell diagram | Ohnaka et al. 2013, arXiv:1304.4800 |
| Spica | 11.43 ± 1.15 + 7.21 ± 0.75 | dynamical, from the orbit of the two stars | Tkachenko et al. 2016, arXiv:1601.08069 |
| Pollux | 1.91 ± 0.09 | from its pulsations (asteroseismology) and angular diameter | Hatzes et al. 2012, arXiv:1205.5889 |
| Aldebaran | 1.16 ± 0.07 | from its pulsations (asteroseismology) | Farr et al. 2018, arXiv:1802.09812 |
| Fomalhaut | 1.92 ± 0.02 | evolutionary tracks fitted to its position in the Hertzsprung–Russell diagram | Mamajek 2012, arXiv:1206.6353 |
| Deneb | 19 ± 3 | from the spectrum (non-LTE analysis) | Schiller & Przybilla 2008, arXiv:0712.0040 |
| Polaris | 3.45 ± 0.75 | dynamical, preliminary | Evans et al. 2018, arXiv:1807.06115 |
| Hadar | 9.1 + 9.1 | from the orbit of the two stars | Davis et al. 2005, arXiv:astro-ph/0411054 |
| Menkalinan | 2.376 ± 0.027 + 2.291 ± 0.027 | eclipsing binary | Southworth et al. 2007, arXiv:astro-ph/0703634 |
| Acrux | 17.2 ± 1.2 + 6.8 ± 0.3 (Acrux A's two stars) | dynamical, from the orbit | Waisberg et al. 2026, arXiv:2603.11194 |
| Alnitak | ≈ 40 (Alnitak A) | model-atmosphere fit to the spectrum, no uncertainty given | Bouret et al. 2008, arXiv:0806.2162 |

The Sun and the planets in the info box need no source for the mass (the Sun is the unit). Their distances come from the same
models as their positions (`Planets.distanceAu`, `Moon.topocentricDistanceKm`), and the light-minute conversion is the IAU 2012 AU
divided by the speed of light (499.004784 s).

### Giant stars and the stars' sizes

`tools/make_sky_objects.py` writes `SkyObjectsData.kt`: the naked-eye giants that are not among the 103 bright stars, the measured
angular diameter of every star it uses, and their spectral types. It was run on 2026-12-29. Each VizieR table is asked for at CDS in
Strasbourg first and at the Harvard mirror (`https://vizier.cfa.harvard.edu`) when CDS does not answer; that day CDS was down, so all
came from Harvard. The tool stops when a table's number of rows is not the one it expects (the counts below), so a changed source is
seen before it is used.

| What | Source | How it is used | Status |
| --- | --- | --- | --- |
| Which stars are seen with the naked eye, and where | Hipparcos, ESA 1997 (VizieR I/239, `hip_main`: HIP, Vmag, HD, RAICRS, DEICRS, pmRA, pmDE, Plx, e_Plx; Vmag < 6.5, 8,789 rows) | V 6.0 or brighter. The position, at epoch 1991.25, is moved to J2000 by its proper motion | Read from the catalogue |
| Distance | Hipparcos, van Leeuwen 2007 (VizieR I/311, `hip2`: Hpmag < 7.5, 23,268 rows) and ESA 1997 | The parallax with the smaller formal error, as for the bright stars (see Distances above). Two giants have the 1997 value: Almaaz and R Doradus | Read from the catalogues |
| Angular diameter | JMDC, the JMMC Measured Stellar Diameters Catalogue (Duvert 2016, VizieR II/345, 2,013 rows) | Measured directly: by optical or intensity interferometry or a lunar occultation. Matched to a Hipparcos star within 30″. See the rules below | Read from the catalogue; two errors in it found and handled (below) |
| Radius | Computed | Half the angular diameter over the parallax, times 215.032 solar radii per AU (the AU, IAU 2012 B2, over the nominal solar radius, IAU 2015 B3: 149,597,870.7 / 695,700 km). The error is the two relative errors added in quadrature. A star is a giant at 100 solar radii | Computed |
| Spectral type | The Bright Star Catalogue, 5th edition (Hoffleit & Warren 1991, VizieR V/50, 9,110 rows), matched by HD number | As printed, except that a luminosity class 0 written straight after the subtype is set apart: "G20e" (Rho Cassiopeiae) is shown "G2 0e", "G40" (V509 Cassiopeiae) "G4 0". The picture's colour: O, B and A blue-white; F and G yellow; K, M, C and S red | Read from the catalogue |
| Name | The IAU WGSN's list of star names (`https://exopla.net/star-names/modern-iau-star-names/`, names adopted up to 2026-07-01); the BSC's names; the GCVS (VizieR B/gcvs, 60,894 rows, within 10″); the IAU's list of the 88 constellations with their genitives (`https://www.iau.org/IAU/IAU/Astronomy-FAQs/Constellations.aspx`) | The IAU name; else the Bayer letter or Flamsteed number written out with the genitive ("Omicron¹ Orionis", "119 Tauri"); else the variable star's name ("R Doradus", "V509 Cassiopeiae", without the zero that GCVS 5.1 pads the V number with); else "HR" and the BSC number. Two IAU names on one Hipparcos star (Izar and Pulcherrima) are told apart by the HR number | Read from the lists |
| Constellation | The IAU boundaries, Roman 1987 (VizieR VI/42, 357 rows) | The position precessed to B1875.0 (IAU 1976), then the boundary table. Checked on the 103 bright stars: all 103 agree with `Stars.kt`. A designation's genitive agrees with the computed constellation for every giant | Computed, checked |

**Which diameter.** A star can have several rows in JMDC. Only rows with an error, in a band from U to K and without the flag for an
imprecise identifier are used. In the L, M, N and Q bands the dust and molecules round a cool giant make it look larger than its
surface, so Theta Apodis, U Antliae and X Trianguli Australis, measured only in N, are left out. Of the rows left, a limb-darkened
diameter in H or K comes first, then the limb-darkened one with the smallest error, then the uniform disc with the smallest error. VV
Cephei has no row in JMDC and is left out.

**Errors in JMDC.**

- For one paper (van Belle et al. 2009, `2009MNRAS.394.1925V`, 74 rows) the column of limb-darkened diameters holds the factor from a
  uniform disc to a limb-darkened one, about 1.02, and not a diameter: Deneb's row gives 1.017 next to its uniform disc of 2.285 mas.
  A limb-darkened value that is not 0.95 to 1.25 times the uniform disc of its row is therefore not used, and the row's uniform disc
  is. That leaves out 46 rows, among them a 1991 row for Aldebaran (12.21 mas against a uniform disc of 19.689).
- 15 rows have the bibcode `1997AJ....112.294D`, which is not a bibcode's 19 characters. AJ volume 112 is 1996's, and its page 294
  begins Dyck, van Belle & Benson 1996, "Angular Diameters and Effective Temperatures of Carbon Stars" (doi:10.1086/118014, found
  with Crossref); the rows are carbon stars, and the rows under `1996AJ....112..294D` are for 12 of the same stars, 10 with the same
  uniform disc and error. The tool writes `1996AJ....112..294D`, and stops at any other bibcode that is not 19 characters.

**Capella** is two giants of nearly the same brightness in a 104-day orbit, so a single disc fitted to both is neither star's size.
Its card gives the two radii of Torres et al. 2009 (arXiv:0906.0977; abstract read): 11.87 ± 0.56 and 8.75 ± 0.32 solar radii.

**The result.** 149 stars have a diameter: 75 of the 103 bright stars and the 74 giants. 84 stars are drawn as giants: 10 of the
bright stars (Betelgeuse, Antares, Deneb, Wezen, Atria, Sadr, Enif, Scheat, Menkar and Tarazed) and the 74, 68 of them red. Betelgeuse
is 690 ± 13 % solar radii (42.28 ± 0.41 mas, K band, `2014A&A...572A..17M`, at 6.55 ± 0.83 mas). For 8 giants the parallax is
known to worse than 30 % (Almaaz, the Garnet Star, Rho Cassiopeiae, 47 Cygni, V509 Cassiopeiae, UU Aurigae, 41 Geminorum and
HR 2169); their cards give the size as the range the parallax allows, and for UU Aurigae, whose error is larger than its
parallax, only the lower bound. The size is for the star the measurement is of: for Rigil Kent that is Alpha Centauri A.

### Star clusters and nebulae

`tools/make_sky_objects.py` also writes the star clusters and nebulae that can be seen with the naked eye; the rule that chooses them is
in `tools/deep_sky.py`, with its offline tests in `tools/tests/test_deep_sky.py`. It was run on 2026-12-30. CDS in Strasbourg has had an
IT security incident since early December (CDS's own page, cds.unistra.fr, updated 7 December), so every VizieR table came from the
Harvard mirror (`https://vizier.cfa.harvard.edu`) and SIMBAD's answers from its mirror at IDIA (`https://simbad.idia.ac.za`); the tool
writes the server that answered next to each answer. The tool stops when a table's number of rows, or the number of clusters the rule
keeps, is not the one it expects.

| What | Source | How it is used | Status |
| --- | --- | --- | --- |
| Which open clusters are bright enough | Kharchenko et al. 2009, A&A 504, 681 (VizieR J/A+A/504/681, `catalog`, 650 rows) | The integrated V = I(M.V) + DM(V); 137 clusters have V ≤ 6.0. The card says it agrees with other measurements to about 0.6 mag | Verified (the table's ReadMe) |
| Whether a cluster shows as one | Kharchenko's members: Kharchenko et al. 2004, AN 325, 740 (J/AN/325/740, `csoca`, V < 7, 1,248 rows) and 2005, A&A 440, 403 (J/A+A/440/403, `stars`, V < 7, 178 rows) | The light left once the 1σ members (Pkin ≥ 0.61, Pph ≥ 0.61, Psp = 1) of V ≤ 6.0 are taken out must be V ≤ 6.0; or at least three Hipparcos stars of V ≤ 6.0 within 2 r50 whose parallax agrees (3σ + 0.3 mas), not drawn by the app, with a Poisson probability below 1 % in the field (the band of the same galactic latitude on both hemispheres, without the disc of 3 radii round the cluster, at least 0.25 stars) | Own rule, primary data |
| Match, type and reliability | Hunt & Reffert 2024, A&A 686, A42, arXiv:2403.05143 (J/A+A/686/A42, `clusters`, 7,167 rows; the table also carries the 2023 columns CST and CMDCl50 of Hunt & Reffert 2023, A&A 673, A114) | Matched by the same name within max(0.5°, 2 r50), else by another name; one found by another name at another distance (outside 0.5–2 times Kharchenko's) is another group (Collinder 97). Kept when Type is "o" (bound; the paper's table 3) and CST ≥ 5 and CMDCl50 ≥ 0.5 (NGC 6530, the Lagoon's cluster, by hand). 121 matched, 89 pass, 88 after NGC 1746 (below) | Verified (the paper and the ReadMe) |
| Position, distance, size, members and age | Hunt & Reffert 2024, as above | Position and dist50. The span: the parallax error with Gaia's systematic 0.010 mas added in quadrature (Vasiliev & Baumgardt 2021, MNRAS 505, 5978, arXiv:2102.09568: a lower limit of about 0.01 mas on the uncertainty of average parallaxes; Maíz Apellániz et al. 2021, A&A 649, A13, arXiv:2101.10206: 10.3 µas). The ring and the size row: r50J, "radius containing 50 % of members within the best fitting Jacobi radius", with NJ, the number of stars within it. The age: logAge16 to logAge84; below 6.5 at the 16th percentile, near the catalogue's floor of 6.4, only the upper end | Verified |
| The Hyades | Perryman et al. 1998, A&A 331, 81 (J/A+A/331/81, `table2`, 282 rows) and Hipparcos (I/239) | Kharchenko lacks them. V 0.66: the Hipparcos V of the 134 members (Memb = 1) within 10 pc of the centre, summed. Aldebaran is not in Perryman's table; its card row uses the app's own Hipparcos distance | Verified |
| Globular clusters | Harris 1996, AJ 112, 1487, 2010 edition (`https://physics.mcmaster.ca/~harris/mwgc.dat`) | Position, V_t and r_h. The eight with V_t ≤ 6.0: ω Cen 3.68, 47 Tuc 3.95, M22 5.10, NGC 6752 5.40, M4 5.63, M5 5.65, NGC 6397 5.73, M13 5.78 | Verified (the file) |
| Their distances | Baumgardt's globular cluster database, version 4 (`https://people.smp.uq.edu.au/HolgerBaumgardt/globular/orbits_table.txt`), mostly from Baumgardt & Vasiliev 2021, MNRAS 505, 5957, arXiv:2105.09526 | R_sun and its error. That paper combines Gaia EDR3 parallaxes, kinematic distances, subdwarf fitting and HST counts; about 20 nearby clusters to 1 % or better, the methods agreeing to about 2 % | Verified |
| Names and Messier numbers | SIMBAD (TAP) | Every NAME and M identifier of each object, asked by every spelling of its catalogue name. A title is "common name · catalogue name"; the 18 common names are a fixed table in `deep_sky.py`, each checked to be SIMBAD's NAME of that object (written out: "tet Car Cluster" → "Theta Carinae Cluster"). "Double Cluster" is not a SIMBAD name; the merged marker is "h and χ Persei · NGC 869 & NGC 884". Names after one star's catalogue number ("HIP 67014 Cluster") are not used. The 17 Messier numbers are checked both ways. The other names are search words | Verified |
| The two nebulae | SIMBAD for the position; Hunt & Reffert 2024 for the clusters | The Lagoon Nebula (M8) and the Carina Nebula (NGC 3372). The card lists the reliable bound clusters within 1.0° of the cluster at the centre (NGC 6530, Trumpler 16) and within 25 % of its distance, which then have no markers of their own; the marker's magnitude is the brightest of them in Kharchenko's table (NGC 6530 4.90, Collinder 228 4.94). SIMBAD has no sizes for them, so they have no ring | Verified |
| Decided by hand | | Melotte 22 (the Pleiades, written by hand as M45; its ring and size come from Hunt & Reffert); Collinder 70 (its light is Alnilam and Mintaka, which the app draws); NGC 1746 (SIMBAD's type for it is "err": not an object; Hunt & Reffert have two other clusters there) | Own |

The result: 85 open-cluster markers and the Hyades, 8 globular clusters and 2 nebulae. The Sky view draws one of magnitude 4.0 or
brighter at any zoom and a fainter one once zoomed in below 50°, as the stars; a picture that would overlap a giant star's, another
landmark's or a brighter cluster's is left out (see docs/DESIGN.md).

### The galaxy, Andromeda, the Milky Way band

| Item | In code | Source | Status |
| --- | --- | --- | --- |
| Distance to the galactic centre | 8.178 kpc, shown as ≈ 26,700 ly | GRAVITY Collaboration 2019, A&A 625, L10, arXiv:1904.05721: R₀ = 8178 ± 13 (stat) ± 22 (sys) pc | Verified |
| Galactic centre marker | Sgr A*, RA 266.4168°, Dec −29.0078° (NED), that is l = 359.944°, b = −0.046° | The marker is the black hole, not the origin of the galactic coordinates ((l, b) = (0°, 0°), RA 266.405°, Dec −28.936°), which is 0.072° away. The origin stays a definition: the band of the Milky Way is laid out from it. The marker, Sgr A*'s card and Aim there, the Space view's centre of the galaxy and its flight destination all use `Galaxy.sgrADir`; the disc in the Space view is centred there, with its axes turned so that the Sun's circle of radius R₀ passes through the Sun | Verified (`GalaxyTest`, `SpaceSceneTest`, `SgrAMarkerTest`) |
| Brightness profile of the band | 0.3 + 0.7·exp(−(l/45°)²) | Our own construction | Own. The position of the plane (b = 0°) is exact |
| Andromeda position | RA 10.68479°, Dec +41.26906° | NED `ObjectLookup`: 10.68479°, +41.26906° (identical). 2MASS Large Galaxy Atlas (Jarrett et al. 2003, via IRSA): 10.68471°, +41.26875° | Verified |
| Andromeda size and tilt | 190.5′ × 61.7′ (3.18° × 1.03°), position angle 35° | RC3 (de Vaucouleurs et al. 1991), NASA HEASARC table `rc3`, row NGC 224, queried 2026-12-22: `log_d25` = 3.28 ± 0.01 (D25 in units of 0.1′ at μB = 25 mag/arcsec²), `log_r25` = 0.49 ± 0.02, `position_angle` = 35° (equinox 1950.0; precession to J2000 turns it by about 0.07°, so it is used unchanged). D25 = 10^3.28 × 0.1′ = 190.55′, d25 = D25 / 10^0.49 = 61.66′. The code keeps the two logarithms and converts them. The optical size depends on the isophote: the 2MASS Large Galaxy Atlas gives smaller near-infrared values (3σ semi-major axis 1184″, extrapolated 3100″, axis ratio 0.47, PA 45°) because it is shallow. Drawing choices, not catalogue values: the gradient and bright core inside the ellipse, and a smallest size on screen | Verified (Finding 4) |
| Andromeda distance | 2.56 ± 0.08 Mly = 785 ± 25 kpc | McConnachie et al. 2005, MNRAS 356, 979, arXiv:astro-ph/0410489, tip of the red giant branch, table of distances: M31 785 ± 25 kpc (the same table lists 794 ± 37 kpc from Brown et al. 2004) | Verified |

### Landmarks

Positions were compared with NED (`ObjectLookup`) on 2026-12-20. Cosmological distances use Planck 2018 Results VI,
arXiv:1807.06209, Table 2 (TT,TE,EE+lowE+lensing+BAO): H₀ = 67.66 ± 0.42 km/s/Mpc, Ωm = 0.3111 ± 0.0056, flat ΛCDM (comoving
distance by numerical integration, lookback time likewise).

| Landmark | In code | Source and check | Status |
| --- | --- | --- | --- |
| Virgo Cluster, position | RA 187.69717°, Dec +12.33897° | NED "Virgo cluster", next to M87 (187.706°, +12.391°). Earlier versions had 186.75°, +12.717° (1.0° away) from a secondary source | Verified |
| Virgo Cluster, distance | 53.8 Mly (16.5 Mpc) | Mei et al. 2007, ApJ 655, 144, arXiv:astro-ph/0702510: 16.5 ± 0.1 (random) ± 1.1 (systematic) Mpc. The card gives both uncertainties | Verified |
| Virgo Cluster, size | ≈ 8° ring | Our own choice for orientation. The cluster has no sharp edge | Own |
| Great Attractor | Marker on the Norma Cluster (Abell 3627): RA 243.60320°, Dec −60.86691°; ≈ 238 Mly | Position and heliocentric redshift z = 0.016248: NED. Woudt & Kraan-Korteweg, arXiv:astro-ph/9909094: the Norma cluster is "its previously unseen but predicted core". Kraan-Korteweg & Riad 2011, arXiv:1107.1069: the overdensity along the Norma Wall. Distance: the redshift moved to the CMB frame (z = 0.016530, see [the galaxy field](#the-galaxy-field-41637-galaxies)), comoving 73.0 Mpc = 238 Mly with Planck 2018; it includes the cluster's peculiar velocity and is rough. Before 22 December 2026 the heliocentric redshift was used directly: 71.7 Mpc = 234 Mly. Earlier versions had the marker at (l, b) = (307°, +9°), 24° away, from a secondary source that could not be traced to Lynden-Bell et al. 1988 (Finding 5) | Verified (position, redshift); distance Own |
| Shapley Supercluster | Marker on Abell 3558: RA 201.98958°, Dec −31.5025°; ≈ 705 Mly | NED Abell 3558: 201.98958°, −31.50250°, heliocentric z = 0.0483668. NED's centroid of the whole supercluster (SCL 124): 196.49082°, −33.06746°, z = 0.0507, 5° away. In the CMB frame z = 0.049356: comoving distance 216.1 Mpc = 705 Mly (Planck 2018); the heliocentric redshift, used directly before 22 December 2026, gave 211.9 Mpc = 691 Mly. Earlier versions had (201.25°, −30.0°) and 652 Mly from a secondary source | Verified (position, redshift); distance Own |
| Large Magellanic Cloud | RA 80.89417°, Dec −69.75611°; 163,000 ly; 10.76° × 9.16° | NED: 80.89417°, −69.75611°. Distance: Pietrzyński et al. 2013, Nature 495, 76, arXiv:1303.2063: 49.97 ± 0.19 (stat) ± 1.11 (sys) kpc = 163 kly. Size: RC3 D25 (HEASARC `rc3`, row LMC, queried 2026-12-22): `log_d25` = 3.81, `log_r25` = 0.07, so 645.65′ × 549.54′. Drawn as a circle of the mean diameter | Verified |
| Small Magellanic Cloud | RA 13.18667°, Dec −72.82861°; 203.7 kly; 5.27° × 3.10° | NED: 13.18667°, −72.82861°. Distance: Graczyk et al. 2020, ApJ 904, 13, arXiv:2010.08754: 62.44 ± 0.47 (stat) ± 0.81 (sys) kpc = 203.7 kly; the card gives both, ±1.5 and ±2.6 thousand light-years. Size: RC3 D25 (HEASARC `rc3`, row SMC, queried 2026-12-22): `log_d25` = 3.50, `log_r25` = 0.23, so 316.23′ × 186.21′. The earlier 5.33° × 3.08° did not match the catalogue. Drawn as a circle of the mean diameter | Verified |
| M33 | RA 23.46204°, Dec +30.66022°; 2.64 Mly; 70.8′ × 41.7′ | NED: 23.46204°, +30.66022°; 2MASS LGA 23.46210°, +30.65994°. Distance: McConnachie et al. 2005, arXiv:astro-ph/0410489: 809 ± 24 kpc (TRGB); the same table lists 855 ± 60 kpc (Galletti et al. 2004), and other methods give up to about 0.96 Mpc. Size: RC3 D25 (HEASARC `rc3`, row NGC 598, queried 2026-12-22): `log_d25` = 2.85, `log_r25` = 0.23, so 70.79′ × 41.69′ | Verified |
| Pleiades (M45) | RA 56.6077°, Dec +24.0952°; 442 ly (135.5 pc); ring of 3.07° | Computed from the ESA Gaia archive, DR3, within 8° of (56.75°, +24.12°): parallax 6.2–8.6 mas, parallax/error > 20, proper motion in the box (15–25, −51 to −40) mas/yr, RUWE < 1.4. That selects 1,406 members. Median position, median parallax 7.3612 mas (68 % interval 7.354–7.369), median proper motion (19.92, −45.35) mas/yr. Distance 1/(parallax + 0.017 mas zero-point) = 135.5 pc (without the zero-point 135.8 pc). Half of the members lie within 1.55° of the centre (90 % within 4.07°). Since 2026-12-30 the ring is drawn as for the other open clusters (below): 2 × r50J = 2 × 1.53538° = 3.07° from Hunt & Reffert 2024 (Melotte_22, NJ 1,639). NED lists M45 at 56.86909°, +24.10531° (0.24° from our centre) | Own (computed from primary data) |
| Orion Nebula (M42) | RA 83.81866°, Dec −5.38968°; 1,266 ly (388 pc); ≈ 1° | Position: NED "Messier 042". Distance: Kounkel et al. 2017, ApJ 834, 142, arXiv:1609.04041, VLBA parallaxes: 388 ± 5 pc towards the Orion Nebula Cluster. Size: our own estimate of the bright nebula | Verified (position, distance); size Own |
| Cygnus X-1 | RA 299.590316°, Dec +35.201607°; 7,240 ly | Position: Gaia DR3 source 2059383668236814720 (HD 226868): 299.59029°, +35.20158° (epoch 2016). Distance: Miller-Jones et al. 2021, Science 371, 1046, arXiv:2102.09091: 2.22 +0.18/−0.17 kpc = 7,240 ly (+590/−550). Gaia DR3 parallax 0.444 ± 0.015 mas gives about 2.25 kpc | Verified |
| 3C 273 | RA 187.27792°, Dec +2.05239°; ≈ 2.2 Gly | NED: 187.27792°, +2.05239°, heliocentric z = 0.158338994; in the CMB frame z = 0.159671. With Planck 2018: comoving distance 680.5 Mpc = 2,219 Mly, lookback time 2.06 Gyr, luminosity distance 789 Mpc (the heliocentric redshift, used directly before 22 December 2026, gave 675.0 Mpc = 2,202 Mly and 2.05 Gyr). (Earlier versions gave 749 Mpc = 2.44 Gly, a luminosity distance from a different cosmology, as "the distance".) With H₀ = 67.24 the comoving distance is 685 Mpc, so the model uncertainty is below 1 % | Verified (position, redshift); distance Own |
| Barnard's Star | Propagated from J2016.0 | [Gaia DR3 source 4472832130942575872 and propagation](#barnards-star) | Verified inputs, modelled trail |
| M87* (first black hole imaged) | RA 187.7059308°, Dec +12.39112326° (the galaxy M87); ≈ 55 Mly (16.8 Mpc); ring 42 ± 3 μas; 6.5 ± 0.7 × 10⁹ solar masses | Position: NED "M87", the position of the galaxy, as the black hole is at its centre. EHT Collaboration 2019, Paper I (ApJ 875, L1, arXiv:1906.11238): ring 42 ± 3 μas, M = (6.5 ± 0.7) × 10⁹ M☉. Paper VI (ApJ 875, L6, arXiv:1906.11243): distance 16.8 +0.8/−0.7 Mpc. Images released 10 April 2019. Both ids were opened on arXiv. No vector: it is a marker | Verified |
| Sgr A* (black hole, imaged 2022) | RA 266.4168°, Dec −29.0078° (the galactic-centre marker is drawn here); ≈ 26,700 ly | Position: NED. EHT Collaboration 2022, Sgr A* Paper I (ApJL 930, L12, arXiv:2311.08680): ring diameter 51.8 ± 2.3 μas, M ≈ 4 × 10⁶ M☉. Distance: GRAVITY 2019, arXiv:1904.05721 (see the galaxy section). The galactic-centre marker in the Sky view and the Space view is the label for this black hole; the landmark draws no marker of its own | Verified |
| Galactic and ecliptic poles | `fromGalactic(0, ±90)`, `fromEcliptic(0, ±90)` | Defined by the matrix and the obliquity above | Computed |

## 4. The Space view

The Space view (a second view next to the Sky view) draws bodies in three dimensions in **light-years, equatorial J2000 axes, with
the Sun at the origin**. Everything below is either a catalogue entry with a source or a labelled construction of our own.
Nothing here uses an encyclopedia, and the tests `SpaceCatalogTest` check that no catalogue entry cites one.

### The Local Group (101 galaxies)

| Item | In code | Source | Status |
| --- | --- | --- | --- |
| Positions and distances of the Local Group galaxies | `SpaceCatalogData.LOCAL_GROUP`: galactic (l, b) and heliocentric distance in kpc for 101 rows, with the table's distance error as upper and lower bounds (four rows are asymmetric, such as Andromeda XI's +70/−175 kpc; Pisces II and Andromeda XXII have no error, written as null) | McConnachie 2012, AJ 144, 4, arXiv:1204.1562, Table 2, read from the LaTeX source of the arXiv e-print (`tools/make_space_catalog.py` turns it into the generated Kotlin file) | Verified (table read directly, 101 rows) |
| Distance to Andromeda | 2.56 Mly = 785 kpc, as in the Sky view | McConnachie et al. 2005, arXiv:astro-ph/0410489, Table 1: (m − M)₀ = 24.47 ± 0.07, 785 ± 25 kpc. McConnachie 2012, Table 2 gives 783 ± 25 kpc from the same distance modulus (10^(24.47/5 + 1) pc = 783.4 kpc), 0.3 % apart; the Space view uses the Sky view's value so both views agree, and its card names the 2005 paper and NED for what is drawn, with the table's 783 kpc | Verified, two values noted |
| Magellanic Clouds | McConnachie 2012: LMC 51 kpc, SMC 64 kpc | The landmark cards use the eclipsing-binary distances (Pietrzyński et al. 2013, Nature 495, 76: 49.97 kpc; Graczyk et al. 2020, ApJ 904, 13: 62.44 kpc), which differ by a few per cent; the Space view uses the table as it is | Differences noted, not a problem at this scale |
| The Local Group's barycentre | The midpoint of the line between the Milky Way's centre and Andromeda | McConnachie 2012 argues that the Milky Way and Andromeda have roughly equal mass. **An assumption, not a measurement**; the arrow of the vector "Local Group vs CMB" starts there | Approximation, flagged |
| Radius of the dotted Local Group ring | 1,060 ± 70 kpc | McConnachie 2012: the zero-velocity surface, from the six outermost members | Verified in the paper |

### Nearby galaxies (40 named, 794 in the field)

| Item | In code | Source | Status |
| --- | --- | --- | --- |
| Nearby bright galaxies | `SpaceCatalogData.NEARBY`: 40 galaxies with M_B ≤ −19.5 between 1.1 and 12 Mpc, with equatorial position, distance and the catalogue's distance method | Karachentsev et al. 2013, AJ 145, 101, Updated Nearby Galaxy Catalog, through the NASA HEASARC table `neargalcat` (869 rows) | Verified (queried through HEASARC TAP; the 40 are those with M_B ≤ −19.5 in the distance range) |
| Virgo Cluster | 16.5 Mpc | Mei et al. 2007, ApJ 655, 144, arXiv:astro-ph/0702510 (16.5 ± 0.1 ± 1.1 Mpc); position as in the Sky view | Verified. The uncertainty of the cluster's centre is larger than the point drawn |
| Great Attractor | Norma Cluster, heliocentric z = 0.016248 moved to the CMB frame, comoving distance from Planck 2018 | NED redshift of the Norma Cluster (see Landmarks). The Great Attractor has no single centre | Approximation, flagged in the card |
| Shapley Supercluster | Heliocentric z = 0.0483668 moved to the CMB frame, comoving distance from Planck 2018 | NED redshift of Abell 3558, the cluster at the core of the supercluster; the point drawn is the one used in the Sky view | Approximation, flagged in the card |
| Quasar 3C 273 | Heliocentric z = 0.158339 moved to the CMB frame, comoving distance from Planck 2018 | NED | Verified |

The cosmology is the one used for the landmarks: Planck 2018 Results VI, arXiv:1807.06209, Table 2: H₀ = 67.66 km/s/Mpc,
Ωm = 0.3111, flat ΛCDM, integrated numerically (`Cosmology.kt`). The three redshifts are moved to the CMB frame by
`Cosmology.cmbFrameZ`, the same correction as the galaxy field's (below), so each marker sits among the field's galaxies.

### The galaxy field (41,637 galaxies)

The faint dots in the Space view are real galaxies, made by `tools/make_galaxy_field.py` into `app/src/main/res/raw/galaxy_field.bin`
(541,293 bytes, SHA-256 `be740ff2924235bff41336fff3879cebc3e177411e66ce70d08f02222bdfd4f0`). The file is reproducible: run the script
and it downloads the three tables below and writes it again (rebuilt on 22 December 2026 from tables with the documented row counts).

| Part | Rows used | Source |
| --- | --- | --- |
| Updated Nearby Galaxy Catalog | 794 (galaxies at 1.1 Mpc or farther with their own distance) | Karachentsev et al. 2013, HEASARC `neargalcat` |
| CfA Redshift Catalog | 38,458 | Huchra et al., June 1995 edition, HEASARC `zcat` (58,738 rows, 41,600 with a velocity, 102 of them not galaxies) |
| RC3 | 2,385 | de Vaucouleurs et al. 1991, HEASARC `rc3` (10,663 rows with a velocity) |

How a position is made:

1. CfA entries with `morph_type` above 20 are dropped first, as HEASARC's zcat documentation asks ("users should filter out objects of
   morph_type greater than 20 before using this catalog as a simple catalog of galaxies";
   `https://heasarc.gsfc.nasa.gov/W3Browse/galaxy-catalog/zcat.html`). They are 102 of the 41,600 rows with a velocity: 70 single
   components of multiple-nucleus galaxies (type 40), 15 HII regions in other galaxies (32), 11 stars or plate flaws (25) and 6 other
   galactic objects (a T Tauri star, a globular cluster, two planetary nebulae, two reflection nebulae). The query reads `morph_type`
   for this. The 20,895 entries without a type are kept: the documentation gives no reason to drop them. Until 22 December 2026 the
   field had 74 points from such entries (67 of type 40, 7 of type 32); the other 28 were outside the velocity window or duplicates.
2. Each galaxy's heliocentric redshift z_helio = cz / c is moved to the CMB frame by multiplying the factors of 1 + z, as Carr & Davis
   2021 (arXiv:2102.06874, eq. 2) show it must be: (1 + z_helio) = (1 + z_CMB)(1 + z_Sun). z_Sun is our own motion's part: the
   special-relativistic Doppler shift of 369.82 km/s towards galactic (l, b) = (264.021°, 48.253°) (Planck 2018 I, the same values as
   the vector "Solar system vs CMB"), projected on the line of sight (their section 2.2). At the apex it is −0.0012328; to first order
   it is 369.82 / c = 0.0012336, the value Carr & Davis quote. The function is `cmb_frame_z`, and the app's `Cosmology.cmbFrameZ` is
   the same for the Great Attractor, Shapley and 3C 273. Until 22 December 2026 the field used the additive form v_CMB = v_helio +
   369.82 · cos(angle to the apex), which is short by exactly z_CMB · z_Sun: up to 1.6 × 10⁻⁴ in z at the far edge. The change moved
   the points by up to 0.67 Mpc (0.15 %), median 0.008 Mpc, and brought one galaxy inside the 40,000 km/s limit (A0003−5105:
   39,994 km/s, 40,019 km/s in the additive form).
3. Only galaxies with c · z_CMB between 600 and 40,000 km/s are kept from the redshift catalogues. Below that the peculiar velocities are
   as big as the Hubble flow, so a redshift says nothing about the distance. Those nearby galaxies come from the Updated Nearby Galaxy
   Catalog, which has real distances.
4. The distance is the comoving distance of z_CMB in the Planck 2018 cosmology above.
5. Duplicates are removed by matching positions within 30″: the Nearby Galaxy Catalog wins, then the CfA catalogue.

Checks made on the result: the distances have the percentiles 5 / 50 / 95 / maximum = 20.8 / 112.4 / 378.6 / 572.4 Mpc;
a cone of 2° around the Coma Cluster at 85–115 Mpc holds 254 galaxies against 3.5 on average elsewhere (73 times as many); a cone of 6°
around the Virgo Cluster at 8–30 Mpc holds 249 against 16.4 (15 times as many). (Coma's cone held 258 before the CMB-frame change: the
change moves Coma's galaxies 0.10 Mpc outwards, and four of them lay just inside the cone's 115 Mpc edge.) The J2000 equinox of all
positions was checked against the known positions of M87, NGC 4874 and NGC 5128.

**Check of the CMB-frame correction against NED** (22 December 2026). NED's Velocity Correction Calculator
(`https://ned.ipac.caltech.edu/velocity_calculator`) was given Planck's apex as its own apex vector and asked to move ten heliocentric
velocities to its "3K" frame: the Norma Cluster, Abell 3558, 3C 273 and the seven redshift galaxies of the tool tests' fixture. NED adds
369.82 · cos α, the additive form (its guide says it uses "traditional approximations ... applicable for low redshifts"), so its output
minus its input is NED's own angle to the apex. That angle agrees with the generator's and the app's within 2 × 10⁻⁶ in cos α, and
their additive velocities within 0.001 km/s. From NED's angle, Carr & Davis eq. 2 and scipy's `quad` for the distance integral, a
separate script that shares no code with the app gave the values the tests check against (`tools/tests/test_catalogues.py`,
`CosmologyTest`):

| Object | z (NED, heliocentric) | z_CMB | Comoving distance | Heliocentric z used directly |
| --- | --- | --- | --- | --- |
| Norma Cluster (Great Attractor) | 0.016248 | 0.0165305 | 72.96 Mpc = 237.97 Mly | 233.92 Mly |
| Abell 3558 (Shapley) | 0.0483668 | 0.0493559 | 216.15 Mpc = 704.98 Mly | 691.02 Mly |
| 3C 273 | 0.158339 | 0.1596711 | 680.46 Mpc = 2,219.35 Mly | 2,201.58 Mly |

NED's own CMB-frame velocities (its default apex is COBE's, 371 km/s towards (264.14°, 48.26°), Fixsen et al. 1996, with the additive
form, as Carr & Davis found) differ from these by 1.2 × 10⁻⁶ (a fixture galaxy at 4,000 km/s) to 1.8 × 10⁻⁴ (3C 273) in z. Someone who
compares the app with NED's "3K" numbers will see that difference.

**Cross-check against NED** (`tools/verify_galaxy_field.py`, random seed 7, run on 22 December 2026 on the shipped file): 60 galaxies with
NGC, IC or UGC numbers between 1,500 and 25,000 km/s were drawn from the 4,794 such CfA rows that are in the field, and NED was asked for the same galaxies. Which rows are in the field comes from the generator itself, so a row it drops (not a galaxy, outside the velocity window, or the same galaxy as a Nearby Galaxy Catalog entry) is never drawn, and each galaxy is compared with its own point in the file; the script first checks that the file is the one the cache gives, point for point. NED answered for 59. Position difference between HEASARC and NED: median 5.6″, 90 % within 51″, largest 141″ (invisible at the scale of the view). Velocity difference (catalogue minus NED): median below 1 km/s, 90 % within 106 km/s. **Four of the 59 (7 %) differ by more than 500 km/s**: NGC 6470 (6,658 km/s), NGC 5820 (2,352 km/s), IC 4923 (1,156 km/s) and NGC 6942 (692 km/s). For NGC 6470 that is a distance difference of 98 Mpc, so a few percent of the points are in the wrong place, which is the age of the 1995 catalogue and not a fault in the pipeline. Each galaxy's point lay exactly where the catalogue's own velocity puts it with the same CMB-frame correction (largest offset 0.000 Mpc), so the file is what the catalogues say and the catalogues agree with NED for 93 % of the galaxies. An earlier version of the script drew from all the raw CfA rows, also ones the generator drops, and compared with the nearest point of any catalogue; its sample found three such galaxies of 59 (NGC 4908, IC 4923 and NGC 6942).

**What the field is not.** It is drawn in *redshift space*: the clusters are stretched along the line of sight ("fingers of God"), so a
cluster looks like a rod pointing at the Sun. The catalogues cover the sky unevenly (the Zone of Avoidance behind the Milky Way and
the parts of the sky the CfA survey did not reach are empty), so a gap in the field is not a void. The cut at 600 km/s leaves the region
at 11–15 Mpc thinner than it is. About 25 distances in the Nearby Galaxy Catalog are rounded to 0.01 Mpc. It is a real sample of
real galaxies, not a map of the universe.

### The Milky Way in the Space view

| Item | In code | Source | Status |
| --- | --- | --- | --- |
| Centre of the galaxy | 26,674 ly from the Sun | GRAVITY Collaboration 2019 (section 3) | Verified |
| The disc | A glow whose brightness is exp(−r / 2.6 kpc), out to 15 kpc where it has faded to nothing (no sharp edge), drawn as one polygon with a radial gradient | Bland-Hawthorn & Gerhard 2016, ARA&A 54, 529, arXiv:1602.07702: R_d ≈ 2.6 kpc, "no strong evidence for a truncation" of the stellar disc, and the Monoceros ring at 15–20 kpc | **Schematic.** The shape is a drawing, not a model of the galaxy. The scale length and the absence of an edge are from the paper |
| The Sun's orbit | A dashed ring with the Sun's distance from the centre as radius | Our own symbol | Own. Marked "schematic" in the view |
| The Sun's height above the midplane | 20.8 pc (68 ly) | Bennett & Bovy 2019, MNRAS 482, 1417, arXiv:1809.03507: 20.8 ± 0.3 pc above the local midplane, from the north–south asymmetry of Gaia DR2 star counts. They note that earlier measurements gave about 15–25 pc | Verified |
| The Sun's vertical period | 95 million years | Konietzka et al. 2024, Nature 628, 62, arXiv:2402.12596: "a period of 95 +12/−10 Myr", from the oscillation of the Radcliffe Wave, with an assumed W of 7.8 km/s; the Sun's height changes it by less than 0.5 Myr | Verified |
| The Sun's up and down | One cycle of a sine from the Sun along the orbit's circle, drawn 20 times taller, with thin lines down to the circle; its card gives the figures below | Computed (`SolarOscillation`): the sine with the period above through today's height (the row above) and W = 7.25 km/s (Schönrich et al. 2010). Amplitude √(z₀² + (W/ω)²) = 114 pc (372 ly); last crossing of the midplane 2.8 million years ago, northwards; the top 21.0 and the next crossing 44.7 million years ahead. The sine leaves out that the pull weakens with height (a curve a little flatter than a sine) and that the motion is not strictly periodic: the period's uncertainty alone moves the end of the cycle by about ten million years. The orbit's in-and-out motion is left out. The 20 times is a drawing choice | Computed. The exaggeration is our own |

Spiral arms are not drawn: they were not verified against Reid et al. 2019 and an invented pattern would look like a measurement.

### Arrows in the Space view

| Item | Rule | Status |
| --- | --- | --- |
| Length | speed × a time window T, in the scale of the world: 1 km/s for one year is 3.3356 × 10⁻⁶ ly (c = 299,792.458 km/s, Julian year). All arrows share T, so the lengths are proportional to the speeds | Our own convention, written in the view ("Arrows = speed × T of travel") |
| Directions only | From the Galaxy stop outwards every arrow is 56 dp long and only shows a direction; the speeds are in the labels, and the view says so. The lengths go over between 3,000 and 30,000 light-years | Our own (the owner's choice) |
| T | Picked from a ladder of 24 steps between 1 day and 1 billion years so that the fastest arrow in view is about a fifth of the screen's short side, with a hysteresis so that it does not flicker | Our own |
| Straight arrows | An arrow is velocity × T, not a path. Orbits curve, so over a long T the straight arrow overstates where the body goes | Flagged in the view and in the README |
| Short arrows | Under 10 dp: a stub of 10 dp with a break mark across it, marked "not to scale" (and a legend line under the scale axis) (the Earth's rotation, 0.25 km/s, never grows to a visible length) | Our own |
| Where an arrow starts | Rotation, orbit and total: Earth. Solar apex, galactic motion, CMB and heliosphere nose: the Sun. Milky Way vs CMB: the galactic centre. Local Group vs CMB and the three parts of the Local Sheet's motion: the Local Group's barycentre (above). Andromeda: Andromeda | Our own assignment; each motion has an anchor and a test fails if a new one has none |
| Andromeda's arrow | Points from Andromeda *to the Sun*. In the Sky view the marker is the direction to Andromeda, but the velocity (−301 km/s relative to the Sun, van der Marel et al. 2012) is the approach, so the arrow goes the other way | Verified against the sign of the radial velocity |

### The CMB map

Drawn behind everything when the CMB layer is on (the Sky view, and the Space view as a backdrop at infinity). `res/raw/cmb_map.bin`
is made by [tools/make_cmb_map.py](../tools/make_cmb_map.py); every step below is in that script and the checks run each time it does.

| Item | Value and rule | Source and check | Status |
| --- | --- | --- | --- |
| The map | Planck 2018 (Public Data Release 3) SMICA CMB temperature map, HEALPix Nside 2048, NESTED, Galactic coordinates, field I_STOKES in K_CMB; 50,331,648 pixels, none unseen | `https://irsa.ipac.caltech.edu/data/Planck/release_3/all-sky-maps/maps/component-maps/cmb/COM_CMB_IQU-smica_2048_R3.00_full.fits`, 2,013,312,960 bytes, downloaded 2026-12-21, SHA-256 60952c645eb33d151905ddf5837477e15ca02a3261feca4ceca3c3feece4f9ac. The FITS header was read: METHOD = SMICA, AST-COMP = CMB, ORDERING = NESTED, COORDSYS = GALACTIC, NSIDE = 2048, TUNIT1 = K_CMB. Method: Planck 2018 results IV, "Diffuse component separation" (arXiv:1807.06208, opened) | Verified |
| What the pipeline did to it | The Galactic plane's strong foreground, and bright point sources, are replaced by a constrained realisation (inpainting). The picture shows this as a paler, smoother strip along the plane near the galactic centre and a few smooth patches | Planck 2018 IV, Sect. 4.1: "Only SMICA has been inpainted within a Galactic mask", and such maps "are primarily intended for publication and presentation purposes, rather than scientific analysis" (read in the paper's text). Presentation is what the app uses it for, and the About page says so | Verified |
| Reduction | Nside 2048 → 256 (the mean of the 64 NESTED children); resampled to an equirectangular grid of 1440 × 720 cells (0.25°) in J2000 equatorial coordinates, the galactic matrix being the one in `Astro.kt`; one byte per cell, level = 127.5 + 127.5 · T / 300 µK | Our own, in the script. The matrix puts the galactic centre (RA 266.405°, Dec −28.936°) at l = 0, b = 0 within 10⁻³ (asserted). The HEALPix routines (`nest2ang`, `ang2nest`) were checked against the known centres of the Nside 1 pixels and by the round trip over all 786,432 pixels of Nside 256 | Checked |
| Monopole and dipole | Not in the map: our own motion is drawn as vectors. The script fits a monopole and a dipole to the whole sky and subtracts them | Fitted monopole −0.00 µK and dipole 0.00 µK: the SMICA map is delivered with both removed, so the subtraction changes nothing (kept as a check). `CmbMapTest` also finds the dipole of the shipped file to be under 10 µK, where our own motion would give about 3,360 µK (3.36 mK is the CMB dipole, Planck 2018 I) | Verified |
| Size of the anisotropies | RMS 108.4 µK at full resolution, 101.0 µK at Nside 256; 0.33 % of the cells are beyond ±300 µK and are clipped | Measured on the file, by the script. ±300 µK is the colour range of the Planck papers' maps (our choice of the same range) | Measured |
| Orientation | The Cold Spot, at (b, l) = (−57°, 209°) (Vielva et al. 2004, arXiv:astro-ph/0310273, opened: "b = −57°, l = 209°"; discussed in the Planck data in Planck 2018 VII, arXiv:1906.02552, Sect. 6.5) is cold in the file: −109 µK averaged within 5°. The mirror images (l → 151°, b → +57°) and the opposite point give +27, −14 and +25 µK. A wrong axis or a mirrored map would fail this (the script and `CmbMapTest`) | Measured | Verified |
| Smoothness | Neighbouring cells differ by 36 µK on average, against about 114 µK for independent noise: the pixel ordering is right | Measured | Verified |
| The temperature of the CMB | 2.72548 ± 0.00057 K (the map shows differences around it) | Fixsen 2009, arXiv:0911.1955 (abstract opened) | Verified |
| The distance to it | About 13,885 Mpc = 45.3 billion light-years, comoving: D_M(z*) = r* / θ*, with r* = 144.57 Mpc and 100 θ* = 1.04119 (Table 2, TT,TE,EE+lowE+lensing+BAO). z* = 1089.80 ± 0.21 | Planck 2018 results VI, arXiv:1807.06209, Table 2 (read in the paper's text). `Cosmology.kt` (matter and Λ only) gives a value within 3 % of this, the difference being the radiation it leaves out | Verified |
| Colours | A blue (colder) – white (average) – red (warmer) palette in seven stops, like the one in the Planck papers' maps | Our own stops, not Planck's colour table | Own |
| In the Space view | A backdrop at infinity that turns with the camera. A true 3D picture would shift directions by up to about 8° (asin 6/45) for a camera six billion light-years from the Sun; that parallax is not drawn | Our own simplification, said in the code and in the README | Flagged |
| When it is drawn | Off in the Sky view and in the Space view, except when the Space view is zoomed far out (it fades in between 0.8 and 2.5 billion light-years). The checkbox in the list turns it on or off in every view and then overrides this | Our own choice (the request) | Our own |

### The moons of the planets

The Space view draws the 21 major moons of Mars, Jupiter, Saturn, Uranus and Neptune round their planets, and the Moon round the Earth. Their orbits are in
`MoonsData.kt`, written by [tools/make_moons.py](../tools/make_moons.py); every step below is in that script, and nothing is written
unless every check in it passes. The moons are there to be looked at: each orbit is a simple model that follows JPL's positions for
2000–2050, not an ephemeris.

| Item | Value and rule | Source and check | Status |
| --- | --- | --- | --- |
| Positions the models are fitted to | Each moon from its planet's centre, ICRF, every 572 minutes from 2000-01-01 to 2050-01-01 UT (45,977 times per moon), in UT because the app's clock has no ΔT. Horizons' ephemerides: Mars mar099, Jupiter jup365_merged, Saturn sat441l, Uranus ura184_merged, Neptune nep098_merged | [JPL Horizons API](https://ssd.jpl.nasa.gov/api/horizons.api), `EPHEM_TYPE='VECTORS'`, `CENTER='500@<planet>'`, `REF_SYSTEM='ICRF'`, `TIME_TYPE='UT'`, downloaded 2026-12-31. The script checks each answer's body, centre, frame, time scale, number of rows and step | Verified |
| The model | In the moon's reference plane: the e-vector e (cos ϖ, sin ϖ) turning at a constant rate, the plane sin i (sin Ω, cos Ω) turning at a constant rate, the mean longitude λ0 + n t plus at most two sinusoids, Kepler's equation for the rest. Hyperion adds a second e-vector that turns with Titan's periapsis (their 4:3 resonance); Triton's node follows Neptune's pole | Our own model, fitted by least squares on the positions in km (scipy) | Our own |
| Start values and reference planes | Each moon's frame (its Laplace plane with the pole given there, the J2000 ecliptic, or the planet's equator) and the start values of a, e, i, ϖ, Ω, n and the apsidal and nodal periods | JPL SSD, [Planetary Satellite Mean Elements](https://ssd.jpl.nasa.gov/sats/elem/) (reference: Brozović, Jacobson & Park 2025), downloaded 2026-12-31. The fitted a, e and i must stay within 0.5 % (the table gives some a with three or four digits: Mimas 186,000 km, the fit 185,533), 0.01 and 0.3° of the table's; Hyperion's e is exempt, since it swings with the resonance | Verified |
| Phobos's periapsis | The table gives its apsidal and nodal periods as 1.1 and 2.3 years, which put the periapsis 580° out of step after 50 years. The script searches ϖ̇ in the positions: 0.43518°/day (the table's periods give 0.46749). Without it the fit loses the eccentricity (e 0.0007 instead of 0.0151) and is 2.4° off | Our own search, in the script; it is used for every moon with e between 0.002 and 0.1 whenever it fits better | Verified |
| Planets' poles | Uranus: the IAU north pole (α, δ) = (257.311°, −15.175°) turned round, since its moons go round the way it turns. Neptune: α = 299.36° + 0.70° sin N, δ = 43.46° − 0.51° cos N, N = 357.85° + 52.316° T (T in Julian centuries from J2000); Triton's node follows N. The ecliptic's pole: the obliquity 84,381.448″ (IAU 1976) | IAU WGCCRE 2015 (Archinal et al. 2018, Celest. Mech. Dyn. Astr. 130:22, doi:10.1007/s10569-017-9805-5), read in NAIF's `pck00011.tpc` (`BODY799_POLE_RA`, `BODY899_POLE_RA`, `BODY899_NUT_PREC_RA`, `BODY8_NUT_PREC_ANGLES`) | Verified |
| Sinusoids in λ | Added only while the largest error is over 1.5° (for Nereid 1 % of a), at most two, with periods from 10 days to twice the span, and only if they make the error smaller. Mimas 47.87° at 27,662 days and Tethys 2.30° at 27,534 days (their libration in the Mimas–Tethys resonance), Hyperion 9.13° at 640.5 days, Miranda 1.43° at 4,588 days, Nereid 0.51° at 366.4 days. Below 10 days a sinusoid can match the 572-minute points without being real: Phobos's orbit shows up at 1.6 days | The residual's spectrum, then least squares, in the script | Our own |
| Radii | The mean radius of each moon; the Moon 1737.4 km | JPL SSD, [Planetary Satellite Physical Parameters](https://ssd.jpl.nasa.gov/sats/phys_par/), downloaded 2026-12-31 | Verified |
| Errors, 2000–2050 | The angle seen from the planet, median / largest on the fit's points: Phobos 0.19 / 0.54°, Deimos 0.10 / 0.38°, Io 0.03 / 0.06°, Europa 0.05 / 0.14°, Ganymede 0.05 / 0.18°, Callisto 0.02 / 0.05°, Mimas 0.27 / 1.02°, Enceladus 0.19 / 0.46°, Tethys 0.03 / 0.07°, Dione 0.03 / 0.07°, Rhea 0.04 / 0.08°, Titan 0.01 / 0.03°, Hyperion 0.27 / 1.38°, Iapetus 0.05 / 0.13°, Miranda 0.12 / 0.23°, Ariel 0.07 / 0.26°, Umbriel 0.04 / 0.12°, Titania 0.06 / 0.23°, Oberon 0.06 / 0.19°, Triton 0.01 / 0.04°, Nereid 0.05 / 1.76° (1.1 % of a; its orbit has e = 0.75, so its limit is in km). On a separate series every 30 days the largest errors are the same or smaller | The script stops if any moon is over 3° (Nereid 2 % of a) on either series. `app/src/test/resources/moons_check.csv` keeps 101 times per moon between the fit's points, with Horizons' positions and the model's | Verified |
| Before 2000 | The moons keep going round with the same elements, less and less in step. The largest error, 1800–1849: Phobos 64°, Mimas 55°, Nereid 52°, Deimos 3°, Tethys, Miranda, Ariel and Hyperion 2°, the others 1° or less | The same check series, every 30 days from 1800 (printed by the script; no limit) | Measured |
| The Earth and the Moon | The Moon from the Earth by the app's own lunar series (`Moon.kt`, Schlyter), the Earth–Moon barycentre from the planets' elements; the Earth at the barycentre − μ r and the Moon at the barycentre + (1 − μ) r, with μ = GM☾ / (GM⊕ + GM☾) = 4902.800118 / (398600.435507 + 4902.800118) = 0.0121506 (the Earth 4,671 km from the barycentre when the Moon is 384,400 km away) | JPL SSD, [Astrodynamic Parameters](https://ssd.jpl.nasa.gov/astro_par.html) (the GMs of DE440), downloaded 2026-12-31. Checked against Horizons (`301` from `500@399`) at the 101 times of the check file, 2000–2050: within 0.072°, the distance 0.06 % off in the median and 0.31 % at most (`MoonsTest`) | Verified |
| Saturn's rings | Drawn from 74,658 km (the C ring's inner edge) to 136,780 km (the A ring's outer edge), with the Cassini division between 117,507 km (the B ring's outer edge) and 122,340 km (the A ring's inner edge) and the C ring darker than the B ring; in the plane of Saturn's equator, its north pole α = 40.589° − 0.036° T, δ = 83.537° − 0.004° T (T in Julian centuries from J2000). The colours are our own, and the planet's shadow on the rings is not drawn | NSSDCA, [Saturnian Rings Fact Sheet](https://nssdc.gsfc.nasa.gov/planetary/factsheet/satringfact.html), downloaded 2026-12-31; the pole from IAU WGCCRE 2015 in NAIF's `pck00011.tpc` (`BODY699_POLE_RA`, `BODY699_POLE_DEC`) | Verified |

## Findings

Nothing in the physics was changed. Citations and card texts that were wrong were corrected; the values that need a decision
are listed here.

1. **Local Group (corrected citation).** The code and DESIGN cited Kogut et al. 1993. Kogut et al. (arXiv:astro-ph/9312056)
   give 627 ± 22 km/s towards (276° ± 3°, 30° ± 3°). The values in the code (620 km/s, 271.9°, 29.6°) are the PDG review's,
   derived from Planck 2018 I. The comments, README and DESIGN now cite PDG/Planck.
2. **Heliosphere nose (resolved).** The numbers had been read from abstracts and search results, and the direction convention
   was a guess. Both papers' tables now confirm them. McComas's (75.7°, −5.1°) and Bzowski's (255.8°, +5.16°) are antipodal:
   one is the direction the gas flows towards, the other the direction it comes from, and the Sun moves towards the latter.
   Bzowski's own convention ("inflow direction") is the one used.
3. **Speed of the Sun around the galaxy (open, within the stated error).** The code uses 242.6 km/s (230 + 12.24). The
   Sgr A* proper motion with GRAVITY's R₀ gives 248.5 km/s, and Θ₀ values range from 229 (Eilers) to 240 (Reid). The ±10 km/s
   on the card covers all of them. Decision needed only if a tighter value is wanted.
4. **Andromeda size (resolved 2026-12-22).** The drawn size had been 190′ × 60′, and this file had said that RC3 lists
   178′ × 63′. The RC3 row itself, read from NASA HEASARC's `rc3` table, gives log D25 = 3.28 and log R25 = 0.49, that is
   190.5′ × 61.7′, and position angle 35°. The 178′ × 63′ could not be traced to the catalogue and is dropped. The drawing now
   uses the catalogue's values; the length hardly changes (0.01°) and the width grows by 1.7′. The same conversion moved the
   SMC from 5.33° × 3.08° to 5.27° × 3.10° and the LMC by 0.01°; M33 already matched.
5. **Wikipedia values replaced (done 2026-12-20).** Landmark values that had been taken from Wikipedia were replaced by primary
   values. What changed on the sky and on the cards:
   - Virgo Cluster marker: moved 1.0° to the NED position near M87. The unsourced galaxy count was removed.
   - Great Attractor marker: moved 24° to the Norma Cluster (NED position), which the literature identifies as the core.
     The old direction (307°, +9°) could not be traced to a primary source.
   - Shapley marker: moved 1.6° to the core cluster Abell 3558 (NED); distance 650 → 690 Mly from the redshift.
   - M31 distance 2.54 → 2.56 Mly (McConnachie 2005); M33 distance 2.88 → 2.64 Mly (same paper, tip of the red giant branch);
     M33 position moved 0.003° to NED.
   - Pleiades: centre moved 0.095° to our own Gaia DR3 median, distance 444 → 442 ly, drawn size 2° → 3.1° (the half-number
     radius of the members).
   - Orion Nebula: position moved 0.002° to NED, distance 1,267 → 1,266 ly (388 ± 5 pc).
   - Cygnus X-1: distance 7,300 ± 300 → 7,240 ly +590/−550 (Miller-Jones 2021).
   - 3C 273: the card now gives the comoving distance (≈ 2.2 Gly) and the lookback time (≈ 2.0 Gyr) from the Planck 2018
     cosmology instead of the 749 Mpc luminosity distance.
   - Voyager 1 and 2 are now markers with their speed on the card, not vectors in the list.
6. **Stars (a posteriori).** The star list matches HYG to 0.005°, but where the numbers originally came from was never
   recorded.
7. **Wrong identifiers I used (corrected).** While checking I used two arXiv numbers from memory that were wrong:
   1005.4915 (a paper on qubits, not Schönrich; the right one is 0912.3693) and 2001.09188 (a statistics paper, not Reid &
   Brunthaler; the right one is 2001.04386). Neither was ever written into the code or docs. Always open an identifier
   before citing it.

8. **Hipparcos parallaxes are still uncertain for a few of the brightest stars (shown as such).** With the more precise of the
   two reductions, 11 stars have errors of 10–27 %, and the box marks them "(uncertain)": Alnilam (1.65 ± 0.45 mas), Wezen,
   Antares, Sadr, Alnitak, Deneb, Shaula, Betelgeuse (6.55 ± 0.83 mas), Mintaka, Dschubba and Regor. For Hadar (8.32 ± 0.50 mas,
   392 light-years) the orbit of the close binary gives 102.3 pc, 334 light-years (Davis et al. 2005, arXiv:astro-ph/0411054), a
   disagreement that is noted on the card. Better distances exist in the literature for some of them but were not fetched.
9. **Capella's masses disagree between papers.** Torres et al. 2009 (arXiv:0906.0977) give 2.466 ± 0.018 and 2.443 ± 0.013;
   Weber & Strassmeier 2011 (arXiv:1104.0342) give 2.573 ± 0.009 and 2.488 ± 0.008, a difference of several standard errors. The
   box shows the first and names the second.
10. **Gaia DR3 model masses (FLAME) were not used.** The query to the Gaia archive for them returned HTTP 503 and was not retried:
    they are model estimates, and the brightest stars are likely to lack them.

11. **The Milky Way disc in the first Space build was not exponential (corrected).** The disc was 22 equally spaced translucent rings of equal opacity, which falls off linearly with the radius, while the documentation said exponentially with the scale length 2.6 kpc. It is now one polygon with a radial gradient that follows exp(−r / 2.6 kpc), as documented. The shape is still a drawing (see section 4).
12. **About 5 % of the galaxy field's catalogue velocities disagree with NED by more than 500 km/s.** See the cross-check in section 4. It does not change what the field shows (structure), but a single dot may be in the wrong place, and the About page says so.
13. **The CMB map has made-up detail where the foreground was filled in.** The SMICA map is inpainted in a Galactic mask and at bright point sources (Planck 2018 IV, Sect. 4.1), and the authors recommend such maps for presentation, not analysis. The app draws it as a picture, and the About page and the README say which parts are filled in (a pale strip near the galactic centre, a few smooth patches). The colour palette is ours.
14. **Three citations in my own comments were first written from memory and have been checked:** Fixsen 2009 (2.72548 ± 0.00057 K, from the abstract), Vielva et al. 2004 (the Cold Spot's position, from the paper's text) and the claim that SMICA is inpainted (from Planck 2018 IV). The first draft of the tool also said that the Galactic plane was "filled in so that the map is complete", which the FITS header does not say; it is now worded as the paper says it.
15. **Non-galaxies in the galaxy field, and two redshift frames (resolved 2026-12-22).** The field had 74 points that HEASARC's zcat
    documentation marks as not galaxies (67 single components of multiple-nucleus galaxies, 7 HII regions in other galaxies). They are
    filtered out now (review finding F20). The field moved redshifts to the CMB frame with the additive approximation, and the Great
    Attractor, Shapley and 3C 273 used NED's heliocentric redshifts directly, so a marker and a field galaxy with the same redshift
    were 14 Mly apart at Shapley's distance (691 against 705 Mly). Both now use the multiplicative correction of Carr & Davis 2021 (finding F21). Net: 41,710 → 41,637
    galaxies; the markers moved outwards by 4.1 Mly (Norma), 14.0 Mly (Shapley) and 17.8 Mly (3C 273). See
    [the galaxy field](#the-galaxy-field-41637-galaxies).

## Not verified

- The CMB layer on a phone: the map file, its orientation, its numbers and the mesh geometry are tested, and I have looked at the map rendered
  outside the app, but I have not seen the layer in the app on the phone (the phone was locked), nor the frame times of the mesh at the widest view.
- The Virgo ring and the M42 size are our own choices. (The optical sizes of Andromeda, the Magellanic Clouds and M33 were checked
  against RC3 at NASA HEASARC on 2026-12-22; see the table above.)
- The Lynden-Bell et al. 1988 direction of the Great Attractor (no longer used).
- The Earth, WGS-84 and sidereal-day constants (standard values, used for the computed checks above).
- The GMST formula (not fetched, but exercised indirectly by the Horizons tests). The precession angles used to bound the Polaris test were
  read from ERFA (`prec76.c`, `p06e.c`); the Moon's precession constant (5,029.0966″, IAU 1976) was not re-fetched.
- The Moon's radius in the IAU WGCCRE 2015 report: its table could not be opened. The NSSDC fact sheet gives 1,737.4 km.
- The ESA 1997 defining angles of the galactic system.
- The star masses are taken from abstracts, not from the papers' tables. Pourbaix & Boffin (1.13 and 0.97), Davis et al. (9.1 + 9.1)
  and Bouret et al. (≈ 40) give no uncertainty in the abstract. The Castor masses (Torres et al. 2022, arXiv:2210.16322) are in
  that paper's tables and were not read, so Castor shows no mass.
- Pointing accuracy on a real phone (the field test in DESIGN.md).
- The Space view: only the Galaxy scale has been looked at on the phone (the disc, the arrows, the pills); the gestures have not been tried by me; the Milky Way disc is a drawing; the
  Local Group's barycentre is the midpoint assumption of McConnachie 2012; the galaxy field is in redshift space and uneven.

## Where to look it up again

| What | Address |
| --- | --- |
| Papers on arXiv | `https://arxiv.org/abs/<id>` and `https://arxiv.org/pdf/<id>`: 1807.06205 (Planck 2018 I), 0912.3693 (Schönrich), 1904.05721 (GRAVITY), 1205.6864 (van der Marel), 1510.04835 (Bzowski), 1810.09466 (Eilers), 1401.5377 (Reid 2014), 1602.07702 (Bland-Hawthorn & Gerhard), 2001.04386 (Reid & Brunthaler), 1303.2063 (LMC), 2010.08754 (SMC), 2102.09091 (Cygnus X-1), astro-ph/0702510 (Virgo), astro-ph/9312056 (Kogut) |
| McComas et al. 2015 | `https://iopscience.iop.org/article/10.1088/0067-0049/220/2/22/pdf` (doi:10.1088/0067-0049/220/2/22) |
| PDG CMB review | `https://pdg.lbl.gov/2024/reviews/rpp2024-rev-cosmic-microwave-background.pdf` (change the year for other editions) |
| Planet elements | `https://ssd.jpl.nasa.gov/planets/approx_pos.html` (Table 1 and the accuracy table) |
| The Moon's series | `https://www.stjarnhimlen.se/comp/ppcomp.html` (sections 6 and 9) |
| Planetary fact sheets | `https://nssdc.gsfc.nasa.gov/planetary/factsheet/<planet>fact.html` (`mercury`, `venus`, `earth`, `mars`, `jupiter`, `saturn`, `uranus`, `neptune`), the table `https://nssdc.gsfc.nasa.gov/planetary/factsheet/` and its notes `https://nssdc.gsfc.nasa.gov/planetary/factsheet/planetfact_notes.html` |
| The Sun's coordinates | `https://aa.usno.navy.mil/faq/sun_approx` |
| Sun rise and set (the check) | `https://aa.usno.navy.mil/api/rstt/oneday?date=YYYY-MM-DD&coords=<lat>,<lon>&tz=<hours>` (JSON, local time) |
| The Earth's perihelion and aphelion | `python3 tools/make_earth_year.py --data <a directory outside the repository>`: it downloads `https://aa.usno.navy.mil/api/seasons?year=YEAR` for 2027–2049 (the service is described at `https://aa.usno.navy.mil/data/api`) |
| EHT papers | arXiv 1906.11238 (M87* Paper I), 1906.11243 (M87* Paper VI), 2311.08680 (Sgr A* Paper I) |
| The moons' orbits | `python3 tools/make_moons.py --data <a directory outside the repository>`: it downloads `https://ssd.jpl.nasa.gov/sats/elem/`, `https://ssd.jpl.nasa.gov/sats/phys_par/` and 43 answers from `https://ssd.jpl.nasa.gov/api/horizons.api` (each moon every 572 minutes 2000–2050 and every 30 days 1800–2050, and the Moon), keeps them there, and rewrites `MoonsData.kt` and `moons_check.csv`. NAIF's planetary constants: `https://naif.jpl.nasa.gov/pub/naif/generic_kernels/pck/pck00011.tpc` |
| Voyager and Moon ephemerides | `https://ssd.jpl.nasa.gov/api/horizons.api` with `COMMAND='-31'` / `'-32'` / `'301'`, `CENTER='500@10'` (heliocentric) or `'500@399'` (geocentric), `EPHEM_TYPE='OBSERVER'`, `QUANTITIES='1,20'` |
| NED positions and redshifts | `https://ned.ipac.caltech.edu/srs/ObjectLookup?name=<name>&of=ascii_bar` (JSON) |
| 2MASS Large Galaxy Atlas | `https://irsa.ipac.caltech.edu/TAP/sync` with `QUERY=SELECT ... FROM lga_v2 WHERE name IN ('M31','M33')` |
| Gaia DR3 | `https://gea.esac.esa.int/tap-server/tap/sync` with `REQUEST=doQuery`, `LANG=ADQL`, `FORMAT=csv` and a cone search on `gaiadr3.gaia_source` |
| Hipparcos parallaxes (star distances) | New reduction: `https://vizier.cfa.harvard.edu/viz-bin/asu-tsv?-source=I/311/hip2&-out=HIP,Plx,e_Plx&HIP=<comma-separated HIP numbers>` (or the same at `vizier.cds.unistra.fr`). Original catalogue: the same Gaia archive service, table `public.hipparcos` (columns `hip`, `plx`, `e_plx` in mas): `SELECT hip, plx, e_plx FROM public.hipparcos WHERE hip IN (...)`; its double-star flags with `-source=I/239/hip_main&-out=HIP,CCDM,MultFlag` at VizieR |
| Giants, diameters, spectral types, names | `python3 tools/make_sky_objects.py --data <a directory outside the repository>`: it downloads VizieR I/239, I/311, II/345, V/50, B/gcvs and VI/42 (CDS, else the Harvard mirror), the WGSN list and the IAU's constellation page, keeps them there, and rewrites `SkyObjectsData.kt`; `--refresh` downloads again |
| Star masses | arXiv API `http://export.arxiv.org/api/query?search_query=...` (or `id_list=<id>`) to find a paper and read its abstract; the ids are in the mass table above |
| HEASARC catalogues (the galaxy field, nearby galaxies) | `https://heasarc.gsfc.nasa.gov/xamin/vo/tap/sync` with `REQUEST=doQuery`, `LANG=ADQL` and an ADQL query on `neargalcat`, `zcat` or `rc3`. The answer is a binary VOTable (the service refuses `FORMAT=csv`), which `tools/make_galaxy_field.py` decodes |
| Planck CMB map | `https://irsa.ipac.caltech.edu/data/Planck/release_3/all-sky-maps/maps/component-maps/cmb/` (the SMICA, Commander, NILC and SEVEM maps at Nside 2048), also at the ESA Planck Legacy Archive (`pla.esac.esa.int`) and NASA LAMBDA. Papers: arXiv 1807.06208 (Planck 2018 IV), 1807.06209 (VI), 1906.02552 (VII), astro-ph/0310273 (Vielva), 0911.1955 (Fixsen) |
| Heliocentric redshifts to the CMB frame | Carr & Davis 2021, arXiv e-print `https://arxiv.org/e-print/2102.06874` (LaTeX source: eq. 2 and section 2.2) |
| NED's frame conversion (the check above) | `https://ned.ipac.caltech.edu/velocity_calculator?in_csys=Equatorial&in_equinox=J2000.0&ra=<hms>&dec=<dms>&vel=<km/s>&vfrom=Heliocentric&vto=3K&user_defined=1&a_csys=Galactic&a_equinox=J2000.0&alon=264.021&alat=48.253&avel=369.82` (an HTML page; `user_defined=0` gives NED's default COBE apex) |
| Local Group table | arXiv e-print `https://arxiv.org/e-print/1204.1562v2` (a gzipped LaTeX source with Table 2; `tools/make_space_catalog.py` checks its SHA-256) |
| RC3 sizes and Andromeda's RC3 velocities | The HEASARC TAP service above with `SELECT name, log_d25, log_d25_error, log_r25, log_r25_error, position_angle, radial_velocity, radial_velocity_error, h_21cm_radial_vel, h_21cm_radial_vel_error FROM rc3 WHERE name IN ('NGC 224', 'NGC 598', 'LMC', 'SMC')`. Column definitions: `https://heasarc.gsfc.nasa.gov/W3Browse/galaxy-catalog/rc3.html` |
| Star catalogue used for the check | `https://raw.githubusercontent.com/astronexus/HYG-Database/main/hyg/CURRENT/hygdata_v41.csv` (the `ra` column is in hours) |

SIMBAD, VizieR and HyperLEDA could not be reached from the machine used for the check, which is why NED, Gaia and IRSA were used
instead. The RC3 sizes were read from NASA HEASARC's TAP service (above) instead.
