package com.cosmicapex.notify

import com.cosmicapex.astro.Astro
import com.cosmicapex.astro.Ctx
import com.cosmicapex.astro.EarthYear
import com.cosmicapex.astro.Moon
import com.cosmicapex.astro.Motions
import com.cosmicapex.ui.common.Format
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Directions in words, for the notifications. */
object Words {
    private val cardinal = setOf("north", "east", "south", "west")

    /** "due south" for the four cardinal points, else "in the south-south-east". */
    fun where(azDeg: Double): String = Format.compassWords(azDeg).let { if (it in cardinal) "due $it" else "in the $it" }
}

/**
 * The words of a notification, worked out when it is shown, with the app's own numbers at that moment: so they agree with what the app
 * shows when the notification is tapped. Pure Kotlin.
 */
object NotifyText {
    class Text(val title: String, val body: String)

    private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val date = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)

    private fun clock(ms: Long, zone: ZoneId) = clock.format(Instant.ofEpochMilli(ms).atZone(zone))

    /** "15:24", or "00:15 on Monday 19 July" when [ms] falls on another local day than [shownMs]. */
    private fun clockOn(ms: Long, shownMs: Long, zone: ZoneId): String {
        val at = Instant.ofEpochMilli(ms).atZone(zone)
        return if (at.toLocalDate() == Instant.ofEpochMilli(shownMs).atZone(zone).toLocalDate()) clock.format(at)
        else clock.format(at) + " on " + date.format(at)
    }

    fun of(e: NotifyEvent, nowMs: Long, place: NotifyPlace, zone: ZoneId): Text = when (e.kind) {
        NotifyKind.GA -> Text(NotifyKind.GA.title, ga(e.gaMoment ?: GaMoment.LOWEST, nowMs, place))
        NotifyKind.SUNSET -> Text(NotifyKind.SUNSET.title, sunset(e.momentMs, place, zone))
        NotifyKind.MOON -> Text(NotifyKind.MOON.title, moon(e, nowMs, place, zone))
        NotifyKind.YEAR -> year(e, zone)
    }

    /**
     * Where the marker is at [nowMs], and the moment the notification is for: never "now" for a moment that may be some minutes past
     * when the alarm comes (G1), and nothing about falling towards it (G7).
     */
    fun ga(moment: GaMoment, nowMs: Long, place: NotifyPlace): String {
        val (az, alt) = GaSky.altAz(nowMs, place.latDeg, place.lonDeg)
        val pos = when {
            alt <= -45.0 -> "${Format.num(90.0 + alt, 1)}° from straight down"
            alt >= 45.0 -> "${Format.num(90.0 - alt, 1)}° from straight up"
            else -> "${Words.where(az)}, ${Format.num(abs(alt), 0)}° ${if (alt < 0) "below" else "above"} the horizon"
        }
        val what = when (moment) {
            GaMoment.LOWEST -> "The Great Attractor is $pos now, near its lowest point today."
            GaMoment.HIGHEST -> "The Great Attractor is $pos now, near its highest point today."
            GaMoment.RISE -> "The Great Attractor has just risen ${Words.where(az)}."
            GaMoment.SET -> "The Great Attractor has just set ${Words.where(az)}."
        }
        return "$what The marker points to the Norma Cluster."
    }

    fun sunset(setMs: Long, place: NotifyPlace, zone: ZoneId): String {
        val az = NotifyPlan.sunAzimuthDeg(setMs, place)
        val ms = Motions.rotationSpeed(Ctx(setMs, place.latDeg, place.lonDeg)) * 1000.0
        return "The Sun sets at ${clock(setMs, zone)} ${Words.where(az)}. It is the Earth turning: here it carries you east at " +
            "${Format.num(ms, 0)} m/s."
    }

    fun moon(e: NotifyEvent, nowMs: Long, place: NotifyPlace, zone: ZoneId): String {
        if (e.moonUpAllNight) {
            val km = Moon.topocentricDistanceKm(Ctx(e.momentMs, place.latDeg, place.lonDeg))
            return "Full Moon tonight. It is up all night, ${thousands(km)} km away."
        }
        val ctx = Ctx(e.momentMs, place.latDeg, place.lonDeg)
        val az = Astro.toAltAz(Moon.topocentricEnu(ctx)).first
        val km = Moon.topocentricDistanceKm(ctx)
        return "Full Moon tonight. It rises at ${clockOn(e.momentMs, nowMs, zone)} ${Words.where(az)}, ${thousands(km)} km away."
    }

    private fun thousands(km: Double) = Format.num((km / 1000.0).roundToLong() * 1000.0, 0)

    fun year(e: NotifyEvent, zone: ZoneId): Text = when (e.yearMoment) {
        YearMoment.PERIHELION -> Text("Perihelion", "Perihelion today at ${clock(e.momentMs, zone)}: the Earth is closest to the Sun this " +
            "year, about ${Format.num(EarthYear.sunDistanceKm(e.momentMs) / 1e6, 1)} million km away.")
        YearMoment.APHELION -> Text("Aphelion", "Aphelion today at ${clock(e.momentMs, zone)}: the Earth is farthest from the Sun this " +
            "year, about ${Format.num(EarthYear.sunDistanceKm(e.momentMs) / 1e6, 1)} million km away.")
        YearMoment.FASTEST -> Text("Fastest day of the year", "Earth's estimated speed relative to the cosmic microwave background peaks " +
            "today at ${Format.num(EarthYear.cmbSpeedKmS(e.momentMs), 1)} km/s, excluding daily rotation.")
        YearMoment.SLOWEST, null -> Text("Slowest day of the year", "Earth's estimated speed relative to the cosmic microwave background is " +
            "at its lowest today, ${Format.num(EarthYear.cmbSpeedKmS(e.momentMs), 1)} km/s, excluding daily rotation.")
    }
}
