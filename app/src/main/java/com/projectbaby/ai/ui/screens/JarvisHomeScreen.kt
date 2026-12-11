package com.projectbaby.ai.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.projectbaby.ai.automation.BabyAccessibilityService
import com.projectbaby.ai.automation.BabyCallManager
import com.projectbaby.ai.automation.BabyNotificationListener
import com.projectbaby.ai.automation.MoodMusicEngine
import com.projectbaby.ai.automation.SkillStoreManager
import com.projectbaby.ai.automation.VisionSheetsEngine
import com.projectbaby.ai.brain.HybridAiBrain
import com.projectbaby.ai.brain.PersonalityAndProfileStore
import com.projectbaby.ai.core.BabyFeature
import com.projectbaby.ai.core.CapabilityMatrix
import com.projectbaby.ai.core.ConnectivitySwitch
import com.projectbaby.ai.core.DeviceAutoOptimizer
import com.projectbaby.ai.core.PermissionManager
import com.projectbaby.ai.core.PowerModeManager
import com.projectbaby.ai.core.PowerModeTier
import com.projectbaby.ai.core.SelfHealWatchdog
import com.projectbaby.ai.core.WatchdogSeverity
import com.projectbaby.ai.memory.ActivityAuditEntity
import com.projectbaby.ai.memory.AuditDao
import com.projectbaby.ai.security.BiometricGuard
import com.projectbaby.ai.security.SecurityHardening
import com.projectbaby.ai.security.ZeroTrustVault
import com.projectbaby.ai.ui.components.CyberGlassCard
import com.projectbaby.ai.ui.components.DataClassFieldParser
import com.projectbaby.ai.ui.components.HolographicCoreAura
import com.projectbaby.ai.ui.components.HolographicGlobeWidget
import com.projectbaby.ai.ui.components.HudSectionHeader
import com.projectbaby.ai.ui.components.HudThreatNode
import com.projectbaby.ai.ui.components.HudVoicePhase
import com.projectbaby.ai.ui.components.JarvisBottomHudDock
import com.projectbaby.ai.ui.components.JarvisCyberBackdrop
import com.projectbaby.ai.ui.components.JarvisShieldLogo
import com.projectbaby.ai.ui.components.LiveThreatMapCanvas
import com.projectbaby.ai.ui.components.NeonPulseSparkline
import com.projectbaby.ai.ui.components.NeonQuickActionTile
import com.projectbaby.ai.ui.components.NeonStatusPill
import com.projectbaby.ai.ui.components.ReactiveMultiColorWaveform
import com.projectbaby.ai.ui.components.SystemStatusShieldGauge
import com.projectbaby.ai.ui.components.ThreatLevel
import com.projectbaby.ai.ui.components.rememberHudPowerPolicy
import com.projectbaby.ai.ui.components.resolveHudVoicePhase
import com.projectbaby.ai.ui.theme.ChamferedHudShape
import com.projectbaby.ai.ui.theme.HexPodShape
import com.projectbaby.ai.ui.theme.HudPowerPolicy
import com.projectbaby.ai.ui.theme.JarvisColors
import com.projectbaby.ai.voice.FemaleNeuralTtsEngine
import com.projectbaby.ai.voice.HybridSttEngine
import com.projectbaby.ai.voice.VoicePipelineCoordinator
import com.projectbaby.ai.voice.WakeWordForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.roundToInt

private data class RailDestinationItem(
    val destination: JarvisDestination,
    val label: String,
    val icon: ImageVector
)

private data class SecurityMetricRow(
    val label: String,
    val value: String,
    val healthy: Boolean
)

private data class RecentActivityItem(
    val title: String,
    val subtitle: String,
    val level: ThreatLevel,
    val targetDestination: JarvisDestination
)

private data class LaunchableAppItem(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap?,
    val isPrivacyShielded: Boolean
)

@Composable
fun JarvisHomeScreen(
    powerModeManager: PowerModeManager,
    permissionManager: PermissionManager,
    deviceAutoOptimizer: DeviceAutoOptimizer,
    capabilityMatrix: CapabilityMatrix,
    connectivitySwitch: ConnectivitySwitch,
    watchdog: SelfHealWatchdog,
    vault: ZeroTrustVault,
    voicePipelineCoordinator: VoicePipelineCoordinator,
    ttsEngine: FemaleNeuralTtsEngine,
    sttEngine: HybridSttEngine,
    hybridAiBrain: HybridAiBrain,
    personalityStore: PersonalityAndProfileStore,
    callManager: BabyCallManager? = null,
    visionSheetsEngine: VisionSheetsEngine? = null,
    moodMusicEngine: MoodMusicEngine? = null,
    skillStoreManager: SkillStoreManager? = null,
    auditDao: AuditDao? = null,
    currentDestination: JarvisDestination = JarvisDestination.HOME,
    onNavigate: (JarvisDestination) -> Unit,
    onOpenOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val powerPolicy = rememberHudPowerPolicy(powerModeManager)
    val autoProtectEnabled by powerModeManager.autoProtectEnabled.collectAsState()
    val deviceProfile by deviceAutoOptimizer.profile.collectAsState()
    val permissionSnapshot by permissionManager.status.collectAsState()
    val capabilitySnapshot by capabilityMatrix.snapshot.collectAsState()
    val networkState by connectivitySwitch.state.collectAsState()
    val watchdogEvents by watchdog.events.collectAsState()
    val safeModeActive by watchdog.safeModeActive.collectAsState()

    val isWakeWordRunning by WakeWordForegroundService.isRunning.collectAsState()
    val wakePhrase by WakeWordForegroundService.wakePhrase.collectAsState()
    val rejectedVoiceCount by WakeWordForegroundService.rejectedVoiceCount.collectAsState()
    val liveAmplitude by WakeWordForegroundService.liveAmplitude.collectAsState()
    val liveSpectrum by WakeWordForegroundService.liveSpectrum.collectAsState()

    val pipelineState by voicePipelineCoordinator.pipelineState.collectAsState()
    val liveCaption by voicePipelineCoordinator.liveCaption.collectAsState()
    val isMuted by voicePipelineCoordinator.isMuted.collectAsState()
    val activeTtsEngine by ttsEngine.activeEngineLabel.collectAsState()
    val isTtsSpeaking by ttsEngine.isSpeaking.collectAsState()
    val sttState by sttEngine.state.collectAsState()
    val brainModelStatus by hybridAiBrain.activeModelStatus.collectAsState()
    val brainRoutingMode by hybridAiBrain.routingMode.collectAsState()
    val personality by personalityStore.personality.collectAsState()
    val userProfile by personalityStore.profile.collectAsState()

    val accessibilityConnected by BabyAccessibilityService.isConnected.collectAsState()
    val activeForegroundPkg by BabyAccessibilityService.activePackage.collectAsState()
    val recentNotifications by BabyNotificationListener.recentNotifications.collectAsState()
    val activeIncomingCall by BabyCallManager.activeIncomingCall.collectAsState()
    val nowPlayingState = moodMusicEngine?.nowPlaying?.collectAsState()?.value
    val isVisionActive = visionSheetsEngine?.isVisionActive?.collectAsState()?.value ?: false
    val installedSkills = skillStoreManager?.installedSkills?.collectAsState()?.value ?: emptyList()
    val recentAuditEntries: List<ActivityAuditEntity> by remember(auditDao) {
        auditDao?.observeRecentAudit() ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    var showCompactLeftRail by remember { mutableStateOf(true) }
    var showAppDrawer by remember { mutableStateOf(false) }
    var transientHudAlert by remember { mutableStateOf<String?>(null) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var liveTelemetryText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionManager.refreshStatus()
                capabilityMatrix.refresh()
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(deviceProfile == null) {
        if (deviceProfile == null) runCatching { deviceAutoOptimizer.scanAndOptimize() }
    }

    LaunchedEffect(autoProtectEnabled) {
        while (true) {
            runCatching {
                val telemetry = deviceAutoOptimizer.readLiveTelemetry()
                if (autoProtectEnabled) powerModeManager.evaluateAutoProtection(telemetry)
                val bat = DataClassFieldParser.extractInt(telemetry, "batteryPercent", "batteryPct", "batteryLevel", "battery")
                val temp = DataClassFieldParser.extractFloat(telemetry, "temperatureC", "batteryTempC", "tempC", "thermalC")
                liveTelemetryText = buildString {
                    if (bat != null) append("BAT $bat%")
                    if (temp != null) {
                        if (isNotEmpty()) append(" • ")
                        append("${temp.roundToInt()}°C")
                    }
                }.ifBlank { null }
            }
            delay(20_000L)
        }
    }

    LaunchedEffect(powerModeManager) {
        powerModeManager.downshiftAlerts.collect { transientHudAlert = it }
    }
    LaunchedEffect(Unit) {
        BabyAccessibilityService.humanHandoffAlerts.collect { transientHudAlert = it }
    }
    LaunchedEffect(transientHudAlert) {
        if (transientHudAlert != null) {
            delay(6_000L)
            transientHudAlert = null
        }
    }

    val assistantDisplayName = remember(personality) {
        (DataClassFieldParser.extractString(personality, "assistantName", "name", "displayName", "personaName")
            ?.takeIf { it.isNotBlank() } ?: "BABY").uppercase()
    }
    val userCallsign = remember(userProfile) {
        DataClassFieldParser.extractString(userProfile, "preferredName", "userName", "callsign", "name", "ownerName")
            ?.takeIf { it.isNotBlank() } ?: "Agent 007"
    }
    val timeGreeting = remember(resumeTick) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good Morning"
            hour < 17 -> "Good Afternoon"
            else -> "Good Evening"
        }
    }
    val isOnlineNow = remember(networkState) {
        connectivitySwitch.isOnlineNow &&
            !networkState.toString().uppercase().let { it.contains("OFFLINE") || it.contains("NONE") }
    }
    val isDefaultLauncher = remember(permissionSnapshot, resumeTick) {
        runCatching { permissionManager.isDefaultHomeLauncher() }.getOrDefault(false)
    }

    val voicePhase = remember(pipelineState, isTtsSpeaking) {
        val resolved = resolveHudVoicePhase(pipelineState)
        if (resolved == HudVoicePhase.IDLE && isTtsSpeaking) HudVoicePhase.SPEAKING else resolved
    }
    val sttPartial = remember(sttState) {
        DataClassFieldParser.extractString(sttState, "partialText", "partialTranscript", "transcript", "text", "finalText")
    }
    val activePromptCaption = remember(liveCaption, sttPartial, voicePhase, activeTtsEngine, brainModelStatus) {
        when {
            !sttPartial.isNullOrBlank() && voicePhase == HudVoicePhase.LISTENING -> sttPartial
            liveCaption.isNotBlank() -> liveCaption
            voicePhase == HudVoicePhase.LISTENING -> "Listening live... speak naturally."
            voicePhase == HudVoicePhase.THINKING -> "Analyzing via $brainModelStatus..."
            voicePhase == HudVoicePhase.SPEAKING -> "Speaking ($activeTtsEngine)..."
            else -> "How can I help you today?"
        }
    }

    val systemMetrics = remember(permissionSnapshot, capabilitySnapshot, networkState, accessibilityConnected, safeModeActive, watchdogEvents.size, resumeTick) {
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val overlayGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        val batteryIgnored = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(context.packageName) == true
        val biometricReady = BiometricGuard.isDeviceAuthenticationAvailable(context)
        val deviceSecPct = ((listOf(micGranted, overlayGranted, batteryIgnored, biometricReady, !safeModeActive).count { it } / 5f) * 100f).roundToInt()
        val networkPct = when {
            isOnlineNow && !networkState.toString().contains("DEGRADED", true) -> 100
            isOnlineNow -> 82
            else -> 65
        }
        val providerCount = runCatching { vault.getConfiguredProviderCount() }.getOrDefault(0)
        val dataProtectionPct = if (providerCount > 0) 100 else 96
        val allFeatures = BabyFeature.entries
        val activeFeatureCount = allFeatures.count { capabilityMatrix.isFeatureActive(it) }
        val shieldPct = if (allFeatures.isNotEmpty()) ((activeFeatureCount.toFloat() / allFeatures.size) * 100f).roundToInt().coerceIn(20, 100) else 100
        Triple(
            ((deviceSecPct + networkPct + dataProtectionPct + shieldPct) / 400f).coerceIn(0f, 1f),
            listOf(
                SecurityMetricRow("Device Security", "$deviceSecPct%", deviceSecPct >= 80),
                SecurityMetricRow("Network Link", if (isOnlineNow) "$networkPct%" else "Local", isOnlineNow),
                SecurityMetricRow("Vault Shield", "$dataProtectionPct%", true),
                SecurityMetricRow("Privacy Matrix", "$shieldPct%", shieldPct >= 50)
            ),
            activeFeatureCount to allFeatures.size
        )
    }

    val overallStatusScore = systemMetrics.first
    val securityMetricRows = systemMetrics.second
    val activeFeatureRatio = systemMetrics.third

    val highSeverityCount = remember(watchdogEvents) {
        watchdogEvents.count { it.toString().uppercase().let { s -> s.contains("CRITICAL") || s.contains("ERROR") || s.contains("HIGH") } }
    }
    val statusBadgeColor = when {
        safeModeActive || highSeverityCount > 0 -> JarvisColors.NeonCrimson
        overallStatusScore < 0.72f -> JarvisColors.NeonAmber
        else -> JarvisColors.NeonEmerald
    }
    val statusBadgeText = when {
        safeModeActive -> "SAFE MODE"
        highSeverityCount > 0 -> "ALERT"
        overallStatusScore < 0.72f -> "GUARDED"
        else -> "SECURE"
    }
    val statusSubtext = when {
        safeModeActive -> "Self-heal safe mode active"
        highSeverityCount > 0 -> "$highSeverityCount watchdog alert(s)"
        else -> "${activeFeatureRatio.first}/${activeFeatureRatio.second} systems active"
    }

    val threatNodes = remember(watchdogEvents, isOnlineNow, safeModeActive, accessibilityConnected) {
        val nodes = mutableListOf(
            HudThreatNode(0.18f, 0.34f, if (isOnlineNow) ThreatLevel.LOW else ThreatLevel.MEDIUM),
            HudThreatNode(0.28f, 0.66f, if (accessibilityConnected) ThreatLevel.LOW else ThreatLevel.MEDIUM),
            HudThreatNode(0.51f, 0.30f, if (safeModeActive) ThreatLevel.HIGH else ThreatLevel.LOW),
            HudThreatNode(0.76f, 0.38f, ThreatLevel.LOW),
            HudThreatNode(0.84f, 0.76f, ThreatLevel.LOW)
        )
        watchdogEvents.take(5).forEachIndexed { idx, event ->
            val raw = event.toString().uppercase()
            val sev = when {
                raw.contains("CRITICAL") || raw.contains("ERROR") || raw.contains("HIGH") -> ThreatLevel.HIGH
                raw.contains("WARN") || raw.contains("MED") -> ThreatLevel.MEDIUM
                else -> ThreatLevel.LOW
            }
            nodes[idx % nodes.size] = nodes[idx % nodes.size].copy(level = sev)
        }
        nodes
    }

    val recentActivities = remember(watchdogEvents, recentAuditEntries, recentNotifications, isWakeWordRunning, brainRoutingMode, rejectedVoiceCount, installedSkills.size) {
        buildList {
            watchdogEvents.take(2).forEach { event ->
                val msg = DataClassFieldParser.extractString(event, "message", "detail", "description") ?: "Watchdog event"
                val src = DataClassFieldParser.extractString(event, "source", "component") ?: "Watchdog"
                val sev = WatchdogSeverity.entries.firstOrNull { event.toString().contains(it.name, true) }?.name?.uppercase().orEmpty()
                val lvl = when {
                    sev.contains("CRIT") || sev.contains("ERR") || sev.contains("HIGH") -> ThreatLevel.HIGH
                    sev.contains("WARN") -> ThreatLevel.MEDIUM
                    else -> ThreatLevel.LOW
                }
                add(RecentActivityItem(msg, src, lvl, JarvisDestination.REPORTS))
            }
            recentAuditEntries.take(2).forEach { audit ->
                val title = DataClassFieldParser.extractString(audit, "title", "action", "summary", "description") ?: "Audit recorded"
                val cat = DataClassFieldParser.extractString(audit, "category", "source", "type") ?: "Audit"
                add(RecentActivityItem(title, cat, ThreatLevel.LOW, JarvisDestination.REPORTS))
            }
            recentNotifications.take(1).forEach { notif ->
                val title = DataClassFieldParser.extractString(notif, "title", "appName") ?: "Notification"
                val body = DataClassFieldParser.extractString(notif, "text", "content", "body") ?: "Ready for reply"
                add(RecentActivityItem(title, body, ThreatLevel.MEDIUM, JarvisDestination.REMINDERS))
            }
            if (size < 4) {
                add(
                    RecentActivityItem(
                        title = if (isWakeWordRunning) "Wake engine armed ($wakePhrase)" else "Wake engine standby",
                        subtitle = if (rejectedVoiceCount > 0) "$rejectedVoiceCount spoof voice blocked" else "Voiceprint DSP ready",
                        level = if (isWakeWordRunning) ThreatLevel.LOW else ThreatLevel.MEDIUM,
                        targetDestination = JarvisDestination.VOICE_LAB
                    )
                )
            }
            if (size < 4) {
                add(
                    RecentActivityItem(
                        title = "Brain: ${DataClassFieldParser.formatEnumLabel(brainRoutingMode.toString())}",
                        subtitle = "$brainModelStatus • ${installedSkills.size} skills",
                        level = ThreatLevel.LOW,
                        targetDestination = JarvisDestination.CHAT
                    )
                )
            }
            if (size < 4) {
                add(
                    RecentActivityItem(
                        title = "Zero-Trust Vault verified",
                        subtitle = "${vault.getConfiguredProviderCount()} provider(s) encrypted",
                        level = ThreatLevel.LOW,
                        targetDestination = JarvisDestination.SETTINGS
                    )
                )
            }
        }.take(4)
    }

    val railItems = remember {
        listOf(
            RailDestinationItem(JarvisDestination.HOME, "Home", Icons.Rounded.Home),
            RailDestinationItem(JarvisDestination.SCAN, "Scan", Icons.Rounded.Search),
            RailDestinationItem(JarvisDestination.NEWS, "News", Icons.Rounded.Newspaper),
            RailDestinationItem(JarvisDestination.CHAT, "Chat", Icons.Rounded.Forum),
            RailDestinationItem(JarvisDestination.REMINDERS, "Reminders", Icons.Rounded.EventNote),
            RailDestinationItem(JarvisDestination.REPORTS, "Reports", Icons.Rounded.BarChart),
            RailDestinationItem(JarvisDestination.SETTINGS, "Settings", Icons.Rounded.Settings)
        )
    }

    val handleTalkTrigger: () -> Unit = {
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            transientHudAlert = "Microphone permission required — opening Setup Wizard."
            onOpenOnboarding()
        } else if (voicePhase == HudVoicePhase.LISTENING || voicePhase == HudVoicePhase.SPEAKING) {
            voicePipelineCoordinator.stopAll()
        } else {
            voicePipelineCoordinator.bargeInAndListen()
        }
    }

    val handleWakeToggle: () -> Unit = {
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            transientHudAlert = "Grant Microphone in Setup Wizard to arm Wake Word."
            onOpenOnboarding()
        } else if (isWakeWordRunning) {
            runCatching { WakeWordForegroundService.stop(context) }
        } else {
            runCatching { WakeWordForegroundService.start(context) }
                .onFailure { transientHudAlert = "Unable to start Wake Word: ${it.localizedMessage}" }
        }
    }

    JarvisCyberBackdrop(modifier = modifier, powerPolicy = powerPolicy) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isExpandedDesktop = maxWidth >= 840.dp
            val isTabletOrFoldable = maxWidth >= 600.dp
            val isUltraCompactPhone = maxWidth < 360.dp

            if (isTabletOrFoldable) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AdaptiveTabletChromeOsRail(
                        expanded = isExpandedDesktop,
                        items = railItems,
                        currentDestination = currentDestination,
                        powerPolicy = powerPolicy,
                        isWakeWordRunning = isWakeWordRunning,
                        isDefaultLauncher = isDefaultLauncher,
                        onSelectDestination = onNavigate,
                        onOpenAppDrawer = { showAppDrawer = true },
                        onCyclePowerMode = {
                            val next = powerModeManager.cyclePowerMode()
                            transientHudAlert = "Power tier: ${PowerModeTier.entries.firstOrNull { powerModeManager.configFor(it) == next }?.let { DataClassFieldParser.formatEnumLabel(it.name) } ?: "Updated"}"
                        },
                        onToggleWakeWord = handleWakeToggle,
                        onOpenOnboarding = onOpenOnboarding
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        JarvisTopHeaderBar(
                            assistantName = assistantDisplayName,
                            userCallsign = userCallsign,
                            isOnline = isOnlineNow,
                            powerPolicy = powerPolicy,
                            onMenuClick = { showAppDrawer = !showAppDrawer },
                            onSettingsClick = { onNavigate(JarvisDestination.SETTINGS) },
                            onStatusClick = { coroutineScope.launch { connectivitySwitch.verifyCloudHealth() } }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LiveSystemBanners(
                            activeIncomingCall = activeIncomingCall,
                            callManager = callManager,
                            safeModeActive = safeModeActive,
                            watchdog = watchdog,
                            transientAlert = transientHudAlert,
                            nowPlayingState = nowPlayingState,
                            moodMusicEngine = moodMusicEngine,
                            onDismissAlert = { transientHudAlert = null }
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GreetingHudCard(timeGreeting, userCallsign, safeModeActive, liveTelemetryText, liveAmplitude, powerPolicy, onClick = onOpenOnboarding)
                                    Box(modifier = Modifier.fillMaxWidth().height(if (isExpandedDesktop) 340.dp else 290.dp)) {
                                        HolographicCoreAura(voicePhase, liveAmplitude, isWakeWordRunning, Modifier.fillMaxSize(), powerPolicy)
                                        CyberGlassCard(
                                            modifier = Modifier.align(Alignment.BottomStart).size(106.dp),
                                            accentColor = if (isOnlineNow) JarvisColors.NeonCyan else JarvisColors.NeonAmber,
                                            contentPadding = PaddingValues(6.dp),
                                            powerPolicy = powerPolicy,
                                            onClick = { coroutineScope.launch { connectivitySwitch.verifyCloudHealth() } }
                                        ) { HolographicGlobeWidget(isOnlineNow, Modifier.fillMaxSize(), powerPolicy) }
                                    }
                                    VoiceAssistantPedestalBanner(isWakeWordRunning, voicePhase, wakePhrase, powerPolicy, onClick = handleWakeToggle)
                                    QuickActionsHudPanel(
                                        powerPolicy = powerPolicy,
                                        isVisionActive = isVisionActive,
                                        onCyclePower = { powerModeManager.cyclePowerMode() },
                                        onControlPhone = { onNavigate(JarvisDestination.SETTINGS) },
                                        onSearchNews = { onNavigate(JarvisDestination.NEWS) },
                                        onTalkChat = { onNavigate(JarvisDestination.CHAT) },
                                        onReminders = { onNavigate(JarvisDestination.REMINDERS) },
                                        onVoiceAssistant = { onNavigate(JarvisDestination.VOICE_LAB) }
                                    )
                                }
                                Column(modifier = Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SystemStatusHudCard(overallStatusScore, statusBadgeText, statusSubtext, statusBadgeColor, securityMetricRows, powerPolicy, onClick = onOpenOnboarding)
                                    LiveThreatMapCard(threatNodes, powerPolicy, onClick = { onNavigate(JarvisDestination.REPORTS) })
                                    RecentActivityHudCard(recentActivities, powerPolicy, onSelectItem = { onNavigate(it.targetDestination) })
                                    PowerModeControlStrip(powerModeManager, powerPolicy, autoProtectEnabled)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        VoiceWaveformPromptBar(
                            assistantName = assistantDisplayName,
                            caption = activePromptCaption,
                            spectrumBars = liveSpectrum,
                            amplitude = liveAmplitude,
                            voicePhase = voicePhase,
                            isMuted = isMuted,
                            powerPolicy = powerPolicy,
                            onStartTalking = handleTalkTrigger,
                            onToggleMute = { voicePipelineCoordinator.toggleMute() }
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JarvisTopHeaderBar(
                            assistantName = assistantDisplayName,
                            userCallsign = userCallsign,
                            isOnline = isOnlineNow,
                            powerPolicy = powerPolicy,
                            onMenuClick = { showCompactLeftRail = !showCompactLeftRail },
                            onSettingsClick = { onNavigate(JarvisDestination.SETTINGS) },
                            onStatusClick = { coroutineScope.launch { connectivitySwitch.verifyCloudHealth() } }
                        )
                        LiveSystemBanners(
                            activeIncomingCall = activeIncomingCall,
                            callManager = callManager,
                            safeModeActive = safeModeActive,
                            watchdog = watchdog,
                            transientAlert = transientHudAlert,
                            nowPlayingState = nowPlayingState,
                            moodMusicEngine = moodMusicEngine,
                            onDismissAlert = { transientHudAlert = null }
                        )

                        if (isUltraCompactPhone) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                                if (showCompactLeftRail) {
                                    CompactFloatingLeftRail(railItems, currentDestination, isDefaultLauncher, powerPolicy, onNavigate) { showAppDrawer = true }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GreetingHudCard(timeGreeting, userCallsign, safeModeActive, liveTelemetryText, liveAmplitude, powerPolicy, compact = true, onClick = onOpenOnboarding)
                                    Box(Modifier.fillMaxWidth().height(220.dp)) {
                                        HolographicCoreAura(voicePhase, liveAmplitude, isWakeWordRunning, Modifier.fillMaxSize(), powerPolicy)
                                    }
                                    VoiceAssistantPedestalBanner(isWakeWordRunning, voicePhase, wakePhrase, powerPolicy, compact = true, onClick = handleWakeToggle)
                                }
                            }
                            SystemStatusHudCard(overallStatusScore, statusBadgeText, statusSubtext, statusBadgeColor, securityMetricRows, powerPolicy, compact = true, onClick = onOpenOnboarding)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LiveThreatMapCard(threatNodes, powerPolicy, compact = true, modifier = Modifier.weight(1f)) { onNavigate(JarvisDestination.REPORTS) }
                                RecentActivityHudCard(recentActivities.take(3), powerPolicy, compact = true, modifier = Modifier.weight(1f)) { onNavigate(it.targetDestination) }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                                if (showCompactLeftRail) {
                                    Column(Modifier.width(78.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CompactFloatingLeftRail(railItems, currentDestination, isDefaultLauncher, powerPolicy, onNavigate) { showAppDrawer = true }
                                        CyberGlassCard(
                                            modifier = Modifier.fillMaxWidth().height(84.dp),
                                            accentColor = if (isOnlineNow) JarvisColors.NeonCyan else JarvisColors.NeonAmber,
                                            contentPadding = PaddingValues(4.dp),
                                            powerPolicy = powerPolicy,
                                            onClick = { coroutineScope.launch { connectivitySwitch.verifyCloudHealth() } }
                                        ) { HolographicGlobeWidget(isOnlineNow, Modifier.fillMaxSize(), powerPolicy) }
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GreetingHudCard(timeGreeting, userCallsign, safeModeActive, liveTelemetryText, liveAmplitude, powerPolicy, compact = true, onClick = onOpenOnboarding)
                                    Box(Modifier.fillMaxWidth().height(256.dp), contentAlignment = Alignment.Center) {
                                        HolographicCoreAura(voicePhase, liveAmplitude, isWakeWordRunning, Modifier.fillMaxSize(), powerPolicy)
                                        if (!showCompactLeftRail) {
                                            CyberGlassCard(
                                                modifier = Modifier.align(Alignment.BottomStart).size(74.dp),
                                                accentColor = if (isOnlineNow) JarvisColors.NeonCyan else JarvisColors.NeonAmber,
                                                contentPadding = PaddingValues(4.dp),
                                                powerPolicy = powerPolicy,
                                                onClick = { coroutineScope.launch { connectivitySwitch.verifyCloudHealth() } }
                                            ) { HolographicGlobeWidget(isOnlineNow, Modifier.fillMaxSize(), powerPolicy) }
                                        }
                                    }
                                    VoiceAssistantPedestalBanner(isWakeWordRunning, voicePhase, wakePhrase, powerPolicy, compact = true, onClick = handleWakeToggle)
                                }
                                Column(Modifier.width(128.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SystemStatusHudCard(overallStatusScore, statusBadgeText, statusSubtext, statusBadgeColor, securityMetricRows, powerPolicy, compact = true, onClick = onOpenOnboarding)
                                    LiveThreatMapCard(threatNodes, powerPolicy, compact = true) { onNavigate(JarvisDestination.REPORTS) }
                                    RecentActivityHudCard(recentActivities.take(3), powerPolicy, compact = true) { onNavigate(it.targetDestination) }
                                }
                            }
                        }

                        QuickActionsHudPanel(
                            powerPolicy = powerPolicy,
                            isVisionActive = isVisionActive,
                            onCyclePower = {
                                val next = powerModeManager.cyclePowerMode()
                                transientHudAlert = "Power Tier: ${PowerModeTier.entries.firstOrNull { powerModeManager.configFor(it) == next }?.let { DataClassFieldParser.formatEnumLabel(it.name) } ?: "Switched"}"
                            },
                            onControlPhone = { onNavigate(JarvisDestination.SETTINGS) },
                            onSearchNews = { onNavigate(JarvisDestination.NEWS) },
                            onTalkChat = { onNavigate(JarvisDestination.CHAT) },
                            onReminders = { onNavigate(JarvisDestination.REMINDERS) },
                            onVoiceAssistant = { onNavigate(JarvisDestination.VOICE_LAB) }
                        )
                        VoiceWaveformPromptBar(
                            assistantName = assistantDisplayName,
                            caption = activePromptCaption,
                            spectrumBars = liveSpectrum,
                            amplitude = liveAmplitude,
                            voicePhase = voicePhase,
                            isMuted = isMuted,
                            powerPolicy = powerPolicy,
                            onStartTalking = handleTalkTrigger,
                            onToggleMute = { voicePipelineCoordinator.toggleMute() }
                        )
                    }

                    JarvisBottomHudDock(
                        selectedTabIndex = when (currentDestination) {
                            JarvisDestination.HOME -> 0
                            JarvisDestination.SCAN -> 1
                            JarvisDestination.REPORTS -> 3
                            else -> 4
                        },
                        voicePhase = voicePhase,
                        isMuted = isMuted,
                        onSelectHome = { onNavigate(JarvisDestination.HOME) },
                        onSelectScan = { onNavigate(JarvisDestination.SCAN) },
                        onMicClick = handleTalkTrigger,
                        onMicLongClick = {
                            val nowMuted = voicePipelineCoordinator.toggleMute()
                            transientHudAlert = if (nowMuted) "Voice microphone muted" else "Voice microphone active"
                        },
                        onSelectReports = { onNavigate(JarvisDestination.REPORTS) },
                        onSelectMore = { showAppDrawer = true },
                        powerPolicy = powerPolicy
                    )
                }
            }

            AnimatedVisibility(
                visible = showAppDrawer,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 3 })
            ) {
                JarvisSearchableAppDrawer(
                    permissionManager = permissionManager,
                    isDefaultLauncher = isDefaultLauncher,
                    activeForegroundPackage = activeForegroundPkg,
                    isExpandedLayout = isTabletOrFoldable,
                    powerPolicy = powerPolicy,
                    onOpenSkills = {
                        showAppDrawer = false
                        onNavigate(JarvisDestination.SKILLS)
                    },
                    onOpenSetup = {
                        showAppDrawer = false
                        onOpenOnboarding()
                    },
                    onDismiss = { showAppDrawer = false }
                )
            }
        }
    }
}

@Composable
private fun JarvisTopHeaderBar(
    assistantName: String,
    userCallsign: String,
    isOnline: Boolean,
    powerPolicy: HudPowerPolicy,
    onMenuClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onStatusClick: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CyberGlassCard(Modifier.weight(1.35f), JarvisColors.NeonCyan, RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp), powerPolicy = powerPolicy) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(JarvisColors.DeepGlowBlue.copy(alpha = 0.45f)).clickable(onClick = onMenuClick), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Menu, "Toggle Navigation", tint = JarvisColors.NeonCyan, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                JarvisShieldLogo(Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = JarvisColors.TextPrimary, fontWeight = FontWeight.ExtraBold)) { append(assistantName) }
                            append(" ")
                            withStyle(SpanStyle(color = JarvisColors.NeonCyan, fontWeight = FontWeight.ExtraBold)) { append("AI") }
                        },
                        style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 1.2.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("VOICE ASSISTANT", style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.TextSecondary, fontSize = 8.sp, letterSpacing = 1.5.sp), maxLines = 1)
                }
            }
        }
        CyberGlassCard(Modifier.weight(1f), if (isOnline) JarvisColors.ElectricBlue else JarvisColors.NeonAmber, RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp), powerPolicy = powerPolicy, onClick = onStatusClick) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(JarvisColors.DeepGlowBlue.copy(alpha = 0.7f)).border(1.2.dp, JarvisColors.NeonCyan, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SmartToy, "Operator Avatar", tint = JarvisColors.NeonCyan, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text("Welcome Back", style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary, fontSize = 8.5.sp), maxLines = 1)
                    Text(userCallsign, style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 10.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(if (isOnline) JarvisColors.NeonEmerald else JarvisColors.NeonAmber))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isOnline) "Online" else "Local", style = MaterialTheme.typography.labelSmall.copy(color = if (isOnline) JarvisColors.NeonEmerald else JarvisColors.NeonAmber, fontSize = 8.sp), maxLines = 1)
                    }
                }
                Box(Modifier.size(26.dp).clip(CircleShape).clickable(onClick = onSettingsClick), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Settings, "Settings", tint = JarvisColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun LiveSystemBanners(
    activeIncomingCall: Any?,
    callManager: BabyCallManager?,
    safeModeActive: Boolean,
    watchdog: SelfHealWatchdog,
    transientAlert: String?,
    nowPlayingState: Any?,
    moodMusicEngine: MoodMusicEngine?,
    onDismissAlert: () -> Unit
) {
    if (activeIncomingCall != null && callManager != null) {
        val caller = DataClassFieldParser.extractString(activeIncomingCall, "callerName", "contactName", "displayName", "phoneNumber", "number") ?: "Incoming Call"
        CyberGlassCard(accentColor = JarvisColors.NeonEmerald, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Call, null, tint = JarvisColors.NeonEmerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("INCOMING CALL", style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.NeonEmerald))
                        Text(caller, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NeonStatusPill("Answer", JarvisColors.NeonEmerald, onClick = { callManager.answerRingingCall(true) })
                    NeonStatusPill("Silence", JarvisColors.NeonCrimson, onClick = { callManager.silenceRinger() })
                }
            }
        }
    }
    if (safeModeActive) {
        CyberGlassCard(accentColor = JarvisColors.NeonCrimson, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Warning, null, tint = JarvisColors.NeonCrimson, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Self-Heal Safe Mode Active", style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.TextPrimary), maxLines = 1)
                }
                NeonStatusPill("Exit Safe Mode", JarvisColors.NeonEmerald, onClick = { watchdog.exitSafeMode() })
            }
        }
    }
    val isMusicPlaying = DataClassFieldParser.extractBoolean(nowPlayingState, "isPlaying", "playing") == true
    if (isMusicPlaying && moodMusicEngine != null) {
        val track = DataClassFieldParser.extractString(nowPlayingState, "title", "trackTitle", "mood") ?: "Mood Stream"
        CyberGlassCard(accentColor = JarvisColors.NeonViolet, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Now Playing: $track", style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.TextPrimary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { moodMusicEngine.togglePlayPause() }, modifier = Modifier.size(28.dp)) {
                    Icon(if (isMusicPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Toggle Playback", tint = JarvisColors.NeonCyan, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    if (!transientAlert.isNullOrBlank()) {
        CyberGlassCard(accentColor = JarvisColors.NeonAmber, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), onClick = onDismissAlert) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(transientAlert, style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.Close, "Dismiss", tint = JarvisColors.TextSecondary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun CompactFloatingLeftRail(
    items: List<RailDestinationItem>,
    currentDestination: JarvisDestination,
    isDefaultLauncher: Boolean,
    powerPolicy: HudPowerPolicy,
    onSelectDestination: (JarvisDestination) -> Unit,
    onOpenApps: () -> Unit
) {
    CyberGlassCard(Modifier.fillMaxWidth(), JarvisColors.ElectricBlue, RoundedCornerShape(14.dp), contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp), powerPolicy = powerPolicy) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { item ->
                val selected = item.destination == currentDestination
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .then(if (selected) Modifier.background(Brush.horizontalGradient(listOf(JarvisColors.CyberRailActiveStart, JarvisColors.CyberRailActiveEnd))) else Modifier)
                        .clickable { onSelectDestination(item.destination) }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(item.icon, item.label, tint = if (selected) JarvisColors.TextPrimary else JarvisColors.TextSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(item.label, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) JarvisColors.TextPrimary else JarvisColors.TextSecondary, fontSize = 9.sp, letterSpacing = 0.2.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            HorizontalDivider(color = JarvisColors.DividerHud, modifier = Modifier.padding(vertical = 2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isDefaultLauncher) JarvisColors.NeonCyan.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable(onClick = onOpenApps)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Apps, "Apps Drawer", tint = JarvisColors.NeonCyan, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text("Apps", style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.NeonCyan, fontSize = 9.sp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun AdaptiveTabletChromeOsRail(
    expanded: Boolean,
    items: List<RailDestinationItem>,
    currentDestination: JarvisDestination,
    powerPolicy: HudPowerPolicy,
    isWakeWordRunning: Boolean,
    isDefaultLauncher: Boolean,
    onSelectDestination: (JarvisDestination) -> Unit,
    onOpenAppDrawer: () -> Unit,
    onCyclePowerMode: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onOpenOnboarding: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(if (expanded) 212.dp else 82.dp)
            .fillMaxHeight()
            .background(JarvisColors.AbyssNavy.copy(alpha = 0.94f))
            .border(1.dp, JarvisColors.BorderBlueDim)
            .padding(horizontal = 10.dp, vertical = 14.dp),
        horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center) {
                JarvisShieldLogo(Modifier.size(34.dp))
                if (expanded) {
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("HUD RAIL", style = MaterialTheme.typography.titleSmall)
                        Text("${powerPolicy.tierDisplayName} • ${powerPolicy.targetVisualFps} FPS", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.5.sp))
                    }
                }
            }
            items.forEach { item ->
                val selected = item.destination == currentDestination
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (selected) Modifier.background(Brush.horizontalGradient(listOf(JarvisColors.CyberRailActiveStart, JarvisColors.CyberRailActiveEnd))) else Modifier)
                        .clickable { onSelectDestination(item.destination) }
                        .padding(horizontal = if (expanded) 12.dp else 0.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
                ) {
                    Icon(item.icon, item.label, tint = if (selected) JarvisColors.TextPrimary else JarvisColors.TextSecondary, modifier = Modifier.size(20.dp))
                    if (expanded) {
                        Spacer(Modifier.width(12.dp))
                        Text(item.label, style = MaterialTheme.typography.labelLarge.copy(color = if (selected) JarvisColors.TextPrimary else JarvisColors.TextSecondary), maxLines = 1)
                    }
                }
            }
            HorizontalDivider(color = JarvisColors.DividerHud, modifier = Modifier.padding(vertical = 6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(JarvisColors.NeonCyan.copy(alpha = 0.12f))
                    .border(1.dp, JarvisColors.BorderCyanSoft, RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenAppDrawer)
                    .padding(horizontal = if (expanded) 12.dp else 0.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
            ) {
                Icon(Icons.Rounded.Apps, "App Drawer", tint = JarvisColors.NeonCyan, modifier = Modifier.size(20.dp))
                if (expanded) {
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("App Drawer", style = MaterialTheme.typography.labelLarge.copy(color = JarvisColors.NeonCyan))
                        if (isDefaultLauncher) Text("Home Launcher Active", style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.NeonEmerald, fontSize = 9.sp))
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonStatusPill(if (expanded) "Wake: ${if (isWakeWordRunning) "ARMED" else "OFF"}" else "Mic", if (isWakeWordRunning) JarvisColors.NeonEmerald else JarvisColors.NeonAmber, Modifier.fillMaxWidth(), onClick = onToggleWakeWord)
            NeonStatusPill(if (expanded) "Power: ${powerPolicy.tierDisplayName}" else "${powerPolicy.targetVisualFps}fps", if (powerPolicy.isPowerSaving) JarvisColors.NeonAmber else JarvisColors.NeonCyan, Modifier.fillMaxWidth(), onClick = onCyclePowerMode)
            NeonStatusPill(if (expanded) "Permissions Wizard" else "Setup", JarvisColors.ElectricBlue, Modifier.fillMaxWidth(), onClick = onOpenOnboarding)
        }
    }
}

@Composable
private fun GreetingHudCard(
    greeting: String,
    callsign: String,
    safeModeActive: Boolean,
    telemetryLine: String?,
    amplitude: Float,
    powerPolicy: HudPowerPolicy,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    CyberGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (safeModeActive) JarvisColors.NeonCrimson else JarvisColors.NeonCyan,
        shape = ChamferedHudShape(bottomEndCut = 16.dp),
        contentPadding = PaddingValues(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 7.dp else 10.dp),
        powerPolicy = powerPolicy,
        onClick = onClick
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(if (compact) 26.dp else 34.dp).clip(RoundedCornerShape(8.dp)).background(JarvisColors.ElectricBlue.copy(alpha = 0.22f)).border(1.dp, JarvisColors.NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Shield, null, tint = JarvisColors.NeonCyan, modifier = Modifier.size(if (compact) 16.dp else 20.dp))
                }
                Spacer(Modifier.width(7.dp))
                Column(Modifier.weight(1f)) {
                    Text(greeting, style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary, fontSize = if (compact) 9.sp else 11.sp), maxLines = 1)
                    Text(callsign, style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall).copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = when {
                        safeModeActive -> "Safe mode engaged. Tap to inspect."
                        !telemetryLine.isNullOrBlank() -> "Your digital world is secure • $telemetryLine"
                        else -> "Your digital world is secure.\nStay alert, stay protected."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary, fontSize = if (compact) 8.5.sp else 10.5.sp, lineHeight = if (compact) 11.sp else 14.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                NeonPulseSparkline(Modifier.width(if (compact) 34.dp else 52.dp).height(16.dp), if (safeModeActive) JarvisColors.NeonCrimson else JarvisColors.NeonCyan, amplitude)
            }
        }
    }
}

@Composable
private fun VoiceAssistantPedestalBanner(
    isWakeWordRunning: Boolean,
    voicePhase: HudVoicePhase,
    wakePhrase: String,
    powerPolicy: HudPowerPolicy,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val accent = when {
        voicePhase == HudVoicePhase.LISTENING -> JarvisColors.NeonCyan
        voicePhase == HudVoicePhase.SPEAKING -> JarvisColors.NeonTeal
        voicePhase == HudVoicePhase.THINKING -> JarvisColors.NeonViolet
        isWakeWordRunning -> JarvisColors.NeonCyan
        else -> JarvisColors.ElectricBlue
    }
    val subline = when (voicePhase) {
        HudVoicePhase.LISTENING -> "LISTENING LIVE • SPEAK NOW"
        HudVoicePhase.THINKING -> "PROCESSING NEURAL REQUEST"
        HudVoicePhase.SPEAKING -> "SPEAKING • TAP TO INTERRUPT"
        HudVoicePhase.ERROR -> "VOICE PIPELINE STANDBY"
        HudVoicePhase.IDLE -> if (isWakeWordRunning) "ALWAYS LISTENING • \"$wakePhrase\"" else "STANDBY • TAP TO ARM WAKE WORD"
    }
    CyberGlassCard(Modifier.fillMaxWidth(), accent, HexPodShape(if (compact) 12.dp else 18.dp), 1.4.dp, contentPadding = PaddingValues(horizontal = if (compact) 14.dp else 22.dp, vertical = if (compact) 6.dp else 8.dp), powerPolicy = powerPolicy, onClick = onClick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = accent, modifier = Modifier.size(if (compact) 12.dp else 15.dp))
                Spacer(Modifier.width(5.dp))
                Text("AI VOICE ASSISTANT", style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = if (compact) 9.5.sp else 12.sp, letterSpacing = 1.1.sp), maxLines = 1)
            }
            Spacer(Modifier.height(2.dp))
            Text(subline.uppercase(), style = MaterialTheme.typography.labelSmall.copy(color = accent, fontSize = if (compact) 7.sp else 8.5.sp, letterSpacing = 0.7.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SystemStatusHudCard(
    score: Float,
    statusText: String,
    subtext: String,
    accentColor: Color,
    metrics: List<SecurityMetricRow>,
    powerPolicy: HudPowerPolicy,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    CyberGlassCard(Modifier.fillMaxWidth(), accentColor, contentPadding = PaddingValues(horizontal = if (compact) 7.dp else 12.dp, vertical = if (compact) 8.dp else 10.dp), powerPolicy = powerPolicy, onClick = onClick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            HudSectionHeader("System Status")
            Spacer(Modifier.height(6.dp))
            SystemStatusShieldGauge(score, statusText, accentColor, powerPolicy = powerPolicy)
            Text(subtext, style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary, fontSize = if (compact) 8.sp else 10.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Spacer(Modifier.height(7.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                metrics.forEach { row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(if (row.healthy) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null, tint = if (row.healthy) JarvisColors.NeonEmerald else JarvisColors.NeonAmber, modifier = Modifier.size(if (compact) 10.dp else 13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(row.label, style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary, fontSize = if (compact) 8.sp else 10.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(row.value, style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.TextPrimary, fontSize = if (compact) 8.sp else 10.5.sp), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveThreatMapCard(
    nodes: List<HudThreatNode>,
    powerPolicy: HudPowerPolicy,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    CyberGlassCard(modifier.fillMaxWidth(), JarvisColors.ElectricBlue, contentPadding = PaddingValues(horizontal = if (compact) 7.dp else 12.dp, vertical = if (compact) 7.dp else 10.dp), powerPolicy = powerPolicy, onClick = onClick) {
        Column(Modifier.fillMaxWidth()) {
            HudSectionHeader("Live Threat Map")
            Spacer(Modifier.height(5.dp))
            LiveThreatMapCanvas(nodes, Modifier.fillMaxWidth().height(if (compact) 58.dp else 88.dp).clip(RoundedCornerShape(8.dp)).background(JarvisColors.AbyssNavy.copy(alpha = 0.72f)), powerPolicy)
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                ThreatLevel.entries.forEach { lvl ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(lvl.color))
                        Spacer(Modifier.width(3.dp))
                        Text(lvl.label, style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary, fontSize = if (compact) 7.5.sp else 9.5.sp), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentActivityHudCard(
    items: List<RecentActivityItem>,
    powerPolicy: HudPowerPolicy,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onSelectItem: (RecentActivityItem) -> Unit
) {
    CyberGlassCard(modifier.fillMaxWidth(), JarvisColors.ElectricBlue, contentPadding = PaddingValues(horizontal = if (compact) 7.dp else 12.dp, vertical = if (compact) 7.dp else 10.dp), powerPolicy = powerPolicy) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)) {
            HudSectionHeader("Recent Activity")
            items.forEach { item ->
                val iconVec = when (item.level) {
                    ThreatLevel.HIGH -> Icons.Rounded.Warning
                    ThreatLevel.MEDIUM -> Icons.Rounded.Lock
                    ThreatLevel.LOW -> Icons.Rounded.CheckCircle
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onSelectItem(item) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(if (compact) 16.dp else 22.dp).clip(CircleShape).background(item.level.color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                        Icon(iconVec, null, tint = item.level.color, modifier = Modifier.size(if (compact) 10.dp else 13.dp))
                    }
                    Spacer(Modifier.width(5.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.TextPrimary, fontSize = if (compact) 8.sp else 10.5.sp, letterSpacing = 0.1.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.subtitle, style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextMuted, fontSize = if (compact) 7.sp else 9.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = JarvisColors.TextMuted, modifier = Modifier.size(if (compact) 11.dp else 14.dp))
                }
            }
        }
    }
}

@Composable
private fun QuickActionsHudPanel(
    powerPolicy: HudPowerPolicy,
    isVisionActive: Boolean,
    onCyclePower: () -> Unit,
    onControlPhone: () -> Unit,
    onSearchNews: () -> Unit,
    onTalkChat: () -> Unit,
    onReminders: () -> Unit,
    onVoiceAssistant: () -> Unit
) {
    CyberGlassCard(Modifier.fillMaxWidth(), JarvisColors.ElectricBlue, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp), powerPolicy = powerPolicy) {
        Column(Modifier.fillMaxWidth()) {
            HudSectionHeader(
                title = "Quick Actions",
                trailing = {
                    NeonStatusPill("${powerPolicy.tierDisplayName} • ${powerPolicy.targetVisualFps} FPS", if (powerPolicy.isPowerSaving) JarvisColors.NeonAmber else JarvisColors.NeonCyan, onClick = onCyclePower)
                }
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonQuickActionTile("Control Phone", if (isVisionActive) "Vision Live" else "Apps • WiFi", Icons.Rounded.PhoneAndroid, JarvisColors.NeonTeal, onControlPhone, Modifier.weight(1f), powerPolicy)
                NeonQuickActionTile("Search News", "Hunter • OSINT", Icons.Rounded.Newspaper, JarvisColors.ElectricBlue, onSearchNews, Modifier.weight(1f), powerPolicy)
                NeonQuickActionTile("Talk & Chat", "Hybrid AI", Icons.Rounded.Forum, JarvisColors.NeonViolet, onTalkChat, Modifier.weight(1f), powerPolicy)
                NeonQuickActionTile("Reminders", "Sheets • Tasks", Icons.Rounded.EventNote, JarvisColors.NeonAmber, onReminders, Modifier.weight(1f), powerPolicy)
                NeonQuickActionTile("Voice Lab", "Wake • TTS", Icons.Rounded.Mic, JarvisColors.NeonIndigo, onVoiceAssistant, Modifier.weight(1f), powerPolicy)
            }
        }
    }
}

@Composable
private fun VoiceWaveformPromptBar(
    assistantName: String,
    caption: String,
    spectrumBars: List<Float>,
    amplitude: Float,
    voicePhase: HudVoicePhase,
    isMuted: Boolean,
    powerPolicy: HudPowerPolicy,
    onStartTalking: () -> Unit,
    onToggleMute: () -> Unit
) {
    val active = voicePhase == HudVoicePhase.LISTENING || voicePhase == HudVoicePhase.SPEAKING
    val ctaAccent = when {
        isMuted -> JarvisColors.NeonCrimson
        active -> JarvisColors.NeonTeal
        else -> JarvisColors.NeonCyan
    }
    CyberGlassCard(Modifier.fillMaxWidth(), ctaAccent, RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp), powerPolicy = powerPolicy) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ReactiveMultiColorWaveform(spectrumBars, amplitude, voicePhase, Modifier.width(56.dp).height(34.dp).clickable(onClick = onToggleMute), 13, powerPolicy)
            Column(Modifier.weight(1f)) {
                Text("Hi ${assistantName.lowercase().replaceFirstChar { it.uppercase() }},", style = MaterialTheme.typography.labelLarge.copy(color = JarvisColors.TextPrimary), maxLines = 1)
                Text(caption, style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ctaAccent.copy(alpha = 0.16f))
                    .border(BorderStroke(1.2.dp, ctaAccent), RoundedCornerShape(50))
                    .clickable(onClick = onStartTalking)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Mic, null, tint = ctaAccent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = when {
                        isMuted -> "Unmute"
                        voicePhase == HudVoicePhase.LISTENING -> "Listening"
                        voicePhase == HudVoicePhase.SPEAKING -> "Stop"
                        else -> "Start Talking"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.TextPrimary, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PowerModeControlStrip(
    powerModeManager: PowerModeManager,
    powerPolicy: HudPowerPolicy,
    autoProtectEnabled: Boolean
) {
    CyberGlassCard(Modifier.fillMaxWidth(), if (powerPolicy.isPowerSaving) JarvisColors.NeonAmber else JarvisColors.NeonCyan, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp), powerPolicy = powerPolicy) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HudSectionHeader(
                title = "Power & Thermal Guard",
                trailing = {
                    NeonStatusPill(if (autoProtectEnabled) "Auto-Protect ON" else "Auto-Protect OFF", if (autoProtectEnabled) JarvisColors.NeonEmerald else JarvisColors.NeonAmber, onClick = { powerModeManager.setAutoProtectEnabled(!autoProtectEnabled) })
                }
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PowerModeTier.entries.forEach { tier ->
                    val selected = tier == powerPolicy.activeTier
                    NeonStatusPill(DataClassFieldParser.formatEnumLabel(tier.name), if (selected) JarvisColors.NeonCyan else JarvisColors.TextMuted, onClick = { powerModeManager.setPowerMode(tier, persist = true) })
                }
            }
            Text("HUD Budget: ${powerPolicy.targetVisualFps} FPS • Safe CPU Threads: ${powerPolicy.safeThreadCount}", style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextMuted))
        }
    }
}

@Composable
private fun JarvisSearchableAppDrawer(
    permissionManager: PermissionManager,
    isDefaultLauncher: Boolean,
    activeForegroundPackage: String,
    isExpandedLayout: Boolean,
    powerPolicy: HudPowerPolicy,
    onOpenSkills: () -> Unit,
    onOpenSetup: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var filterShieldedOnly by remember { mutableStateOf(false) }

    val installedApps by produceState<List<LaunchableAppItem>>(initialValue = emptyList(), key1 = context) {
        value = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }

    val filteredApps = remember(installedApps, searchQuery, filterShieldedOnly) {
        val q = searchQuery.trim().lowercase()
        installedApps.filter { app ->
            (!filterShieldedOnly || app.isPrivacyShielded) &&
                (q.isEmpty() || app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q))
        }
    }

    Box(Modifier.fillMaxSize().background(JarvisColors.DeepSpace.copy(alpha = 0.92f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        CyberGlassCard(Modifier.fillMaxSize(), JarvisColors.NeonCyan, RoundedCornerShape(20.dp), contentPadding = PaddingValues(14.dp), powerPolicy = powerPolicy) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Apps, null, tint = JarvisColors.NeonCyan, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("JARVIS APP LAUNCHER", style = MaterialTheme.typography.titleMedium.copy(color = JarvisColors.NeonCyan, letterSpacing = 1.1.sp))
                            Text(if (isDefaultLauncher) "Home Launcher Active • ${installedApps.size} apps" else "Quick App Drawer • ${installedApps.size} apps", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close Drawer", tint = JarvisColors.TextPrimary) }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search apps or package name...", style = MaterialTheme.typography.bodyMedium.copy(color = JarvisColors.TextMuted)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = JarvisColors.NeonCyan) },
                    trailingIcon = { if (searchQuery.isNotEmpty()) IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Rounded.Close, "Clear", tint = JarvisColors.TextSecondary) } },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = JarvisColors.NeonCyan,
                        unfocusedBorderColor = JarvisColors.BorderCyanSoft,
                        focusedContainerColor = JarvisColors.AbyssNavy.copy(alpha = 0.85f),
                        unfocusedContainerColor = JarvisColors.AbyssNavy.copy(alpha = 0.7f),
                        focusedTextColor = JarvisColors.TextPrimary,
                        unfocusedTextColor = JarvisColors.TextPrimary,
                        cursorColor = JarvisColors.NeonCyan
                    )
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonStatusPill(if (filterShieldedOnly) "Privacy Shielded Only" else "All Apps", if (filterShieldedOnly) JarvisColors.NeonCyan else JarvisColors.NeonEmerald, onClick = { filterShieldedOnly = !filterShieldedOnly })
                    NeonStatusPill(if (isDefaultLauncher) "Default Home Active" else "Set as Home Launcher", if (isDefaultLauncher) JarvisColors.NeonEmerald else JarvisColors.NeonAmber, onClick = { safeLaunchIntent(context, permissionManager.createHomeLauncherSettingsIntent()) })
                    NeonStatusPill("Skill Store", JarvisColors.NeonViolet, onClick = onOpenSkills)
                    NeonStatusPill("Setup Wizard", JarvisColors.ElectricBlue, onClick = onOpenSetup)
                }
                if (activeForegroundPackage.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Last foreground package: $activeForegroundPackage", style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(10.dp))
                if (filteredApps.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(if (installedApps.isEmpty()) "Scanning installed apps..." else "No apps match \"$searchQuery\"", style = MaterialTheme.typography.bodyMedium.copy(color = JarvisColors.TextSecondary))
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isExpandedLayout) 6 else 4),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(JarvisColors.AbyssNavy.copy(alpha = 0.65f))
                                    .border(0.8.dp, if (app.isPrivacyShielded) JarvisColors.NeonCyan.copy(alpha = 0.55f) else JarvisColors.BorderBlueDim, RoundedCornerShape(12.dp))
                                    .clickable {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                                            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            runCatching { context.startActivity(it) }
                                            onDismiss()
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                    if (app.icon != null) {
                                        Image(app.icon, app.label, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                                    } else {
                                        Icon(Icons.Rounded.Apps, app.label, tint = JarvisColors.NeonCyan, modifier = Modifier.size(30.dp))
                                    }
                                    if (app.isPrivacyShielded) {
                                        Box(Modifier.align(Alignment.BottomEnd).size(16.dp).clip(CircleShape).background(JarvisColors.DeepSpace).border(1.dp, JarvisColors.NeonCyan, CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.PrivacyTip, "Privacy Shielded", tint = JarvisColors.NeonCyan, modifier = Modifier.size(10.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(app.label, style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary, fontSize = 10.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun loadLaunchableApps(context: Context): List<LaunchableAppItem> {
    val pm = context.packageManager
    val resolved = runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0) }.getOrDefault(emptyList())
    val seen = HashSet<String>()
    val items = ArrayList<LaunchableAppItem>(resolved.size)
    for (info in resolved) {
        val pkg = info.activityInfo?.packageName ?: continue
        if (pkg == context.packageName || !seen.add(pkg)) continue
        val label = runCatching { info.loadLabel(pm)?.toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg
        val icon = runCatching { info.loadIcon(pm)?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
        items.add(LaunchableAppItem(label, pkg, icon, SecurityHardening.isPackagePrivacyShielded(pkg, emptySet())))
    }
    return items.sortedBy { it.label.lowercase() }
}

private fun safeLaunchIntent(context: Context, intent: Intent) {
    runCatching {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}