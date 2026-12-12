package com.projectbaby.ai.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectbaby.ai.core.PowerModeTier

object JarvisColors {
    // Deep cyber-space backgrounds
    val DeepSpace = Color(0xFF020612)
    val AbyssNavy = Color(0xFF050C1F)
    val MidnightHud = Color(0xFF07132B)
    val CyberPanelBg = Color(0xFF081733)
    val CyberPanelElevated = Color(0xFF0D2147)
    val CyberGlassFill = Color(0xCC07152F)
    val CyberGlassSoft = Color(0xA6051024)
    val CyberRailActiveStart = Color(0xFF0066FF)
    val CyberRailActiveEnd = Color(0xFF00D4FF)

    // Primary neon cyan & arc-reactor blues
    val NeonCyan = Color(0xFF00F0FF)
    val CyanGlowSoft = Color(0xFF39D9FF)
    val ElectricBlue = Color(0xFF008CFF)
    val ArcBlue = Color(0xFF1A6BFF)
    val DeepGlowBlue = Color(0xFF083A8C)

    // Multi-spectrum accents (Quick Actions, Waveform, Telemetry)
    val NeonTeal = Color(0xFF00E5B8)
    val NeonEmerald = Color(0xFF10F58A)
    val NeonViolet = Color(0xFF8B5CF6)
    val NeonIndigo = Color(0xFF4F6BFF)
    val NeonMagenta = Color(0xFFEC4899)
    val NeonAmber = Color(0xFFF5B700)
    val NeonOrange = Color(0xFFFF7A1A)
    val NeonCrimson = Color(0xFFFF3355)

    // Strokes & glass highlights
    val BorderCyanBright = Color(0xCC00F0FF)
    val BorderCyanSoft = Color(0x5500D8FF)
    val BorderBlueDim = Color(0x382A7FFF)
    val GlassSpecular = Color(0x33B8F2FF)
    val DividerHud = Color(0x2B48B8FF)

    // Typography hierarchy
    val TextPrimary = Color(0xFFF2F9FF)
    val TextSecondary = Color(0xFF9AC0E4)
    val TextMuted = Color(0xFF6386AC)
    val TextCyan = Color(0xFF5CF4FF)
}

enum class HudTransitionStyle(val label: String, val durationMs: Int) {
    PIXEL_FLUID("Google Pixel Fluid", 280),
    SAMSUNG_ELASTIC("Samsung OneUI Spring", 340),
    MINIMAL_INSTANT("Zero-Animation Saver", 0)
}

@Immutable
data class HudPowerPolicy(
    val activeTier: PowerModeTier? = null,
    val tierDisplayName: String = "BALANCED",
    val targetVisualFps: Int = 30,
    val enableCoreAuraPulse: Boolean = true,
    val transitionStyle: HudTransitionStyle = HudTransitionStyle.PIXEL_FLUID,
    val enableGlowLayers: Boolean = true,
    val enableThreatMapPulse: Boolean = true,
    val waveformBarCount: Int = 28,
    val particleCount: Int = 14,
    val isPowerSaving: Boolean = false,
    val safeThreadCount: Int = 4
)

val LocalHudPowerPolicy = staticCompositionLocalOf { HudPowerPolicy() }

/**
 * Futuristic sci-fi chamfered card shape matching the JARVIS HUD panels.
 */
class ChamferedHudShape(
    private val topStartCut: Dp = 0.dp,
    private val topEndCut: Dp = 0.dp,
    private val bottomEndCut: Dp = 14.dp,
    private val bottomStartCut: Dp = 0.dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val ts = with(density) { topStartCut.toPx().coerceAtMost(size.minDimension / 2f) }
        val te = with(density) { topEndCut.toPx().coerceAtMost(size.minDimension / 2f) }
        val be = with(density) { bottomEndCut.toPx().coerceAtMost(size.minDimension / 2f) }
        val bs = with(density) { bottomStartCut.toPx().coerceAtMost(size.minDimension / 2f) }

        val path = Path().apply {
            moveTo(ts, 0f)
            lineTo(size.width - te, 0f)
            if (te > 0f) lineTo(size.width, te)
            lineTo(size.width, size.height - be)
            if (be > 0f) lineTo(size.width - be, size.height)
            lineTo(bs, size.height)
            if (bs > 0f) lineTo(0f, size.height - bs)
            lineTo(0f, ts)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * Symmetric hexagonal banner shape used for the central AI Voice Assistant pedestal banner.
 */
class HexPodShape(private val wingCut: Dp = 14.dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cut = with(density) { wingCut.toPx().coerceAtMost(size.width / 4f) }
        val midY = size.height / 2f
        val path = Path().apply {
            moveTo(cut, 0f)
            lineTo(size.width - cut, 0f)
            lineTo(size.width, midY)
            lineTo(size.width - cut, size.height)
            lineTo(cut, size.height)
            lineTo(0f, midY)
            close()
        }
        return Outline.Generic(path)
    }
}

private val JarvisDarkColorScheme = darkColorScheme(
    primary = JarvisColors.NeonCyan,
    onPrimary = JarvisColors.DeepSpace,
    primaryContainer = JarvisColors.DeepGlowBlue,
    onPrimaryContainer = JarvisColors.TextPrimary,
    secondary = JarvisColors.ElectricBlue,
    onSecondary = JarvisColors.TextPrimary,
    secondaryContainer = JarvisColors.CyberPanelElevated,
    onSecondaryContainer = JarvisColors.TextCyan,
    tertiary = JarvisColors.NeonViolet,
    onTertiary = JarvisColors.TextPrimary,
    tertiaryContainer = Color(0xFF21144A),
    onTertiaryContainer = Color(0xFFE0D4FF),
    background = JarvisColors.DeepSpace,
    onBackground = JarvisColors.TextPrimary,
    surface = JarvisColors.CyberPanelBg,
    onSurface = JarvisColors.TextPrimary,
    surfaceVariant = JarvisColors.CyberPanelElevated,
    onSurfaceVariant = JarvisColors.TextSecondary,
    outline = JarvisColors.BorderCyanSoft,
    outlineVariant = JarvisColors.BorderBlueDim,
    error = JarvisColors.NeonCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF420D1A),
    onErrorContainer = Color(0xFFFFB4C2)
)

val JarvisTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = 1.4.sp,
        color = JarvisColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.8.sp,
        color = JarvisColors.TextPrimary
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.6.sp,
        color = JarvisColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.6.sp,
        color = JarvisColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.5.sp,
        color = JarvisColors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.9.sp,
        color = JarvisColors.NeonCyan
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
        color = JarvisColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp,
        color = JarvisColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        color = JarvisColors.TextMuted
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.8.sp,
        color = JarvisColors.TextPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.8.sp,
        color = JarvisColors.TextSecondary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 9.sp,
        lineHeight = 11.sp,
        letterSpacing = 1.0.sp,
        color = JarvisColors.NeonCyan
    )
)

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun JarvisTheme(
    powerPolicy: HudPowerPolicy = HudPowerPolicy(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalHudPowerPolicy provides powerPolicy) {
        MaterialTheme(
            colorScheme = JarvisDarkColorScheme,
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content
        )
    }
}

@Composable
fun ProjectBabyTheme(
    powerPolicy: HudPowerPolicy = HudPowerPolicy(),
    content: @Composable () -> Unit
) {
    JarvisTheme(powerPolicy = powerPolicy, content = content)
}