package com.cosmicapex.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.cosmicapex.DebugLog
import com.cosmicapex.MainActivity
import com.cosmicapex.R
import com.cosmicapex.Settings
import com.cosmicapex.ui.menu.MenuStyle
import java.time.Instant
import java.time.ZoneId

/**
 * Runs the notifications' plan ([NotifyPlan]) and does what it comes to: shows the events that are due, marks them handled, and sets the one
 * alarm for the next. Every trigger comes here (the alarm, a restart of the phone, a change of the clock or the time zone, an update of the app,
 * the app's start, a change in Settings), and the runs take turns, so two never handle the same event.
 *
 * The alarm is inexact ([AlarmManager.setAndAllowWhileIdle]), which needs no permission; it can come late, by as much as three quarters of
 * the time until it, so a far event is reached in steps ([NotifyPlan.wakeAt]), and an event that is no longer valid is let go of.
 * Nothing leaves the phone: the place is the last one saved, and the texts have times but no coordinates.
 */
object NotifyCore {
    /** The extra of the intent a tap on a notification opens the app with: one of [NotifyDone.TARGETS]. */
    const val EXTRA_TARGET = "open_target"

    private const val ALARM_CODE = 1
    private const val TAP_CODE = 10                  // + the target's index, so that each target has its own PendingIntent
    private const val NOTIFICATION_ID = 100          // + the kind's ordinal, so that two kinds can be shown at the same time

    private fun channelId(k: NotifyKind) = "notify_${k.key}"

    /** The plan at [nowMs]: shows what is due, marks it handled and sets the next alarm, or takes the alarm away when nothing is on. */
    @Synchronized
    fun run(context: Context, reason: String, nowMs: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val settings = Settings(app)
        val kinds = NotifyKind.entries.filterTo(HashSet()) { settings.notifyOn(it) }
        val place = settings.savedPlace()
        if (kinds.isEmpty() || place == null) {
            cancelAlarm(app)
            return
        }
        val zone = ZoneId.systemDefault()
        val r = NotifyPlan.run(place, zone, nowMs, kinds, settings.notifyGaWhere, settings.notifyDone(), settings.notifyGaEvery)
        if (r.due.isNotEmpty()) ensureChannels(app)
        // checked again just before it is shown, with the clock and the zone the phone has then
        var shown = 0
        for (e in r.due) if (NotifyPlan.deliverable(e, System.currentTimeMillis(), ZoneId.systemDefault()) && show(app, e, nowMs, place, zone)) shown++
        settings.addNotifyDone(r.handled.map { it.id }, nowMs)
        val next = r.nextWakeMs
        if (next != null) setAlarm(app, NotifyPlan.wakeAt(nowMs, next)) else cancelAlarm(app)
        DebugLog.write("Notifications ($reason): $shown shown, ${r.handled.size - shown} let go, next at ${next?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }}, woken at ${next?.let { Instant.ofEpochMilli(NotifyPlan.wakeAt(nowMs, it)).atZone(zone).toLocalDateTime() }}")
    }

    /**
     * A kind was switched on (or the Great Attractor's choice changed): what fell due before now is marked handled without being shown, so that
     * nothing comes after the fact, and the plan is run.
     */
    @Synchronized
    fun switchedOn(context: Context, kinds: Set<NotifyKind>, nowMs: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val settings = Settings(app)
        val place = settings.savedPlace()
        if (place != null) {
            val r = NotifyPlan.run(place, ZoneId.systemDefault(), nowMs, kinds, settings.notifyGaWhere, settings.notifyDone(), settings.notifyGaEvery)
            settings.addNotifyDone(r.handled.map { it.id }, nowMs)
        }
        run(app, "switched on", nowMs)
    }

    /** The channels and [run] on a thread of its own, for the app's start and its settings, as working out the plan can take a moment. */
    fun runInBackground(context: Context, reason: String) {
        val app = context.applicationContext
        Thread({ ensureChannels(app); run(app, reason) }, "notifications").start()
    }

    fun switchedOnInBackground(context: Context, kinds: Set<NotifyKind>) {
        val app = context.applicationContext
        Thread({ switchedOn(app, kinds) }, "notifications").start()
    }

    /** The channels, one per kind, made (or renamed) every time: the Great Attractor's is silent, as it comes every day. */
    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        for (k in NotifyKind.entries) {
            val importance = if (k == NotifyKind.GA) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT
            nm.createNotificationChannel(NotificationChannel(channelId(k), k.title, importance).apply { description = channelText(k) })
        }
    }

    private fun channelText(k: NotifyKind) = when (k) {
        NotifyKind.GA -> "Where the Great Attractor is: under your feet, over your head or on the horizon"
        NotifyKind.SUNSET -> "A quarter of an hour before the Sun sets"
        NotifyKind.MOON -> "A quarter of an hour before the full Moon rises"
        NotifyKind.YEAR -> "Perihelion, aphelion, and the year's fastest and slowest day"
    }

    /** Whether the kind's channel has been switched off in Android's settings. */
    fun channelBlocked(context: Context, k: NotifyKind): Boolean =
        context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(channelId(k))?.importance == NotificationManager.IMPORTANCE_NONE

    fun channelIdOf(k: NotifyKind) = channelId(k)

    /** Shows [e] with its text at [nowMs]; false if notifications are off for the app. */
    private fun show(context: Context, e: NotifyEvent, nowMs: Long, place: NotifyPlace, zone: ZoneId): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!nm.areNotificationsEnabled()) return false
        val text = NotifyText.of(e, nowMs, place, zone)
        val b = Notification.Builder(context, channelId(e.kind))
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setStyle(Notification.BigTextStyle().bigText(text.body))
            .setColor(MenuStyle.ACTIVE)
            .setAutoCancel(true)
            .setContentIntent(tapIntent(context, e.target))
        e.timeoutAtMs?.let { at -> if (at > nowMs) b.setTimeoutAfter(at - nowMs) }
        nm.notify(NOTIFICATION_ID + e.kind.ordinal, b.build())
        return true
    }

    /** What a tap opens: the app, with the target as an extra; a PendingIntent of its own per target. */
    private fun tapIntent(context: Context, target: String): PendingIntent {
        val i = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_TARGET, target)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val code = TAP_CODE + NotifyDone.TARGETS.indexOf(target).coerceAtLeast(0)
        return PendingIntent.getActivity(context, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, ALARM_CODE, Intent(context, NotifyReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun setAlarm(context: Context, atMs: Long) {
        context.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, alarmIntent(context))
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context))
    }

    // ---------------------------------------------------------------- the debug build's start intent (DebugIntent)

    /**
     * `--es notify ga|sunset|moon|year`: shows the next event of that kind as it will read when it comes, at once. Nothing is marked handled and
     * the alarm is not touched. Before the first saved place, Stockholm is used.
     */
    fun debugShow(context: Context, key: String) {
        val kind = NotifyKind.entries.firstOrNull { it.key == key } ?: return DebugLog.write("Notifications: no kind \"$key\"")
        val app = context.applicationContext
        val settings = Settings(app)
        val place = settings.savedPlace() ?: NotifyPlace(Settings.DEFAULT_LAT.toDouble(), Settings.DEFAULT_LON.toDouble())
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val e = NotifyPlan.events(kind, place, zone, now, settings.notifyGaWhere, settings.notifyGaEvery).firstOrNull { it.plannedMs > now }
            ?: return DebugLog.write("Notifications: no coming event of kind $key")
        ensureChannels(app)
        val ok = show(app, e, e.plannedMs, place, zone)
        DebugLog.write("Notifications: ${e.id} for ${Instant.ofEpochMilli(e.plannedMs).atZone(zone).toLocalDateTime()} " + if (ok) "shown" else "not shown (off for the app)")
    }

    /**
     * `--el notify_now <ms>`: runs the plan and the check before showing as if it were that moment, and shows what would be shown. Nothing is
     * marked handled and the alarm is not touched; no clock is changed.
     */
    fun debugRun(context: Context, nowMs: Long) {
        val app = context.applicationContext
        val settings = Settings(app)
        val place = settings.savedPlace() ?: NotifyPlace(Settings.DEFAULT_LAT.toDouble(), Settings.DEFAULT_LON.toDouble())
        val zone = ZoneId.systemDefault()
        val kinds = NotifyKind.entries.filterTo(HashSet()) { settings.notifyOn(it) }.ifEmpty { NotifyKind.entries.toSet() }
        val r = NotifyPlan.run(place, zone, nowMs, kinds, settings.notifyGaWhere, emptySet(), settings.notifyGaEvery)
        ensureChannels(app)
        val shown = r.due.filter { NotifyPlan.deliverable(it, nowMs, zone) && show(app, it, nowMs, place, zone) }
        DebugLog.write(
            "Notifications at ${Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDateTime()}: due ${r.due.map { it.id }}, shown ${shown.map { it.id }}, " +
                "next at ${r.nextWakeMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }}",
        )
    }
}
