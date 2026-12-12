package com.projectbaby.ai.voice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class VoicePipelineState(val hudLabel: String) {
    IDLE("ALWAYS READY"),
    LISTENING("LISTENING TO SIR..."),
    THINKING("PROCESSING NEURAL CORE..."),
    SPEAKING("SPEAKING · TAP TO BARGE-IN"),
    MUTED("VOICE MUTED")
}

/**
 * Full-Duplex Voice Interaction Coordinator with Instant Barge-In:
 * - Coordinates WakeWordForegroundService triggers, HybridSttEngine, and FemaleNeuralTtsEngine.
 * - Any barge-in (wake word, Mic Orb tap, Stop button, or typing) immediately silences TTS.
 */
class VoicePipelineCoordinator(
    val ttsEngine: FemaleNeuralTtsEngine,
    val sttEngine: HybridSttEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _pipelineState = MutableStateFlow(VoicePipelineState.IDLE)
    val pipelineState: StateFlow<VoicePipelineState> = _pipelineState.asStateFlow()

    private val _liveCaption = MutableStateFlow("Hi Sir, how can I help you today?")
    val liveCaption: StateFlow<String> = _liveCaption.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private var speakJob: Job? = null
    private var continuousLiveSession = false
    private var onUserUtterance: (suspend (String) -> Unit)? = null

    init {
        scope.launch {
            WakeWordForegroundService.wakeEvents.collectLatest { event ->
                if (event.voiceprintVerified && !_isMuted.value) {
                    bargeInAndListen()
                }
            }
        }

        scope.launch {
            sttEngine.state.collectLatest { stt ->
                if (stt.isListening && stt.partialText.isNotBlank()) {
                    _liveCaption.value = stt.partialText
                }
            }
        }
    }

    fun bindUtteranceHandler(handler: suspend (String) -> Unit) {
        onUserUtterance = handler
    }

    fun toggleMute(): Boolean {
        val next = !_isMuted.value
        _isMuted.value = next
        if (next) {
            stopAll()
            _pipelineState.value = VoicePipelineState.MUTED
        } else {
            _pipelineState.value = VoicePipelineState.IDLE
        }
        return next
    }

    fun bargeInAndListen() {
        if (_isMuted.value) return
        continuousLiveSession = true
        speakJob?.cancel()
        ttsEngine.stopSpeaking()
        _pipelineState.value = VoicePipelineState.LISTENING
        _liveCaption.value = "Sun rahi hoon Sir..."

        sttEngine.startListening(
            preferredLocale = "en-IN",
            onFinalResult = { text ->
                _liveCaption.value = text
                _pipelineState.value = VoicePipelineState.THINKING
                scope.launch {
                    val lower = text.trim().lowercase()
                    if (lower == "stop" || lower == "ruko" || lower == "रुको" || lower == "चुप" || lower == "bye") {
                        continuousLiveSession = false
                        _liveCaption.value = "Standing by, Sir."
                        _pipelineState.value = VoicePipelineState.IDLE
                    } else {
                        onUserUtterance?.invoke(text)
                    }
                }
            },
            onError = { msg ->
                if (_pipelineState.value == VoicePipelineState.LISTENING) {
                    _liveCaption.value = msg
                    _pipelineState.value = VoicePipelineState.IDLE
                }
            }
        )
    }

    fun speakResponse(text: String) {
        _liveCaption.value = text
        if (_isMuted.value) {
            _pipelineState.value = VoicePipelineState.MUTED
            return
        }
        speakJob?.cancel()
        speakJob = scope.launch {
            sttEngine.stopListening()
            _pipelineState.value = VoicePipelineState.SPEAKING
            ttsEngine.speak(text)
            if (_pipelineState.value == VoicePipelineState.SPEAKING) {
                if (continuousLiveSession && !_isMuted.value) {
                    delay(400L)
                    bargeInAndListen()
                } else {
                    _pipelineState.value = VoicePipelineState.IDLE
                }
            }
        }
    }

    fun onUserStartedTyping() {
        if (_pipelineState.value == VoicePipelineState.SPEAKING) {
            speakJob?.cancel()
            ttsEngine.stopSpeaking()
            _pipelineState.value = VoicePipelineState.IDLE
        }
    }

    fun setThinking(statusText: String = "Soch rahi hoon Sir...") {
        _pipelineState.value = VoicePipelineState.THINKING
        _liveCaption.value = statusText
    }

    fun stopAll() {
        speakJob?.cancel()
        ttsEngine.stopSpeaking()
        continuousLiveSession = false
        sttEngine.stopListening()
        _pipelineState.value = if (_isMuted.value) VoicePipelineState.MUTED else VoicePipelineState.IDLE
    }
}