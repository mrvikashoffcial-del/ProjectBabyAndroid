package com.projectbaby.ai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.projectbaby.ai.core.ConnectivitySwitch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SttTranscriptState(
    val isListening: Boolean = false,
    val partialText: String = "",
    val finalText: String = "",
    val activeModeLabel: String = "Bilingual hi-IN / en-IN",
    val rmsDb: Float = 0f,
    val lastError: String? = null
)

/**
 * Bilingual Hinglish/English (hi-IN / en-IN) Hybrid Speech-to-Text Engine:
 * - Online: Low-latency streaming SpeechRecognizer with partial captions.
 * - Offline: Automatically switches to EXTRA_PREFER_OFFLINE when ConnectivitySwitch reports OFFLINE.
 */
class HybridSttEngine(
    context: Context,
    private val connectivitySwitch: ConnectivitySwitch
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var forceOfflineFallback = false

    private val _state = MutableStateFlow(SttTranscriptState())
    val state: StateFlow<SttTranscriptState> = _state.asStateFlow()

    private var onFinalCallback: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null

    fun startListening(
        preferredLocale: String = "en-IN",
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        onFinalCallback = onFinalResult
        onErrorCallback = onError

        mainHandler.post {
            stopListeningInternal()
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                val msg = "Speech recognition service unavailable on this device."
                _state.value = _state.value.copy(isListening = false, lastError = msg)
                onError(msg)
                return@post
            }

            val preferOffline = !connectivitySwitch.isOnlineNow || forceOfflineFallback
            val modeLabel = if (preferOffline) "Offline Bilingual STT" else "Online Bilingual STT ($preferredLocale)"

            val rec = SpeechRecognizer.createSpeechRecognizer(appContext)
            rec.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = SttTranscriptState(
                        isListening = true,
                        partialText = "",
                        finalText = "",
                        activeModeLabel = modeLabel
                    )
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    _state.value = _state.value.copy(rmsDb = rmsdB.coerceIn(0f, 12f) / 12f)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false)
                }

                override fun onError(error: Int) {
                    if (error == 11 || error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                    forceOfflineFallback = true
                }
                val errorMsg = mapError(error)
                    _state.value = _state.value.copy(isListening = false, lastError = errorMsg)
                    onErrorCallback?.invoke(errorMsg)
                }

                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    _state.value = _state.value.copy(
                        isListening = false,
                        partialText = text,
                        finalText = text,
                        lastError = null
                    )
                    if (text.isNotEmpty()) {
                        onFinalCallback?.invoke(text)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _state.value = _state.value.copy(partialText = partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, preferredLocale)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
            }

            recognizer = rec
            runCatching { rec.startListening(intent) }.onFailure { err ->
                _state.value = _state.value.copy(isListening = false, lastError = err.message)
                onError(err.message ?: "Failed to start STT")
            }
        }
    }

    fun stopListening() {
        mainHandler.post { stopListeningInternal() }
    }

    private fun stopListeningInternal() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
        _state.value = _state.value.copy(isListening = false)
    }

    private fun mapError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_CLIENT -> "Speech client cancelled"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network unavailable — switching offline"
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that, Sir"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        11 -> "Offline voice ready — tap or speak again"
        else -> "STT error ($code)"
    }
}