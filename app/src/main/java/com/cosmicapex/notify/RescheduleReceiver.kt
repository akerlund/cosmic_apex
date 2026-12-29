package com.cosmicapex.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The system's news that an alarm has to be set again: the phone has started (alarms do not outlive a restart), the clock or the time zone
 * was changed, or the app was updated. Not exported: the system's broadcasts still come.
 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action in ACTIONS) NotifyCore.run(context, action.substringAfterLast('.'))
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
