package com.dhikr.audio.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.dhikr.audio.data.DhikrItem
import java.io.File

/**
 * Thread-safe audio player supporting both bundled raw Sheikh MP3 clips and
 * user-imported/recorded custom audio files across Android 5.0 (API 21) – Android 15 (API 35).
 */
object DhikrAudioPlayer {

    private const val TAG = "DhikrAudioPlayer"
    private const val DEFAULT_MAX_DURATION_MS = 22_000L

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var mediaPlayer: MediaPlayer? = null
    private var audioManagerRef: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var timeoutRunnable: Runnable? = null
    private var activeCompletion: (() -> Unit)? = null

    @Volatile
    var currentlyPlayingId: String? = null
        private set

    fun play(
        context: Context,
        item: DhikrItem,
        volume: Float,
        checkEnvironment: Boolean,
        respectSilentMode: Boolean,
        maxDurationMs: Long = DEFAULT_MAX_DURATION_MS,
        onComplete: () -> Unit = {}
    ) {
        val appContext = context.applicationContext
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        if (checkEnvironment && audioManager != null) {
            val mode = audioManager.mode
            if (mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION ||
                mode == AudioManager.MODE_RINGTONE
            ) {
                Log.d(TAG, "Skipping Dhikr playback during active phone call.")
                onComplete()
                return
            }

            if (respectSilentMode && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                Log.d(TAG, "Skipping Dhikr playback because device is in silent/vibrate mode.")
                onComplete()
                return
            }
        }

        stop()

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        synchronized(lock) {
            audioManagerRef = audioManager
            requestAudioFocusLocked(audioManager, attributes)
            currentlyPlayingId = item.id
            activeCompletion = onComplete

            try {
                val player = MediaPlayer()
                player.setAudioAttributes(attributes)

                val customPath = item.customFilePath
                val rawRes = item.rawResId
                when {
                    customPath != null && File(customPath).exists() -> {
                        player.setDataSource(customPath)
                    }

                    rawRes != null -> {
                        val afd = appContext.resources.openRawResourceFd(rawRes)
                        try {
                            player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        } finally {
                            afd.close()
                        }
                    }

                    else -> {
                        player.release()
                        finishAndCleanup()
                        return
                    }
                }

                val clampedVol = volume.coerceIn(0.1f, 1.0f)
                player.setVolume(clampedVol, clampedVol)
                player.isLooping = false

                player.setOnCompletionListener {
                    finishAndCleanup()
                }
                player.setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                    finishAndCleanup()
                    true
                }

                player.prepare()
                mediaPlayer = player

                val watchdog = Runnable {
                    Log.w(TAG, "Watchdog timeout reached for ${item.id}; releasing player.")
                    finishAndCleanup()
                }
                timeoutRunnable = watchdog
                mainHandler.postDelayed(watchdog, maxDurationMs)

                player.start()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to play Dhikr audio ${item.id}", e)
                finishAndCleanup()
            }
        }
    }

    fun playFilePreview(
        context: Context,
        filePath: String,
        volume: Float,
        onComplete: () -> Unit = {}
    ) {
        val tempItem = DhikrItem(
            id = "__preview_recording__",
            title = "",
            subtitle = "",
            rawResId = null,
            customFilePath = filePath
        )
        play(
            context = context,
            item = tempItem,
            volume = volume,
            checkEnvironment = false,
            respectSilentMode = false,
            onComplete = onComplete
        )
    }

    fun stop() {
        finishAndCleanup()
    }

    private fun finishAndCleanup() {
        val callback: (() -> Unit)?
        synchronized(lock) {
            timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            timeoutRunnable = null

            mediaPlayer?.let { mp ->
                try {
                    if (mp.isPlaying) {
                        mp.stop()
                    }
                } catch (_: IllegalStateException) {
                }
                try {
                    mp.reset()
                } catch (_: Exception) {
                }
                try {
                    mp.release()
                } catch (_: Exception) {
                }
            }
            mediaPlayer = null

            abandonAudioFocusLocked()
            currentlyPlayingId = null
            callback = activeCompletion
            activeCompletion = null
        }

        if (callback != null) {
            mainHandler.post { callback.invoke() }
        }
    }

    private fun requestAudioFocusLocked(
        audioManager: AudioManager?,
        attributes: AudioAttributes
    ) {
        if (audioManager == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attributes)
                    .setWillPauseWhenDucked(false)
                    .build()
                focusRequest = request
                audioManager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioFocus request failed", e)
        }
    }

    private fun abandonAudioFocusLocked() {
        val audioManager = audioManagerRef ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }
}
