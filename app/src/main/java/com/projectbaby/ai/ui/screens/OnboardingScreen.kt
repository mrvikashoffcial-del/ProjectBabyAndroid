package com.projectbaby.ai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.projectbaby.ai.core.CapabilityMatrix
import com.projectbaby.ai.core.DeviceAutoOptimizer
import com.projectbaby.ai.core.PermissionManager
import com.projectbaby.ai.core.PowerModeManager
import com.projectbaby.ai.core.PowerModeTier
import com.projectbaby.ai.ui.theme.JarvisColors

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
    val currentPower by powerModeManager.currentConfig.collectAsState()

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val essentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(JarvisColors.DeepSpace, JarvisColors.AbyssNavy, JarvisColors.MidnightHud)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Assistant,
                    contentDescription = null,
                    tint = JarvisColors.NeonCyan,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Project Baby",
                    style = MaterialTheme.typography.titleLarge,
                    color = JarvisColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            TextButton(onClick = onSkip) {
                Text("Skip", color = JarvisColors.TextCyan)
            }
        }

        Text(
            text = "स्मूथ, हल्का और तुरंत तैयार। कोई जटिल सिस्टम सेटिंग या फालतू परमिशन ज़रूरी नहीं है।",
            style = MaterialTheme.typography.bodyMedium,
            color = JarvisColors.TextSecondary
        )

        // Step 1: Essential Mic Permission Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = JarvisColors.CyberPanelBg,
            border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (micGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (micGranted) JarvisColors.NeonEmerald else JarvisColors.NeonCyan
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Voice Microphone (केवल यही ज़रूरी)",
                                style = MaterialTheme.typography.titleSmall,
                                color = JarvisColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (micGranted) "अनुमति चालू है" else "आवाज़ से बात करने के लिए चालू करें",
                                style = MaterialTheme.typography.bodySmall,
                                color = JarvisColors.TextSecondary
                            )
                        }
                    }
                    if (!micGranted) {
                        Button(
                            onClick = {
                                val perms = buildList {
                                    add(Manifest.permission.RECORD_AUDIO)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }.toTypedArray()
                                essentialLauncher.launch(perms)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.ElectricBlue)
                        ) {
                            Text("Allow", color = JarvisColors.TextPrimary)
                        }
                    }
                }
                Text(
                    text = "नोट: Accessibility या Overlay जैसी एडवांस परमिशन पूरी तरह वैकल्पिक हैं—आप बिना उनके भी ऐप चला सकते हैं।",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisColors.TextMuted
                )
            }
        }

        // Step 2: Clean 3-Power-Mode Selector
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = JarvisColors.CyberPanelBg,
            border = BorderStroke(1.dp, JarvisColors.BorderCyanSoft),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = JarvisColors.NeonAmber
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Power & Animation Mode चुनें",
                        style = MaterialTheme.typography.titleSmall,
                        color = JarvisColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                listOf(
                    Triple(PowerModeTier.ECO_STEALTH, "Battery Saver", "एनिमेशन बंद · शून्य अतिरिक्त बैटरी खपत"),
                    Triple(PowerModeTier.NEURAL_BALANCE, "Smart Balance", "30 FPS स्मूथ एनिमेशन और संतुलन"),
                    Triple(PowerModeTier.OVERDRIVE_CORE, "Full Advance", "60 FPS नियॉन कोर व सभी लाइव इफ़ेक्ट्स")
                ).forEach { (tier, title, desc) ->
                    val selected = currentPower.tier == tier
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) JarvisColors.CyberPanelElevated else JarvisColors.MidnightHud,
                        border = BorderStroke(
                            1.dp,
                            if (selected) JarvisColors.NeonCyan else JarvisColors.DividerHud
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { powerModeManager.setPowerMode(tier) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) JarvisColors.NeonCyan else JarvisColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = JarvisColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Button(
            onClick = onFinished,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.ElectricBlue)
        ) {
            Text(
                text = "Start Project Baby",
                style = MaterialTheme.typography.titleMedium,
                color = JarvisColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
