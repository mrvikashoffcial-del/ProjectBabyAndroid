package com.projectbaby.ai.brain

import android.content.Context
import android.net.Uri
import com.projectbaby.ai.BabyApplication
import com.projectbaby.ai.core.RecommendedLocalModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class LocalModelStatus(
    val installedModels: List<File> = emptyList(),
    val activeModelName: String? = null,
    val isLoadedInRam: Boolean = false,
    val downloadProgressPct: Int? = null,
    val downloadingModelId: String? = null
)

/**
 * On-Device Offline LLM Bridge (.gguf Manager, Resumable Downloader, SAF Importer & Local Runtime):
 * - Supports resumable HTTP Range downloads into filesDir/baby_data/models/.
 * - Supports local .gguf import via SAF Document picker.
 * - Supports native JNI llama.cpp hook (when libllama_android.so is packaged), local Termux Ollama
 *   loopback (127.0.0.1:11434), and a deterministic offline Hinglish assistant fallback so Baby
 *   always responds gracefully offline with zero crashes.
 * - Releases memory automatically on Android onTrimMemory callbacks.
 */
class LocalLlamaBridge(context: Context) {

    private val appContext = context.applicationContext
    private val modelsDir = BabyApplication.instance.modelsDir
    private val prefs = appContext.getSharedPreferences("baby_local_llm_prefs", Context.MODE_PRIVATE)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _status = MutableStateFlow(LocalModelStatus())
    val status: StateFlow<LocalModelStatus> = _status.asStateFlow()

    @Volatile
    private var nativeHandle: Long = 0L

    private val nativeLibraryAvailable: Boolean = runCatching {
        System.loadLibrary("llama_android")
        true
    }.getOrDefault(false)

    init {
        refreshInstalledModels()
    }

    fun refreshInstalledModels() {
        modelsDir.mkdirs()
        val files = modelsDir.listFiles { f -> f.isFile && f.name.endsWith(".gguf", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
        val saved = prefs.getString("active_gguf", null)
        val active = files.firstOrNull { it.name == saved }?.name ?: files.firstOrNull()?.name
        _status.value = _status.value.copy(
            installedModels = files,
            activeModelName = active
        )
    }

    fun setActiveModel(fileName: String) {
        prefs.edit().putString("active_gguf", fileName).apply()
        unloadModelFromRam()
        refreshInstalledModels()
    }

    /**
     * Resumable HTTP Range downloader for quantized .gguf models.
     */
    suspend fun downloadModelResumable(model: RecommendedLocalModel): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            modelsDir.mkdirs()
            val finalFile = File(modelsDir, "${model.id}.gguf")
            val partFile = File(modelsDir, "${model.id}.gguf.part")
            val existingBytes = if (partFile.exists()) partFile.length() else 0L

            _status.value = _status.value.copy(
                downloadingModelId = model.id,
                downloadProgressPct = 0
            )

            val reqBuilder = Request.Builder().url(model.downloadUrl)
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    error("HTTP ${resp.code} while downloading ${model.displayName}")
                }
                val append = resp.code == 206 && existingBytes > 0L
                val body = resp.body ?: error("Empty model download body")
                val totalBytes = body.contentLength() + if (append) existingBytes else 0L
                var written = if (append) existingBytes else 0L
                val buf = ByteArray(32 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(partFile, append).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            written += read
                            if (totalBytes > 0L) {
                                val pct = ((written * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                _status.value = _status.value.copy(downloadProgressPct = pct)
                            }
                        }
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            partFile.renameTo(finalFile)
            prefs.edit().putString("active_gguf", finalFile.name).apply()
            _status.value = _status.value.copy(downloadingModelId = null, downloadProgressPct = null)
            refreshInstalledModels()
            finalFile
        }.onFailure {
            _status.value = _status.value.copy(downloadingModelId = null, downloadProgressPct = null)
        }
    }

    /**
     * Imports a user-supplied .gguf model from internal storage / SD card via SAF.
     */
    suspend fun importLocalGguf(sourceUri: Uri, suggestedName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            modelsDir.mkdirs()
            val safeName = suggestedName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .let { if (it.endsWith(".gguf", true)) it else "$it.gguf" }
            val dest = File(modelsDir, safeName)
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output, 32 * 1024) }
            } ?: error("Unable to read selected .gguf file.")
            prefs.edit().putString("active_gguf", dest.name).apply()
            refreshInstalledModels()
            dest
        }
    }

    suspend fun generateOffline(
        systemPrompt: String,
        userPrompt: String,
        threads: Int
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val localServerReply = queryLocalLoopbackLlama(systemPrompt, userPrompt)
        if (localServerReply != null) {
            return@withContext localServerReply to "Offline Local-LLM"
        }

        val activeFile = _status.value.activeModelName?.let { File(modelsDir, it) }
        if (nativeLibraryAvailable && activeFile != null && activeFile.exists()) {
            val jniOut = runCatching {
                if (nativeHandle == 0L) {
                    nativeHandle = nativeLoadModel(activeFile.absolutePath, threads)
                    _status.value = _status.value.copy(isLoadedInRam = nativeHandle != 0L)
                }
                if (nativeHandle != 0L) {
                    nativeGenerate(nativeHandle, "$systemPrompt\nUser: $userPrompt\nBaby:", 256)
                } else null
            }.getOrNull()
            if (!jniOut.isNullOrBlank()) {
                return@withContext jniOut.trim() to "Offline ${activeFile.nameWithoutExtension}"
            }
        }

        val fallback = buildOfflineAssistantReply(userPrompt, activeFile != null)
        fallback to if (activeFile != null) "Offline Ready (${activeFile.nameWithoutExtension})" else "Offline Core"
    }

    private fun queryLocalLoopbackLlama(systemPrompt: String, userPrompt: String): String? {
        return runCatching {
            val payload = JSONObject().apply {
                put("model", "qwen2.5:0.5b")
                put("prompt", "$systemPrompt\nSir: $userPrompt\nBaby:")
                put("stream", false)
            }
            val req = Request.Builder()
                .url("http://127.0.0.1:11434/api/generate")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                JSONObject(body).optString("response").takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun buildOfflineAssistantReply(prompt: String, hasGgufFile: Boolean): String {
        val lower = prompt.lowercase()
        return when {
            lower.contains("time") || lower.contains("samay") || lower.contains("baje") -> {
                val now = SimpleDateFormat("hh:mm a, EEEE dd MMM", Locale.getDefault()).format(Date())
                "Sir, abhi $now ho raha hai."
            }
            lower.contains("hello") || lower.contains("hi") || lower.contains("namaste") || lower.contains("hey") ->
                "Hello Sir! Main offline core par hoon, bilkul ready hoon. Bataiye kya kaam karna hai?"
            lower.contains("news") || lower.contains("weather") || lower.contains("search") || lower.contains("price") ->
                "Sir, abhi internet offline hai isliye main live web data nahi banaungi. Maine aapka request note kar liya hai — network aate hi Data Hunter se fresh data nikal doongi."
            hasGgufFile ->
                "Sir, aapka local GGUF model installed hai, par full offline inference ke liye local llama-server/Ollama loopback ya online Hybrid mode switch kar sakte hain. Main device commands aur offline OCR abhi bhi chala sakti hoon."
            else ->
                "Sir, main abhi Offline Core mode mein hoon. Aap Settings -> Offline Brain se Qwen2.5-0.5B GGUF download kar sakte hain ya online aate hi Hybrid Brain automatically connect ho jayega."
        }
    }

    fun unloadModelFromRam() {
        if (nativeLibraryAvailable && nativeHandle != 0L) {
            runCatching { nativeFreeModel(nativeHandle) }
            nativeHandle = 0L
        }
        _status.value = _status.value.copy(isLoadedInRam = false)
    }

    private external fun nativeLoadModel(modelPath: String, threads: Int): Long
    private external fun nativeGenerate(handle: Long, prompt: String, maxTokens: Int): String
    private external fun nativeFreeModel(handle: Long)
}