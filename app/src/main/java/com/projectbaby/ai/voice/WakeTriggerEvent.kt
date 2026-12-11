package com.projectbaby.ai.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.projectbaby.ai.BabyApplication
import com.projectbaby.ai.R
import com.projectbaby.ai.core.DeviceAutoOptimizer
import com.projectbaby.ai.core.PowerModeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.FloatBuffer

data class WakeTriggerEvent(
    val phrase: String,
    val voiceprintVerified: Boolean,
    val similarityScore: Float,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Non-Root Low-Power 2-Stage Wake Word + Biometric Voiceprint Foreground Service:
 * - Stage 1: On-device OpenWakeWord/KWS ONNX (or low-power adaptive VAD + syllable burst detector).
 * - Stage 2: VoiceprintVerifier cosine similarity lock (silently ignores non-Sir voices).
 * - Auto-pauses cleanly during active phone calls or critical battery (< 8% unplugged).
 */
class WakeWordForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "baby_wakeword_channel"
        private const val NOTIF_ID = 4001
        private const val ACTION_STOP = "com.projectbaby.ai.action.STOP_WAKEWORD"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _wakePhrase = MutableStateFlow("Hey Baby")
        val wakePhrase: StateFlow<String> = _wakePhrase.asStateFlow()

        private val _wakeEvents = MutableSharedFlow<WakeTriggerEvent>(extraBufferCapacity = 4)
        val wakeEvents: SharedFlow<WakeTriggerEvent> = _wakeEvents.asSharedFlow()

        private val _rejectedVoiceCount = MutableStateFlow(0)
        val rejectedVoiceCount: StateFlow<Int> = _rejectedVoiceCount.asStateFlow()

        private val _liveAmplitude = MutableStateFlow(0f)
        val liveAmplitude: StateFlow<Float> = _liveAmplitude.asStateFlow()

        private val _liveSpectrum = MutableStateFlow(List(16) { 0.06f })
        val liveSpectrum: StateFlow<List<Float>> = _liveSpectrum.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, WakeWordForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun updateWakePhrase(context: Context, phrase: String) {
            val clean = phrase.trim().ifEmpty { "Hey Baby" }
            context.getSharedPreferences("baby_voice_settings", Context.MODE_PRIVATE)
                .edit().putString("wake_phrase", clean).apply()
            _wakePhrase.value = clean
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var listenJob: Job? = null
    private lateinit var dspEngine: AudioDspEngine
    private lateinit var verifier: VoiceprintVerifier
    private lateinit var powerModeManager: PowerModeManager

    private var kwsOrtEnv: OrtEnvironment? = null
    private var kwsOrtSession: OrtSession? = null

    override fun onCreate() {
        super.onCreate()
        val app = BabyApplication.instance
        dspEngine = AudioDspEngine(this)
        verifier = VoiceprintVerifier(this, app.vault)
        powerModeManager = PowerModeManager(this, app.deviceAutoOptimizer)

        val savedPhrase = getSharedPreferences("baby_voice_settings", Context.MODE_PRIVATE)
            .getString("wake_phrase", "Hey Baby") ?: "Hey Baby"
        _wakePhrase.value = savedPhrase

        loadOptionalKwsOnnxModel()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildForegroundNotification("Listening for \"${_wakePhrase.value}\" (Voiceprint Protected)")
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        )

        if (!_isRunning.value) {
            _isRunning.value = true
            startWakeWordLoop()
        }
        return START_STICKY
    }

    private fun startWakeWordLoop() {
        listenJob?.cancel()
        listenJob = serviceScope.launch {
            val frame = ShortArray(AudioDspEngine.FRAME_SAMPLES)
            var speechFrames = 0
            var silenceFrames = 0
            var cooldownUntilMs = 0L

            while (isActive) {
                // Auto-pause during active phone calls or critical unplugged battery (< 8%)
                if (isPhoneCallActive() || isCriticalBattery()) {
                    dspEngine.stopCapture()
                    delay(1500L)
                    continue
                }

                if (!dspEngine.startCapture()) {
                    delay(2000L)
                    continue
                }

                while (isActive && !isPhoneCallActive() && !isCriticalBattery()) {
                    val powerConfig = powerModeManager.currentConfig.value
                    val (read, rms) = dspEngine.readFrame(frame, powerConfig.activeWaveFps)
                    if (read <= 0) {
                        delay(50L)
                        continue
                    }

                    _liveAmplitude.value = dspEngine.amplitude.value
                    _liveSpectrum.value = dspEngine.spectrumBars.value

                    val now = System.currentTimeMillis()
                    if (now < cooldownUntilMs) {
                        if (powerConfig.wakeWordDutySleepMs > 0L) delay(powerConfig.wakeWordDutySleepMs)
                        continue
                    }

                    // Stage 1: Energy + Optional ONNX KWS Trigger Detection
                    val isSpeechEnergy = rms > 0.032f
                    if (isSpeechEnergy) {
                        speechFrames++
                        silenceFrames = 0
                    } else if (speechFrames > 0) {
                        silenceFrames++
                    }

                    // Typical wake phrase ("Hey Baby") lasts 0.45s - 1.5s (~14 to 48 frames)
                    val phraseCompleted = speechFrames in 12..52 && silenceFrames >= 6
                    if (phraseCompleted) {
                        val candidatePcm = dspEngine.snapshotRecentPcm(1500)
                        speechFrames = 0
                        silenceFrames = 0

                        val kwsScore = evaluateStage1Kws(candidatePcm)
                        if (kwsScore >= 0.55f) {
                            // Stage 2: Biometric Voiceprint Lock
                            val verification = verifier.verify(candidatePcm)
                            if (verification.verified) {
                                cooldownUntilMs = now + 2600L
                                _wakeEvents.tryEmit(
                                    WakeTriggerEvent(
                                        phrase = _wakePhrase.value,
                                        voiceprintVerified = true,
                                        similarityScore = verification.similarity
                                    )
                                )
                            } else {
                                // Silently ignore non-Sir voices
                                _rejectedVoiceCount.value += 1
                                cooldownUntilMs = now + 1000L
                            }
                        }
                    } else if (speechFrames > 60) {
                        // Long background conversation, not a short wake phrase
                        speechFrames = 0
                        silenceFrames = 0
                    }

                    if (powerConfig.wakeWordDutySleepMs > 0L) {
                        delay(powerConfig.wakeWordDutySleepMs)
                    }
                }
            }
        }
    }

    private fun loadOptionalKwsOnnxModel() {
        val modelFile = File(BabyApplication.instance.voicesDir, "openwakeword_baby.onnx")
        if (!modelFile.exists() || modelFile.length() < 50_000L) return
        runCatching {
            val env = OrtEnvironment.getEnvironment().also { kwsOrtEnv = it }
            kwsOrtSession = env.createSession(
                modelFile.absolutePath,
                OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) }
            )
        }
    }

    private fun evaluateStage1Kws(pcm: ShortArray): Float {
        val session = kwsOrtSession
        val env = kwsOrtEnv
        if (session != null && env != null) {
            val score = runCatching {
                val inputName = session.inputNames.firstOrNull() ?: return@runCatching null
                val floats = FloatArray(pcm.size) { pcm[it] / 32768f }
                OnnxTensor.createTensor(env, FloatBuffer.wrap(floats), longArrayOf(1L, floats.size.toLong())).use { t ->
                    session.run(mapOf(inputName to t)).use { res ->
                        when (val out = res[0].value) {
                            is Array<*> -> (out.firstOrNull() as? FloatArray)?.maxOrNull()
                            is FloatArray -> out.maxOrNull()
                            else -> null
                        }
                    }
                }
            }.getOrNull()
            if (score != null) return score
        }

        // Built-in Stage 1 syllable-envelope heuristic (detects clean 2–3 syllable vocal burst like "Hey Ba-by")
        var peakCount = 0
        var prevAbove = false
        val step = 640 // 40ms window
        var i = 0
        while (i + step < pcm.size) {
            var acc = 0.0
            for (j in i until i + step) {
                val v = pcm[j] / 32768.0
                acc += v * v
            }
            val windowRms = kotlin.math.sqrt(acc / step)
            val above = windowRms > 0.035
            if (above && !prevAbove) peakCount++
            prevAbove = above
            i += step
        }
        return if (peakCount in 1..4) 0.72f else 0.25f
    }

    private fun isPhoneCallActive(): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_RINGTONE
    }

    private fun isCriticalBattery(): Boolean {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 100)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (scale > 0) (level * 100) / scale else 100
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return !charging && pct < 8
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Baby Wake-Word & Voiceprint Guard",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps offline wake-word detection active with zero cloud streaming."
            setShowBadge(false)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(content: String): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_baby_shield)
            .setContentTitle("Baby AI · Wake Word Active")
            .setContentText(content)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Pause", stopIntent)
            .build()
    }

    override fun onDestroy() {
        _isRunning.value = false
        listenJob?.cancel()
        dspEngine.stopCapture()
        verifier.close()
        runCatching { kwsOrtSession?.close() }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}