package com.projectbaby.ai.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class VoiceprintVerificationResult(
    val verified: Boolean,
    val similarity: Float,
    val threshold: Float,
    val usedNeuralOnnx: Boolean
)

/**
 * Biometric Voiceprint Lock (Sir's Voice Only):
 * - Enrolls 4–5 samples of Sir's wake phrase and stores an AES-256-GCM encrypted embedding
 *   vector in filesDir/baby_data/voiceprint.bin via ZeroTrustVault.
 * - Uses WeSpeaker / ECAPA-TDNN ONNX model if downloaded in voicesDir/wespeaker_ecapa.onnx,
 *   with an automatic 64-dim Spectral + MFCC + Pitch-Formant Speaker Embedding fallback so
 *   voiceprint locking works out-of-the-box with zero external dependencies.
 */
class VoiceprintVerifier(
    context: Context,
    private val vault: ZeroTrustVault
) {
    companion object {
        private const val PREFS_NAME = "baby_voiceprint_prefs"
        private const val KEY_LOCK_ENABLED = "voiceprint_lock_enabled"
        private const val KEY_THRESHOLD = "voiceprint_threshold"
        private const val DEFAULT_THRESHOLD = 0.72f
        private const val EMBEDDING_DIM = 64
        private const val ONNX_MODEL_NAME = "wespeaker_ecapa.onnx"
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val voiceprintFile = File(File(appContext.filesDir, "baby_data"), "voiceprint.bin")
    private val onnxModelFile = File(File(appContext.filesDir, "baby_data/voices"), ONNX_MODEL_NAME)

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var cachedEmbedding: FloatArray? = null

    private val _isEnrolled = MutableStateFlow(false)
    val isEnrolled: StateFlow<Boolean> = _isEnrolled.asStateFlow()

    private val _lockEnabled = MutableStateFlow(prefs.getBoolean(KEY_LOCK_ENABLED, true))
    val lockEnabled: StateFlow<Boolean> = _lockEnabled.asStateFlow()

    private val _threshold = MutableStateFlow(prefs.getFloat(KEY_THRESHOLD, DEFAULT_THRESHOLD))
    val threshold: StateFlow<Float> = _threshold.asStateFlow()

    private val _lastSimilarity = MutableStateFlow(0f)
    val lastSimilarity: StateFlow<Float> = _lastSimilarity.asStateFlow()

    init {
        cachedEmbedding = loadEncryptedEmbedding()
        _isEnrolled.value = cachedEmbedding != null
    }

    fun setLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_ENABLED, enabled).apply()
        _lockEnabled.value = enabled
    }

    fun setThreshold(value: Float) {
        val clamped = value.coerceIn(0.55f, 0.92f)
        prefs.edit().putFloat(KEY_THRESHOLD, clamped).apply()
        _threshold.value = clamped
    }

    fun clearEnrollment() {
        if (voiceprintFile.exists()) voiceprintFile.delete()
        cachedEmbedding = null
        _isEnrolled.value = false
    }

    /**
     * Enrolls Sir's voice from 4–5 PCM16 wake-phrase recordings, computes normalized centroid,
     * and encrypts the resulting vector to voiceprint.bin.
     */
    suspend fun enrollSamples(samples: List<ShortArray>): Boolean = withContext(Dispatchers.Default) {
        if (samples.isEmpty()) return@withContext false
        val embeddings = samples.mapNotNull { pcm ->
            val active = trimSilence(pcm)
            if (active.size < 2400) null else extractEmbedding(active).first
        }
        if (embeddings.isEmpty()) return@withContext false

        val dim = embeddings.first().size
        val centroid = FloatArray(dim)
        for (vec in embeddings) {
            if (vec.size != dim) continue
            for (i in 0 until dim) {
                centroid[i] += vec[i]
            }
        }
        val normalized = l2Normalize(centroid)
        saveEncryptedEmbedding(normalized)
        cachedEmbedding = normalized
        _isEnrolled.value = true
        true
    }

    /**
     * Verifies a candidate wake-word audio segment against Sir's stored voiceprint.
     */
    suspend fun verify(pcm: ShortArray): VoiceprintVerificationResult = withContext(Dispatchers.Default) {
        val enrolled = cachedEmbedding
        val currentThreshold = _threshold.value

        if (!_lockEnabled.value || enrolled == null) {
            return@withContext VoiceprintVerificationResult(
                verified = true,
                similarity = 1.0f,
                threshold = currentThreshold,
                usedNeuralOnnx = false
            )
        }

        val active = trimSilence(pcm)
        if (active.size < 1600) {
            return@withContext VoiceprintVerificationResult(false, 0f, currentThreshold, false)
        }

        val (candidate, usedOnnx) = extractEmbedding(active)
        if (candidate.size != enrolled.size) {
            // Dimension mismatch (e.g., user just added ONNX model after DSP enrollment) -> safe re-eval with DSP
            val fallbackCandidate = extractAcousticSpeakerVector(active)
            val sim = if (fallbackCandidate.size == enrolled.size) {
                cosineSimilarity(enrolled, fallbackCandidate)
            } else 0f
            _lastSimilarity.value = sim
            return@withContext VoiceprintVerificationResult(sim >= currentThreshold, sim, currentThreshold, false)
        }

        val similarity = cosineSimilarity(enrolled, candidate)
        _lastSimilarity.value = similarity
        VoiceprintVerificationResult(
            verified = similarity >= currentThreshold,
            similarity = similarity,
            threshold = currentThreshold,
            usedNeuralOnnx = usedOnnx
        )
    }

    private fun extractEmbedding(pcm: ShortArray): Pair<FloatArray, Boolean> {
        if (onnxModelFile.exists() && onnxModelFile.length() > 100_000L) {
            val onnxVec = runCatching { runOnnxSpeakerModel(pcm) }.getOrNull()
            if (onnxVec != null && onnxVec.isNotEmpty()) {
                return l2Normalize(onnxVec) to true
            }
        }
        return extractAcousticSpeakerVector(pcm) to false
    }

    private fun runOnnxSpeakerModel(pcm: ShortArray): FloatArray? {
        val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
        val session = ortSession ?: env.createSession(
            onnxModelFile.absolutePath,
            OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        ).also { ortSession = it }

        val floats = FloatArray(pcm.size) { pcm[it] / 32768f }
        val inputName = session.inputNames.firstOrNull() ?: return null
        val shape = longArrayOf(1L, floats.size.toLong())
        OnnxTensor.createTensor(env, FloatBuffer.wrap(floats), shape).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { result ->
                val raw = result[0].value
                return when (raw) {
                    is Array<*> -> (raw.firstOrNull() as? FloatArray)
                    is FloatArray -> raw
                    else -> null
                }
            }
        }
    }

    /**
     * Pure-Kotlin 64-dim Biometric Speaker Embedding (24 Mel-band log energies + 24 first-order
     * deltas + 8 pitch/zero-crossing formant stats + 8 spectral tilt & variance descriptors).
     */
    private fun extractAcousticSpeakerVector(pcm: ShortArray): FloatArray {
        val frameSize = 400 // 25ms @ 16kHz
        val hop = 160 // 10ms
        val numFrames = max(1, (pcm.size - frameSize) / hop)
        val melBands = 24
        val melCentersHz = FloatArray(melBands) { idx ->
            val melLow = 2595.0 * kotlin.math.log10(1.0 + 80.0 / 700.0)
            val melHigh = 2595.0 * kotlin.math.log10(1.0 + 7200.0 / 700.0)
            val mel = melLow + (melHigh - melLow) * (idx.toDouble() / (melBands - 1))
            (700.0 * (Math.pow(10.0, mel / 2595.0) - 1.0)).toFloat()
        }

        val frameMel = Array(numFrames) { FloatArray(melBands) }
        val meanMel = FloatArray(melBands)
        val meanDelta = FloatArray(melBands)
        var totalZcr = 0.0
        var totalPitchLag = 0.0
        var voicedFrames = 0

        for (f in 0 until numFrames) {
            val offset = f * hop
            var zcr = 0
            for (i in 1 until frameSize) {
                val a = pcm[offset + i - 1].toInt()
                val b = pcm[offset + i].toInt()
                if ((a >= 0 && b < 0) || (a < 0 && b >= 0)) zcr++
            }
            totalZcr += zcr.toDouble() / frameSize

            // Estimate fundamental vocal pitch lag via autocorrelation (70 Hz - 380 Hz)
            var bestCorr = 0.0
            var bestLag = 80
            for (lag in 42..220 step 2) {
                var corr = 0.0
                for (i in 0 until frameSize - lag step 2) {
                    corr += (pcm[offset + i] / 32768.0) * (pcm[offset + i + lag] / 32768.0)
                }
                if (corr > bestCorr) {
                    bestCorr = corr
                    bestLag = lag
                }
            }
            if (bestCorr > 0.15) {
                totalPitchLag += bestLag
                voicedFrames++
            }

            for (b in 0 until melBands) {
                val omega = (2.0 * PI * melCentersHz[b]) / AudioDspEngine.SAMPLE_RATE
                val coeff = 2.0 * cos(omega)
                var s0: Double
                var s1 = 0.0
                var s2 = 0.0
                for (i in 0 until frameSize step 2) {
                    val window = 0.54 - 0.46 * cos(2.0 * PI * i / frameSize)
                    val sample = (pcm[offset + i] / 32768.0) * window
                    s0 = sample + coeff * s1 - s2
                    s2 = s1
                    s1 = s0
                }
                val energy = max(1e-6, s1 * s1 + s2 * s2 - coeff * s1 * s2)
                val logEnergy = ln(energy).toFloat()
                frameMel[f][b] = logEnergy
                meanMel[b] += logEnergy
            }
        }

        for (b in 0 until melBands) {
            meanMel[b] /= numFrames
        }

        val stdMel = FloatArray(melBands)
        for (f in 0 until numFrames) {
            for (b in 0 until melBands) {
                val diff = frameMel[f][b] - meanMel[b]
                stdMel[b] += diff * diff
                if (f > 0) {
                    meanDelta[b] += kotlin.math.abs(frameMel[f][b] - frameMel[f - 1][b])
                }
            }
        }
        for (b in 0 until melBands) {
            stdMel[b] = sqrt(stdMel[b] / numFrames)
            meanDelta[b] /= max(1, numFrames - 1)
        }

        val vector = FloatArray(EMBEDDING_DIM)
        for (b in 0 until 24) vector[b] = meanMel[b]
        for (b in 0 until 24) vector[24 + b] = meanDelta[b] * 2.5f
        for (i in 0 until 8) vector[48 + i] = stdMel[i * 3] * 1.5f
        val avgPitchHz = if (voicedFrames > 0) AudioDspEngine.SAMPLE_RATE.toFloat() / (totalPitchLag / voicedFrames).toFloat() else 150f
        vector[56] = avgPitchHz / 300f
        vector[57] = (totalZcr / numFrames).toFloat() * 10f
        vector[58] = (meanMel[2] - meanMel[18]) * 0.5f // Spectral tilt
        vector[59] = (meanMel[5] - meanMel[14]) * 0.5f // Formant F1-F3 ratio
        vector[60] = (meanMel[8] - meanMel[21]) * 0.5f
        vector[61] = (voicedFrames.toFloat() / numFrames) * 3f
        vector[62] = meanMel.take(8).average().toFloat() * 0.25f
        vector[63] = meanMel.takeLast(8).average().toFloat() * 0.25f

        return l2Normalize(vector)
    }

    private fun trimSilence(pcm: ShortArray): ShortArray {
        val threshold = 420
        var start = 0
        while (start < pcm.size && kotlin.math.abs(pcm[start].toInt()) < threshold) start++
        var end = pcm.size - 1
        while (end > start && kotlin.math.abs(pcm[end].toInt()) < threshold) end--
        val padStart = max(0, start - 600)
        val padEnd = min(pcm.size, end + 600)
        return if (padEnd > padStart) pcm.copyOfRange(padStart, padEnd) else pcm
    }

    private fun l2Normalize(vec: FloatArray): FloatArray {
        var norm = 0.0
        for (v in vec) norm += v * v
        val denom = sqrt(norm).toFloat().coerceAtLeast(1e-6f)
        return FloatArray(vec.size) { vec[it] / denom }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        val n = min(a.size, b.size)
        for (i in 0 until n) dot += a[i] * b[i]
        return dot.coerceIn(-1f, 1f)
    }

    private fun saveEncryptedEmbedding(vec: FloatArray) {
        val buf = ByteBuffer.allocate(vec.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        vec.forEach { buf.putFloat(it) }
        vault.writeEncryptedFile(voiceprintFile, buf.array())
    }

    private fun loadEncryptedEmbedding(): FloatArray? {
        val bytes = vault.readEncryptedFile(voiceprintFile) ?: return null
        if (bytes.size % 4 != 0 || bytes.isEmpty()) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(bytes.size / 4) { buf.float }
    }

    fun close() {
        runCatching { ortSession?.close() }
        ortSession = null
    }
}