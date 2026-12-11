package com.projectbaby.ai.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectbaby.ai.core.PowerModeConfig
import com.projectbaby.ai.core.PowerModeManager
import com.projectbaby.ai.core.PowerModeTier
import com.projectbaby.ai.ui.theme.HudPowerPolicy
import com.projectbaby.ai.ui.theme.JarvisColors
import com.projectbaby.ai.ui.theme.LocalHudPowerPolicy
import com.projectbaby.ai.voice.VoicePipelineState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class HudVoicePhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

fun resolveHudVoicePhase(state: VoicePipelineState): HudVoicePhase {
    val label = state.toString().uppercase()
    return when {
        label.contains("LISTEN") || label.contains("WAKE") || label.contains("RECORD") -> HudVoicePhase.LISTENING
        label.contains("THINK") || label.contains("PROCESS") || label.contains("PLAN") -> HudVoicePhase.THINKING
        label.contains("SPEAK") || label.contains("TTS") || label.contains("TALK") -> HudVoicePhase.SPEAKING
        label.contains("ERR") || label.contains("FAIL") -> HudVoicePhase.ERROR
        else -> HudVoicePhase.IDLE
    }
}

fun resolveHudPowerPolicy(
    powerModeManager: PowerModeManager,
    currentConfig: PowerModeConfig
): HudPowerPolicy {
    val entries = PowerModeTier.entries
    val matchedTier = entries.firstOrNull { powerModeManager.configFor(it) == currentConfig }
        ?: entries.firstOrNull { currentConfig.toString().contains(it.name, ignoreCase = true) }

    val tierName = matchedTier?.name?.uppercase().orEmpty()
    val configStr = currentConfig.toString()
    val explicitFps = Regex("""(?i)(?:targetVisualFps|visualFps|hudFps|animationFps|fps)\s*=\s*(\d+)""")
        .find(configStr)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8, 120)
    val explicitAnimDisabled = Regex("""(?i)(?:enableAnimations|animationsEnabled|hudGlowEnabled|glowEnabled)\s*=\s*false""")
        .containsMatchIn(configStr)

    val isExtremeSaver = tierName.contains("ULTRA") ||
        tierName.contains("SURVIVAL") ||
        tierName.contains("EXTREME") ||
        tierName.contains("MIN") ||
        (tierName.contains("BATTERY") && tierName.contains("SAVER"))
    val isSaver = isExtremeSaver ||
        tierName.contains("ECO") ||
        tierName.contains("SAVER") ||
        tierName.contains("LOW") ||
        tierName.contains("LITE")
    val isMaxPerf = !isSaver && (
        tierName.contains("MAX") ||
            tierName.contains("TURBO") ||
            tierName.contains("HIGH") ||
            tierName.contains("PERF") ||
            tierName.contains("BOOST") ||
            tierName.contains("OVERDRIVE")
        )

    val baseFps = when {
        isExtremeSaver -> 15
        isSaver -> 24
        isMaxPerf -> 60
        else -> 30
    }

    return HudPowerPolicy(
        activeTier = matchedTier,
        tierDisplayName = matchedTier?.let { DataClassFieldParser.formatEnumLabel(it.name) } ?: "Balanced",
        targetVisualFps = explicitFps ?: baseFps,
        enableCoreAuraPulse = !explicitAnimDisabled && !isExtremeSaver,
        enableGlowLayers = !explicitAnimDisabled && !isSaver,
        enableThreatMapPulse = !explicitAnimDisabled && !isSaver,
        waveformBarCount = when {
            isExtremeSaver -> 14
            isSaver -> 20
            isMaxPerf -> 34
            else -> 26
        },
        particleCount = when {
            explicitAnimDisabled || isExtremeSaver -> 0
            isSaver -> 6
            isMaxPerf -> 26
            else -> 14
        },
        isPowerSaving = isSaver,
        safeThreadCount = powerModeManager.getSafeThreadCount()
    )
}

@Composable
fun rememberHudPowerPolicy(powerModeManager: PowerModeManager): HudPowerPolicy {
    val currentConfig by powerModeManager.currentConfig.collectAsState()
    return remember(currentConfig) {
        resolveHudPowerPolicy(powerModeManager, currentConfig)
    }
}

@Composable
fun rememberFpsThrottledPhase(
    targetFps: Int,
    enabled: Boolean,
    speedPerSecond: Float = 1f
): State<Float> {
    val phaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(targetFps, enabled, speedPerSecond) {
        if (!enabled || targetFps <= 0) return@LaunchedEffect
        val minFrameIntervalNs = 1_000_000_000L / targetFps.coerceIn(5, 120)
        var lastTickNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (lastTickNs == 0L) {
                    lastTickNs = nowNs
                } else {
                    val deltaNs = nowNs - lastTickNs
                    if (deltaNs >= minFrameIntervalNs) {
                        val deltaSec = (deltaNs / 1_000_000_000f).coerceAtMost(0.25f)
                        phaseState.floatValue = (phaseState.floatValue + deltaSec * speedPerSecond) % 10000f
                        lastTickNs = nowNs
                    }
                }
            }
        }
    }
    return phaseState
}

@Composable
fun JarvisCyberBackdrop(
    modifier: Modifier = Modifier,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        JarvisColors.AbyssNavy,
                        JarvisColors.DeepSpace,
                        Color(0xFF030A1B),
                        JarvisColors.DeepSpace
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.minDimension <= 1f) return@Canvas
            if (powerPolicy.enableGlowLayers) {
                val glowR = (size.maxDimension * 0.45f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            JarvisColors.ElectricBlue.copy(alpha = 0.22f),
                            JarvisColors.DeepGlowBlue.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.48f, size.height * 0.42f),
                        radius = glowR
                    ),
                    radius = glowR,
                    center = Offset(size.width * 0.48f, size.height * 0.42f)
                )
            }

            val stepPx = 38.dp.toPx()
            val gridColor = JarvisColors.NeonCyan.copy(alpha = 0.035f)
            var x = 0f
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += stepPx
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += stepPx
            }

            for (i in 0 until powerPolicy.particleCount) {
                val px = ((i * 197 + 43) % 100) / 100f * size.width
                val py = ((i * 313 + 71) % 100) / 100f * size.height
                val radius = (1.5f + (i % 4) * 1.1f).dp.toPx()
                val tint = if (i % 3 == 0) JarvisColors.NeonCyan else JarvisColors.ElectricBlue
                drawCircle(color = tint.copy(alpha = 0.14f), radius = radius, center = Offset(px, py))
            }
        }
        content()
    }
}

@Composable
fun CyberGlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color = JarvisColors.NeonCyan,
    shape: Shape = RoundedCornerShape(14.dp),
    borderWidth: Dp = 1.dp,
    containerColor: Color = JarvisColors.CyberGlassFill,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            accentColor.copy(alpha = if (powerPolicy.enableGlowLayers) 0.85f else 0.55f),
            JarvisColors.ElectricBlue.copy(alpha = 0.35f),
            accentColor.copy(alpha = if (powerPolicy.enableGlowLayers) 0.72f else 0.45f)
        )
    )

    val glowModifier = if (powerPolicy.enableGlowLayers) {
        Modifier.drawBehind {
            if (size.minDimension <= 1f) return@drawBehind
            drawRoundRect(
                color = accentColor.copy(alpha = 0.11f),
                topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                style = Stroke(width = 3.dp.toPx())
            )
        }
    } else {
        Modifier
    }

    val clickableModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .then(glowModifier)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(containerColor, JarvisColors.CyberGlassSoft)))
            .border(BorderStroke(borderWidth, borderBrush), shape)
            .then(clickableModifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, accentColor.copy(alpha = 0.5f), JarvisColors.GlassSpecular, Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun HudSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    accentColor: Color = JarvisColors.NeonCyan,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(12.dp)
                    .background(accentColor, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = accentColor,
                    letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun NeonStatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = dotColor.copy(alpha = 0.55f),
    onClick: (() -> Unit)? = null
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(JarvisColors.CyberPanelBg.copy(alpha = 0.9f))
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .then(clickMod)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = JarvisColors.TextPrimary,
                letterSpacing = 0.6.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun NeonProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    accentColor: Color = JarvisColors.NeonCyan,
    trackColor: Color = JarvisColors.DeepGlowBlue.copy(alpha = 0.45f)
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(JarvisColors.ElectricBlue, accentColor)))
        )
    }
}

@Composable
fun JarvisShieldLogo(
    modifier: Modifier = Modifier,
    accentColor: Color = JarvisColors.NeonCyan
) {
    Canvas(modifier = modifier) {
        if (size.minDimension <= 1f) return@Canvas
        val w = size.width
        val h = size.height

        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.05f)
            lineTo(w * 0.90f, h * 0.22f)
            lineTo(w * 0.85f, h * 0.64f)
            lineTo(w * 0.50f, h * 0.95f)
            lineTo(w * 0.15f, h * 0.64f)
            lineTo(w * 0.10f, h * 0.22f)
            close()
        }
        drawPath(shield, brush = Brush.verticalGradient(listOf(JarvisColors.ElectricBlue.copy(alpha = 0.42f), JarvisColors.AbyssNavy)))
        drawPath(shield, color = accentColor, style = Stroke(width = (w * 0.065f).coerceAtLeast(1.5f), join = StrokeJoin.Round))

        val visor = Path().apply {
            moveTo(w * 0.30f, h * 0.34f)
            lineTo(w * 0.50f, h * 0.24f)
            lineTo(w * 0.70f, h * 0.34f)
            lineTo(w * 0.66f, h * 0.64f)
            lineTo(w * 0.50f, h * 0.78f)
            lineTo(w * 0.34f, h * 0.64f)
            close()
        }
        drawPath(visor, color = accentColor.copy(alpha = 0.22f))
        drawPath(visor, color = JarvisColors.TextPrimary.copy(alpha = 0.85f), style = Stroke(width = (w * 0.04f).coerceAtLeast(1f), join = StrokeJoin.Round))

        drawLine(accentColor, Offset(w * 0.36f, h * 0.46f), Offset(w * 0.46f, h * 0.48f), strokeWidth = (w * 0.06f).coerceAtLeast(1.5f), cap = StrokeCap.Round)
        drawLine(accentColor, Offset(w * 0.64f, h * 0.46f), Offset(w * 0.54f, h * 0.48f), strokeWidth = (w * 0.06f).coerceAtLeast(1.5f), cap = StrokeCap.Round)
        drawCircle(accentColor, radius = w * 0.045f, center = Offset(w * 0.50f, h * 0.63f))
    }
}

@Composable
fun NeonPulseSparkline(
    modifier: Modifier = Modifier,
    color: Color = JarvisColors.NeonCyan,
    amplitude: Float = 0.3f
) {
    Canvas(modifier = modifier) {
        if (size.minDimension <= 1f) return@Canvas
        val midY = size.height * 0.55f
        val peak = size.height * (0.28f + amplitude.coerceIn(0f, 1f) * 0.22f)
        val path = Path().apply {
            moveTo(0f, midY)
            lineTo(size.width * 0.24f, midY)
            lineTo(size.width * 0.34f, midY - peak * 0.45f)
            lineTo(size.width * 0.44f, midY + peak * 0.35f)
            lineTo(size.width * 0.56f, midY - peak)
            lineTo(size.width * 0.68f, midY + peak * 0.72f)
            lineTo(size.width * 0.78f, midY)
            lineTo(size.width, midY)
        }
        drawPath(path, color = color.copy(alpha = 0.28f), style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, color = color, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun HolographicCoreAura(
    voicePhase: HudVoicePhase,
    amplitude: Float,
    isWakeWordActive: Boolean,
    modifier: Modifier = Modifier,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current
) {
    val speed = when (voicePhase) {
        HudVoicePhase.LISTENING -> 2.1f
        HudVoicePhase.THINKING -> 2.7f
        HudVoicePhase.SPEAKING -> 1.8f
        HudVoicePhase.ERROR -> 0.9f
        HudVoicePhase.IDLE -> if (isWakeWordActive) 0.95f else 0.5f
    }
    val phase by rememberFpsThrottledPhase(
        targetFps = powerPolicy.targetVisualFps,
        enabled = powerPolicy.enableCoreAuraPulse,
        speedPerSecond = speed
    )

    val primaryGlow = when (voicePhase) {
        HudVoicePhase.LISTENING -> JarvisColors.NeonCyan
        HudVoicePhase.THINKING -> JarvisColors.NeonViolet
        HudVoicePhase.SPEAKING -> JarvisColors.NeonTeal
        HudVoicePhase.ERROR -> JarvisColors.NeonCrimson
        HudVoicePhase.IDLE -> JarvisColors.ElectricBlue
    }
    val secondaryGlow = when (voicePhase) {
        HudVoicePhase.THINKING -> JarvisColors.NeonCyan
        HudVoicePhase.ERROR -> JarvisColors.NeonAmber
        else -> JarvisColors.NeonCyan
    }
    val liveBoost = amplitude.coerceIn(0f, 1f)

    Canvas(modifier = modifier) {
        if (size.minDimension <= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val coreY = h * 0.36f
        val radiusBase = min(w * 0.44f, h * 0.34f)
        val breath = if (powerPolicy.enableCoreAuraPulse) {
            0.05f * sin(phase * 2.2f) + liveBoost * 0.14f
        } else {
            liveBoost * 0.08f
        }

        if (powerPolicy.enableGlowLayers) {
            val auraR = (radiusBase * (1.38f + breath)).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondaryGlow.copy(alpha = 0.34f + liveBoost * 0.16f),
                        primaryGlow.copy(alpha = 0.18f),
                        JarvisColors.DeepGlowBlue.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(cx, coreY),
                    radius = auraR
                ),
                radius = auraR,
                center = Offset(cx, coreY)
            )
        }

        val outerR = radiusBase * (1.06f + breath * 0.45f)
        val rotDeg1 = (phase * 26f) % 360f
        val rotDeg2 = (-phase * 42f) % 360f

        drawArc(secondaryGlow.copy(alpha = 0.45f), rotDeg1, 72f, false, Offset(cx - outerR, coreY - outerR), Size(outerR * 2f, outerR * 2f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawArc(primaryGlow.copy(alpha = 0.55f), rotDeg1 + 145f, 95f, false, Offset(cx - outerR, coreY - outerR), Size(outerR * 2f, outerR * 2f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))

        val midR = radiusBase * 0.84f
        drawCircle(primaryGlow.copy(alpha = 0.20f), midR, Offset(cx, coreY), style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), phase * 18f)))
        drawArc(secondaryGlow.copy(alpha = 0.65f), rotDeg2, 54f, false, Offset(cx - midR, coreY - midR), Size(midR * 2f, midR * 2f), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
        drawArc(secondaryGlow.copy(alpha = 0.65f), rotDeg2 + 180f, 54f, false, Offset(cx - midR, coreY - midR), Size(midR * 2f, midR * 2f), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))

        val baseY = h * 0.89f
        val baseRx = w * 0.43f
        val baseRy = h * 0.055f
        for (ring in 0..2) {
            val scale = 1f - ring * 0.24f
            val rx = baseRx * scale
            val ry = baseRy * scale
            drawOval(secondaryGlow.copy(alpha = 0.28f + ring * 0.20f), Offset(cx - rx, baseY - ry), Size(rx * 2f, ry * 2f), style = Stroke((1.6f + ring * 0.4f).dp.toPx()))
        }

        val conePath = Path().apply {
            moveTo(cx - baseRx * 0.58f, baseY)
            lineTo(cx - w * 0.24f, h * 0.16f)
            lineTo(cx + w * 0.24f, h * 0.16f)
            lineTo(cx + baseRx * 0.58f, baseY)
            close()
        }
        drawPath(conePath, Brush.verticalGradient(listOf(Color.Transparent, primaryGlow.copy(alpha = 0.11f), secondaryGlow.copy(alpha = 0.24f)), startY = h * 0.16f, endY = baseY))

        drawSentinelHologram(cx, h * 0.11f, h * 0.77f, min(w * 0.56f, h * 0.42f), secondaryGlow, primaryGlow, breath, powerPolicy.enableGlowLayers)

        val orbitCount = min(powerPolicy.particleCount, 12)
        for (i in 0 until orbitCount) {
            val angle = phase * (0.9f + (i % 3) * 0.35f) + (i * (2.0 * PI / max(orbitCount, 1))).toFloat()
            val px = cx + cos(angle) * radiusBase * (0.65f + (i % 4) * 0.16f)
            val py = h * 0.48f + sin(angle) * h * (0.22f + (i % 3) * 0.08f)
            drawCircle(if (i % 2 == 0) secondaryGlow.copy(alpha = 0.75f) else JarvisColors.TextPrimary.copy(alpha = 0.65f), (1.4f + (i % 2)).dp.toPx(), Offset(px, py))
        }
    }
}

private fun DrawScope.drawSentinelHologram(
    cx: Float,
    topY: Float,
    figureHeight: Float,
    figureWidth: Float,
    accent: Color,
    coreAccent: Color,
    pulse: Float,
    enableGlow: Boolean
) {
    val headCenterY = topY + figureHeight * 0.10f
    val headRx = figureWidth * 0.135f
    val headRy = figureHeight * 0.072f

    val helmet = Path().apply {
        moveTo(cx, headCenterY - headRy)
        lineTo(cx + headRx, headCenterY - headRy * 0.35f)
        lineTo(cx + headRx * 0.85f, headCenterY + headRy * 0.70f)
        lineTo(cx, headCenterY + headRy)
        lineTo(cx - headRx * 0.85f, headCenterY + headRy * 0.70f)
        lineTo(cx - headRx, headCenterY - headRy * 0.35f)
        close()
    }
    drawPath(helmet, Brush.verticalGradient(listOf(Color(0xFF143A78), Color(0xFF061635)), startY = headCenterY - headRy, endY = headCenterY + headRy))
    drawPath(helmet, color = accent.copy(alpha = 0.9f), style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))

    drawLine(JarvisColors.TextPrimary, Offset(cx - headRx * 0.56f, headCenterY - headRy * 0.05f), Offset(cx - headRx * 0.16f, headCenterY + headRy * 0.05f), 2.4.dp.toPx(), StrokeCap.Round)
    drawLine(JarvisColors.TextPrimary, Offset(cx + headRx * 0.56f, headCenterY - headRy * 0.05f), Offset(cx + headRx * 0.16f, headCenterY + headRy * 0.05f), 2.4.dp.toPx(), StrokeCap.Round)

    val shoulderY = topY + figureHeight * 0.21f
    val waistY = topY + figureHeight * 0.50f
    val torso = Path().apply {
        moveTo(cx - figureWidth * 0.12f, headCenterY + headRy * 0.88f)
        lineTo(cx - figureWidth * 0.38f, shoulderY + figureHeight * 0.03f)
        lineTo(cx - figureWidth * 0.30f, shoulderY + figureHeight * 0.17f)
        lineTo(cx - figureWidth * 0.19f, waistY)
        lineTo(cx, waistY + figureHeight * 0.055f)
        lineTo(cx + figureWidth * 0.19f, waistY)
        lineTo(cx + figureWidth * 0.30f, shoulderY + figureHeight * 0.17f)
        lineTo(cx + figureWidth * 0.38f, shoulderY + figureHeight * 0.03f)
        lineTo(cx + figureWidth * 0.12f, headCenterY + headRy * 0.88f)
        close()
    }
    drawPath(torso, Brush.verticalGradient(listOf(Color(0xFF17448F), Color(0xFF071A40)), startY = shoulderY, endY = waistY + figureHeight * 0.06f))
    drawPath(torso, color = accent.copy(alpha = 0.85f), style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))

    val armStroke = Stroke(1.4.dp.toPx(), join = StrokeJoin.Round)
    val leftArm = Path().apply {
        moveTo(cx - figureWidth * 0.37f, shoulderY + figureHeight * 0.03f)
        lineTo(cx - figureWidth * 0.48f, shoulderY + figureHeight * 0.18f)
        lineTo(cx - figureWidth * 0.42f, waistY + figureHeight * 0.06f)
        lineTo(cx - figureWidth * 0.31f, waistY + figureHeight * 0.04f)
        lineTo(cx - figureWidth * 0.35f, shoulderY + figureHeight * 0.18f)
        lineTo(cx - figureWidth * 0.28f, shoulderY + figureHeight * 0.12f)
        close()
    }
    val rightArm = Path().apply {
        moveTo(cx + figureWidth * 0.37f, shoulderY + figureHeight * 0.03f)
        lineTo(cx + figureWidth * 0.48f, shoulderY + figureHeight * 0.18f)
        lineTo(cx + figureWidth * 0.42f, waistY + figureHeight * 0.06f)
        lineTo(cx + figureWidth * 0.31f, waistY + figureHeight * 0.04f)
        lineTo(cx + figureWidth * 0.35f, shoulderY + figureHeight * 0.18f)
        lineTo(cx + figureWidth * 0.28f, shoulderY + figureHeight * 0.12f)
        close()
    }
    drawPath(leftArm, Color(0xFF0A2557))
    drawPath(leftArm, accent.copy(alpha = 0.72f), style = armStroke)
    drawPath(rightArm, Color(0xFF0A2557))
    drawPath(rightArm, accent.copy(alpha = 0.72f), style = armStroke)

    val footY = topY + figureHeight * 0.99f
    val kneeY = topY + figureHeight * 0.74f
    val leftLeg = Path().apply {
        moveTo(cx - figureWidth * 0.19f, waistY)
        lineTo(cx - figureWidth * 0.25f, kneeY)
        lineTo(cx - figureWidth * 0.28f, footY)
        lineTo(cx - figureWidth * 0.12f, footY)
        lineTo(cx - figureWidth * 0.10f, kneeY)
        lineTo(cx - figureWidth * 0.03f, waistY + figureHeight * 0.045f)
        close()
    }
    val rightLeg = Path().apply {
        moveTo(cx + figureWidth * 0.19f, waistY)
        lineTo(cx + figureWidth * 0.25f, kneeY)
        lineTo(cx + figureWidth * 0.28f, footY)
        lineTo(cx + figureWidth * 0.12f, footY)
        lineTo(cx + figureWidth * 0.10f, kneeY)
        lineTo(cx + figureWidth * 0.03f, waistY + figureHeight * 0.045f)
        close()
    }
    drawPath(leftLeg, Brush.verticalGradient(listOf(Color(0xFF0B275C), Color(0xFF051536)), startY = waistY, endY = footY))
    drawPath(leftLeg, accent.copy(alpha = 0.75f), style = armStroke)
    drawPath(rightLeg, Brush.verticalGradient(listOf(Color(0xFF0B275C), Color(0xFF051536)), startY = waistY, endY = footY))
    drawPath(rightLeg, accent.copy(alpha = 0.75f), style = armStroke)

    val reactorCenter = Offset(cx, shoulderY + figureHeight * 0.105f)
    val reactorR = figureWidth * (0.095f + pulse * 0.08f)
    if (enableGlow) {
        val glowR = (reactorR * 2.6f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(listOf(JarvisColors.TextPrimary.copy(alpha = 0.9f), accent.copy(alpha = 0.65f), Color.Transparent), reactorCenter, glowR),
            radius = glowR,
            center = reactorCenter
        )
    }
    drawCircle(coreAccent, reactorR * 1.15f, reactorCenter, style = Stroke(1.6.dp.toPx()))
    drawCircle(accent, reactorR * 0.78f, reactorCenter)
    drawCircle(JarvisColors.TextPrimary, reactorR * 0.42f, reactorCenter)
}

@Composable
fun HolographicGlobeWidget(
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current
) {
    val phase by rememberFpsThrottledPhase(powerPolicy.targetVisualFps, powerPolicy.enableCoreAuraPulse, 0.7f)
    val tint = if (isOnline) JarvisColors.NeonCyan else JarvisColors.NeonAmber

    Canvas(modifier = modifier) {
        if (size.minDimension <= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val globeY = h * 0.43f
        val r = min(w * 0.36f, h * 0.34f)

        if (powerPolicy.enableGlowLayers) {
            val glowR = (r * 1.45f).coerceAtLeast(1f)
            drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.32f), JarvisColors.ElectricBlue.copy(alpha = 0.10f), Color.Transparent), Offset(cx, globeY), glowR), glowR, Offset(cx, globeY))
        }
        drawCircle(Brush.radialGradient(listOf(JarvisColors.ElectricBlue.copy(alpha = 0.34f), JarvisColors.AbyssNavy.copy(alpha = 0.85f)), Offset(cx - r * 0.2f, globeY - r * 0.2f), (r * 1.2f).coerceAtLeast(1f)), r, Offset(cx, globeY))
        drawCircle(tint.copy(alpha = 0.9f), r, Offset(cx, globeY), style = Stroke(1.6.dp.toPx()))

        for (lat in listOf(-0.55f, -0.25f, 0f, 0.25f, 0.55f)) {
            val yOff = globeY + lat * r
            val halfChord = r * sqrt((1f - lat * lat).coerceAtLeast(0.01f))
            drawOval(tint.copy(alpha = if (lat == 0f) 0.55f else 0.30f), Offset(cx - halfChord, yOff - halfChord * 0.18f), Size(halfChord * 2f, halfChord * 0.36f), style = Stroke(0.9.dp.toPx()))
        }
        for (m in 0 until 4) {
            val rx = abs(cos((phase + m * (PI / 4.0)).toFloat())) * r
            if (rx > 2f) {
                drawOval(tint.copy(alpha = 0.34f), Offset(cx - rx, globeY - r), Size(rx * 2f, r * 2f), style = Stroke(0.9.dp.toPx()))
            }
        }
        drawOval(tint.copy(alpha = 0.65f), Offset(cx - r * 1.32f, globeY - r * 0.26f), Size(r * 2.64f, r * 0.52f), style = Stroke(1.2.dp.toPx()))
        drawCircle(JarvisColors.TextPrimary, 2.4.dp.toPx(), Offset(cx + cos(phase * 1.8f) * r * 1.32f, globeY + sin(phase * 1.8f) * r * 0.26f))

        val baseY = h * 0.87f
        drawOval(tint.copy(alpha = 0.72f), Offset(cx - w * 0.36f, baseY - h * 0.06f), Size(w * 0.72f, h * 0.12f), style = Stroke(1.6.dp.toPx()))
        drawOval(JarvisColors.ElectricBlue.copy(alpha = 0.45f), Offset(cx - w * 0.24f, baseY - h * 0.035f), Size(w * 0.48f, h * 0.07f), style = Stroke(1.2.dp.toPx()))
    }
}

@Composable
fun SystemStatusShieldGauge(
    scoreFraction: Float,
    statusLabel: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current
) {
    val phase by rememberFpsThrottledPhase(powerPolicy.targetVisualFps, powerPolicy.enableCoreAuraPulse, 0.8f)
    val clamped = scoreFraction.coerceIn(0f, 1f)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.minDimension <= 1f) return@Canvas
                val stroke = 3.5.dp.toPx()
                val pad = stroke + 3.dp.toPx()
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)

                if (powerPolicy.enableGlowLayers) {
                    val glowR = (size.minDimension * 0.56f).coerceAtLeast(1f)
                    drawCircle(Brush.radialGradient(listOf(accentColor.copy(alpha = 0.34f), Color.Transparent), center, glowR), glowR, center)
                }
                drawCircle(accentColor.copy(alpha = 0.28f), size.minDimension * 0.47f, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), phase * 14f)))
                drawArc(JarvisColors.DeepGlowBlue.copy(alpha = 0.6f), -90f, 360f, false, Offset(pad, pad), arcSize, style = Stroke(stroke))
                drawArc(accentColor, -90f, 360f * clamped, false, Offset(pad, pad), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))

                val innerR = size.minDimension * 0.28f
                drawCircle(JarvisColors.AbyssNavy, innerR, center)
                val s = innerR * 0.72f
                val shield = Path().apply {
                    moveTo(center.x, center.y - s)
                    lineTo(center.x + s * 0.85f, center.y - s * 0.55f)
                    lineTo(center.x + s * 0.75f, center.y + s * 0.30f)
                    lineTo(center.x, center.y + s)
                    lineTo(center.x - s * 0.75f, center.y + s * 0.30f)
                    lineTo(center.x - s * 0.85f, center.y - s * 0.55f)
                    close()
                }
                drawPath(shield, accentColor.copy(alpha = 0.22f))
                drawPath(shield, accentColor, style = Stroke(1.4.dp.toPx(), join = StrokeJoin.Round))
                val check = Path().apply {
                    moveTo(center.x - s * 0.35f, center.y + s * 0.02f)
                    lineTo(center.x - s * 0.06f, center.y + s * 0.32f)
                    lineTo(center.x + s * 0.42f, center.y - s * 0.26f)
                }
                drawPath(check, JarvisColors.TextPrimary, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = statusLabel.uppercase(),
            style = MaterialTheme.typography.titleMedium.copy(color = accentColor, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

enum class ThreatLevel(val color: Color, val label: String) {
    LOW(JarvisColors.NeonEmerald, "Low"),
    MEDIUM(JarvisColors.NeonAmber, "Medium"),
    HIGH(JarvisColors.NeonCrimson, "High")
}

data class HudThreatNode(
    val xFraction: Float,
    val yFraction: Float,
    val level: ThreatLevel
)

@Composable
fun LiveThreatMapCanvas(
    nodes: List<HudThreatNode>,
    modifier: Modifier = Modifier,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current
) {
    val phase by rememberFpsThrottledPhase(powerPolicy.targetVisualFps, powerPolicy.enableThreatMapPulse, 1.4f)

    Canvas(modifier = modifier) {
        if (size.minDimension <= 1f) return@Canvas
        val w = size.width
        val h = size.height

        val gridColor = JarvisColors.ElectricBlue.copy(alpha = 0.10f)
        for (i in 1..4) drawLine(gridColor, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 0.8f)
        for (i in 1..6) drawLine(gridColor, Offset(w * i / 7f, 0f), Offset(w * i / 7f, h), 0.8f)

        val continents = listOf(
            listOf(0.06f to 0.24f, 0.22f to 0.16f, 0.30f to 0.30f, 0.24f to 0.48f, 0.16f to 0.46f, 0.10f to 0.36f),
            listOf(0.24f to 0.54f, 0.33f to 0.58f, 0.36f to 0.72f, 0.29f to 0.88f, 0.24f to 0.75f, 0.22f to 0.62f),
            listOf(0.45f to 0.22f, 0.58f to 0.18f, 0.60f to 0.32f, 0.50f to 0.36f, 0.44f to 0.31f),
            listOf(0.45f to 0.41f, 0.58f to 0.42f, 0.61f to 0.58f, 0.55f to 0.78f, 0.48f to 0.70f, 0.44f to 0.53f),
            listOf(0.60f to 0.20f, 0.85f to 0.22f, 0.91f to 0.38f, 0.82f to 0.54f, 0.67f to 0.52f, 0.59f to 0.38f),
            listOf(0.79f to 0.68f, 0.90f to 0.69f, 0.92f to 0.82f, 0.82f to 0.84f, 0.77f to 0.76f)
        )
        continents.forEach { pts ->
            val path = Path().apply {
                pts.forEachIndexed { idx, (fx, fy) -> if (idx == 0) moveTo(w * fx, h * fy) else lineTo(w * fx, h * fy) }
                close()
            }
            drawPath(path, JarvisColors.ElectricBlue.copy(alpha = 0.28f))
            drawPath(path, JarvisColors.NeonCyan.copy(alpha = 0.42f), style = Stroke(0.9.dp.toPx(), join = StrokeJoin.Round))
        }

        if (nodes.size >= 2) {
            for (i in 0 until nodes.lastIndex) {
                val a = Offset(w * nodes[i].xFraction, h * nodes[i].yFraction)
                val b = Offset(w * nodes[i + 1].xFraction, h * nodes[i + 1].yFraction)
                val arcPath = Path().apply {
                    moveTo(a.x, a.y)
                    quadraticBezierTo((a.x + b.x) * 0.5f, min(a.y, b.y) - h * 0.16f, b.x, b.y)
                }
                drawPath(arcPath, nodes[i].level.color.copy(alpha = 0.55f), style = Stroke(1.dp.toPx(), cap = StrokeCap.Round))
            }
        }

        nodes.forEachIndexed { index, node ->
            val pos = Offset(w * node.xFraction, h * node.yFraction)
            val pulseWave = if (powerPolicy.enableThreatMapPulse) ((phase + index * 0.45f) % 1.4f) / 1.4f else 0.35f
            if (powerPolicy.enableGlowLayers) {
                drawCircle(node.level.color.copy(alpha = (1f - pulseWave) * 0.45f), 3.dp.toPx() + pulseWave * 7.dp.toPx(), pos)
            }
            drawCircle(node.level.color, 2.6.dp.toPx(), pos)
            drawCircle(JarvisColors.TextPrimary, 1.dp.toPx(), pos)
        }
    }
}

@Composable
fun ReactiveMultiColorWaveform(
    spectrumBars: List<Float>,
    amplitude: Float,
    voicePhase: HudVoicePhase,
    modifier: Modifier = Modifier,
    barCountOverride: Int? = null,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current
) {
    val activeMotion = voicePhase == HudVoicePhase.LISTENING ||
        voicePhase == HudVoicePhase.SPEAKING ||
        voicePhase == HudVoicePhase.THINKING ||
        amplitude > 0.04f

    val speed = when (voicePhase) {
        HudVoicePhase.LISTENING -> 5.2f
        HudVoicePhase.SPEAKING -> 4.6f
        HudVoicePhase.THINKING -> 3.4f
        HudVoicePhase.ERROR -> 1.8f
        HudVoicePhase.IDLE -> 1.6f
    }
    val animPhase by rememberFpsThrottledPhase(powerPolicy.targetVisualFps, powerPolicy.enableCoreAuraPulse || activeMotion, speed)
    val barCount = (barCountOverride ?: powerPolicy.waveformBarCount).coerceIn(9, 44)
    val palette = remember {
        listOf(JarvisColors.NeonMagenta, JarvisColors.NeonViolet, JarvisColors.ElectricBlue, JarvisColors.NeonCyan, JarvisColors.NeonTeal)
    }

    Canvas(modifier = modifier) {
        if (size.minDimension <= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val midY = h * 0.5f
        val slotWidth = w / barCount.toFloat()
        val barWidth = (slotWidth * 0.56f).coerceIn(2.dp.toPx(), 6.dp.toPx())
        val ampBoost = amplitude.coerceIn(0f, 1f)

        drawLine(Brush.horizontalGradient(palette), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx(), alpha = 0.32f)

        for (i in 0 until barCount) {
            val normPos = i.toFloat() / max(barCount - 1, 1).toFloat()
            val envelope = sin(normPos * PI).toFloat().coerceIn(0.18f, 1f)
            val dspSample = if (spectrumBars.isNotEmpty()) {
                spectrumBars[(normPos * (spectrumBars.size - 1)).toInt().coerceIn(0, spectrumBars.lastIndex)].coerceIn(0f, 1f)
            } else {
                0f
            }
            val harmonic = 0.5f + 0.5f * sin(animPhase * 1.4f + i * 0.65f)
            val secondary = 0.5f + 0.5f * cos(animPhase * 2.1f - i * 0.42f)

            val level = when (voicePhase) {
                HudVoicePhase.LISTENING, HudVoicePhase.SPEAKING -> (0.18f + max(dspSample, ampBoost * (0.45f + harmonic * 0.55f)) * 0.82f) * envelope
                HudVoicePhase.THINKING -> (0.20f + (harmonic * 0.5f + secondary * 0.3f)) * envelope
                HudVoicePhase.ERROR -> (0.16f + 0.25f * harmonic) * envelope
                HudVoicePhase.IDLE -> ((0.16f + harmonic * 0.24f + max(dspSample, ampBoost) * 0.55f) * envelope).coerceIn(0.10f, 0.92f)
            }.coerceIn(0.10f, 0.96f)

            val halfBar = (h * 0.46f * level).coerceAtLeast(barWidth * 0.6f)
            val x = slotWidth * i + (slotWidth - barWidth) * 0.5f
            val color = if (voicePhase == HudVoicePhase.ERROR) JarvisColors.NeonCrimson else interpolatePaletteColor(palette, normPos)

            if (powerPolicy.enableGlowLayers) {
                drawRoundRect(color.copy(alpha = 0.24f), Offset(x - 1.dp.toPx(), midY - halfBar - 1.dp.toPx()), Size(barWidth + 2.dp.toPx(), halfBar * 2f + 2.dp.toPx()), CornerRadius(barWidth, barWidth))
            }
            drawRoundRect(color, Offset(x, midY - halfBar), Size(barWidth, halfBar * 2f), CornerRadius(barWidth, barWidth))
        }
    }
}

@Composable
fun ReactiveMulticolorWaveform(
    spectrumBars: List<Float>,
    amplitude: Float,
    voicePhase: HudVoicePhase,
    modifier: Modifier = Modifier,
    barCountOverride: Int? = null,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current
) {
    ReactiveMultiColorWaveform(
        spectrumBars = spectrumBars,
        amplitude = amplitude,
        voicePhase = voicePhase,
        modifier = modifier,
        barCountOverride = barCountOverride,
        powerPolicy = powerPolicy
    )
}

private fun interpolatePaletteColor(palette: List<Color>, fraction: Float): Color {
    if (palette.isEmpty()) return JarvisColors.NeonCyan
    if (palette.size == 1) return palette.first()
    val scaled = fraction.coerceIn(0f, 1f) * (palette.size - 1)
    val lowIdx = scaled.toInt().coerceIn(0, palette.lastIndex)
    val highIdx = (lowIdx + 1).coerceAtMost(palette.lastIndex)
    val t = scaled - lowIdx
    val a = palette[lowIdx]
    val b = palette[highIdx]
    return Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha + (b.alpha - a.alpha) * t)
}

@Composable
fun NeonQuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current
) {
    CyberGlassCard(
        modifier = modifier,
        accentColor = accentColor,
        shape = RoundedCornerShape(12.dp),
        borderWidth = 1.1.dp,
        containerColor = accentColor.copy(alpha = 0.08f).compositeOver(JarvisColors.CyberPanelBg),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 9.dp),
        powerPolicy = powerPolicy,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(color = JarvisColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(color = accentColor.copy(alpha = 0.85f), fontSize = 8.sp, lineHeight = 9.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun Color.compositeOver(background: Color): Color {
    val fgA = alpha
    val invA = 1f - fgA
    return Color(red * fgA + background.red * invA, green * fgA + background.green * invA, blue * fgA + background.blue * invA, 1f)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JarvisBottomHudDock(
    selectedTabIndex: Int,
    voicePhase: HudVoicePhase,
    isMuted: Boolean,
    onSelectHome: () -> Unit,
    onSelectScan: () -> Unit,
    onMicClick: () -> Unit,
    onMicLongClick: () -> Unit,
    onSelectReports: () -> Unit,
    onSelectMore: () -> Unit,
    modifier: Modifier = Modifier,
    powerPolicy: HudPowerPolicy = LocalHudPowerPolicy.current
) {
    val micAccent = when {
        isMuted -> JarvisColors.NeonCrimson
        voicePhase == HudVoicePhase.LISTENING -> JarvisColors.NeonCyan
        voicePhase == HudVoicePhase.SPEAKING -> JarvisColors.NeonTeal
        voicePhase == HudVoicePhase.THINKING -> JarvisColors.NeonViolet
        else -> JarvisColors.ElectricBlue
    }

    Box(modifier = modifier.fillMaxWidth().height(74.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = JarvisColors.AbyssNavy.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(JarvisColors.BorderBlueDim, JarvisColors.NeonCyan.copy(alpha = 0.65f), JarvisColors.BorderBlueDim)))
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                DockNavItem(Icons.Rounded.Home, "Home", selectedTabIndex == 0, onSelectHome, Modifier.weight(1f))
                DockNavItem(Icons.Rounded.CenterFocusWeak, "Scan", selectedTabIndex == 1, onSelectScan, Modifier.weight(1f))
                Spacer(modifier = Modifier.width(68.dp))
                DockNavItem(Icons.Rounded.Description, "Reports", selectedTabIndex == 3, onSelectReports, Modifier.weight(1f))
                DockNavItem(Icons.Rounded.GridView, "More", selectedTabIndex == 4, onSelectMore, Modifier.weight(1f))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = 2.dp)
                .size(60.dp)
                .drawBehind {
                    if (powerPolicy.enableGlowLayers && size.minDimension > 1f) {
                        val glowR = (size.minDimension * 0.72f).coerceAtLeast(1f)
                        drawCircle(Brush.radialGradient(listOf(micAccent.copy(alpha = 0.52f), Color.Transparent), center, glowR), glowR, center)
                    }
                }
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(micAccent.copy(alpha = 0.35f), JarvisColors.CyberPanelBg, JarvisColors.DeepSpace)))
                .border(2.dp, Brush.sweepGradient(listOf(micAccent, JarvisColors.NeonCyan, JarvisColors.ElectricBlue, micAccent)), CircleShape)
                .combinedClickable(onClick = onMicClick, onLongClick = onMicLongClick),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(micAccent.copy(alpha = 0.22f))
                    .border(1.2.dp, micAccent.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = if (isMuted) "Unmute Assistant" else "Start Talking",
                    tint = JarvisColors.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun DockNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) JarvisColors.NeonCyan else JarvisColors.TextSecondary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = tint, fontSize = 9.5.sp, letterSpacing = 0.4.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}