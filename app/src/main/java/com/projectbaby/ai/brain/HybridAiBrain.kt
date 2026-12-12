package com.projectbaby.ai.brain

import android.content.Context
import com.projectbaby.ai.core.ConnectivitySwitch
import com.projectbaby.ai.core.NativeSystemRouter
import com.projectbaby.ai.core.PowerModeManager
import com.projectbaby.ai.core.SelfHealWatchdog
import com.projectbaby.ai.core.WatchdogSeverity
import com.projectbaby.ai.memory.ChatMessageEntity
import com.projectbaby.ai.security.SecurityHardening
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class BrainRoutingMode(val label: String) {
    HYBRID_AUTO("Hybrid Auto"),
    OFFLINE_ONLY("Offline Only"),
    ONLINE_ONLY("Online Only"),
    PC_BRIDGE("PC Bridge")
}

enum class CloudProvider(val displayName: String, val defaultModel: String, val vaultKey: String) {
    GEMINI("Google Gemini", "gemini-2.5-flash", ZeroTrustVault.KEY_GEMINI_KEYS),
    GROQ("Groq", "llama-3.3-70b-versatile", ZeroTrustVault.KEY_GROQ_KEYS),
    OPENAI("OpenAI", "gpt-4o-mini", ZeroTrustVault.KEY_OPENAI_KEYS),
    CLAUDE("Anthropic Claude", "claude-sonnet-4-6", ZeroTrustVault.KEY_CLAUDE_KEYS),
    DEEPSEEK("DeepSeek", "deepseek-chat", ZeroTrustVault.KEY_DEEPSEEK_KEYS),
    OPENROUTER("OpenRouter", "google/gemini-2.0-flash-001", ZeroTrustVault.KEY_OPENROUTER_KEYS)
}

data class BrainReply(
    val text: String,
    val sourceLabel: String,
    val usedOffline: Boolean
)

/**
 * Hybrid AI Brain with 1-Tap Routing, Multi-Key HTTP 429 Rotation, Fail-Fast HTTP 401/403 Switch,
 * Multimodal Vision Support, Optional LAN/Tailscale PC Bridge, and Seamless Offline GGUF Fallback.
 */
class HybridAiBrain(
    private val context: Context,
    private val vault: ZeroTrustVault,
    private val connectivitySwitch: ConnectivitySwitch,
    private val powerModeManager: PowerModeManager,
    private val localLlamaBridge: LocalLlamaBridge,
    private val personalityStore: PersonalityAndProfileStore,
    private val watchdog: SelfHealWatchdog
) {
    private val prefs = context.applicationContext.getSharedPreferences("baby_brain_prefs", Context.MODE_PRIVATE)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val _routingMode = MutableStateFlow(loadRoutingMode())
    val routingMode: StateFlow<BrainRoutingMode> = _routingMode.asStateFlow()

    private val _preferredProvider = MutableStateFlow(loadProvider())
    val preferredProvider: StateFlow<CloudProvider> = _preferredProvider.asStateFlow()

    private val _activeModelStatus = MutableStateFlow("Hybrid Auto · Ready")
    val activeModelStatus: StateFlow<String> = _activeModelStatus.asStateFlow()

    private val keyRotationIndex = mutableMapOf<CloudProvider, Int>()

    private fun loadRoutingMode(): BrainRoutingMode {
        val raw = prefs.getString("brain_routing_mode", BrainRoutingMode.HYBRID_AUTO.name)
        return runCatching { BrainRoutingMode.valueOf(raw ?: "") }.getOrDefault(BrainRoutingMode.HYBRID_AUTO)
    }

    private fun loadProvider(): CloudProvider {
        val raw = prefs.getString("preferred_cloud_provider", CloudProvider.GEMINI.name)
        return runCatching { CloudProvider.valueOf(raw ?: "") }.getOrDefault(CloudProvider.GEMINI)
    }

    fun setRoutingMode(mode: BrainRoutingMode) {
        prefs.edit().putString("brain_routing_mode", mode.name).apply()
        _routingMode.value = mode
        _activeModelStatus.value = "${mode.label} · Ready"
    }

    fun setPreferredProvider(provider: CloudProvider) {
        prefs.edit().putString("preferred_cloud_provider", provider.name).apply()
        _preferredProvider.value = provider
    }

    suspend fun generateReply(
        userMessage: String,
        history: List<ChatMessageEntity> = emptyList(),
        imageBase64Jpeg: String? = null
    ): BrainReply = withContext(Dispatchers.IO) {
        val systemPrompt = personalityStore.buildSystemPrompt()
        val mode = _routingMode.value

        val nativeActionReply = NativeSystemRouter.tryExecuteOfflineCommand(context, userMessage)
        if (nativeActionReply != null) {
            _activeModelStatus.value = "Offline Native · Instant"
            return@withContext BrainReply(nativeActionReply, "Offline Native Core", usedOffline = true)
        }

        if (mode == BrainRoutingMode.PC_BRIDGE) {
            val pcReply = queryPcBridge(systemPrompt, userMessage)
            if (pcReply != null) {
                _activeModelStatus.value = "PC Bridge · Connected"
                return@withContext BrainReply(pcReply, "PC Bridge", usedOffline = false)
            }
            watchdog.recordEvent("HybridBrain", "PC Bridge unreachable — falling back offline", WatchdogSeverity.WARNING)
            return@withContext runOfflineFallback(systemPrompt, userMessage)
        }

        if (mode == BrainRoutingMode.OFFLINE_ONLY || !connectivitySwitch.isOnlineNow) {
            return@withContext runOfflineFallback(systemPrompt, userMessage)
        }

        val orderedProviders = buildList {
            add(_preferredProvider.value)
            addAll(CloudProvider.entries.filter { it != _preferredProvider.value })
        }

        for (provider in orderedProviders) {
            val keys = vault.getApiKeys(provider.vaultKey)
            if (keys.isEmpty()) continue

            val result = tryProviderWithKeyRotation(
                provider = provider,
                keys = keys,
                systemPrompt = systemPrompt,
                userMessage = userMessage,
                history = history,
                imageBase64Jpeg = imageBase64Jpeg
            )
            if (result != null) {
                val tag = "${provider.displayName} (${provider.defaultModel})"
                _activeModelStatus.value = tag
                return@withContext BrainReply(result, tag, usedOffline = false)
            }
        }

        if (mode == BrainRoutingMode.ONLINE_ONLY) {
            return@withContext BrainReply(
                text = "Sir, Online Only mode active hai par koi valid API key ya network response nahi mila. Settings -> Vault mein API key add karein ya Hybrid Auto chunein.",
                sourceLabel = "Online Unconfigured",
                usedOffline = false
            )
        }

        runOfflineFallback(systemPrompt, userMessage)
    }

    private suspend fun runOfflineFallback(systemPrompt: String, userMessage: String): BrainReply {
        val (reply, label) = localLlamaBridge.generateOffline(
            systemPrompt = systemPrompt,
            userPrompt = userMessage,
            threads = powerModeManager.getSafeThreadCount()
        )
        _activeModelStatus.value = label
        return BrainReply(reply, label, usedOffline = true)
    }

    private fun tryProviderWithKeyRotation(
        provider: CloudProvider,
        keys: List<String>,
        systemPrompt: String,
        userMessage: String,
        history: List<ChatMessageEntity>,
        imageBase64Jpeg: String?
    ): String? {
        val startIdx = (keyRotationIndex[provider] ?: 0) % keys.size
        for (attempt in keys.indices) {
            val idx = (startIdx + attempt) % keys.size
            val apiKey = keys[idx]
            val (code, reply) = callProvider(provider, apiKey, systemPrompt, userMessage, history, imageBase64Jpeg)
            if (reply != null) {
                keyRotationIndex[provider] = idx
                return reply
            }
            when (code) {
                429 -> {
                    watchdog.recordEvent("HybridBrain", "${provider.displayName} HTTP 429 — rotating API key", WatchdogSeverity.HEALED)
                    keyRotationIndex[provider] = (idx + 1) % keys.size
                }
                401, 403 -> {
                    watchdog.recordEvent("HybridBrain", "${provider.displayName} HTTP $code — skipping key", WatchdogSeverity.WARNING)
                }
                -1 -> {
                    connectivitySwitch.markCloudUnreachableTemporarily()
                    return null
                }
                else -> return null
            }
        }
        return null
    }

    private fun callProvider(
        provider: CloudProvider,
        apiKey: String,
        systemPrompt: String,
        userMessage: String,
        history: List<ChatMessageEntity>,
        imageBase64Jpeg: String?
    ): Pair<Int, String?> {
        return when (provider) {
            CloudProvider.GEMINI -> callGemini(apiKey, provider.defaultModel, systemPrompt, userMessage, history, imageBase64Jpeg)
            CloudProvider.CLAUDE -> callClaude(apiKey, provider.defaultModel, systemPrompt, userMessage, history)
            CloudProvider.OPENAI -> callOpenAiCompatible("https://api.openai.com/v1/chat/completions", apiKey, provider.defaultModel, systemPrompt, userMessage, history)
            CloudProvider.GROQ -> callOpenAiCompatible("https://api.groq.com/openai/v1/chat/completions", apiKey, provider.defaultModel, systemPrompt, userMessage, history)
            CloudProvider.DEEPSEEK -> callOpenAiCompatible("https://api.deepseek.com/chat/completions", apiKey, provider.defaultModel, systemPrompt, userMessage, history)
            CloudProvider.OPENROUTER -> callOpenAiCompatible("https://openrouter.ai/api/v1/chat/completions", apiKey, provider.defaultModel, systemPrompt, userMessage, history)
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        history: List<ChatMessageEntity>,
        imageBase64Jpeg: String?
    ): Pair<Int, String?> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val contents = JSONArray()
        history.takeLast(8).forEach { msg ->
            val role = if (msg.role == "assistant") "model" else "user"
            contents.put(JSONObject().apply {
                put("role", role)
                put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
            })
        }

        val currentParts = JSONArray().put(JSONObject().put("text", userMessage))
        if (!imageBase64Jpeg.isNullOrBlank()) {
            currentParts.put(JSONObject().apply {
                put("inlineData", JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", imageBase64Jpeg)
                })
            })
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", currentParts)
        })

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("contents", contents)
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return resp.code to null
                val body = resp.body?.string() ?: return resp.code to null
                val root = JSONObject(body)
                val text = root.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .optString("text")
                    .trim()
                resp.code to text.ifBlank { null }
            }
        }.getOrDefault(-1 to null)
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        history: List<ChatMessageEntity>
    ): Pair<Int, String?> {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.takeLast(8).forEach { msg ->
            messages.put(JSONObject().put("role", msg.role).put("content", msg.content))
        }
        messages.put(JSONObject().put("role", "user").put("content", userMessage))

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", 0.6)
        }

        val req = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return resp.code to null
                val body = resp.body?.string() ?: return resp.code to null
                val text = JSONObject(body)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .optString("content")
                    .trim()
                resp.code to text.ifBlank { null }
            }
        }.getOrDefault(-1 to null)
    }

    private fun callClaude(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        history: List<ChatMessageEntity>
    ): Pair<Int, String?> {
        val messages = JSONArray()
        history.takeLast(8).forEach { msg ->
            messages.put(JSONObject().put("role", if (msg.role == "assistant") "assistant" else "user").put("content", msg.content))
        }
        messages.put(JSONObject().put("role", "user").put("content", userMessage))

        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", 768)
            put("system", systemPrompt)
            put("messages", messages)
        }

        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return resp.code to null
                val body = resp.body?.string() ?: return resp.code to null
                val text = JSONObject(body)
                    .getJSONArray("content")
                    .getJSONObject(0)
                    .optString("text")
                    .trim()
                resp.code to text.ifBlank { null }
            }
        }.getOrDefault(-1 to null)
    }

    private fun queryPcBridge(systemPrompt: String, userMessage: String): String? {
        val url = vault.getSecret(ZeroTrustVault.KEY_PC_BRIDGE_URL)
        val pin = vault.getSecret(ZeroTrustVault.KEY_PC_BRIDGE_PIN)
        if (url.isBlank() || !SecurityHardening.isAllowedPcBridgeUrl(url)) return null

        val payload = JSONObject().apply {
            put("system", systemPrompt)
            put("prompt", userMessage)
            put("source", "ProjectBabyAndroid")
        }
        val req = Request.Builder()
            .url(url)
            .header("X-Baby-PIN", pin)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string() ?: return@runCatching null
                val obj = JSONObject(raw)
                obj.optString("reply").ifBlank { obj.optString("response") }.ifBlank { null }
            }
        }.getOrNull()
    }
}