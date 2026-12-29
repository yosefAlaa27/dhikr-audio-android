package com.dhikr.audio.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import com.dhikr.audio.audio.DhikrAudioPlayer
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.notification.DhikrNotifier
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fires when AlarmManager triggers a scheduled Dhikr.
 * Plays the bundled spoken Arabic audio clip via goAsync() + WakeLock WITHOUT forcing
 * a foreground-service notification. Only posts a visual notification if the user
 * enabled "إظهار إشعار مع الصوت".
 */
class DhikrAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val prefs = DhikrPrefs(appContext)
        val isTest = intent.getBooleanExtra(DhikrScheduler.EXTRA_IS_TEST, false)

        if (!isTest && !prefs.isEnabled) {
            Log.d(TAG, "Receiver fired while disabled; ignoring.")
            return
        }

        // Always reschedule the next cycle first so timing never stalls.
        if (!isTest) {
            DhikrScheduler.scheduleNext(appContext)
        }

        val item = prefs.pickAndAdvanceNextItem()
        val pendingResult = goAsync()
        val finished = AtomicBoolean(false)

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG)?.apply {
                setReferenceCounted(false)
                acquire(WAKELOCK_TIMEOUT_MS)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not acquire WakeLock", e)
            null
        }

        fun finishOnce() {
            if (!finished.compareAndSet(false, true)) return
            try {
                if (wakeLock != null && wakeLock.isHeld) {
                    wakeLock.release()
                }
            } catch (_: Exception) {
            }
            try {
                pendingResult.finish()
            } catch (_: Exception) {
            }
        }

        // Post a silent visual notification ONLY if the user explicitly enabled it.
        if (prefs.showNotification) {
            DhikrNotifier.showDhikrNotification(appContext, item)
        }

        DhikrAudioPlayer.play(
            context = appContext,
            item = item,
            volume = prefs.volume,
            checkEnvironment = !isTest,
            respectSilentMode = prefs.respectSilentMode,
            maxDurationMs = MAX_PLAYBACK_MS,
            onComplete = { finishOnce() }
        )
    }

    companion object {
        private const val TAG = "DhikrAlarmReceiver"
        private const val WAKELOCK_TAG = "DhikrAudio:PlayWakeLock"
        private const val WAKELOCK_TIMEOUT_MS = 9_500L
        private const val MAX_PLAYBACK_MS = 8_800L
    }
}
