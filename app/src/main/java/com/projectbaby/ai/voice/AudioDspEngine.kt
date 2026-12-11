package com.projectbaby.ai.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Phone-Call Grade Full-Duplex Audio Capture & DSP Engine:
 * - Captures 16 kHz Mono PCM16 via VOICE_COMMUNICATION source.
 * - Attaches Hardware AcousticEchoCanceler (AEC) & NoiseSuppressor directly to AudioRecord session.
 * - Maintains a 2.5-second circular PCM ring buffer for instant Voiceprint Biometric verification.
 * - Emits normalized amplitude & 16-band energy spectrum for the reactive Cyber-HUD waveform.
 */
class AudioDspEngine(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAME_SAMPLES = 512 // 32 ms frame
        const val RING_BUFFER_SAMPLES = SAMPLE_RATE * 2 + (SAMPLE_RATE / 2) // 2.5 seconds
    }

    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    private val ringBuffer = ShortArray(RING_BUFFER_SAMPLES)
    private var ringWriteCursor = 0
    private val ringLock = Any()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _spectrumBars = MutableStateFlow(FloatArray(16) { 0.05f }.toList())
    val spectrumBars: StateFlow<List<Float>> = _spectrumBars.asStateFlow()

    private val _isHardwareAecActive = MutableStateFlow(false)
    val isHardwareAecActive: StateFlow<Boolean> = _isHardwareAecActive.asStateFlow()

    private var lastVisualEmitMs = 0L

    fun startCapture(): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        stopCapture()

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_SAMPLES * 4)

        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrNull() ?: return false

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }

        val sessionId = record.audioSessionId
        if (AcousticEchoCanceler.isAvailable()) {
            aec = runCatching {
                AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching {
                NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        _isHardwareAecActive.value = aec?.enabled == true

        audioRecord = record
        record.startRecording()
        return true
    }

    /**
     * Reads one 32ms PCM16 frame, updates the ring buffer, and returns RMS energy in [0..1].
     */
    fun readFrame(buffer: ShortArray, targetVisualFps: Int = 24): Pair<Int, Float> {
        val rec = audioRecord ?: return 0 to 0f
        val read = rec.read(buffer, 0, buffer.size)
        if (read <= 0) return read to 0f

        synchronized(ringLock) {
            for (i in 0 until read) {
                ringBuffer[ringWriteCursor] = buffer[i]
                ringWriteCursor = (ringWriteCursor + 1) % RING_BUFFER_SAMPLES
            }
        }

        var sumSquares = 0.0
        for (i in 0 until read) {
            val norm = buffer[i] / 32768.0
            sumSquares += norm * norm
        }
        val rms = sqrt(sumSquares / read).toFloat().coerceIn(0f, 1f)
        val boostedAmp = (rms * 4.2f).coerceIn(0f, 1f)

        val minVisualInterval = (1000L / targetVisualFps.coerceIn(8, 60))
        val now = System.currentTimeMillis()
        if (now - lastVisualEmitMs >= minVisualInterval) {
            lastVisualEmitMs = now
            _amplitude.value = boostedAmp
            _spectrumBars.value = compute16BandSpectrum(buffer, read)
        }

        return read to rms
    }

    /**
     * Extracts the last [durationMs] of PCM16 audio chronologically from the circular buffer.
     */
    fun snapshotRecentPcm(durationMs: Int = 1800): ShortArray {
        val sampleCount = ((SAMPLE_RATE * durationMs) / 1000).coerceIn(FRAME_SAMPLES, RING_BUFFER_SAMPLES)
        val out = ShortArray(sampleCount)
        synchronized(ringLock) {
            var readIdx = (ringWriteCursor - sampleCount + RING_BUFFER_SAMPLES) % RING_BUFFER_SAMPLES
            for (i in 0 until sampleCount) {
                out[i] = ringBuffer[readIdx]
                readIdx = (readIdx + 1) % RING_BUFFER_SAMPLES
            }
        }
        return out
    }

    fun resetVisuals() {
        _amplitude.value = 0f
        _spectrumBars.value = List(16) { 0.06f }
    }

    fun stopCapture() {
        runCatching { aec?.release() }
        runCatching { noiseSuppressor?.release() }
        aec = null
        noiseSuppressor = null
        _isHardwareAecActive.value = false

        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        resetVisuals()
    }

    /**
     * Lightweight Goertzel-based 16-band voice spectrum analyzer (120 Hz - 4200 Hz).
     */
    private fun compute16BandSpectrum(pcm: ShortArray, length: Int): List<Float> {
        val n = min(length, 256)
        if (n < 64) return List(16) { 0.05f }
        val bands = FloatArray(16)
        val centerFreqs = floatArrayOf(
            140f, 220f, 320f, 440f, 580f, 750f, 950f, 1180f,
            1450f, 1760f, 2100f, 2480f, 2900f, 3350f, 3850f, 4400f
        )
        for (b in 0 until 16) {
            val omega = (2.0 * Math.PI * centerFreqs[b]) / SAMPLE_RATE
            val coeff = 2.0 * cos(omega)
            var s0: Double
            var s1 = 0.0
            var s2 = 0.0
            for (i in 0 until n) {
                val sample = pcm[i] / 32768.0
                s0 = sample + coeff * s1 - s2
                s2 = s1
                s1 = s0
            }
            val power = max(0.0, s1 * s1 + s2 * s2 - coeff * s1 * s2)
            val magnitude = sqrt(power) / (n / 4.0)
            bands[b] = (ln(1.0 + magnitude * 18.0) / 3.2).toFloat().coerceIn(0.06f, 1f)
        }
        return bands.toList()
    }
}