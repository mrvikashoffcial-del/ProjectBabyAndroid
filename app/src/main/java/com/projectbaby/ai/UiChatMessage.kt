package com.projectbaby.ai

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.projectbaby.ai.automation.BabyCallManager
import com.projectbaby.ai.automation.DataHunterEngine
import com.projectbaby.ai.automation.DataHunterResult
import com.projectbaby.ai.automation.EmailAutomationEngine
import com.projectbaby.ai.automation.EmailSummaryItem
import com.projectbaby.ai.automation.GitHubRepoListing
import com.projectbaby.ai.automation.MoodMusicEngine
import com.projectbaby.ai.automation.SkillStoreManager
import com.projectbaby.ai.automation.SocialMediaEngine
import com.projectbaby.ai.automation.VisionSheetsEngine
import com.projectbaby.ai.brain.BackupRestoreManager
import com.projectbaby.ai.brain.BrainRoutingMode
import com.projectbaby.ai.brain.CloudProvider
import com.projectbaby.ai.brain.DecisionEngine
import com.projectbaby.ai.brain.HybridAiBrain
import com.projectbaby.ai.brain.LocalLlamaBridge
import com.projectbaby.ai.brain.PersonalityAndProfileStore
import com.projectbaby.ai.core.CapabilityMatrix
import com.projectbaby.ai.core.ConnectivitySwitch
import com.projectbaby.ai.core.DeviceAutoOptimizer
import com.projectbaby.ai.core.PermissionManager
import com.projectbaby.ai.core.PowerModeManager
import com.projectbaby.ai.core.SelfHealWatchdog
import com.projectbaby.ai.core.WatchdogSeverity
import com.projectbaby.ai.memory.BabyDatabase
import com.projectbaby.ai.memory.ChatMessageEntity
import com.projectbaby.ai.security.ZeroTrustVault
import com.projectbaby.ai.ui.components.DataClassFieldParser
import com.projectbaby.ai.ui.screens.JarvisDestination
import com.projectbaby.ai.voice.FemaleNeuralTtsEngine
import com.projectbaby.ai.voice.HybridSttEngine
import com.projectbaby.ai.voice.VoicePipelineCoordinator
import com.projectbaby.ai.voice.VoiceprintVerifier
import com.projectbaby.ai.voice.WakeWordForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiChatMessage(
    val id: Long,
    val isFromUser: Boolean,
    val text: String,
    val sourceLabel: String,
    val timestampMs: Long = System.currentTimeMillis()
)

class BabyMainViewModel(application: Application) : AndroidViewModel(application) {

    private val babyApp: BabyApplication = application as BabyApplication
    private val appContext: Context = application.applicationContext

    // Core Layer (Batch 1)
    val vault: ZeroTrustVault = babyApp.vault
    val permissionManager: PermissionManager = babyApp.permissionManager
    val deviceAutoOptimizer: DeviceAutoOptimizer = babyApp.deviceAutoOptimizer
    val capabilityMatrix: CapabilityMatrix = babyApp.capabilityMatrix
    val powerModeManager: PowerModeManager = PowerModeManager(appContext, deviceAutoOptimizer)
    val connectivitySwitch: ConnectivitySwitch = ConnectivitySwitch(appContext)
    val watchdog: SelfHealWatchdog = SelfHealWatchdog(appContext)

    // Memory Layer (Batch 2)
    val database: BabyDatabase = BabyDatabase.getInstance(appContext, vault)
    val chatDao = database.chatDao()
    val sheetDao = database.sheetDao()
    val auditDao = database.auditDao()

    // Brain Layer (Batch 2)
    val personalityStore: PersonalityAndProfileStore = PersonalityAndProfileStore(vault, watchdog)
    val backupRestoreManager: BackupRestoreManager = BackupRestoreManager(appContext, vault)
    val decisionEngine: DecisionEngine = DecisionEngine(deviceAutoOptimizer)
    val localLlamaBridge: LocalLlamaBridge = LocalLlamaBridge(appContext)
    val hybridAiBrain: HybridAiBrain = HybridAiBrain(
        context = appContext,
        vault = vault,
        connectivitySwitch = connectivitySwitch,
        powerModeManager = powerModeManager,
        localLlamaBridge = localLlamaBridge,
        personalityStore = personalityStore,
        watchdog = watchdog
    )

    // Voice Layer (Batch 2)
    val voiceprintVerifier: VoiceprintVerifier = VoiceprintVerifier(appContext, vault)
    val ttsEngine: FemaleNeuralTtsEngine = FemaleNeuralTtsEngine(appContext, vault, connectivitySwitch)
    val sttEngine: HybridSttEngine = HybridSttEngine(appContext, connectivitySwitch)
    val voicePipelineCoordinator: VoicePipelineCoordinator = VoicePipelineCoordinator(ttsEngine, sttEngine)

    // Automation Layer (Batch 3)
    val callManager: BabyCallManager = BabyCallManager(appContext, vault, decisionEngine)
    val emailEngine: EmailAutomationEngine = EmailAutomationEngine(appContext, vault, decisionEngine)
    val socialMediaEngine: SocialMediaEngine = SocialMediaEngine(appContext, vault, decisionEngine)
    val dataHunterEngine: DataHunterEngine = DataHunterEngine(connectivitySwitch, watchdog)
    val skillStoreManager: SkillStoreManager = SkillStoreManager(appContext, vault, decisionEngine)
    val visionSheetsEngine: VisionSheetsEngine = VisionSheetsEngine(appContext)
    val moodMusicEngine: MoodMusicEngine = MoodMusicEngine(appContext)

    // Navigation & UI StateFlows
    private val prefs = appContext.getSharedPreferences("project_baby_ui_prefs", Context.MODE_PRIVATE)
    private val initialOnboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, false) &&
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private val _currentDestination = MutableStateFlow(
        if (initialOnboardingCompleted) JarvisDestination.HOME else JarvisDestination.ONBOARDING
    )
    val currentDestination: StateFlow<JarvisDestination> = _currentDestination.asStateFlow()

    private val _screenCaptureShielded = MutableStateFlow(prefs.getBoolean(KEY_CAPTURE_SHIELD, false))
    val screenCaptureShielded: StateFlow<Boolean> = _screenCaptureShielded.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            UiChatMessage(
                id = 1L,
                isFromUser = false,
                text = "JARVIS Neural HUD online. Ask me anything by voice or text, or run a live scan.",
                sourceLabel = "Hybrid Core"
            )
        )
    )
    val chatMessages: StateFlow<List<UiChatMessage>> = _chatMessages.asStateFlow()

    private val _isBrainBusy = MutableStateFlow(false)
    val isBrainBusy: StateFlow<Boolean> = _isBrainBusy.asStateFlow()

    private val _hunterResult = MutableStateFlow<DataHunterResult?>(null)
    val hunterResult: StateFlow<DataHunterResult?> = _hunterResult.asStateFlow()

    private val _isHunterBusy = MutableStateFlow(false)
    val isHunterBusy: StateFlow<Boolean> = _isHunterBusy.asStateFlow()

    private val _repoSearchResults = MutableStateFlow<List<GitHubRepoListing>>(emptyList())
    val repoSearchResults: StateFlow<List<GitHubRepoListing>> = _repoSearchResults.asStateFlow()

    private val _emailSummaries = MutableStateFlow<List<EmailSummaryItem>>(emptyList())
    val emailSummaries: StateFlow<List<EmailSummaryItem>> = _emailSummaries.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _watchdogLogTail = MutableStateFlow("")
    val watchdogLogTail: StateFlow<String> = _watchdogLogTail.asStateFlow()

    init {
        bindVoicePipeline()
        observeWakeWordTriggers()
        bootstrapCoreSubsystems()
    }

    private fun bootstrapCoreSubsystems() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { deviceAutoOptimizer.scanAndOptimize() }
            runCatching { permissionManager.refreshStatus() }
            runCatching { capabilityMatrix.refresh() }
            runCatching { localLlamaBridge.refreshInstalledModels() }
            runCatching { skillStoreManager.refreshInstalledSkills() }
            runCatching { _watchdogLogTail.value = watchdog.readErrorLogTail(40) }
        }
    }

    private fun bindVoicePipeline() {
        voicePipelineCoordinator.bindUtteranceHandler { utterance ->
            processUtteranceInternal(rawInput = utterance, speakReply = true)
        }
    }

    private fun observeWakeWordTriggers() {
        viewModelScope.launch {
            WakeWordForegroundService.wakeEvents.collect {
                voicePipelineCoordinator.bargeInAndListen()
            }
        }
    }

    fun navigateTo(destination: JarvisDestination) {
        _currentDestination.value = destination
        if (destination == JarvisDestination.REPORTS) {
            refreshWatchdogLogs()
        }
    }

    fun completeOnboarding() {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        permissionManager.refreshStatus()
        capabilityMatrix.refresh()
        _currentDestination.value = JarvisDestination.HOME
    }

    fun setScreenCaptureShield(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAPTURE_SHIELD, enabled).apply()
        _screenCaptureShielded.value = enabled
        postStatusBanner(if (enabled) "Screen Capture Shield enabled." else "Screen Capture Shield disabled.")
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun postStatusBanner(message: String) {
        _statusBanner.value = message
    }

    fun sendTextPrompt(text: String, speakReply: Boolean = false) {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || _isBrainBusy.value) return
        voicePipelineCoordinator.onUserStartedTyping()
        viewModelScope.launch {
            processUtteranceInternal(rawInput = cleaned, speakReply = speakReply)
        }
    }

    private suspend fun processUtteranceInternal(rawInput: String, speakReply: Boolean) {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return

        appendUiMessage(isFromUser = true, text = cleaned, sourceLabel = "You")
        _isBrainBusy.value = true
        voicePipelineCoordinator.setThinking("Thinking...")

        try {
            // 1. Check voice-driven power mode commands
            val switchedPower = powerModeManager.trySwitchFromVoiceCommand(cleaned)
            if (switchedPower != null) {
                val reply = "Power mode updated to ${DataClassFieldParser.extractString(switchedPower, "tier", "name") ?: "requested tier"}."
                appendUiMessage(isFromUser = false, text = reply, sourceLabel = "Power Guard")
                if (speakReply) voicePipelineCoordinator.speakResponse(reply)
                return
            }

            // 2. Check explicit user memory commands ("remember that ...")
            val memoryAck = personalityStore.tryExtractMemoryCommand(cleaned)
            if (!memoryAck.isNullOrBlank()) {
                appendUiMessage(isFromUser = false, text = memoryAck, sourceLabel = "Memory Vault")
                if (speakReply) voicePipelineCoordinator.speakResponse(memoryAck)
                return
            }

            // 3. Query recent persisted chat history if a session exists
            val recentHistory: List<ChatMessageEntity> = withContext(Dispatchers.IO) {
                runCatching {
                    val sessions = chatDao.observeSessions().firstOrNull().orEmpty()
                    val firstId = sessions.firstOrNull()?.let {
                        DataClassFieldParser.extractLong(it, "id")
                    }
                    if (firstId != null) chatDao.getRecentMessages(firstId, 16) else emptyList()
                }.getOrDefault(emptyList())
            }

            // 4. Generate hybrid cloud/local reply
            val brainReply = withContext(Dispatchers.IO) {
                hybridAiBrain.generateReply(
                    userMessage = cleaned,
                    history = recentHistory,
                    imageBase64Jpeg = null
                )
            }

            val replyText = DataClassFieldParser.extractString(
                brainReply,
                "text",
                "replyText",
                "content",
                "message",
                "response"
            ) ?: brainReply.toString()

            val replySource = DataClassFieldParser.extractString(
                brainReply,
                "providerLabel",
                "modelName",
                "provider",
                "source"
            ) ?: hybridAiBrain.activeModelStatus.value

            appendUiMessage(isFromUser = false, text = replyText, sourceLabel = replySource)
            if (speakReply) {
                voicePipelineCoordinator.speakResponse(replyText)
            }
        } catch (t: Throwable) {
            val errMsg = "Brain recovery engaged: ${t.localizedMessage ?: "temporary error"}"
            recordWatchdogInfo("BabyMainViewModel", errMsg, isWarning = true)
            appendUiMessage(isFromUser = false, text = errMsg, sourceLabel = "Watchdog")
            if (speakReply) {
                voicePipelineCoordinator.speakResponse("I encountered a temporary hiccup and logged it for self-healing.")
            }
        } finally {
            _isBrainBusy.value = false
        }
    }

    private fun appendUiMessage(isFromUser: Boolean, text: String, sourceLabel: String) {
        val nextId = (_chatMessages.value.lastOrNull()?.id ?: 0L) + 1L
        _chatMessages.value = _chatMessages.value + UiChatMessage(
            id = nextId,
            isFromUser = isFromUser,
            text = text,
            sourceLabel = sourceLabel
        )
    }

    fun runWebSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            _isHunterBusy.value = true
            _hunterResult.value = withContext(Dispatchers.IO) {
                dataHunterEngine.searchWebPublic(q)
            }
            _isHunterBusy.value = false
        }
    }

    fun runDomainOsint(domain: String) {
        val d = domain.trim()
        if (d.isEmpty()) return
        viewModelScope.launch {
            _isHunterBusy.value = true
            _hunterResult.value = withContext(Dispatchers.IO) {
                dataHunterEngine.inspectDomainOsint(d)
            }
            _isHunterBusy.value = false
        }
    }

    fun runLeadExtraction(url: String) {
        val u = url.trim()
        if (u.isEmpty()) return
        viewModelScope.launch {
            _isHunterBusy.value = true
            _hunterResult.value = withContext(Dispatchers.IO) {
                dataHunterEngine.extractPublicLeadsFromUrl(u)
            }
            _isHunterBusy.value = false
        }
    }

    fun searchSkills(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                skillStoreManager.searchGitHubRepos(q)
            }
            result.onSuccess { list ->
                _repoSearchResults.value = list
                postStatusBanner("Found ${list.size} skill repositories.")
            }.onFailure { err ->
                postStatusBanner("Skill search failed: ${err.localizedMessage ?: "offline"}")
            }
        }
    }

    fun installSkill(repo: GitHubRepoListing) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                skillStoreManager.installSkill(repo) { alert ->
                    voicePipelineCoordinator.speakResponse(alert)
                }
            }
            result.onSuccess {
                skillStoreManager.refreshInstalledSkills()
                postStatusBanner("Skill installed successfully.")
            }.onFailure { err ->
                postStatusBanner("Skill install blocked/failed: ${err.localizedMessage ?: "cancelled"}")
            }
        }
    }

    fun removeSkill(slug: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                skillStoreManager.removeSkillGuarded(slug)
            }
            result.onSuccess { msg ->
                skillStoreManager.refreshInstalledSkills()
                postStatusBanner(msg)
            }.onFailure { err ->
                postStatusBanner("Skill removal failed: ${err.localizedMessage ?: "cancelled"}")
            }
        }
    }

    fun refreshEmailSummaries() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                emailEngine.fetchRecentInboxSummary(maxResults = 10)
            }
            result.onSuccess { list ->
                _emailSummaries.value = list
                postStatusBanner("Loaded ${list.size} inbox messages.")
            }.onFailure { err ->
                postStatusBanner("Email sync: ${err.localizedMessage ?: "configure credentials in Vault"}")
            }
        }
    }

    fun saveApiKeyToVault(provider: CloudProvider, rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) return
        val providerKey = provider.name.lowercase()
        val existing = vault.getApiKeys(providerKey).toMutableList()
        if (!existing.contains(cleaned)) {
            existing.add(0, cleaned)
        }
        vault.putApiKeys(providerKey, existing)
        postStatusBanner("Encrypted API key saved for ${DataClassFieldParser.formatEnumLabel(provider.name)}.")
    }

    fun setBrainRouting(mode: BrainRoutingMode) {
        hybridAiBrain.setRoutingMode(mode)
        postStatusBanner("Brain routing: ${DataClassFieldParser.formatEnumLabel(mode.name)}")
    }

    fun setPreferredCloudProvider(provider: CloudProvider) {
        hybridAiBrain.setPreferredProvider(provider)
        postStatusBanner("Preferred provider: ${DataClassFieldParser.formatEnumLabel(provider.name)}")
    }

    fun exportEncryptedBackup(destinationUri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                backupRestoreManager.exportEncryptedBackup(destinationUri)
            }
            postStatusBanner(result.getOrElse { "Backup export failed: ${it.localizedMessage}" })
        }
    }

    fun importEncryptedBackup(sourceUri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                backupRestoreManager.importEncryptedBackup(sourceUri)
            }
            postStatusBanner(result.getOrElse { "Backup restore failed: ${it.localizedMessage}" })
        }
    }

    fun importLocalGgufModel(sourceUri: Uri, suggestedName: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                localLlamaBridge.importLocalGguf(sourceUri, suggestedName)
            }
            result.onSuccess { file ->
                localLlamaBridge.refreshInstalledModels()
                localLlamaBridge.setActiveModel(file.name)
                postStatusBanner("Imported offline GGUF model: ${file.name}")
            }.onFailure { err ->
                postStatusBanner("Model import failed: ${err.localizedMessage}")
            }
        }
    }

    fun exportSheetCsvIntent(): Result<Intent> = visionSheetsEngine.exportCsvAndCreateShareIntent()

    fun trimCachesAndRefreshLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = watchdog.trimTemporaryCaches()
            _watchdogLogTail.value = watchdog.readErrorLogTail(40)
            postStatusBanner("Trimmed temporary caches (${freed / 1024L} KB freed).")
        }
    }

    fun refreshWatchdogLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            _watchdogLogTail.value = watchdog.readErrorLogTail(40)
        }
    }

    private fun recordWatchdogInfo(source: String, message: String, isWarning: Boolean) {
        val severity = if (isWarning) {
            WatchdogSeverity.entries.firstOrNull { it.name.contains("WARN", true) || it.name.contains("MED", true) }
                ?: WatchdogSeverity.entries.last()
        } else {
            WatchdogSeverity.entries.firstOrNull { it.name.contains("INFO", true) || it.name.contains("LOW", true) }
                ?: WatchdogSeverity.entries.first()
        }
        watchdog.recordEvent(source, message, severity)
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { voicePipelineCoordinator.stopAll() }
        runCatching { ttsEngine.release() }
        runCatching { voiceprintVerifier.close() }
        runCatching { moodMusicEngine.release() }
        runCatching { connectivitySwitch.unregister() }
        runCatching { localLlamaBridge.unloadModelFromRam() }
    }

    companion object {
        private const val KEY_ONBOARDING_DONE = "onboarding_completed_v1"
        private const val KEY_CAPTURE_SHIELD = "screen_capture_shield_v1"
    }
}