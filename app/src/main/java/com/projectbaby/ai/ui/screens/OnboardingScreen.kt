package com.projectbaby.ai.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.projectbaby.ai.automation.BabyAccessibilityService
import com.projectbaby.ai.automation.BabyNotificationListener
import com.projectbaby.ai.core.BabyFeature
import com.projectbaby.ai.core.CapabilityMatrix
import com.projectbaby.ai.core.DeviceAutoOptimizer
import com.projectbaby.ai.core.DeviceProfile
import com.projectbaby.ai.core.OemSkin
import com.projectbaby.ai.core.PermissionManager
import com.projectbaby.ai.core.PowerModeManager
import com.projectbaby.ai.ui.components.CyberGlassCard
import com.projectbaby.ai.ui.components.DataClassFieldParser
import com.projectbaby.ai.ui.components.HudSectionHeader
import com.projectbaby.ai.ui.components.JarvisCyberBackdrop
import com.projectbaby.ai.ui.components.JarvisShieldLogo
import com.projectbaby.ai.ui.components.NeonProgressBar
import com.projectbaby.ai.ui.components.NeonStatusPill
import com.projectbaby.ai.ui.components.SystemStatusShieldGauge
import com.projectbaby.ai.ui.components.rememberHudPowerPolicy
import com.projectbaby.ai.ui.theme.ChamferedHudShape
import com.projectbaby.ai.ui.theme.HudPowerPolicy
import com.projectbaby.ai.ui.theme.JarvisColors

private const val SHIZUKU_PERMISSION_REQUEST_CODE = 4091

private data class LivePermissionsAudit(
    val runtimePermissions: Map<String, Boolean>,
    val accessibilityEnabled: Boolean,
    val notificationListenerEnabled: Boolean,
    val overlayGranted: Boolean,
    val batteryUnrestricted: Boolean,
    val defaultAssistantActive: Boolean,
    val defaultHomeLauncherActive: Boolean,
    val developerModeEnabled: Boolean
) {
    val runtimeGrantedCount: Int get() = runtimePermissions.values.count { it }
    val runtimeTotalCount: Int get() = runtimePermissions.size
    val allRuntimeGranted: Boolean get() = runtimePermissions.isNotEmpty() && runtimePermissions.values.all { it }
    val coreGrantedCount: Int
        get() = listOf(
            allRuntimeGranted,
            accessibilityEnabled,
            notificationListenerEnabled,
            overlayGranted,
            batteryUnrestricted,
            defaultAssistantActive
        ).count { it }
    val coreTotalCount: Int get() = 6
    val readinessFraction: Float get() = (coreGrantedCount.toFloat() / coreTotalCount.toFloat()).coerceIn(0f, 1f)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    permissionManager: PermissionManager,
    deviceAutoOptimizer: DeviceAutoOptimizer,
    capabilityMatrix: CapabilityMatrix,
    powerModeManager: PowerModeManager,
    onFinished: () -> Unit,
    onSkip: () -> Unit = onFinished,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val powerPolicy = rememberHudPowerPolicy(powerModeManager)
    val permissionSnapshot by permissionManager.status.collectAsState()
    val capabilitySnapshot by capabilityMatrix.snapshot.collectAsState()
    val deviceProfile by deviceAutoOptimizer.profile.collectAsState()
    val accessibilityServiceConnected by BabyAccessibilityService.isConnected.collectAsState()

    var includeOptionalSms by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var restrictedStep1Completed by remember { mutableStateOf(false) }
    var pendingRestrictedStep1Return by remember { mutableStateOf(false) }
    var showRestrictedHelper by remember { mutableStateOf(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) }
    var wizardFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(deviceProfile == null) {
        if (deviceProfile == null) runCatching { deviceAutoOptimizer.scanAndOptimize() }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionManager.refreshStatus()
                capabilityMatrix.refresh()
                if (pendingRestrictedStep1Return) {
                    restrictedStep1Completed = true
                    pendingRestrictedStep1Return = false
                    wizardFeedback = "Step 1 complete — now finish Step 2 to enable Accessibility or Notifications."
                }
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { resultMap ->
        permissionManager.refreshStatus()
        capabilityMatrix.refresh()
        resumeTick++
        wizardFeedback = "Runtime batch updated: ${resultMap.values.count { it }} / ${resultMap.size} granted."
    }

    val audit = remember(permissionSnapshot, accessibilityServiceConnected, includeOptionalSms, resumeTick) {
        evaluateLivePermissionsAudit(context, permissionManager, includeOptionalSms, accessibilityServiceConnected)
    }
    val activeCapabilityCount = remember(capabilitySnapshot, resumeTick) {
        BabyFeature.entries.count { capabilityMatrix.isFeatureActive(it) }
    }
    val totalCapabilityCount = BabyFeature.entries.size

    val detectedOemSkin = remember(deviceProfile) { resolveDetectedOemSkin(deviceProfile) }
    var selectedOemSkin by remember(detectedOemSkin) { mutableStateOf(detectedOemSkin) }
    val oemTipText = remember(selectedOemSkin) { permissionManager.getOemAutoStartTip(selectedOemSkin) }

    val safeStartSettingsIntent: (Intent, String) -> Unit = { targetIntent, fallbackMessage ->
        val launched = runCatching {
            if (context !is Activity) targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(targetIntent)
            true
        }.getOrDefault(false)
        if (!launched) {
            wizardFeedback = fallbackMessage
            runCatching {
                val appDetails = permissionManager.createAppDetailsRestrictedSettingsIntent()
                if (context !is Activity) appDetails.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(appDetails)
            }
        }
    }

    JarvisCyberBackdrop(modifier = modifier, powerPolicy = powerPolicy) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isWideLayout = maxWidth >= 720.dp

            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        JarvisShieldLogo(Modifier.size(34.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "1-TAP PERMISSIONS WIZARD",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = JarvisColors.NeonCyan,
                                    letterSpacing = 1.2.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Live ON_RESUME sync • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                permissionManager.refreshStatus()
                                capabilityMatrix.refresh()
                                resumeTick++
                                wizardFeedback = "Live permission states refreshed."
                            }
                        ) {
                            Icon(Icons.Rounded.Refresh, "Refresh Status", tint = JarvisColors.NeonCyan)
                        }
                        NeonStatusPill("Skip", JarvisColors.TextMuted, onClick = onSkip)
                    }
                }

                AnimatedVisibility(visible = !wizardFeedback.isNullOrBlank()) {
                    CyberGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                        accentColor = JarvisColors.NeonCyan,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        powerPolicy = powerPolicy,
                        onClick = { wizardFeedback = null }
                    ) {
                        Text(
                            text = wizardFeedback.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val leftColumn: @Composable () -> Unit = {
                        ReadinessSummaryCard(audit, activeCapabilityCount, totalCapabilityCount, powerPolicy)
                        RuntimeBatchWizardCard(
                            audit = audit,
                            includeOptionalSms = includeOptionalSms,
                            onToggleOptionalSms = { includeOptionalSms = it },
                            onLaunchBatch = {
                                runtimePermissionsLauncher.launch(
                                    permissionManager.getRuntimePermissionsBatch(includeOptionalSms)
                                )
                            },
                            powerPolicy = powerPolicy
                        )
                        Android13To15RestrictedSettingsCard(
                            expanded = showRestrictedHelper,
                            onToggleExpanded = { showRestrictedHelper = !showRestrictedHelper },
                            step1Completed = restrictedStep1Completed,
                            accessibilityEnabled = audit.accessibilityEnabled,
                            notificationEnabled = audit.notificationListenerEnabled,
                            onLaunchStep1AppInfo = {
                                pendingRestrictedStep1Return = true
                                safeStartSettingsIntent(
                                    permissionManager.createAppDetailsRestrictedSettingsIntent(),
                                    "Open App Info -> 3-dot menu -> Allow restricted settings."
                                )
                            },
                            onLaunchStep2Accessibility = {
                                safeStartSettingsIntent(
                                    permissionManager.createAccessibilitySettingsIntent(),
                                    "Open Accessibility -> Installed Apps -> Project Baby."
                                )
                            },
                            onLaunchStep2Notification = {
                                safeStartSettingsIntent(
                                    permissionManager.createNotificationListenerIntent(),
                                    "Open Notification Access -> Project Baby."
                                )
                            },
                            powerPolicy = powerPolicy
                        )
                    }
                    val rightColumn: @Composable () -> Unit = {
                        SpecialPermissionsMatrixCard(
                            audit = audit,
                            permissionManager = permissionManager,
                            powerPolicy = powerPolicy,
                            onLaunchIntent = safeStartSettingsIntent,
                            onRequestShizuku = {
                                val ok = runCatching {
                                    permissionManager.requestShizukuPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
                                }.getOrDefault(false)
                                wizardFeedback = if (ok) {
                                    "Shizuku permission prompt sent."
                                } else {
                                    "Shizuku service not detected or already granted."
                                }
                            }
                        )
                        OemBatteryGuideCard(
                            detectedOem = detectedOemSkin,
                            selectedOem = selectedOemSkin,
                            oemTipText = oemTipText,
                            batteryUnrestricted = audit.batteryUnrestricted,
                            onSelectOem = { selectedOemSkin = it },
                            onOpenBatteryExempt = {
                                safeStartSettingsIntent(
                                    permissionManager.createIgnoreBatteryOptimizationIntent(),
                                    "Open App Info -> Battery -> Unrestricted."
                                )
                            },
                            onOpenAppInfo = {
                                safeStartSettingsIntent(
                                    permissionManager.createAppDetailsRestrictedSettingsIntent(),
                                    "Unable to open App Info directly."
                                )
                            },
                            powerPolicy = powerPolicy
                        )
                    }

                    if (isWideLayout) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                leftColumn()
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                rightColumn()
                            }
                        }
                    } else {
                        leftColumn()
                        rightColumn()
                    }
                }

                CyberGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    accentColor = if (audit.allRuntimeGranted) JarvisColors.NeonEmerald else JarvisColors.NeonCyan,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    powerPolicy = powerPolicy
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "${audit.coreGrantedCount}/${audit.coreTotalCount} Core Modules Armed",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = if (audit.coreGrantedCount >= 4) JarvisColors.NeonEmerald else JarvisColors.NeonCyan
                                )
                            )
                            Text(
                                text = "$activeCapabilityCount/$totalCapabilityCount Baby capabilities unlocked",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = {
                                permissionManager.refreshStatus()
                                capabilityMatrix.refresh()
                                onFinished()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JarvisColors.NeonCyan,
                                contentColor = JarvisColors.DeepSpace
                            )
                        ) {
                            Text(
                                text = "Launch HUD",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = JarvisColors.DeepSpace,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessSummaryCard(
    audit: LivePermissionsAudit,
    activeCapabilityCount: Int,
    totalCapabilityCount: Int,
    powerPolicy: HudPowerPolicy
) {
    val accent = when {
        audit.readinessFraction >= 0.85f -> JarvisColors.NeonEmerald
        audit.readinessFraction >= 0.5f -> JarvisColors.NeonCyan
        else -> JarvisColors.NeonAmber
    }
    CyberGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = accent,
        shape = ChamferedHudShape(bottomEndCut = 18.dp),
        contentPadding = PaddingValues(14.dp),
        powerPolicy = powerPolicy
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SystemStatusShieldGauge(
                scoreFraction = audit.readinessFraction,
                statusLabel = if (audit.readinessFraction >= 0.85f) "READY" else "SETUP",
                accentColor = accent,
                powerPolicy = powerPolicy
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SYSTEM AUTHORIZATION MATRIX", style = MaterialTheme.typography.titleSmall.copy(color = accent))
                Text(
                    text = "Grant runtime & system permissions below. Status refreshes automatically on ON_RESUME.",
                    style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary)
                )
                NeonProgressBar(audit.readinessFraction, accentColor = accent)
                Text(
                    text = "Core: ${audit.coreGrantedCount}/${audit.coreTotalCount} • Runtime: ${audit.runtimeGrantedCount}/${audit.runtimeTotalCount} • Caps: $activeCapabilityCount/$totalCapabilityCount",
                    style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.TextSecondary)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuntimeBatchWizardCard(
    audit: LivePermissionsAudit,
    includeOptionalSms: Boolean,
    onToggleOptionalSms: (Boolean) -> Unit,
    onLaunchBatch: () -> Unit,
    powerPolicy: HudPowerPolicy
) {
    CyberGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (audit.allRuntimeGranted) JarvisColors.NeonEmerald else JarvisColors.NeonCyan,
        contentPadding = PaddingValues(14.dp),
        powerPolicy = powerPolicy
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HudSectionHeader(
                title = "Step 1 • Runtime Permissions Batch",
                accentColor = if (audit.allRuntimeGranted) JarvisColors.NeonEmerald else JarvisColors.NeonCyan,
                trailing = {
                    NeonStatusPill(
                        label = "${audit.runtimeGrantedCount}/${audit.runtimeTotalCount}",
                        dotColor = if (audit.allRuntimeGranted) JarvisColors.NeonEmerald else JarvisColors.NeonAmber
                    )
                }
            )
            Text(
                text = "Voice wake-word, camera OCR vision, contacts lookup, and hands-free call handling require Android runtime permissions.",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(JarvisColors.AbyssNavy.copy(alpha = 0.7f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Include Optional SMS & Telecom Batch", style = MaterialTheme.typography.labelLarge)
                    Text("Enables busy-call auto-SMS replies via BabyCallManager", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = includeOptionalSms,
                    onCheckedChange = onToggleOptionalSms,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = JarvisColors.DeepSpace,
                        checkedTrackColor = JarvisColors.NeonCyan
                    )
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                audit.runtimePermissions.forEach { (perm, granted) ->
                    NeonStatusPill(
                        label = formatRuntimePermissionName(perm),
                        dotColor = if (granted) JarvisColors.NeonEmerald else JarvisColors.NeonAmber
                    )
                }
            }
            Button(
                onClick = onLaunchBatch,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (audit.allRuntimeGranted) JarvisColors.NeonEmerald else JarvisColors.NeonCyan,
                    contentColor = JarvisColors.DeepSpace
                )
            ) {
                Icon(
                    imageVector = if (audit.allRuntimeGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (audit.allRuntimeGranted) "ALL RUNTIME PERMISSIONS GRANTED" else "1-TAP GRANT RUNTIME PERMISSIONS",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = JarvisColors.DeepSpace,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }
        }
    }
}

@Composable
private fun Android13To15RestrictedSettingsCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    step1Completed: Boolean,
    accessibilityEnabled: Boolean,
    notificationEnabled: Boolean,
    onLaunchStep1AppInfo: () -> Unit,
    onLaunchStep2Accessibility: () -> Unit,
    onLaunchStep2Notification: () -> Unit,
    powerPolicy: HudPowerPolicy
) {
    val bothUnlocked = accessibilityEnabled && notificationEnabled
    val cardAccent = when {
        bothUnlocked -> JarvisColors.NeonEmerald
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> JarvisColors.NeonAmber
        else -> JarvisColors.ElectricBlue
    }
    CyberGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = cardAccent,
        contentPadding = PaddingValues(14.dp),
        powerPolicy = powerPolicy
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (bothUnlocked) Icons.Rounded.VerifiedUser else Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = cardAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("ANDROID 13–15 RESTRICTED SETTINGS", style = MaterialTheme.typography.titleSmall.copy(color = cardAccent))
                        Text(
                            text = if (bothUnlocked) "Unlocked — Accessibility & Notifications active" else "2-Step sideloaded APK unlock guide (API 33–35)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                NeonStatusPill(if (expanded) "Hide" else "Guide", cardAccent, onClick = onToggleExpanded)
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "On Android 13–15, sideloaded APKs show \"Restricted setting\" when enabling Accessibility or Notifications. Complete these 2 steps in order:",
                        style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(JarvisColors.AbyssNavy.copy(alpha = 0.82f))
                            .border(
                                width = 1.dp,
                                color = if (step1Completed || bothUnlocked) JarvisColors.NeonEmerald.copy(alpha = 0.6f) else JarvisColors.NeonAmber.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "STEP 1 • ALLOW RESTRICTED SETTINGS",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (step1Completed || bothUnlocked) JarvisColors.NeonEmerald else JarvisColors.NeonAmber
                            )
                        )
                        Text(
                            text = "1. Tap \"Open App Info\" below.\n2. Tap top-right ⋮ menu -> \"Allow restricted settings\".\n3. Confirm with Fingerprint / PIN, then press Back.",
                            style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary)
                        )
                        OutlinedButton(
                            onClick = onLaunchStep1AppInfo,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, JarvisColors.NeonAmber)
                        ) {
                            Text(
                                text = "1. Open App Info (⋮ -> Allow Restricted Settings)",
                                style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.NeonAmber)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(JarvisColors.AbyssNavy.copy(alpha = 0.82f))
                            .border(
                                width = 1.dp,
                                color = if (bothUnlocked) JarvisColors.NeonEmerald.copy(alpha = 0.6f) else JarvisColors.NeonCyan.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("STEP 2 • ENABLE PROTECTED SERVICES", style = MaterialTheme.typography.labelLarge.copy(color = JarvisColors.NeonCyan))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onLaunchStep2Accessibility,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (accessibilityEnabled) JarvisColors.NeonEmerald else JarvisColors.NeonCyan)
                            ) {
                                Text(
                                    text = if (accessibilityEnabled) "Accessibility ✓" else "2A. Accessibility",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (accessibilityEnabled) JarvisColors.NeonEmerald else JarvisColors.NeonCyan
                                    ),
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = onLaunchStep2Notification,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (notificationEnabled) JarvisColors.NeonEmerald else JarvisColors.NeonCyan)
                            ) {
                                Text(
                                    text = if (notificationEnabled) "Notifications ✓" else "2B. Notifications",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (notificationEnabled) JarvisColors.NeonEmerald else JarvisColors.NeonCyan
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecialPermissionsMatrixCard(
    audit: LivePermissionsAudit,
    permissionManager: PermissionManager,
    powerPolicy: HudPowerPolicy,
    onLaunchIntent: (Intent, String) -> Unit,
    onRequestShizuku: () -> Unit
) {
    CyberGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = JarvisColors.ElectricBlue,
        contentPadding = PaddingValues(14.dp),
        powerPolicy = powerPolicy
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HudSectionHeader("System & Automation Privileges")
            PermissionActionRow(
                icon = Icons.Rounded.AccessibilityNew,
                title = "Accessibility Control Engine",
                description = "Safe UI automation with automatic banking & password shield.",
                granted = audit.accessibilityEnabled,
                actionLabel = "Enable"
            ) {
                onLaunchIntent(permissionManager.createAccessibilitySettingsIntent(), "Open Accessibility -> Project Baby.")
            }
            PermissionActionRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notification Listener & Direct Reply",
                description = "Reads incoming alerts and replies hands-free on command.",
                granted = audit.notificationListenerEnabled,
                actionLabel = "Enable"
            ) {
                onLaunchIntent(permissionManager.createNotificationListenerIntent(), "Open Notification Access -> Project Baby.")
            }
            PermissionActionRow(
                icon = Icons.Rounded.Layers,
                title = "Floating HUD Overlay",
                description = "Displays draggable JARVIS voice orb over other apps.",
                granted = audit.overlayGranted,
                actionLabel = "Allow"
            ) {
                onLaunchIntent(permissionManager.createOverlaySettingsIntent(), "Open Display over other apps -> Project Baby.")
            }
            PermissionActionRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Unrestricted Background Battery",
                description = "Prevents Doze from stopping Wake Word & voice services.",
                granted = audit.batteryUnrestricted,
                actionLabel = "Exempt"
            ) {
                onLaunchIntent(permissionManager.createIgnoreBatteryOptimizationIntent(), "Open Battery -> Unrestricted.")
            }
            PermissionActionRow(
                icon = Icons.Rounded.Assistant,
                title = "Default Digital Assistant",
                description = "Long-press power/home summons Baby Voice Interaction.",
                granted = audit.defaultAssistantActive,
                actionLabel = "Set Default"
            ) {
                onLaunchIntent(permissionManager.createDefaultAssistantIntent(), "Open Default Apps -> Digital Assistant App.")
            }
            PermissionActionRow(
                icon = Icons.Rounded.Home,
                title = "Optional: Home Launcher Mode",
                description = "Replaces default home with JARVIS HUD + App Drawer.",
                granted = audit.defaultHomeLauncherActive,
                actionLabel = "Configure",
                optional = true
            ) {
                onLaunchIntent(permissionManager.createHomeLauncherSettingsIntent(), "Open Default Apps -> Home App.")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(JarvisColors.AbyssNavy.copy(alpha = 0.72f))
                    .border(1.dp, JarvisColors.BorderBlueDim, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(JarvisColors.NeonViolet.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.DeveloperMode, null, tint = JarvisColors.NeonViolet, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Optional Power-User: Shizuku & Dev Mode", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = if (audit.developerModeEnabled) "Developer Options active • Shizuku ready" else "Optional ADB/Shizuku layer for shell automation",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonStatusPill("Request Shizuku", JarvisColors.NeonViolet, onClick = onRequestShizuku)
                        NeonStatusPill(
                            label = "Dev Options",
                            dotColor = if (audit.developerModeEnabled) JarvisColors.NeonEmerald else JarvisColors.TextMuted,
                            onClick = {
                                onLaunchIntent(
                                    permissionManager.createDeveloperOptionsIntent(),
                                    "Enable Developer Options in About Phone -> Build Number x7."
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    optional: Boolean = false,
    onAction: () -> Unit
) {
    val badgeColor = when {
        granted -> JarvisColors.NeonEmerald
        optional -> JarvisColors.ElectricBlue
        else -> JarvisColors.NeonAmber
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(JarvisColors.AbyssNavy.copy(alpha = 0.72f))
            .border(
                width = 1.dp,
                color = if (granted) JarvisColors.NeonEmerald.copy(alpha = 0.45f) else JarvisColors.BorderBlueDim,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onAction)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(badgeColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (granted) Icons.Rounded.CheckCircle else icon, null, tint = badgeColor, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        NeonStatusPill(if (granted) "Active" else actionLabel, badgeColor, onClick = onAction)
    }
}

@Composable
private fun OemBatteryGuideCard(
    detectedOem: OemSkin,
    selectedOem: OemSkin,
    oemTipText: String,
    batteryUnrestricted: Boolean,
    onSelectOem: (OemSkin) -> Unit,
    onOpenBatteryExempt: () -> Unit,
    onOpenAppInfo: () -> Unit,
    powerPolicy: HudPowerPolicy
) {
    CyberGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (batteryUnrestricted) JarvisColors.NeonTeal else JarvisColors.NeonAmber,
        contentPadding = PaddingValues(14.dp),
        powerPolicy = powerPolicy
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HudSectionHeader(
                title = "OEM Battery & Auto-Start Guide",
                trailing = {
                    NeonStatusPill(
                        label = "${Build.MANUFACTURER.uppercase()} • ${DataClassFieldParser.formatEnumLabel(detectedOem.name)}",
                        dotColor = JarvisColors.NeonCyan
                    )
                }
            )
            Text(
                text = "Aggressive OEM task killers can pause background Wake Word detection. Select your ROM skin for exact auto-start & battery steps:",
                style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextSecondary)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OemSkin.entries.forEach { skin ->
                    val selected = skin == selectedOem
                    val label = DataClassFieldParser.formatEnumLabel(skin.name)
                    NeonStatusPill(
                        label = if (skin == detectedOem) "$label (Detected)" else label,
                        dotColor = if (selected) JarvisColors.NeonCyan else JarvisColors.TextMuted,
                        onClick = { onSelectOem(skin) }
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(JarvisColors.CyberPanelElevated.copy(alpha = 0.75f), JarvisColors.AbyssNavy.copy(alpha = 0.85f))
                        )
                    )
                    .border(1.dp, JarvisColors.BorderCyanSoft, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, null, tint = JarvisColors.NeonTeal, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${DataClassFieldParser.formatEnumLabel(selectedOem.name)} Checklist",
                        style = MaterialTheme.typography.labelLarge.copy(color = JarvisColors.NeonTeal)
                    )
                }
                Text(oemTipText, style = MaterialTheme.typography.bodyMedium.copy(color = JarvisColors.TextPrimary))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenBatteryExempt,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, JarvisColors.NeonTeal)
                ) {
                    Text(
                        text = if (batteryUnrestricted) "Battery Exempt ✓" else "Battery Exemption",
                        style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.NeonTeal),
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onOpenAppInfo,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, JarvisColors.ElectricBlue)
                ) {
                    Text(
                        text = "Open App Info",
                        style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.NeonCyan),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun evaluateLivePermissionsAudit(
    context: Context,
    permissionManager: PermissionManager,
    includeOptionalSms: Boolean,
    accessibilityServiceConnected: Boolean
): LivePermissionsAudit {
    val batch = permissionManager.getRuntimePermissionsBatch(includeOptionalSms)
    val runtimeMap = LinkedHashMap<String, Boolean>(batch.size)
    for (perm in batch) {
        runtimeMap[perm] = ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
    val accessibilitySetting = runCatching {
        Settings.Secure.getString(context.contentResolver, "enabled_accessibility_services")
            ?.contains(context.packageName, true) == true
    }.getOrDefault(false)
    val notificationSetting = runCatching {
        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?.contains(context.packageName, true) == true
    }.getOrDefault(false)
    val overlayGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
    val batteryUnrestricted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true
    val assistantActive = runCatching {
        val a = Settings.Secure.getString(context.contentResolver, "assistant").orEmpty()
        val v = Settings.Secure.getString(context.contentResolver, "voice_interaction_service").orEmpty()
        a.contains(context.packageName, true) || v.contains(context.packageName, true)
    }.getOrDefault(false)

    return LivePermissionsAudit(
        runtimePermissions = runtimeMap,
        accessibilityEnabled = accessibilityServiceConnected || accessibilitySetting,
        notificationListenerEnabled = BabyNotificationListener.instance != null || notificationSetting,
        overlayGranted = overlayGranted,
        batteryUnrestricted = batteryUnrestricted,
        defaultAssistantActive = assistantActive,
        defaultHomeLauncherActive = runCatching { permissionManager.isDefaultHomeLauncher() }.getOrDefault(false),
        developerModeEnabled = runCatching { DeviceAutoOptimizer.isDeveloperModeEnabled(context) }.getOrDefault(false)
    )
}

private fun resolveDetectedOemSkin(profile: DeviceProfile?): OemSkin {
    val entries = OemSkin.entries
    profile?.toString()?.let { str -> entries.firstOrNull { str.contains(it.name, true) } }?.let { return it }
    val brand = "${Build.MANUFACTURER} ${Build.BRAND}".uppercase()
    val candidate = when {
        brand.contains("XIAOMI") || brand.contains("REDMI") || brand.contains("POCO") ->
            entries.firstOrNull { it.name.contains("MIUI", true) || it.name.contains("HYPER", true) || it.name.contains("XIAOMI", true) }
        brand.contains("SAMSUNG") ->
            entries.firstOrNull { it.name.contains("ONE", true) || it.name.contains("SAMSUNG", true) }
        brand.contains("ONEPLUS") ->
            entries.firstOrNull { it.name.contains("OXYGEN", true) || it.name.contains("COLOR", true) }
        brand.contains("OPPO") || brand.contains("REALME") ->
            entries.firstOrNull { it.name.contains("COLOR", true) || it.name.contains("REALME", true) }
        brand.contains("VIVO") || brand.contains("IQOO") ->
            entries.firstOrNull { it.name.contains("FUNTOUCH", true) || it.name.contains("ORIGIN", true) || it.name.contains("VIVO", true) }
        brand.contains("HUAWEI") || brand.contains("HONOR") ->
            entries.firstOrNull { it.name.contains("EMUI", true) || it.name.contains("MAGIC", true) || it.name.contains("HUAWEI", true) }
        else ->
            entries.firstOrNull { it.name.contains("STOCK", true) || it.name.contains("AOSP", true) || it.name.contains("PIXEL", true) || it.name.contains("GENERIC", true) }
    }
    return candidate ?: entries.first()
}

private fun formatRuntimePermissionName(permission: String): String =
    when (val short = permission.substringAfterLast('.')) {
        "RECORD_AUDIO" -> "Microphone"
        "CAMERA" -> "Camera"
        "POST_NOTIFICATIONS" -> "Notifications"
        "READ_CONTACTS" -> "Contacts"
        "READ_PHONE_STATE" -> "Phone State"
        "ANSWER_PHONE_CALLS" -> "Answer Calls"
        "CALL_PHONE" -> "Place Calls"
        "ACCESS_FINE_LOCATION" -> "Precise Location"
        "ACCESS_COARSE_LOCATION" -> "Location"
        "BLUETOOTH_CONNECT" -> "Bluetooth"
        "SEND_SMS" -> "Send SMS"
        "READ_SMS" -> "Read SMS"
        "READ_CALL_LOG" -> "Call Log"
        else -> DataClassFieldParser.formatEnumLabel(short)
    }