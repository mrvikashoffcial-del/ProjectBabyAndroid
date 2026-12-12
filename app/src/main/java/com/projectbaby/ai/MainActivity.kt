package com.projectbaby.ai

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import com.projectbaby.ai.automation.BabyCallManager
import com.projectbaby.ai.automation.BabyNotificationListener
import com.projectbaby.ai.automation.BusyCallHandlingMode
import com.projectbaby.ai.brain.BrainRoutingMode
import com.projectbaby.ai.brain.CloudProvider
import com.projectbaby.ai.brain.ImpactChoice
import com.projectbaby.ai.brain.PendingImpactWarning
import com.projectbaby.ai.brain.PendingSecurityGate
import com.projectbaby.ai.core.BabyFeature
import com.projectbaby.ai.core.PowerModeTier
import com.projectbaby.ai.security.BiometricGuard
import com.projectbaby.ai.ui.components.CyberGlassCard
import com.projectbaby.ai.ui.components.DataClassFieldParser
import com.projectbaby.ai.ui.components.HudSectionHeader
import com.projectbaby.ai.ui.components.JarvisCyberBackdrop
import com.projectbaby.ai.ui.components.NeonStatusPill
import com.projectbaby.ai.ui.components.ReactiveMultiColorWaveform
import com.projectbaby.ai.ui.components.rememberHudPowerPolicy
import com.projectbaby.ai.ui.components.resolveHudVoicePhase
import com.projectbaby.ai.ui.screens.JarvisDestination
import com.projectbaby.ai.ui.screens.JarvisHomeScreen
import com.projectbaby.ai.ui.screens.OnboardingScreen
import com.projectbaby.ai.ui.theme.HudPowerPolicy
import com.projectbaby.ai.ui.theme.JarvisColors
import com.projectbaby.ai.ui.theme.JarvisTheme
import com.projectbaby.ai.voice.TtsProviderChoice
import com.projectbaby.ai.voice.WakeWordForegroundService

class MainActivity : FragmentActivity() {

    private val viewModel: BabyMainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        setContent {
            val powerPolicy = rememberHudPowerPolicy(viewModel.powerModeManager)
            val screenShielded by viewModel.screenCaptureShielded.collectAsState()

            LaunchedEffect(screenShielded) {
                BiometricGuard.setScreenCaptureShield(this@MainActivity, screenShielded)
            }

            JarvisTheme(powerPolicy = powerPolicy) {
                ProjectBabyAppRoot(
                    activity = this@MainActivity,
                    viewModel = viewModel,
                    powerPolicy = powerPolicy
                )
            }
        }
    }
}

@Composable
private fun ProjectBabyAppRoot(
    activity: FragmentActivity,
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy
) {
    val destination by viewModel.currentDestination.collectAsState()
    val pendingImpact by viewModel.decisionEngine.pendingImpact.collectAsState()
    val pendingSecurity by viewModel.decisionEngine.pendingSecurity.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) viewModel.exportEncryptedBackup(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importEncryptedBackup(uri)
    }

    val importGgufLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importLocalGgufModel(uri, "imported-local-model.gguf")
    }

    // Back button returns cleanly from sub-screens to Home HUD
    BackHandler(enabled = destination != JarvisDestination.HOME && destination != JarvisDestination.ONBOARDING) {
        viewModel.navigateTo(JarvisDestination.HOME)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        androidx.compose.animation.Crossfade(
            targetState = destination,
            animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
            label = "BabyScreenTransition"
        ) { activeDestination ->
            when (activeDestination) {
            JarvisDestination.ONBOARDING -> {
                OnboardingScreen(
                    permissionManager = viewModel.permissionManager,
                    deviceAutoOptimizer = viewModel.deviceAutoOptimizer,
                    capabilityMatrix = viewModel.capabilityMatrix,
                    powerModeManager = viewModel.powerModeManager,
                    onFinished = { viewModel.completeOnboarding() },
                    onSkip = { viewModel.completeOnboarding() }
                )
            }

            JarvisDestination.HOME -> {
                JarvisHomeScreen(
                    powerModeManager = viewModel.powerModeManager,
                    permissionManager = viewModel.permissionManager,
                    deviceAutoOptimizer = viewModel.deviceAutoOptimizer,
                    capabilityMatrix = viewModel.capabilityMatrix,
                    connectivitySwitch = viewModel.connectivitySwitch,
                    watchdog = viewModel.watchdog,
                    vault = viewModel.vault,
                    voicePipelineCoordinator = viewModel.voicePipelineCoordinator,
                    ttsEngine = viewModel.ttsEngine,
                    sttEngine = viewModel.sttEngine,
                    hybridAiBrain = viewModel.hybridAiBrain,
                    personalityStore = viewModel.personalityStore,
                    callManager = viewModel.callManager,
                    visionSheetsEngine = viewModel.visionSheetsEngine,
                    moodMusicEngine = viewModel.moodMusicEngine,
                    skillStoreManager = viewModel.skillStoreManager,
                    auditDao = viewModel.auditDao,
                    currentDestination = destination,
                    onNavigate = { viewModel.navigateTo(it) },
                    onOpenOnboarding = { viewModel.navigateTo(JarvisDestination.ONBOARDING) }
                )
            }

            JarvisDestination.CHAT -> {
                JarvisChatConsoleScreen(
                    viewModel = viewModel,
                    powerPolicy = powerPolicy,
                    onBack = { viewModel.navigateTo(JarvisDestination.HOME) }
                )
            }

            JarvisDestination.SCAN -> {
                JarvisVisionSheetsScreen(
                    viewModel = viewModel,
                    powerPolicy = powerPolicy,
                    onBack = { viewModel.navigateTo(JarvisDestination.HOME) }
                )
            }

            JarvisDestination.NEWS -> {
                JarvisDataHunterScreen(
                    viewModel = viewModel,
                    powerPolicy = powerPolicy,
                    onBack = { viewModel.navigateTo(JarvisDestination.HOME) }
                )
            }

            JarvisDestination.REMINDERS -> {
                JarvisRemindersCommsScreen(
                    viewModel = viewModel,
                    powerPolicy = powerPolicy,
                    onBack = { viewModel.navigateTo(JarvisDestination.HOME) }
                )
            }

            JarvisDestination.REPORTS -> {
                JarvisReportsWatchdogScreen(
                    viewModel = viewModel,
                    powerPolicy = powerPolicy,
                    onBack = { viewModel.navigateTo(JarvisDestination.HOME) }
                )
            }

            JarvisDestination.SKILLS -> {
                JarvisSkillStoreScreen(
                    viewModel = viewModel,
                    powerPolicy = powerPolicy,
                    onBack = { viewModel.navigateTo(JarvisDestination.HOME) }
                )
            }

            JarvisDestination.VOICE_LAB -> {
                JarvisVoiceLabScreen(
                    viewModel = viewModel,
                    powerPolicy = powerPolicy,
                    onBack = { viewModel.navigateTo(JarvisDestination.HOME) }
                )
            }

            JarvisDestination.SETTINGS -> {
                JarvisSettingsVaultScreen(
                    viewModel = viewModel,
                    powerPolicy = powerPolicy,
                    onExportBackup = { exportBackupLauncher.launch("projectbaby-backup.enc") },
                    onImportBackup = { importBackupLauncher.launch(arrayOf("*/*")) },
                    onImportGguf = { importGgufLauncher.launch(arrayOf("*/*")) },
                    onOpenOnboarding = { viewModel.navigateTo(JarvisDestination.ONBOARDING) },
                    onOpenSkills = { viewModel.navigateTo(JarvisDestination.SKILLS) },
                    onOpenVoiceLab = { viewModel.navigateTo(JarvisDestination.VOICE_LAB) },
                    onBack = { viewModel.navigateTo(JarvisDestination.HOME) }
                )
            }
        }
        }

        // Global Status Toast Banner
        if (!statusBanner.isNullOrBlank() && destination != JarvisDestination.HOME) {
            CyberGlassCard(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                accentColor = JarvisColors.NeonCyan,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                powerPolicy = powerPolicy,
                onClick = { viewModel.clearStatusBanner() }
            ) {
                Text(
                    text = statusBanner.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary)
                )
            }
        }

        // Global DecisionEngine Tier B Impact Warning Modal
        pendingImpact?.let { warning ->
            TierBImpactDialog(
                warning = warning,
                onChoose = { choice -> viewModel.decisionEngine.resolveImpactWarning(choice) }
            )
        }

        // Global DecisionEngine Tier C Biometric Security Gate Modal
        pendingSecurity?.let { gate ->
            TierCSecurityGateDialog(
                activity = activity,
                gate = gate,
                onApprove = { viewModel.decisionEngine.resolveSecurityGate(true) },
                onDeny = { viewModel.decisionEngine.resolveSecurityGate(false) }
            )
        }
    }
}

@Composable
private fun SubScreenScaffold(
    title: String,
    subtitle: String,
    powerPolicy: HudPowerPolicy,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    JarvisCyberBackdrop(powerPolicy = powerPolicy) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            CyberGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = JarvisColors.NeonCyan,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                powerPolicy = powerPolicy
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = JarvisColors.NeonCyan
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title.uppercase(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = JarvisColors.NeonCyan,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.1.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    trailing?.invoke()
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                content()
            }
        }
    }
}

@Composable
private fun JarvisChatConsoleScreen(
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy,
    onBack: () -> Unit
) {
    val messages by viewModel.chatMessages.collectAsState()
    val isBusy by viewModel.isBrainBusy.collectAsState()
    val activeModel by viewModel.hybridAiBrain.activeModelStatus.collectAsState()
    val routingMode by viewModel.hybridAiBrain.routingMode.collectAsState()
    val pipelineState by viewModel.voicePipelineCoordinator.pipelineState.collectAsState()
    val liveSpectrum by WakeWordForegroundService.liveSpectrum.collectAsState()
    val liveAmplitude by WakeWordForegroundService.liveAmplitude.collectAsState()
    var inputText by remember { mutableStateOf("") }

    SubScreenScaffold(
        title = "Hybrid AI Neural Chat",
        subtitle = "$activeModel • ${DataClassFieldParser.formatEnumLabel(routingMode.name)}",
        powerPolicy = powerPolicy,
        onBack = onBack
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BrainRoutingMode.entries.forEach { mode ->
                    val selected = mode == routingMode
                    NeonStatusPill(
                        label = DataClassFieldParser.formatEnumLabel(mode.name),
                        dotColor = if (selected) JarvisColors.NeonCyan else JarvisColors.TextMuted,
                        onClick = { viewModel.setBrainRouting(mode) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isFromUser) Arrangement.End else Arrangement.Start
                    ) {
                        CyberGlassCard(
                            modifier = Modifier.fillMaxWidth(0.86f),
                            accentColor = if (msg.isFromUser) JarvisColors.ElectricBlue else JarvisColors.NeonCyan,
                            contentPadding = PaddingValues(10.dp),
                            powerPolicy = powerPolicy
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = msg.sourceLabel.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (msg.isFromUser) JarvisColors.ElectricBlue else JarvisColors.NeonCyan
                                    )
                                )
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = JarvisColors.TextPrimary)
                                )
                            }
                        }
                    }
                }
            }

            CyberGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = JarvisColors.NeonCyan,
                contentPadding = PaddingValues(8.dp),
                powerPolicy = powerPolicy
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReactiveMultiColorWaveform(
                        spectrumBars = liveSpectrum,
                        amplitude = liveAmplitude,
                        voicePhase = resolveHudVoicePhase(pipelineState),
                        powerPolicy = powerPolicy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Ask Baby anything...") },
                            singleLine = true,
                            colors = hudTextFieldColors()
                        )
                        IconButton(
                            onClick = { viewModel.voicePipelineCoordinator.bargeInAndListen() }
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Voice Input", tint = JarvisColors.NeonCyan)
                        }
                        IconButton(
                            enabled = !isBusy && inputText.isNotBlank(),
                            onClick = {
                                val toSend = inputText
                                inputText = ""
                                viewModel.sendTextPrompt(toSend, speakReply = false)
                            }
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = "Send", tint = JarvisColors.NeonEmerald)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisVisionSheetsScreen(
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isVisionActive by viewModel.visionSheetsEngine.isVisionActive.collectAsState()
    val lastOcrText by viewModel.visionSheetsEngine.lastOcrText.collectAsState()
    val motionDetected by viewModel.visionSheetsEngine.motionDetected.collectAsState()
    val sheet by viewModel.visionSheetsEngine.sheet.collectAsState()
    var ocrDraft by remember { mutableStateOf("") }

    val sheetTitle = DataClassFieldParser.extractString(sheet, "title", "name") ?: "Mini-Sheet Workspace"
    val numericTotals = remember(sheet) { runCatching { sheet.computeNumericColumnTotals() }.getOrDefault(emptyMap()) }

    SubScreenScaffold(
        title = "Vision OCR & Mini-Sheets",
        subtitle = if (isVisionActive) "Vision Active • Motion: $motionDetected" else "Offline ML Kit OCR + CSV Sheets",
        powerPolicy = powerPolicy,
        onBack = onBack,
        trailing = {
            IconButton(
                onClick = {
                    viewModel.exportSheetCsvIntent()
                        .onSuccess { intent ->
                            runCatching { context.startActivity(Intent.createChooser(intent, "Export Sheet CSV")) }
                        }
                        .onFailure { viewModel.postStatusBanner("CSV export failed: ${it.localizedMessage}") }
                }
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Export CSV", tint = JarvisColors.NeonCyan)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CyberGlassCard(accentColor = JarvisColors.NeonTeal, powerPolicy = powerPolicy) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Live Vision Pipeline", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (motionDetected) "Motion detected in 64x48 delta scanner" else "Ready for offline OCR & table extraction",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = isVisionActive,
                        onCheckedChange = { viewModel.visionSheetsEngine.setVisionActive(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = JarvisColors.NeonTeal)
                    )
                }
            }

            CyberGlassCard(accentColor = JarvisColors.ElectricBlue, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Import OCR Lines Into Sheet")
                    OutlinedTextField(
                        value = ocrDraft,
                        onValueChange = { ocrDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Paste or edit OCR text lines (comma/tab separated)...") },
                        minLines = 3,
                        colors = hudTextFieldColors()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val src = ocrDraft.ifBlank { lastOcrText }
                                if (src.isNotBlank()) {
                                    viewModel.visionSheetsEngine.importOcrLinesIntoSheet(src)
                                    viewModel.postStatusBanner("Imported lines into $sheetTitle.")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.NeonCyan, contentColor = JarvisColors.DeepSpace)
                        ) {
                            Text("Parse to Sheet")
                        }
                        OutlinedButton(
                            onClick = { viewModel.visionSheetsEngine.addRow(null) },
                            border = BorderStroke(1.dp, JarvisColors.NeonCyan)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Row", color = JarvisColors.NeonCyan)
                        }
                    }
                }
            }

            CyberGlassCard(accentColor = JarvisColors.NeonAmber, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudSectionHeader(sheetTitle, accentColor = JarvisColors.NeonAmber)
                    Text(
                        text = sheet.toString(),
                        style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary)
                    )
                    if (numericTotals.isNotEmpty()) {
                        Text(
                            text = "Column Totals: ${numericTotals.entries.joinToString { "Col ${it.key + 1} = ${"%.2f".format(it.value)}" }}",
                            style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.NeonEmerald)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisDataHunterScreen(
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy,
    onBack: () -> Unit
) {
    val result by viewModel.hunterResult.collectAsState()
    val busy by viewModel.isHunterBusy.collectAsState()
    var query by remember { mutableStateOf("") }
    val queuedCount = remember(result, busy) { viewModel.dataHunterEngine.getQueuedTasks().size }

    SubScreenScaffold(
        title = "Data Hunter & OSINT",
        subtitle = "Web Search • Lead Extraction • Domain Intel • Queued: $queuedCount",
        powerPolicy = powerPolicy,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CyberGlassCard(accentColor = JarvisColors.ElectricBlue, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Enter search topic, domain (example.com), or URL...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = JarvisColors.NeonCyan) },
                        colors = hudTextFieldColors()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !busy && query.isNotBlank(),
                            onClick = { viewModel.runWebSearch(query) },
                            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.NeonCyan, contentColor = JarvisColors.DeepSpace)
                        ) { Text("Web Search") }
                        OutlinedButton(
                            enabled = !busy && query.isNotBlank(),
                            onClick = { viewModel.runDomainOsint(query) },
                            border = BorderStroke(1.dp, JarvisColors.ElectricBlue)
                        ) { Text("Domain OSINT", color = JarvisColors.NeonCyan) }
                        OutlinedButton(
                            enabled = !busy && query.isNotBlank(),
                            onClick = { viewModel.runLeadExtraction(query) },
                            border = BorderStroke(1.dp, JarvisColors.NeonTeal)
                        ) { Text("Extract Leads", color = JarvisColors.NeonTeal) }
                    }
                }
            }

            if (busy) {
                CyberGlassCard(accentColor = JarvisColors.NeonAmber, powerPolicy = powerPolicy) {
                    Text("Hunting public intelligence...", style = MaterialTheme.typography.labelLarge)
                }
            }

            result?.let { hunterData ->
                CyberGlassCard(accentColor = JarvisColors.NeonCyan, powerPolicy = powerPolicy) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HudSectionHeader("Intelligence Output")
                        Text(
                            text = DataClassFieldParser.extractString(hunterData, "summary", "content", "report")
                                ?: hunterData.toString(),
                            style = MaterialTheme.typography.bodyMedium.copy(color = JarvisColors.TextPrimary)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisRemindersCommsScreen(
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy,
    onBack: () -> Unit
) {
    val notifications by BabyNotificationListener.recentNotifications.collectAsState()
    val busyCallMode by viewModel.callManager.busyMode.collectAsState()
    val emails by viewModel.emailSummaries.collectAsState()
    val callerSummary = remember { viewModel.callManager.describeLatestCaller() }

    SubScreenScaffold(
        title = "Comms, Calls & Inbox",
        subtitle = "Notifications (${notifications.size}) • Busy Call Guard • Inbox",
        powerPolicy = powerPolicy,
        onBack = onBack,
        trailing = {
            IconButton(onClick = { viewModel.refreshEmailSummaries() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Sync Inbox", tint = JarvisColors.NeonCyan)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CyberGlassCard(accentColor = JarvisColors.NeonAmber, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Busy Call Handling Mode", accentColor = JarvisColors.NeonAmber)
                    Text(callerSummary, style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BusyCallHandlingMode.entries.forEach { mode ->
                            NeonStatusPill(
                                label = DataClassFieldParser.formatEnumLabel(mode.name),
                                dotColor = if (mode == busyCallMode) JarvisColors.NeonEmerald else JarvisColors.TextMuted,
                                onClick = { viewModel.callManager.setBusyMode(mode) }
                            )
                        }
                    }
                }
            }

            CyberGlassCard(accentColor = JarvisColors.NeonCyan, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudSectionHeader("Captured Notifications (${notifications.size})")
                    if (notifications.isEmpty()) {
                        Text("No notifications captured yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        notifications.take(8).forEach { n ->
                            val title = DataClassFieldParser.extractString(n, "title", "appName") ?: "Notification"
                            val text = DataClassFieldParser.extractString(n, "text", "body", "content") ?: n.toString()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(JarvisColors.AbyssNavy.copy(alpha = 0.7f))
                                    .padding(8.dp)
                            ) {
                                Text(title, style = MaterialTheme.typography.labelLarge)
                                Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            CyberGlassCard(accentColor = JarvisColors.ElectricBlue, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudSectionHeader("Inbox Summary (${emails.size})")
                    if (emails.isEmpty()) {
                        Text("Tap refresh above to fetch inbox summary (requires Vault email credentials).", style = MaterialTheme.typography.bodySmall)
                    } else {
                        emails.forEach { item ->
                            val subject = DataClassFieldParser.extractString(item, "subject", "title") ?: "Email"
                            val from = DataClassFieldParser.extractString(item, "from", "sender") ?: ""
                            Text("$subject • $from", style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisReportsWatchdogScreen(
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy,
    onBack: () -> Unit
) {
    val events by viewModel.watchdog.events.collectAsState()
    val safeMode by viewModel.watchdog.safeModeActive.collectAsState()
    val logTail by viewModel.watchdogLogTail.collectAsState()
    val capSnapshot by viewModel.capabilityMatrix.snapshot.collectAsState()

    SubScreenScaffold(
        title = "Watchdog & Capability Matrix",
        subtitle = "Events: ${events.size} • Safe Mode: ${if (safeMode) "ACTIVE" else "OFF"}",
        powerPolicy = powerPolicy,
        onBack = onBack,
        trailing = {
            NeonStatusPill(
                label = "Trim Caches",
                dotColor = JarvisColors.NeonTeal,
                onClick = { viewModel.trimCachesAndRefreshLogs() }
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (safeMode) {
                CyberGlassCard(accentColor = JarvisColors.NeonCrimson, powerPolicy = powerPolicy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Safe Mode is currently active.", style = MaterialTheme.typography.labelLarge)
                        NeonStatusPill(
                            label = "Exit Safe Mode",
                            dotColor = JarvisColors.NeonEmerald,
                            onClick = { viewModel.watchdog.exitSafeMode() }
                        )
                    }
                }
            }

            // Live Capability Matrix Switches
            CyberGlassCard(accentColor = JarvisColors.NeonCyan, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudSectionHeader("Capability Matrix (${BabyFeature.entries.count { viewModel.capabilityMatrix.isFeatureActive(it) }}/${BabyFeature.entries.size} Active)")
                    BabyFeature.entries.forEach { feature ->
                        val enabled = remember(capSnapshot) { viewModel.capabilityMatrix.isUserEnabled(feature) }
                        val active = remember(capSnapshot) { viewModel.capabilityMatrix.isFeatureActive(feature) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(DataClassFieldParser.formatEnumLabel(feature.name), style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = if (active) "Active & Armed" else "Paused / Missing Privilege",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = if (active) JarvisColors.NeonEmerald else JarvisColors.TextMuted
                                    )
                                )
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { viewModel.capabilityMatrix.setFeatureEnabled(feature, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = JarvisColors.NeonCyan)
                            )
                        }
                    }
                }
            }

            // Watchdog Error Log Tail
            CyberGlassCard(accentColor = JarvisColors.ElectricBlue, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudSectionHeader("Self-Heal Error Log Tail")
                    Text(
                        text = logTail.ifBlank { "No watchdog errors logged. All subsystems nominal." },
                        style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary)
                    )
                }
            }
        }
    }
}

@Composable
private fun JarvisSkillStoreScreen(
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy,
    onBack: () -> Unit
) {
    val installedSkills by viewModel.skillStoreManager.installedSkills.collectAsState()
    val repoResults by viewModel.repoSearchResults.collectAsState()
    var searchQuery by remember { mutableStateOf("") }

    SubScreenScaffold(
        title = "Autonomous Skill Store",
        subtitle = "${installedSkills.size} Installed Skills • GitHub Search & Termux Guard",
        powerPolicy = powerPolicy,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CyberGlassCard(accentColor = JarvisColors.NeonViolet, powerPolicy = powerPolicy) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Search GitHub skills...") },
                        colors = hudTextFieldColors()
                    )
                    Button(
                        onClick = { viewModel.searchSkills(searchQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.NeonViolet)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search")
                    }
                }
            }

            if (repoResults.isNotEmpty()) {
                CyberGlassCard(accentColor = JarvisColors.NeonCyan, powerPolicy = powerPolicy) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HudSectionHeader("GitHub Results (${repoResults.size})")
                        repoResults.take(8).forEach { repo ->
                            val name = DataClassFieldParser.extractString(repo, "fullName", "name") ?: "Skill Repo"
                            val desc = DataClassFieldParser.extractString(repo, "description") ?: ""
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(desc, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { viewModel.installSkill(repo) }) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Install Skill", tint = JarvisColors.NeonEmerald)
                                }
                            }
                        }
                    }
                }
            }

            CyberGlassCard(accentColor = JarvisColors.ElectricBlue, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Installed Skills (${installedSkills.size})")
                    if (installedSkills.isEmpty()) {
                        Text("No skills installed yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        installedSkills.forEach { skill ->
                            val slug = DataClassFieldParser.extractString(skill, "slug", "id", "name") ?: skill.toString()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(slug, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.removeSkill(slug) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove Skill", tint = JarvisColors.NeonCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisVoiceLabScreen(
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val wakeRunning by WakeWordForegroundService.isRunning.collectAsState()
    val wakePhrase by WakeWordForegroundService.wakePhrase.collectAsState()
    val rejectedCount by WakeWordForegroundService.rejectedVoiceCount.collectAsState()
    val selectedTts by viewModel.ttsEngine.selectedProvider.collectAsState()
    val ttsLabel by viewModel.ttsEngine.activeEngineLabel.collectAsState()
    val voiceprintEnrolled by viewModel.voiceprintVerifier.isEnrolled.collectAsState()
    val voiceprintLocked by viewModel.voiceprintVerifier.lockEnabled.collectAsState()
    var phraseInput by remember(wakePhrase) { mutableStateOf(wakePhrase) }

    SubScreenScaffold(
        title = "Voice Lab & Biometric Lock",
        subtitle = "TTS: $ttsLabel • Rejected Spoofs: $rejectedCount",
        powerPolicy = powerPolicy,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CyberGlassCard(accentColor = JarvisColors.NeonCyan, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Always-On Wake Word Service")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (wakeRunning) "Foreground Wake Engine ARMED" else "Wake Engine Standby",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Switch(
                            checked = wakeRunning,
                            onCheckedChange = { enable ->
                                runCatching {
                                    if (enable) WakeWordForegroundService.start(context)
                                    else WakeWordForegroundService.stop(context)
                                }
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = JarvisColors.NeonEmerald)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = phraseInput,
                            onValueChange = { phraseInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Wake Phrase") },
                            colors = hudTextFieldColors()
                        )
                        Button(
                            onClick = {
                                WakeWordForegroundService.updateWakePhrase(context, phraseInput.trim())
                                viewModel.postStatusBanner("Wake phrase updated.")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.NeonCyan, contentColor = JarvisColors.DeepSpace)
                        ) { Text("Save") }
                    }
                }
            }

            CyberGlassCard(accentColor = JarvisColors.NeonViolet, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Female Neural TTS Provider", accentColor = JarvisColors.NeonViolet)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TtsProviderChoice.entries.forEach { choice ->
                            NeonStatusPill(
                                label = DataClassFieldParser.formatEnumLabel(choice.name),
                                dotColor = if (choice == selectedTts) JarvisColors.NeonViolet else JarvisColors.TextMuted,
                                onClick = { viewModel.ttsEngine.setProvider(choice) }
                            )
                        }
                    }
                }
            }

            CyberGlassCard(accentColor = JarvisColors.NeonTeal, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Voiceprint Speaker Lock", accentColor = JarvisColors.NeonTeal)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (voiceprintEnrolled) "Voiceprint Enrolled" else "Not Enrolled",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text("Reject non-owner wake activations automatically", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = voiceprintLocked,
                            onCheckedChange = { viewModel.voiceprintVerifier.setLockEnabled(it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = JarvisColors.NeonTeal)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LegacyAdvancedSettingsVault(
    viewModel: BabyMainViewModel,
    powerPolicy: HudPowerPolicy,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onImportGguf: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenSkills: () -> Unit,
    onOpenVoiceLab: () -> Unit,
    onBack: () -> Unit
) {
    val preferredProvider by viewModel.hybridAiBrain.preferredProvider.collectAsState()
    val localStatus by viewModel.localLlamaBridge.status.collectAsState()
    val screenShielded by viewModel.screenCaptureShielded.collectAsState()
    val autoProtect by viewModel.powerModeManager.autoProtectEnabled.collectAsState()
    var apiKeyInput by remember { mutableStateOf("") }

    SubScreenScaffold(
        title = "Settings & Zero-Trust Vault",
        subtitle = "${viewModel.vault.getConfiguredProviderCount()} Encrypted Providers • ${powerPolicy.tierDisplayName}",
        powerPolicy = powerPolicy,
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Quick Links
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeonStatusPill("Permissions Wizard", JarvisColors.NeonCyan, onClick = onOpenOnboarding)
                NeonStatusPill("Skill Store", JarvisColors.NeonViolet, onClick = onOpenSkills)
                NeonStatusPill("Voice Lab", JarvisColors.NeonTeal, onClick = onOpenVoiceLab)
            }

            // Zero-Trust Vault API Key Entry
            CyberGlassCard(accentColor = JarvisColors.NeonCyan, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Zero-Trust API Key Vault")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CloudProvider.entries.forEach { provider ->
                            NeonStatusPill(
                                label = DataClassFieldParser.formatEnumLabel(provider.name),
                                dotColor = if (provider == preferredProvider) JarvisColors.NeonCyan else JarvisColors.TextMuted,
                                onClick = { viewModel.setPreferredCloudProvider(provider) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            placeholder = { Text("Enter ${DataClassFieldParser.formatEnumLabel(preferredProvider.name)} API key") },
                            colors = hudTextFieldColors()
                        )
                        Button(
                            enabled = apiKeyInput.isNotBlank(),
                            onClick = {
                                viewModel.saveApiKeyToVault(preferredProvider, apiKeyInput)
                                apiKeyInput = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.NeonCyan, contentColor = JarvisColors.DeepSpace)
                        ) { Text("Store") }
                    }
                }
            }

            // Local Offline LLM & Encrypted Backup
            CyberGlassCard(accentColor = JarvisColors.ElectricBlue, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Offline GGUF Model & Encrypted Backup")
                    Text(
                        text = localStatus.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onImportGguf,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, JarvisColors.NeonCyan)
                        ) { Text("Import GGUF", color = JarvisColors.NeonCyan, maxLines = 1) }
                        OutlinedButton(
                            onClick = onExportBackup,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, JarvisColors.NeonEmerald)
                        ) { Text("Export Vault", color = JarvisColors.NeonEmerald, maxLines = 1) }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, JarvisColors.NeonAmber)
                        ) { Text("Restore", color = JarvisColors.NeonAmber, maxLines = 1) }
                    }
                }
            }

            // Power Mode & Security Hardening
            CyberGlassCard(accentColor = JarvisColors.NeonTeal, powerPolicy = powerPolicy) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSectionHeader("Power Tier & Privacy Shield", accentColor = JarvisColors.NeonTeal)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PowerModeTier.entries.forEach { tier ->
                            NeonStatusPill(
                                label = DataClassFieldParser.formatEnumLabel(tier.name),
                                dotColor = if (tier == powerPolicy.activeTier) JarvisColors.NeonCyan else JarvisColors.TextMuted,
                                onClick = { viewModel.powerModeManager.setPowerMode(tier, persist = true) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Thermal & Battery Auto-Protect", style = MaterialTheme.typography.labelLarge)
                        Switch(
                            checked = autoProtect,
                            onCheckedChange = { viewModel.powerModeManager.setAutoProtectEnabled(it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = JarvisColors.NeonTeal)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Screen Capture Shield (FLAG_SECURE)", style = MaterialTheme.typography.labelLarge)
                        Switch(
                            checked = screenShielded,
                            onCheckedChange = { viewModel.setScreenCaptureShield(it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = JarvisColors.NeonCrimson)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TierBImpactDialog(
    warning: PendingImpactWarning,
    onChoose: (ImpactChoice) -> Unit
) {
    val title = DataClassFieldParser.extractString(warning, "title") ?: "Resource Impact Warning"
    val sizeMb = DataClassFieldParser.extractInt(warning, "sizeMb")
    val ramMb = DataClassFieldParser.extractInt(warning, "estimatedRamMb")
    val lighter = DataClassFieldParser.extractString(warning, "lighterAlternativeLabel")

    AlertDialog(
        onDismissRequest = {
            val cancelChoice = ImpactChoice.entries.firstOrNull {
                it.name.contains("CANCEL", true) || it.name.contains("DENY", true) || it.name.contains("ABORT", true)
            } ?: ImpactChoice.entries.last()
            onChoose(cancelChoice)
        },
        containerColor = JarvisColors.CyberPanelBg,
        icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = JarvisColors.NeonAmber) },
        title = { Text(title, color = JarvisColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = buildString {
                        if (sizeMb != null) append("Estimated storage: ${sizeMb} MB\n")
                        if (ramMb != null) append("Estimated RAM: ${ramMb} MB\n")
                        if (!lighter.isNullOrBlank()) append("Lighter option: $lighter")
                    }.ifBlank { warning.toString() },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ImpactChoice.entries.forEach { choice ->
                    TextButton(onClick = { onChoose(choice) }) {
                        Text(
                            text = DataClassFieldParser.formatEnumLabel(choice.name),
                            color = JarvisColors.NeonCyan
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun TierCSecurityGateDialog(
    activity: FragmentActivity,
    gate: PendingSecurityGate,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    val title = DataClassFieldParser.extractString(gate, "actionTitle", "title") ?: "Security Approval Required"
    val details = DataClassFieldParser.extractString(gate, "details", "description") ?: gate.toString()
    var bioError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDeny,
        containerColor = JarvisColors.CyberPanelBg,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = JarvisColors.NeonCrimson) },
        title = { Text(title, color = JarvisColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(details, style = MaterialTheme.typography.bodyMedium)
                if (!bioError.isNullOrBlank()) {
                    Text(bioError.orEmpty(), style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.NeonCrimson))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDeny) {
                Text("Deny", color = JarvisColors.NeonCrimson)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (BiometricGuard.isDeviceAuthenticationAvailable(activity)) {
                        BiometricGuard.authenticate(
                            activity = activity,
                            title = title,
                            subtitle = "Verify identity to authorize sensitive Baby action",
                            onAuthenticated = onApprove,
                            onDenied = { reason -> bioError = reason }
                        )
                    } else {
                        onApprove()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.NeonEmerald, contentColor = JarvisColors.DeepSpace)
            ) {
                Text("Authorize")
            }
        }
    )
}

@Composable
private fun hudTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = JarvisColors.NeonCyan,
    unfocusedBorderColor = JarvisColors.BorderCyanSoft,
    focusedContainerColor = JarvisColors.AbyssNavy.copy(alpha = 0.85f),
    unfocusedContainerColor = JarvisColors.AbyssNavy.copy(alpha = 0.7f),
    focusedTextColor = JarvisColors.TextPrimary,
    unfocusedTextColor = JarvisColors.TextPrimary,
    cursorColor = JarvisColors.NeonCyan
)