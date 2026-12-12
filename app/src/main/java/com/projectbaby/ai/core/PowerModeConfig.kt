package com.projectbaby.ai.core

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class PowerModeConfig(
    val tier: PowerModeTier,
    val displayName: String,
    val shortBadge: String,
    val subtitle: String,
    val enableBlurAndGlowShaders: Boolean,
    val enableHologramAnimation: Boolean,
    val activeWaveFps: Int,
    val telemetryPollIntervalMs: Long,
    val allowPassiveVision: Boolean,
    val preWarmOfflineLlm: Boolean,
    val wakeWordDutySleepMs: Long,
    val recommendedOfflineModelId: String
)

/**
 * Manages the 3 Adaptive Power & Performance Modes (ECO STEALTH, NEURAL BALANCE, OVERDRIVE CORE)
 * with automatic battery (< 20% unplugged) and thermal (>= MODERATE) downshift protection.
 */
class PowerModeManager(
    context: Context,
    private val deviceAutoOptimizer: DeviceAutoOptimizer
) {
    companion object {
        private const val PREFS_NAME = "baby_power_mode_prefs"
        private const val KEY_MODE = "active_power_mode"
        private const val KEY_AUTO_PROTECT = "auto_thermal_battery_protect"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _currentConfig = MutableStateFlow(configFor(loadSavedTier()))
    val currentConfig: StateFlow<PowerModeConfig> = _currentConfig.asStateFlow()

    private val _autoProtectEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_PROTECT, true))
    val autoProtectEnabled: StateFlow<Boolean> = _autoProtectEnabled.asStateFlow()

    private val _downshiftAlerts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val downshiftAlerts: SharedFlow<String> = _downshiftAlerts.asSharedFlow()

    private var lastAlertEpochMs: Long = 0L

    private fun loadSavedTier(): PowerModeTier {
        val saved = prefs.getString(KEY_MODE, null)
        if (saved != null) {
            runCatching { return PowerModeTier.valueOf(saved) }
        }
        return deviceAutoOptimizer.profile.value?.recommendedPowerMode ?: PowerModeTier.NEURAL_BALANCE
    }

    fun setPowerMode(tier: PowerModeTier, persist: Boolean = true) {
        if (persist) {
            prefs.edit().putString(KEY_MODE, tier.name).apply()
        }
        _currentConfig.value = configFor(tier)
    }

    fun cyclePowerMode(): PowerModeConfig {
        val next = when (_currentConfig.value.tier) {
            PowerModeTier.ECO_STEALTH -> PowerModeTier.NEURAL_BALANCE
            PowerModeTier.NEURAL_BALANCE -> PowerModeTier.OVERDRIVE_CORE
            PowerModeTier.OVERDRIVE_CORE -> PowerModeTier.ECO_STEALTH
        }
        setPowerMode(next)
        return _currentConfig.value
    }

    fun setAutoProtectEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_PROTECT, enabled).apply()
        _autoProtectEnabled.value = enabled
    }

    /**
     * Parses Hinglish/English voice commands like "eco mode on karo", "overdrive boost", "balance mode".
     */
    fun trySwitchFromVoiceCommand(utterance: String): PowerModeConfig? {
        val lower = utterance.lowercase()
        val target = when {
            lower.contains("eco") || lower.contains("battery saver") || lower.contains("saver") || lower.contains("stealth") ->
                PowerModeTier.ECO_STEALTH
            lower.contains("overdrive") || lower.contains("advance") || lower.contains("boost") || lower.contains("max performance") ->
                PowerModeTier.OVERDRIVE_CORE
            lower.contains("balance") || lower.contains("normal mode") || lower.contains("neural") ->
                PowerModeTier.NEURAL_BALANCE
            else -> null
        } ?: return null
        setPowerMode(target)
        return _currentConfig.value
    }

    /**
     * Automatic Thermal & Battery Protection:
     * Downshifts cleanly if battery < 20% (unplugged) or thermal >= THERMAL_STATUS_MODERATE.
     */
    fun evaluateAutoProtection(telemetry: DeviceAutoOptimizer.LiveTelemetry): Boolean {
        if (!_autoProtectEnabled.value) return false
        val current = _currentConfig.value.tier
        if (current == PowerModeTier.ECO_STEALTH) return false

        val lowBattery = !telemetry.isCharging && telemetry.batteryPercent < 20
        val warmDevice = telemetry.thermalStatusCode >= PowerManager.THERMAL_STATUS_MODERATE

        if (!lowBattery && !warmDevice) return false

        val targetTier = if (lowBattery || telemetry.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE) {
            PowerModeTier.ECO_STEALTH
        } else if (current == PowerModeTier.OVERDRIVE_CORE) {
            PowerModeTier.NEURAL_BALANCE
        } else {
            PowerModeTier.ECO_STEALTH
        }

        if (targetTier != current) {
            setPowerMode(targetTier, persist = false)
            val now = System.currentTimeMillis()
            if (now - lastAlertEpochMs > 180_000L) {
                lastAlertEpochMs = now
                val reason = if (lowBattery) {
                    "Sir, battery ${telemetry.batteryPercent}% hai — maine power bachane ke liye ${configFor(targetTier).displayName} mode laga diya hai."
                } else {
                    "Sir, device thoda warm (${telemetry.thermalLabel}) ho raha hai — safety ke liye maine ${configFor(targetTier).displayName} mode switch kar diya hai."
                }
                _downshiftAlerts.tryEmit(reason)
            }
            return true
        }
        return false
    }

    fun getSafeThreadCount(): Int {
        val base = deviceAutoOptimizer.profile.value?.optimalInferenceThreads ?: 4
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        return when (_currentConfig.value.tier) {
            PowerModeTier.ECO_STEALTH -> 2
            PowerModeTier.NEURAL_BALANCE -> base.coerceIn(2, 6)
            PowerModeTier.OVERDRIVE_CORE -> (cores - 1).coerceIn(4, 8)
        }
    }

    fun configFor(tier: PowerModeTier): PowerModeConfig = when (tier) {
        PowerModeTier.ECO_STEALTH -> PowerModeConfig(
            tier = PowerModeTier.ECO_STEALTH,
            displayName = "ECO STEALTH",
            shortBadge = "ECO",
            subtitle = "Battery Saver · Static HUD · Qwen2.5-0.5B · 60s Passive Check",
            enableBlurAndGlowShaders = false,
            enableHologramAnimation = false,
            activeWaveFps = 12,
            telemetryPollIntervalMs = 60_000L,
            allowPassiveVision = false,
            preWarmOfflineLlm = false,
            wakeWordDutySleepMs = 90L,
            recommendedOfflineModelId = "qwen2.5-0.5b-q4"
        )

        PowerModeTier.NEURAL_BALANCE -> PowerModeConfig(
            tier = PowerModeTier.NEURAL_BALANCE,
            displayName = "SMART BALANCE",
            shortBadge = "BAL",
            subtitle = "Balanced Cyber-Glass · 24 FPS Voice Wave · Smart Hybrid AI",
            enableBlurAndGlowShaders = true,
            enableHologramAnimation = true,
            activeWaveFps = 30,
            telemetryPollIntervalMs = 8_000L,
            allowPassiveVision = false,
            preWarmOfflineLlm = false,
            wakeWordDutySleepMs = 30L,
            recommendedOfflineModelId = "qwen2.5-1.5b-q4"
        )

        PowerModeTier.OVERDRIVE_CORE -> PowerModeConfig(
            tier = PowerModeTier.OVERDRIVE_CORE,
            displayName = "FULL ADVANCE",
            shortBadge = "ADV",
            subtitle = "Max Speed · Full Neon HUD · Fast Barge-In · Pre-Warmed Offline Core",
            enableBlurAndGlowShaders = true,
            enableHologramAnimation = true,
            activeWaveFps = 60,
            telemetryPollIntervalMs = 3_000L,
            allowPassiveVision = true,
            preWarmOfflineLlm = true,
            wakeWordDutySleepMs = 0L,
            recommendedOfflineModelId = deviceAutoOptimizer.profile.value?.recommendedModel?.id
                ?: "qwen2.5-1.5b-q4"
        )
    }
}