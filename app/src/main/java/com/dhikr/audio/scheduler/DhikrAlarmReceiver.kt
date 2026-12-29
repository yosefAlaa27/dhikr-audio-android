package com.dhikr.audio.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.dhikr.audio.audio.DhikrAudioPlayer
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.notification.DhikrNotifier
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fires when AlarmManager triggers a scheduled Dhikr.
 * Plays bundled real Sheikh voices (or custom user voices) WITHOUT forcing any notification
 * when showNotification == false. Uses dual-safe release so BroadcastReceiver never ANRs even
 * on longer 12-18 second Adhkar while keeping WakeLock active until audio finishes.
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

        if (!isTest) {
            DhikrScheduler.scheduleNext(appContext)
        }

        val item = prefs.pickAndAdvanceNextItem()
        val pendingResult = goAsync()
        val mainHandler = Handler(Looper.getMainLooper())
        val pendingFinished = AtomicBoolean(false)
        val wakeLockReleased = AtomicBoolean(false)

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

        // Guarantee BroadcastReceiver finishes well inside Android's 10s ANR window
        val pendingGuard = Runnable { finishPendingOnce() }
        mainHandler.postDelayed(pendingGuard, PENDING_RESULT_MAX_MS)

        if (prefs.showNotification) {
            DhikrNotifier.showDhikrNotification(appContext, item)
        }

        DhikrAudioPlayer.play(
            context = appContext,
            item = item,
            volume = prefs.volume,
            checkEnvironment = !isTest,
            respectSilentMode = prefs.respectSilentMode,
            speed = prefs.getEffectiveSpeed(item.id),
            maxDurationMs = MAX_PLAYBACK_MS,
            onComplete = {
                mainHandler.removeCallbacks(pendingGuard)
                releaseAllOnce()
            }
        )
    }

    companion object {
        private const val TAG = "DhikrAlarmReceiver"
        private const val WAKELOCK_TAG = "DhikrAudio:PlayWakeLock"
        private const val PENDING_RESULT_MAX_MS = 8_200L
        private const val MAX_PLAYBACK_MS = 32_000L
        private const val WAKELOCK_TIMEOUT_MS = 34_000L
    }
}
