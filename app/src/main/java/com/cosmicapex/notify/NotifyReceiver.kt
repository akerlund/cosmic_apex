package com.cosmicapex.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The alarm that [NotifyCore] sets: not exported, and with no intent filter, so only the app's own alarm reaches it. */
class NotifyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = NotifyCore.run(context, "alarm")
}
