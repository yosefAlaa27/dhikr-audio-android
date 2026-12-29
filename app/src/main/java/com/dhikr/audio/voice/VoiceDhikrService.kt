package com.dhikr.audio.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dhikr.audio.R
import com.dhikr.audio.audio.DhikrAudioPlayer
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.overlay.FloatingTasbihMath
import com.dhikr.audio.overlay.FloatingTasbihService
import com.dhikr.audio.ui.MainActivity

/**
 * Foreground microphone service that continuously listens for spoken Arabic Adhkar
 * even when the user exits the app or uses other apps.
 * - Automatically increments per-Dhikr counts and syncs live to the Floating Transparent Counter.
 * - Automatically pauses mic while DhikrAudioPlayer plays scheduled Sheikh audio (preventing self-echo)
 *   and during active phone calls, then resumes smoothly.
 */
class VoiceDhikrService : Service() {

    private lateinit var prefs: DhikrPrefs
    private lateinit var recognizer: VoiceDhikrRecognizer
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pausedForPlayback = false
    private var audioManager: AudioManager? = null

    private val resumeAfterPlaybackRunnable = Runnable {
        if (isRunning && !pausedForPlayback && !isInPhoneCall()) {
            recognizer.start()
        }
    }

    private val callCheckRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return
            if (isInPhoneCall()) {
                if (recognizer.isListening) {
                    recognizer.stop()
                }
            } else if (!pausedForPlayback && !recognizer.isListening) {
                recognizer.start()
            }
            mainHandler.postDelayed(this, 2_500L)
        }
    }

    private val playbackListener: (Boolean) -> Unit = { playing ->
        mainHandler.post {
            if (!isRunning) return@post
            if (playing) {
                pausedForPlayback = true
                mainHandler.removeCallbacks(resumeAfterPlaybackRunnable)
                if (recognizer.isListening) {
                    recognizer.stop()
                }
            } else if (pausedForPlayback) {
                pausedForPlayback = false
                mainHandler.removeCallbacks(resumeAfterPlaybackRunnable)
                mainHandler.postDelayed(resumeAfterPlaybackRunnable, 450L)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = DhikrPrefs(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        recognizer = VoiceDhikrRecognizer(
            context = this,
            onListeningChanged = {
                broadcastVoiceState()
            },
            onPartialTranscript = { partial ->
                lastHeardText = partial
                broadcastVoiceState()
            },
            onFinalHypotheses = { hypotheses ->
                handleHypotheses(hypotheses)
            },
            onErrorMessage = { msg ->
                lastErrorMessage = msg
                Log.w(TAG, "Voice recognizer error: $msg")
                stopAndTeardown()
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAndTeardown()
                return START_NOT_STICKY
            }

            else -> {
                if (!hasMicPermission(this)) {
                    lastErrorMessage = getString(R.string.toast_voice_mic_required)
                    stopAndTeardown()
                    return START_NOT_STICKY
                }

                lastErrorMessage = ""
                isRunning = true
                startAsForeground()

                DhikrAudioPlayer.onPlaybackStateChanged = playbackListener
                // Stop any in-app preview playback so mic begins cleanly
                if (DhikrAudioPlayer.currentlyPlayingId != null) {
                    DhikrAudioPlayer.stop()
                }

                pausedForPlayback = false
                if (!isInPhoneCall()) {
                    recognizer.start()
                }
                mainHandler.removeCallbacks(callCheckRunnable)
                mainHandler.postDelayed(callCheckRunnable, 2_500L)

                broadcastVoiceState()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        cleanupInternal()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handleHypotheses(hypotheses: List<String>) {
        val topHeard = hypotheses.firstOrNull().orEmpty()
        if (topHeard.isNotBlank()) {
            lastHeardText = topHeard
        }

        val matches = DhikrVoiceMatcher.matchHypotheses(
            hypotheses = hypotheses,
            availableItems = prefs.getAllAvailableItems()
        )

        if (matches.isNotEmpty()) {
            var totalAdded = 0
            for (m in matches) {
                prefs.incrementVoiceCount(m.dhikrId, m.count)
                totalAdded += m.count
            }

            val displayTitle = if (matches.size == 1) {
                matches.first().title
            } else {
                matches.joinToString(" • ") { it.title }
            }
            lastMatchedSummary = getString(R.string.voice_matched_prefix, displayTitle, totalAdded)

            // Always sync live to Floating Transparent Counter even outside the app
            if (prefs.voiceSyncFloatingCounter) {
                var current = prefs.floatingCount
                repeat(totalAdded) {
                    current = FloatingTasbihMath.increment(current)
                }
                prefs.floatingCount = current
                FloatingTasbihService.pulseRecognized(this)
            }

            updateForegroundNotification()
        }

        broadcastVoiceState()
    }

    private fun isInPhoneCall(): Boolean {
        val am = audioManager ?: return false
        val mode = am.mode
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }

    private fun startAsForeground() {
        ensureNotificationChannel()
        val notification = buildNotification()
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start VoiceDhikrService in foreground", e)
            lastErrorMessage = getString(R.string.voice_bg_start_failed)
            stopAndTeardown()
        }
    }

    private fun updateForegroundNotification() {
        if (!isRunning) return
        try {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            mgr?.notify(NOTIFICATION_ID, buildNotification())
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(): Notification {
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(this, 20, openIntent, piFlags)

        val stopIntent = Intent(this, VoiceDhikrService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(this, 21, stopIntent, piFlags)

        val total = prefs.getTotalVoiceCount()
        val contentText = if (lastMatchedSummary.isNotBlank()) {
            "$lastMatchedSummary • الإجمالي: $total"
        } else {
            getString(R.string.voice_notif_desc, total)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.voice_notif_title))
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.btn_voice_stop), stopPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.voice_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.voice_notif_title)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            mgr.createNotificationChannel(ch)
        }
    }

    private fun stopAndTeardown() {
        cleanupInternal()
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        broadcastVoiceState()
        stopSelf()
    }

    private fun cleanupInternal() {
        isRunning = false
        pausedForPlayback = false
        mainHandler.removeCallbacksAndMessages(null)
        if (DhikrAudioPlayer.onPlaybackStateChanged === playbackListener) {
            DhikrAudioPlayer.onPlaybackStateChanged = null
        }
        if (::recognizer.isInitialized) {
            recognizer.stop()
        }
    }

    private fun broadcastVoiceState() {
        val intent = Intent(ACTION_VOICE_STATE_CHANGED).apply {
            setPackage(packageName)
        }
        sendBroadcast(intent)
    }

    companion object {
        private const val TAG = "VoiceDhikrService"
        private const val CHANNEL_ID = "voice_dhikr_bg_channel"
        private const val NOTIFICATION_ID = 7003

        const val ACTION_START = "com.dhikr.audio.action.VOICE_START"
        const val ACTION_STOP = "com.dhikr.audio.action.VOICE_STOP"
        const val ACTION_VOICE_STATE_CHANGED = "com.dhikr.audio.action.VOICE_STATE_CHANGED"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var lastHeardText: String = ""
            private set

        @Volatile
        var lastMatchedSummary: String = ""
            private set

        @Volatile
        var lastErrorMessage: String = ""
            private set

        fun clearLiveMessages() {
            lastHeardText = ""
            lastMatchedSummary = ""
            lastErrorMessage = ""
        }

        fun hasMicPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        fun start(context: Context) {
            if (!hasMicPermission(context)) return
            val intent = Intent(context, VoiceDhikrService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, VoiceDhikrService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                isRunning = false
            }
        }
    }
}
