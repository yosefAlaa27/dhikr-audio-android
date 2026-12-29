package com.dhikr.audio.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * Lifecycle-safe continuous Arabic SpeechRecognizer wrapper for live Dhikr voice recognition.
 * Automatically handles partial results, finalized hypotheses, silence timeouts, and clean teardown.
 */
class VoiceDhikrRecognizer(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalHypotheses: (List<String>) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var shouldKeepListening = false
    private var lastPartialText = ""
    private var consecutiveErrors = 0

    val isListening: Boolean
        get() = shouldKeepListening

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start() {
        if (shouldKeepListening) return
        if (!isAvailable()) {
            onErrorMessage("خدمة التعرف على الصوت غير متوفرة على هذا الجهاز")
            return
        }
        shouldKeepListening = true
        consecutiveErrors = 0
        onListeningChanged(true)
        ensureRecognizer()
        beginSinglePass()
    }

    fun stop() {
        shouldKeepListening = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        lastPartialText = ""
        onListeningChanged(false)
    }

    private fun ensureRecognizer() {
        if (recognizer != null) return
        val sr = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                consecutiveErrors = 0
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val top = list?.firstOrNull()?.trim().orEmpty()
                if (top.isNotEmpty()) {
                    lastPartialText = top
                    onPartialTranscript(top)
                }
            }

            override fun onResults(results: Bundle?) {
                consecutiveErrors = 0
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()

                lastPartialText = ""
                if (list.isNotEmpty()) {
                    onFinalHypotheses(list)
                }
                scheduleRestartIfActive(RESTART_DELAY_MS)
            }

            override fun onError(error: Int) {
                Log.d(TAG, "SpeechRecognizer error=$error")
                // If partial text was captured right before timeout/no-match, still evaluate it
                if ((error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                    lastPartialText.isNotBlank()
                ) {
                    val fallback = lastPartialText
                    lastPartialText = ""
                    onFinalHypotheses(listOf(fallback))
                } else {
                    lastPartialText = ""
                }

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        scheduleRestartIfActive(RESTART_DELAY_MS)
                    }

                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        scheduleRestartIfActive(700L)
                    }

                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        stop()
                        onErrorMessage("يرجى منح إذن الميكروفون للتعرف على الصوت")
                    }

                    SpeechRecognizer.ERROR_AUDIO,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        consecutiveErrors++
                        if (consecutiveErrors >= 3) {
                            stop()
                            onErrorMessage("تعذر الوصول للميكروفون، حاول مرة أخرى")
                        } else {
                            destroyRecognizer()
                            scheduleRestartIfActive(650L)
                        }
                    }

                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    SpeechRecognizer.ERROR_SERVER -> {
                        consecutiveErrors++
                        if (consecutiveErrors >= 3) {
                            stop()
                            onErrorMessage("يلزم اتصال بالإنترنت أو تنزيل حزمة اللغة العربية على الجهاز للتعرف على الصوت")
                        } else {
                            scheduleRestartIfActive(900L)
                        }
                    }

                    else -> {
                        consecutiveErrors++
                        if (consecutiveErrors >= 4) {
                            stop()
                            onErrorMessage("توقف التعرف على الصوت مؤقتاً، اضغط للبدء مجدداً")
                        } else {
                            destroyRecognizer()
                            scheduleRestartIfActive(700L)
                        }
                    }
                }
            }
        })
        recognizer = sr
    }

    private fun beginSinglePass() {
        if (!shouldKeepListening) return
        ensureRecognizer()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
        }
        try {
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.w(TAG, "startListening failed", e)
            destroyRecognizer()
            scheduleRestartIfActive(700L)
        }
    }

    private fun scheduleRestartIfActive(delayMs: Long) {
        if (!shouldKeepListening) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (shouldKeepListening) {
                beginSinglePass()
            }
        }, delayMs)
    }

    private fun destroyRecognizer() {
        recognizer?.let { sr ->
            try {
                sr.cancel()
            } catch (_: Exception) {
            }
            try {
                sr.destroy()
            } catch (_: Exception) {
            }
        }
        recognizer = null
    }

    companion object {
        private const val TAG = "VoiceDhikrRecognizer"
        private const val RESTART_DELAY_MS = 320L
    }
}
