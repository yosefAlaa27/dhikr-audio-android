package com.dhikr.audio.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.prayer.PrayerAlarmScheduler

/**
 * Automatically restores the scheduled spoken Dhikr after device reboot,
 * package update, clock/timezone changes, or exact-alarm permission changes.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
            action == ACTION_QUICKBOOT_POWERON ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == ACTION_EXACT_ALARM_CHANGED

        if (!relevant) return

        val appContext = context.applicationContext
        val prefs = DhikrPrefs(appContext)
        if (prefs.isEnabled) {
            Log.d(TAG, "Rescheduling Dhikr after system broadcast: $action")
            DhikrScheduler.scheduleNext(appContext)
        }
        PrayerAlarmScheduler.scheduleNextPrayer(appContext)
    }

    companion object {
        private const val TAG = "BootReceiver"
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        private const val ACTION_EXACT_ALARM_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}
