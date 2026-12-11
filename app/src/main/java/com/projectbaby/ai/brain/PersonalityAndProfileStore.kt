package com.projectbaby.ai.brain

import com.projectbaby.ai.BabyApplication
import com.projectbaby.ai.core.SelfHealWatchdog
import com.projectbaby.ai.security.ZeroTrustVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class BabyPersonalityConfig(
    val assistantName: String = "Baby",
    val userHonorific: String = "Sir",
    val languageStyle: String = "Natural warm Hinglish & crisp English",
    val tone: String = "Intelligent, loyal, calm, witty cyber-assistant with natural female voice persona",
    val conciseness: String = "Keep voice answers natural and under 3 sentences unless Sir asks for deep details.",
    val customSystemPrompt: String = "You are Baby, Sir's personal Zero-Trust Android OS AI Assistant. Speak warmly in natural Hinglish or English matching Sir's language. Never fabricate live data when offline."
)

@Serializable
data class UserMemoryFact(
    val id: Long = System.currentTimeMillis(),
    val fact: String,
    val category: String = "General",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class UserLearningProfile(
    val preferredName: String = "Sir",
    val cityOrTimezone: String = "India (IST)",
    val workFocus: String = "Android, AI & Security",
    val rememberedFacts: List<UserMemoryFact> = emptyList()
)

/**
 * Manages editable Female Personality (personality.json) and AES-256 encrypted
 * Self-Learning User Profile (user_profile.json).
 */
class PersonalityAndProfileStore(
    private val vault: ZeroTrustVault,
    private val watchdog: SelfHealWatchdog
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val personalityFile = File(BabyApplication.instance.babyDataDir, "personality.json")
    private val profileFile = File(BabyApplication.instance.babyDataDir, "user_profile.json")

    private val _personality = MutableStateFlow(loadPersonality())
    val personality: StateFlow<BabyPersonalityConfig> = _personality.asStateFlow()

    private val _profile = MutableStateFlow(loadEncryptedProfile())
    val profile: StateFlow<UserLearningProfile> = _profile.asStateFlow()

    private fun loadPersonality(): BabyPersonalityConfig {
        val defaultStr = json.encodeToString(BabyPersonalityConfig())
        val raw = watchdog.readJsonWithSelfHeal(personalityFile, defaultStr)
        return runCatching { json.decodeFromString<BabyPersonalityConfig>(raw) }
            .getOrDefault(BabyPersonalityConfig())
    }

    fun updatePersonality(config: BabyPersonalityConfig) {
        _personality.value = config
        watchdog.writeJsonWithBackup(personalityFile, json.encodeToString(config))
    }

    private fun loadEncryptedProfile(): UserLearningProfile {
        val decrypted = vault.readEncryptedFile(profileFile) ?: return UserLearningProfile()
        return runCatching {
            json.decodeFromString<UserLearningProfile>(decrypted.toString(Charsets.UTF_8))
        }.getOrDefault(UserLearningProfile())
    }

    fun updateProfile(profile: UserLearningProfile) {
        _profile.value = profile
        val raw = json.encodeToString(profile).toByteArray(Charsets.UTF_8)
        vault.writeEncryptedFile(profileFile, raw)
    }

    fun rememberFact(factText: String, category: String = "Memory") {
        val clean = factText.trim()
        if (clean.isEmpty()) return
        val current = _profile.value
        val updated = current.copy(
            rememberedFacts = (listOf(UserMemoryFact(fact = clean, category = category)) + current.rememberedFacts)
                .distinctBy { it.fact.lowercase() }
                .take(100)
        )
        updateProfile(updated)
    }

    fun forgetFact(factId: Long) {
        val current = _profile.value
        updateProfile(current.copy(rememberedFacts = current.rememberedFacts.filterNot { it.id == factId }))
    }

    /**
     * Detects explicit voice memory commands ("yaad rakhna ...", "remember that ...").
     */
    fun tryExtractMemoryCommand(utterance: String): String? {
        val lower = utterance.lowercase()
        val prefixes = listOf("yaad rakhna ", "yaad rakho ", "remember that ", "remember my ", "note down ")
        val matched = prefixes.firstOrNull { lower.contains(it) } ?: return null
        val idx = lower.indexOf(matched) + matched.length
        val extracted = utterance.substring(idx).trim()
        if (extracted.length < 4) return null
        rememberFact(extracted, "Voice Memory")
        return extracted
    }

    fun buildSystemPrompt(): String {
        val p = _personality.value
        val u = _profile.value
        val factsBlock = if (u.rememberedFacts.isEmpty()) {
            "No custom facts saved yet."
        } else {
            u.rememberedFacts.take(15).joinToString("\n") { "- [${it.category}] ${it.fact}" }
        }
        return buildString {
            appendLine("Identity: You are ${p.assistantName}, a female AI OS assistant for ${p.userHonorific}.")
            appendLine("Tone: ${p.tone}")
            appendLine("Language: ${p.languageStyle}")
            appendLine("Constraint: ${p.conciseness}")
            appendLine("Directive: ${p.customSystemPrompt}")
            appendLine("User Profile: Name=${u.preferredName}, Region=${u.cityOrTimezone}, Focus=${u.workFocus}")
            appendLine("Remembered User Facts:\n$factsBlock")
        }
    }
}