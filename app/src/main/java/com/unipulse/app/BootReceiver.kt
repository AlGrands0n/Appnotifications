package com.unipulse.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-registers every lecture's alarms after a reboot, a clock or timezone change, or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> loadLectures(context).forEach { scheduleLecture(context, it) }
        }
    }
}
