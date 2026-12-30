package com.dhikr.audio.prayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.dhikr.audio.R
import com.dhikr.audio.audio.DhikrAudioPlayer
import com.dhikr.audio.data.DhikrItem
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.notification.DhikrNotifier
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Triggers at prayer time. Plays the chosen non-musical soft chime ("تن"), Takbir, or full Makkah Adhan
 * directly WITHOUT forcing any notification popup unless the user explicitly enabled prayer notifications.
 */
class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val prayerPrefs = PrayerPrefs(appContext)
        val dhikrPrefs = DhikrPrefs(appContext)

        // Immediately schedule the following prayer
        PrayerAlarmScheduler.scheduleNextPrayer(appContext)

        if (!prayerPrefs.prayerAlertsEnabled) return
        val sound = prayerPrefs.prayerAlertSound
        if (sound == PrayerAlertSound.SILENT) return

        val prayerType = PrayerType.fromKey(intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY))
            ?: PrayerType.FAJR

        val audioResId = when (sound) {
            PrayerAlertSound.SOFT_DING -> R.raw.prayer_soft_ding
            PrayerAlertSound.TAKBIR -> R.raw.dhikr_allahu_akbar
            PrayerAlertSound.ADHAN -> R.raw.prayer_adhan
            PrayerAlertSound.SILENT -> return
        }

        val maxPlaybackMs = if (sound == PrayerAlertSound.ADHAN) 190_000L else 12_000L
        val pendingResult = goAsync()
        val mainHandler = Handler(Looper.getMainLooper())
        val pendingFinished = AtomicBoolean(false)
        val wakeLockReleased = AtomicBoolean(false)

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG)?.apply {
                setReferenceCounted(false)
                acquire(maxPlaybackMs + 3_000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock failed", e)
            null
        }

        fun finishPendingOnce() {
            if (!pendingFinished.compareAndSet(false, true)) return
            try {
                pendingResult.finish()
            } catch (_: Exception) {
            }
        }

        fun releaseAllOnce() {
            finishPendingOnce()
            if (!wakeLockReleased.compareAndSet(false, true)) return
            try {
                if (wakeLock != null && wakeLock.isHeld) {
                    wakeLock.release()
                }
            } catch (_: Exception) {
            }
        }

        val pendingGuard = Runnable { finishPendingOnce() }
        mainHandler.postDelayed(pendingGuard, 8_200L)

        val item = DhikrItem(
            id = "prayer_${prayerType.key}",
            title = "حان الآن موعد صلاة ${prayerType.arabicName}",
            subtitle = sound.arabicName,
            rawResId = audioResId
        )

        // Post silent visual notification ONLY if the user explicitly enabled prayer notifications
        if (prayerPrefs.prayerShowNotification) {
            DhikrNotifier.showDhikrNotification(appContext, item)
        }

        DhikrAudioPlayer.play(
            context = appContext,
            item = item,
            volume = dhikrPrefs.volume,
            checkEnvironment = true,
            respectSilentMode = dhikrPrefs.respectSilentMode,
            speed = 1.0f,
            maxDurationMs = maxPlaybackMs,
            onComplete = {
                mainHandler.removeCallbacks(pendingGuard)
                releaseAllOnce()
            }
        )
    }

    companion object {
        private const val TAG = "PrayerAlarmReceiver"
        private const val WAKELOCK_TAG = "DhikrAudio:PrayerWakeLock"
    }
}
