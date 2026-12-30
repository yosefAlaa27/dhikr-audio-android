package com.dhikr.audio.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.dhikr.audio.scheduler.DhikrScheduler
import java.util.TimeZone

/**
 * Schedules the exact next prayer alert across Android 5.0 (API 21) – Android 15 (API 35).
 */
object PrayerAlarmScheduler {

    private const val TAG = "PrayerAlarmScheduler"
    private const val REQUEST_CODE = 6021
    const val ACTION_PRAYER_TIME = "com.dhikr.audio.action.PRAYER_TIME"
    const val EXTRA_PRAYER_KEY = "extra_prayer_key"

    fun scheduleNextPrayer(context: Context): NextPrayerInfo? {
        val appContext = context.applicationContext
        val prefs = PrayerPrefs(appContext)
        if (!prefs.prayerAlertsEnabled || prefs.prayerAlertSound == PrayerAlertSound.SILENT) {
            cancel(appContext)
            return null
        }

        val anyEnabled = PrayerType.entries.any { prefs.isPrayerEnabled(it) }
        if (!anyEnabled) {
            cancel(appContext)
            return null
        }

        val next = PrayerTimesCalculator.findNextPrayer(
            nowMillis = System.currentTimeMillis() + 2_000L,
            latitude = prefs.latitude,
            longitude = prefs.longitude,
            timeZone = TimeZone.getDefault(),
            method = prefs.calculationMethod,
            madhab = prefs.asrMadhab,
            offsetsMinutes = prefs.getAllOffsetsMap(),
            enabledFilter = { prefs.isPrayerEnabled(it) }
        )

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return null
        val pendingIntent = buildPendingIntent(appContext, next.type)

        try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    if (DhikrScheduler.canScheduleExactAlarms(appContext)) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            next.triggerAtMillis,
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            next.triggerAtMillis,
                            pendingIntent
                        )
                    }
                }

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        next.triggerAtMillis,
                        pendingIntent
                    )
                }

                else -> {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        next.triggerAtMillis,
                        pendingIntent
                    )
                }
            }
            Log.d(TAG, "Scheduled ${next.type.arabicName} at ${next.triggerAtMillis}")
            return next
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact prayer alarm denied; falling back to inexact", e)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    next.triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, next.triggerAtMillis, pendingIntent)
            }
            return next
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pi = buildPendingIntent(appContext, PrayerType.FAJR)
        alarmManager?.cancel(pi)
        pi.cancel()
    }

    private fun buildPendingIntent(context: Context, prayerType: PrayerType): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_PRAYER_TIME
            putExtra(EXTRA_PRAYER_KEY, prayerType.key)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
    }
}
