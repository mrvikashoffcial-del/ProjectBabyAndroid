package com.projectbaby.ai.brain

import com.projectbaby.ai.core.DeviceAutoOptimizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DecisionTier {
    TIER_A_AUTONOMOUS_SAFE,
    TIER_B_IMPACT_WARNING,
    TIER_C_SECURITY_GATE
}

data class PendingImpactWarning(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val itemSizeMb: Int,
    val estimatedRamMb: Int,
    val freeRamMb: Long,
    val predictedReaction: String,
    val lighterAlternativeLabel: String?,
    val hinglishVoiceAlert: String,
    internal val deferred: CompletableDeferred<ImpactChoice>
)

enum class ImpactChoice {
    ALLOW_ANYWAY,
    USE_LIGHTER_ALTERNATIVE,
    CANCEL
}

data class PendingSecurityGate(
    val id: Long = System.currentTimeMillis(),
    val actionTitle: String,
    val details: String,
    val category: String,
    internal val deferred: CompletableDeferred<Boolean>
)

/**
 * 3-Tier Autonomous Decision Engine:
 * - Tier A: Immediate safe autonomous action.
 * - Tier B: Heavy download / RAM / Thermal impact card with Hinglish voice warning & lighter option.
 * - Tier C: Mandatory hard security gate for sending messages/emails/posts, calls, deletes, or CLI commands.
 */
class DecisionEngine(
    private val deviceAutoOptimizer: DeviceAutoOptimizer
) {
    private val _pendingImpact = MutableStateFlow<PendingImpactWarning?>(null)
    val pendingImpact: StateFlow<PendingImpactWarning?> = _pendingImpact.asStateFlow()

    private val _pendingSecurity = MutableStateFlow<PendingSecurityGate?>(null)
    val pendingSecurity: StateFlow<PendingSecurityGate?> = _pendingSecurity.asStateFlow()

    /**
     * Evaluates a heavy download or local AI model load against live Free RAM & Storage.
     * Automatically triggers Tier B Impact Warning when RAM/Size threshold is crossed.
     */
    suspend fun evaluateTierBImpact(
        title: String,
        sizeMb: Int,
        estimatedRamMb: Int,
        lighterAlternativeLabel: String? = null,
        onSpeakAlert: ((String) -> Unit)? = null
    ): ImpactChoice {
        val telemetry = deviceAutoOptimizer.readLiveTelemetry()
        val isHeavy = sizeMb >= 250 || estimatedRamMb > (telemetry.availableRamMb * 0.60)
        if (!isHeavy) return ImpactChoice.ALLOW_ANYWAY

        val reaction = when {
            estimatedRamMb > telemetry.availableRamMb ->
                "High Risk: Exceeds live Free RAM (${telemetry.availableRamMb} MB) — may cause lag or OOM kill."
            estimatedRamMb > telemetry.availableRamMb * 0.7 ->
                "Moderate Impact: Uses >70% Free RAM (${telemetry.availableRamMb} MB) — background apps may close."
            else ->
                "Noticeable Storage/Thermal Load ($sizeMb MB download)."
        }

        val voiceAlert = "Sir, $title lagbhag $sizeMb MB ka hai aur aapke phone mein abhi ${telemetry.availableRamMb} MB free RAM hai. Kya main continue karoon ya lighter option choose karoon?"
        onSpeakAlert?.invoke(voiceAlert)

        val deferred = CompletableDeferred<ImpactChoice>()
        _pendingImpact.value = PendingImpactWarning(
            title = title,
            itemSizeMb = sizeMb,
            estimatedRamMb = estimatedRamMb,
            freeRamMb = telemetry.availableRamMb,
            predictedReaction = reaction,
            lighterAlternativeLabel = lighterAlternativeLabel,
            hinglishVoiceAlert = voiceAlert,
            deferred = deferred
        )
        return deferred.await()
    }

    fun resolveImpactWarning(choice: ImpactChoice) {
        val current = _pendingImpact.value ?: return
        _pendingImpact.value = null
        current.deferred.complete(choice)
    }

    /**
     * Mandatory Tier C Hard Security Gate. Blocks execution until Sir explicitly taps Approve.
     */
    suspend fun requestTierCApproval(
        actionTitle: String,
        details: String,
        category: String = "Security Gate"
    ): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        _pendingSecurity.value = PendingSecurityGate(
            actionTitle = actionTitle,
            details = details,
            category = category,
            deferred = deferred
        )
        return deferred.await()
    }

    fun resolveSecurityGate(approved: Boolean) {
        val current = _pendingSecurity.value ?: return
        _pendingSecurity.value = null
        current.deferred.complete(approved)
    }
}