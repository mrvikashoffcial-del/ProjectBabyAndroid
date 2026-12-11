package com.projectbaby.ai.core

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class CapabilityLayer(
    val title: String,
    val badge: String,
    val description: String
) {
    LAYER_1_STANDARD_CORE(
        title = "Layer 1 — Standard Core",
        badge = "NO SPECIAL PERMS",
        description = "Runs on any Android device with zero Accessibility, zero Developer Mode, and zero Root."
    ),
    LAYER_2_ACCESSIBILITY_HANDS(
        title = "Layer 2 — Accessibility OS Hands",
        badge = "NO DEV MODE / NO ROOT",
        description = "Optional OS screen control, smart call handling, and notification automation."
    ),
    LAYER_3_DEVELOPER_POWER(
        title = "Layer 3 — Developer / Shizuku Power Tier",
        badge = "OPTIONAL POWER USER",
        description = "Optional advanced system toggles and CLI/Termux automation. Safely locks if Dev Mode is OFF."
    )
}

enum class FeatureEffectiveState {
    ACTIVE,
    DISABLED_BY_USER,
    LOCKED_NEEDS_PERMISSION,
    LOCKED_NEEDS_DEV_MODE_OR_SHIZUKU
}

enum class BabyFeature(
    val id: String,
    val title: String,
    val subtitle: String,
    val layer: CapabilityLayer,
    val defaultEnabled: Boolean = true
) {
    // Layer 1 — Standard Core
    VOICE_AND_TEXT_CHAT(
        "voice_text_chat", "Voice & Text Chat",
        "Natural Female Hinglish/English full-duplex conversation.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    HYBRID_AI_BRAIN(
        "hybrid_ai_brain", "Hybrid Online/Offline AI Brain",
        "Auto-switches between Cloud LLMs, Offline GGUF, and optional PC Bridge.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    WAKE_WORD_VOICEPRINT(
        "wake_word_voiceprint", "Wake Word + Biometric Voiceprint Lock",
        "Offline 'Hey Baby' trigger locked strictly to Sir's voice embedding.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    FEMALE_NEURAL_TTS_STT(
        "female_neural_tts_stt", "Female Neural TTS & Bilingual STT",
        "Edge/Gemini online + Kokoro-82M / Piper ONNX offline voice stack.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    WEB_DATA_HUNTER(
        "web_data_hunter", "Web Data Hunter & OSINT Research",
        "Public web search, RSS/news digest, lead extraction & DNS/HTTP checks.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    EMAIL_API_ENGINE(
        "email_api_engine", "Email Manager (Gmail API / SMTP)",
        "Background inbox summary & Tier C confirmed email dispatch.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    SOCIAL_OFFICIAL_APIS(
        "social_official_apis", "YouTube & Meta Official APIs",
        "Manage YouTube uploads/stats & Meta Business/Creator posts.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    CAMERAX_VISION_OCR(
        "camerax_vision_ocr", "On-Demand CameraX Vision & OCR",
        "0% load when OFF; live multimodal analysis & offline ML Kit OCR.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    MINI_SPREADSHEET(
        "mini_spreadsheet", "Vision-to-Sheets Mini-Spreadsheet",
        "Editable tables, auto-totals, CSV export & Share to Google Sheets.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    MOOD_MUSIC_PLAYER(
        "mood_music_player", "Mood Music & Media3 Player",
        "In-app playback + YouTube PiP with slim HUD bar.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),
    CYBER_HUD_HOME_LAUNCHER(
        "cyber_hud_launcher", "Optional Cyber-HUD Home Launcher",
        "App drawer, quick dock & 1-tap switch with OEM default launcher.",
        CapabilityLayer.LAYER_1_STANDARD_CORE
    ),

    // Layer 2 — Accessibility OS Hands
    ACCESSIBILITY_OS_HANDS(
        "accessibility_os_hands", "Accessibility Screen Automation",
        "Read UI, click, type, scroll & automate apps with Privacy Shield.",
        CapabilityLayer.LAYER_2_ACCESSIBILITY_HANDS
    ),
    NOTIFICATION_SMART_REPLIES(
        "notification_smart_replies", "Smart Notification Reader & Reply",
        "Read WhatsApp/SMS alerts aloud and reply hands-free.",
        CapabilityLayer.LAYER_2_ACCESSIBILITY_HANDS
    ),
    SMART_CALL_ASSISTANT(
        "smart_call_assistant", "Smart Incoming Call & Busy Auto-Reply",
        "Announce caller, voice answer, or decline with personalized SMS/WhatsApp.",
        CapabilityLayer.LAYER_2_ACCESSIBILITY_HANDS
    ),
    SOCIAL_ASSISTED_POSTING(
        "social_assisted_posting", "Assisted Social Posting & CAPTCHA Handoff",
        "Human-in-the-loop Instagram/Gmail UI assist with strict Tier C approval.",
        CapabilityLayer.LAYER_2_ACCESSIBILITY_HANDS
    ),

    // Layer 3 — Optional Developer Mode / Shizuku Power Tier
    SHIZUKU_SYSTEM_TOGGLES(
        "shizuku_system_toggles", "Direct Wi-Fi / BT / Data Controls",
        "Direct radio toggles on Android 10+ via optional Shizuku binder.",
        CapabilityLayer.LAYER_3_DEVELOPER_POWER,
        defaultEnabled = false
    ),
    DEEP_PROCESS_DIAGNOSTICS(
        "deep_process_diagnostics", "Advanced Process & Cache Diagnostics",
        "Deep system memory/process inspection via Developer/Shizuku tier.",
        CapabilityLayer.LAYER_3_DEVELOPER_POWER,
        defaultEnabled = false
    ),
    TERMUX_CLI_SKILL_BRIDGE(
        "termux_cli_bridge", "Termux / Linux CLI Skill Execution",
        "Routes Python/Go/Shell GitHub skills safely to Termux or PC Bridge.",
        CapabilityLayer.LAYER_3_DEVELOPER_POWER,
        defaultEnabled = false
    )
}

data class CapabilityEntry(
    val feature: BabyFeature,
    val userEnabled: Boolean,
    val effectiveState: FeatureEffectiveState,
    val lockReason: String? = null
)

data class CapabilitySnapshot(
    val isDeveloperModeEnabled: Boolean = false,
    val isShizukuAvailable: Boolean = false,
    val isShizukuAuthorized: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isNotificationListenerEnabled: Boolean = false,
    val isTermuxInstalled: Boolean = false,
    val entries: List<CapabilityEntry> = emptyList()
)

/**
 * Central 3-Layer Optional Capability Matrix with automatic graceful degradation.
 * Disabling Developer Mode, Shizuku, or Accessibility NEVER crashes or blocks Layer 1.
 */
class CapabilityMatrix(
    context: Context,
    private val permissionManager: PermissionManager
) {
    companion object {
        private const val PREFS_NAME = "baby_capability_matrix"
        const val DEV_MODE_LOCK_MESSAGE = "Requires Developer Mode / Shizuku — Tap to view quick enable guide."
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _snapshot = MutableStateFlow(CapabilitySnapshot())
    val snapshot: StateFlow<CapabilitySnapshot> = _snapshot.asStateFlow()

    init {
        refresh()
    }

    fun isUserEnabled(feature: BabyFeature): Boolean {
        return prefs.getBoolean("feat_${feature.id}", feature.defaultEnabled)
    }

    fun setFeatureEnabled(feature: BabyFeature, enabled: Boolean) {
        prefs.edit().putBoolean("feat_${feature.id}", enabled).apply()
        refresh()
    }

    fun isFeatureActive(feature: BabyFeature): Boolean {
        return _snapshot.value.entries
            .firstOrNull { it.feature == feature }
            ?.effectiveState == FeatureEffectiveState.ACTIVE
    }

    fun refresh(): CapabilitySnapshot {
        val permState = permissionManager.refreshStatus()
        val devModeOn = DeviceAutoOptimizer.isDeveloperModeEnabled(appContext)
        val shizukuRunning = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val shizukuAuthorized = shizukuRunning && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        val termuxInstalled = runCatching {
            appContext.packageManager.getPackageInfo("com.termux", 0)
            true
        }.getOrDefault(false)

        val entries = BabyFeature.entries.map { feature ->
            val enabled = isUserEnabled(feature)
            if (!enabled) {
                CapabilityEntry(
                    feature = feature,
                    userEnabled = false,
                    effectiveState = FeatureEffectiveState.DISABLED_BY_USER,
                    lockReason = "Turned OFF by Sir in Control Matrix."
                )
            } else {
                evaluateRuntimeState(
                    feature = feature,
                    permState = permState,
                    devModeOn = devModeOn,
                    shizukuRunning = shizukuRunning,
                    shizukuAuthorized = shizukuAuthorized,
                    termuxInstalled = termuxInstalled
                )
            }
        }

        val updated = CapabilitySnapshot(
            isDeveloperModeEnabled = devModeOn,
            isShizukuAvailable = shizukuRunning,
            isShizukuAuthorized = shizukuAuthorized,
            isAccessibilityEnabled = permState.accessibilityEnabled,
            isNotificationListenerEnabled = permState.notificationListenerEnabled,
            isTermuxInstalled = termuxInstalled,
            entries = entries
        )
        _snapshot.value = updated
        return updated
    }

    private fun evaluateRuntimeState(
        feature: BabyFeature,
        permState: PermissionStatusSnapshot,
        devModeOn: Boolean,
        shizukuRunning: Boolean,
        shizukuAuthorized: Boolean,
        termuxInstalled: Boolean
    ): CapabilityEntry {
        return when (feature.layer) {
            CapabilityLayer.LAYER_1_STANDARD_CORE -> {
                if (feature == BabyFeature.CAMERAX_VISION_OCR && !permState.cameraGranted) {
                    CapabilityEntry(
                        feature, true, FeatureEffectiveState.LOCKED_NEEDS_PERMISSION,
                        "Grant Camera permission when ready to use Live Vision."
                    )
                } else {
                    CapabilityEntry(feature, true, FeatureEffectiveState.ACTIVE, null)
                }
            }

            CapabilityLayer.LAYER_2_ACCESSIBILITY_HANDS -> {
                when (feature) {
                    BabyFeature.ACCESSIBILITY_OS_HANDS,
                    BabyFeature.SOCIAL_ASSISTED_POSTING -> {
                        if (permState.accessibilityEnabled) {
                            CapabilityEntry(feature, true, FeatureEffectiveState.ACTIVE, null)
                        } else {
                            CapabilityEntry(
                                feature, true, FeatureEffectiveState.LOCKED_NEEDS_PERMISSION,
                                "Enable Baby AI OS Hands in Android Accessibility Settings."
                            )
                        }
                    }

                    BabyFeature.NOTIFICATION_SMART_REPLIES -> {
                        if (permState.notificationListenerEnabled) {
                            CapabilityEntry(feature, true, FeatureEffectiveState.ACTIVE, null)
                        } else {
                            CapabilityEntry(
                                feature, true, FeatureEffectiveState.LOCKED_NEEDS_PERMISSION,
                                "Enable Notification Access for Baby AI Smart Alerts."
                            )
                        }
                    }

                    BabyFeature.SMART_CALL_ASSISTANT -> {
                        if (permState.phoneStateGranted) {
                            CapabilityEntry(feature, true, FeatureEffectiveState.ACTIVE, null)
                        } else {
                            CapabilityEntry(
                                feature, true, FeatureEffectiveState.LOCKED_NEEDS_PERMISSION,
                                "Grant Phone & Contacts permission for Smart Call Assistant."
                            )
                        }
                    }

                    else -> CapabilityEntry(feature, true, FeatureEffectiveState.ACTIVE, null)
                }
            }

            CapabilityLayer.LAYER_3_DEVELOPER_POWER -> {
                val powerTierUnlocked = devModeOn || (shizukuRunning && shizukuAuthorized)
                if (!powerTierUnlocked) {
                    CapabilityEntry(
                        feature = feature,
                        userEnabled = true,
                        effectiveState = FeatureEffectiveState.LOCKED_NEEDS_DEV_MODE_OR_SHIZUKU,
                        lockReason = DEV_MODE_LOCK_MESSAGE
                    )
                } else if (feature == BabyFeature.TERMUX_CLI_SKILL_BRIDGE && !termuxInstalled) {
                    CapabilityEntry(
                        feature = feature,
                        userEnabled = true,
                        effectiveState = FeatureEffectiveState.LOCKED_NEEDS_PERMISSION,
                        lockReason = "Install Termux (F-Droid) or connect PC Bridge for CLI skills."
                    )
                } else {
                    CapabilityEntry(feature, true, FeatureEffectiveState.ACTIVE, null)
                }
            }
        }
    }
}