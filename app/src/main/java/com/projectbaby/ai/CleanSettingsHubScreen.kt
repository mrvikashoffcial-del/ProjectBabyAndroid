package com.projectbaby.ai

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.projectbaby.ai.BabyMainViewModel
import com.projectbaby.ai.core.AvatarPersonaStore
import com.projectbaby.ai.core.BabyAvatarPersona
import com.projectbaby.ai.core.EncryptedCloudSyncEngine
import com.projectbaby.ai.core.ShadowSpaceManager
import com.projectbaby.ai.ui.theme.HudPowerPolicy
import com.projectbaby.ai.ui.theme.JarvisColors

@Composable
fun JarvisSettingsVaultScreen(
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
    var showAdvancedVault by remember { mutableStateOf(false) }

    if (showAdvancedVault) {
        LegacyAdvancedSettingsVault(
            viewModel = viewModel,
            powerPolicy = powerPolicy,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            onImportGguf = onImportGguf,
            onOpenOnboarding = onOpenOnboarding,
            onOpenSkills = onOpenSkills,
            onOpenVoiceLab = onOpenVoiceLab,
            onBack = { showAdvancedVault = false }
        )
        return
    }

    val context = LocalContext.current
    val activePersona by AvatarPersonaStore.activePersona.collectAsState()
    val cloudSyncEnabled by EncryptedCloudSyncEngine.syncEnabled.collectAsState()
    val activeSpace by ShadowSpaceManager.activeProfile.collectAsState()

    LaunchedEffect(Unit) {
        AvatarPersonaStore.load(context)
        EncryptedCloudSyncEngine.loadState(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(JarvisColors.DeepSpace, JarvisColors.AbyssNavy, JarvisColors.MidnightHud)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = JarvisColors.TextPrimary
                    )
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = JarvisColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            TextButton(onClick = { showAdvancedVault = true }) {
                Text("API & Advanced", color = JarvisColors.NeonCyan)
            }
        }

        // Card 1: Voice & Brain
        SettingsSectionCard(
            title = "1. Voice & Brain",
            subtitle = "आवाज़, भाषा और Gemini API Key",
            icon = Icons.Rounded.Mic
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showAdvancedVault = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.ElectricBlue)
                ) {
                    Text("API Keys", color = JarvisColors.TextPrimary)
                }
                OutlinedButton(
                    onClick = onOpenVoiceLab,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft)
                ) {
                    Text("Voice Lab", color = JarvisColors.TextCyan)
                }
            }
        }

        // Card 2: Appearance, Power & Avatar Persona
        SettingsSectionCard(
            title = "2. Appearance & Power",
            subtitle = "वर्तमान मोड: ${powerPolicy.tierDisplayName}",
            icon = Icons.Rounded.AutoAwesome
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "अवतार पर्सोना चुनें:",
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisColors.TextSecondary
                )
                BabyAvatarPersona.values().forEach { persona ->
                    val selected = activePersona == persona
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) JarvisColors.CyberPanelElevated else JarvisColors.MidnightHud,
                        border = BorderStroke(
                            1.dp,
                            if (selected) JarvisColors.NeonCyan else JarvisColors.DividerHud
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AvatarPersonaStore.select(context, persona) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = persona.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) JarvisColors.NeonCyan else JarvisColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = persona.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = JarvisColors.TextSecondary
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onOpenOnboarding,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft)
                ) {
                    Text("Power Mode बदलें (Saver / Balance / Advance)", color = JarvisColors.TextCyan)
                }
            }
        }

        // Card 3: Privacy & Encrypted Cloud Sync
        SettingsSectionCard(
            title = "3. Privacy & Lock",
            subtitle = "Shadow Space: ${activeSpace.name} · AES-256 बैकअप",
            icon = Icons.Rounded.Lock
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Optional AES-256 Cloud Sync",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisColors.TextPrimary
                        )
                        Text(
                            text = if (cloudSyncEnabled) "चालू (एन्क्रिप्टेड)" else "बंद (केवल लोकल फ़ोन पर)",
                            style = MaterialTheme.typography.bodySmall,
                            color = JarvisColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = cloudSyncEnabled,
                        onCheckedChange = { EncryptedCloudSyncEngine.setSyncEnabled(context, it) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft)
                    ) {
                        Text("Export Backup", color = JarvisColors.TextCyan)
                    }
                    OutlinedButton(
                        onClick = onImportBackup,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft)
                    ) {
                        Text("Import Backup", color = JarvisColors.TextCyan)
                    }
                }
            }
        }

        // Card 4: Optional Power Tools
        SettingsSectionCard(
            title = "4. Optional Power Tools",
            subtitle = "केवल ज़रूरत पड़ने पर चालू करें",
            icon = Icons.Rounded.Build
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSkills,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft)
                    ) {
                        Text("Skills Hub", color = JarvisColors.TextCyan)
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft)
                    ) {
                        Text("Accessibility", color = JarvisColors.TextCyan)
                    }
                }
                Text(
                    text = "Oppo/Vivo टिप: यदि Accessibility टॉगल ग्रे दिखे, तो App Info → ऊपर ⋮ → 'Allow restricted settings' दबाएं।",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisColors.TextMuted
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = JarvisColors.CyberPanelBg,
        border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = JarvisColors.NeonCyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = JarvisColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = JarvisColors.TextSecondary
                    )
                }
            }
            content()
        }
    }
}
