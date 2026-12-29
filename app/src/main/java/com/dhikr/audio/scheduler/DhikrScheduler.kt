package com.dhikr.audio.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.dhikr.audio.data.DhikrPrefs

/**
 * Cross-version AlarmManager scheduler supporting Android 5.0 (API 21) through Android 15 (API 35).
 */
object DhikrScheduler {

    private const val TAG = "DhikrScheduler"
    private const val REQUEST_CODE = 5021
    const val ACTION_PLAY_DHIKR = "com.dhikr.audio.action.PLAY_DHIKR"
    const val ACTION_SCHEDULE_UPDATED = "com.dhikr.audio.action.SCHEDULE_UPDATED"
    const val EXTRA_IS_TEST = "extra_is_test"

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleNext(context: Context): Long {
        val appContext = context.applicationContext
        val prefs = DhikrPrefs(appContext)
        if (!prefs.isEnabled) {
            cancel(appContext)
            return 0L
        }

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return 0L

        val intervalMillis = prefs.intervalMinutes.toLong() * 60_000L
        val triggerAtMillis = System.currentTimeMillis() + intervalMillis
        val pendingIntent = buildAlarmPendingIntent(appContext)

        try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
                    }
                }

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }

                else -> {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
            }

            prefs.nextTriggerAtMillis = triggerAtMillis
            notifyScheduleUpdated(appContext)
            Log.d(TAG, "Scheduled next Dhikr in ${prefs.intervalMinutes} min (at $triggerAtMillis)")
            return triggerAtMillis
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm denied; falling back to inexact alarm", e)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            prefs.nextTriggerAtMillis = triggerAtMillis
            notifyScheduleUpdated(appContext)
            return triggerAtMillis
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pendingIntent = buildAlarmPendingIntent(appContext)
        alarmManager?.cancel(pendingIntent)
        pendingIntent.cancel()

        val prefs = DhikrPrefs(appContext)
        prefs.nextTriggerAtMillis = 0L
        notifyScheduleUpdated(appContext)
        Log.d(TAG, "Canceled Dhikr schedule.")
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DhikrAlarmReceiver::class.java).apply {
            action = ACTION_PLAY_DHIKR
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
    }

    private fun notifyScheduleUpdated(context: Context) {
        val updateIntent = Intent(ACTION_SCHEDULE_UPDATED).apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(updateIntent)
    }
}
