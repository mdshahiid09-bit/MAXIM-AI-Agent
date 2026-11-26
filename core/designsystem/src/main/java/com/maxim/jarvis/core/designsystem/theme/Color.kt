package com.maxim.jarvis.core.designsystem.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Core color tokens and gradient definitions for the MAXIM JARVIS design system.
 */
object MaximColors {

    // Primary Cyan Accents
    val Cyan = Color(0xFF00E5FF)
    val CyanLight = Color(0xFF6EFFFF)
    val CyanDark = Color(0xFF00B2CC)
    val CyanMuted = Color(0xFF008394)
    val CyanContainerDark = Color(0xFF003B47)
    val CyanOnContainerDark = Color(0xFFA6F7FF)
    val CyanLightTheme = Color(0xFF007E91)
    val CyanContainerLight = Color(0xFFC8F7FF)
    val CyanOnContainerLight = Color(0xFF002026)

    // Secondary Electric Blue Accents
    val ElectricBlue = Color(0xFF2979FF)
    val ElectricBlueLight = Color(0xFF75A7FF)
    val ElectricBlueDark = Color(0xFF004ECB)
    val ElectricBlueContainerDark = Color(0xFF0D2954)
    val ElectricBlueOnContainerDark = Color(0xFFD6E4FF)
    val ElectricBlueLightTheme = Color(0xFF1A5FD6)
    val ElectricBlueContainerLight = Color(0xFFDAE5FF)
    val ElectricBlueOnContainerLight = Color(0xFF001944)

    // Tertiary Violet Accents
    val Violet = Color(0xFF7C4DFF)
    val VioletLight = Color(0xFFB47CFF)
    val VioletDark = Color(0xFF3F1DCB)
    val VioletContainerDark = Color(0xFF2A1759)
    val VioletOnContainerDark = Color(0xFFE7DCFF)
    val VioletLightTheme = Color(0xFF6236E8)
    val VioletContainerLight = Color(0xFFECE2FF)
    val VioletOnContainerLight = Color(0xFF1F005E)

    // Dark Navy & Charcoal Foundations
    val Navy = Color(0xFF0A0E1A)
    val DeepNavy = Color(0xFF0A0E1A)
    val NavyAbyss = Color(0xFF060912)
    val Charcoal = Color(0xFF121829)
    val SurfaceVariantDark = Color(0xFF1A2035)

    // Dark Surface Elevations (tonal depth hierarchy)
    val SurfaceElevation0 = Color(0xFF0A0E1A)
    val SurfaceElevation1 = Color(0xFF121829)
    val SurfaceElevation2 = Color(0xFF1A2035)
    val SurfaceElevation3 = Color(0xFF212944)
    val SurfaceElevation4 = Color(0xFF283252)
    val SurfaceElevation5 = Color(0xFF303C61)
    val OutlineDark = Color(0xFF2E3A5C)
    val OutlineVariantDark = Color(0xFF1F2843)

    // Light Backgrounds & Surface Elevations
    val LightBackground = Color(0xFFF3F7FD)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFE3EAF5)
    val LightSurfaceElevation0 = Color(0xFFF3F7FD)
    val LightSurfaceElevation1 = Color(0xFFFFFFFF)
    val LightSurfaceElevation2 = Color(0xFFEEF3FB)
    val LightSurfaceElevation3 = Color(0xFFE3EAF5)
    val LightSurfaceElevation4 = Color(0xFFD7E0EF)
    val LightOutline = Color(0xFFCBD5E1)
    val LightOutlineVariant = Color(0xFFE2E8F0)

    // Glow & Aura Colors
    val GlowCyan = Color(0x6600E5FF)
    val GlowCyanSoft = Color(0x3300E5FF)
    val GlowCyanStrong = Color(0xB300E5FF)
    val GlowElectricBlue = Color(0x662979FF)
    val GlowViolet = Color(0x667C4DFF)
    val GlowSuccess = Color(0x6600E676)
    val GlowWarning = Color(0x66FFB300)
    val GlowError = Color(0x66FF5252)

    // Glassmorphism Colors
    val GlassSurfaceDark = Color(0xB8121829)
    val GlassSurfaceDarkFallback = Color(0xDE141B2E)
    val GlassBorderDark = Color(0x4D00E5FF)
    val GlassHighlightDark = Color(0x24FFFFFF)

    val GlassSurfaceLight = Color(0xCCFFFFFF)
    val GlassSurfaceLightFallback = Color(0xEBFFFFFF)
    val GlassBorderLight = Color(0x4D007E91)
    val GlassHighlightLight = Color(0x99FFFFFF)

    // Text Hierarchy Colors
    val TextPrimaryDark = Color(0xFFF8FAFC)
    val TextSecondaryDark = Color(0xFFCBD5E1)
    val TextTertiaryDark = Color(0xFF94A3B8)
    val TextDisabledDark = Color(0xFF475569)
    val TextOnCyan = Color(0xFF04121C)

    val TextPrimaryLight = Color(0xFF0F172A)
    val TextSecondaryLight = Color(0xFF334155)
    val TextTertiaryLight = Color(0xFF64748B)
    val TextDisabledLight = Color(0xFF94A3B8)

    // Semantic Status Colors
    val Success = Color(0xFF00E676)
    val SuccessDark = Color(0xFF059669)
    val SuccessContainerDark = Color(0xFF073322)
    val SuccessContainerLight = Color(0xFFD1FAE5)

    val Warning = Color(0xFFFFB300)
    val WarningDark = Color(0xFFD97706)
    val WarningContainerDark = Color(0xFF3A2800)
    val WarningContainerLight = Color(0xFFFEF3C7)

    val Error = Color(0xFFFF5252)
    val ErrorLightTheme = Color(0xFFDC2626)
    val ErrorContainerDark = Color(0xFF421118)
    val ErrorContainerLight = Color(0xFFFEE2E2)
    val OnErrorDark = Color(0xFF2B0307)

    val Info = Color(0xFF00B0FF)
    val InfoDark = Color(0xFF0284C7)
    val InfoContainerDark = Color(0xFF072B45)
    val InfoContainerLight = Color(0xFFE0F2FE)

    // Gradient Stop Lists
    val CyanElectricGradientColors = listOf(Cyan, ElectricBlue)
    val JarvisSpectrumColors = listOf(Cyan, ElectricBlue, Violet)
    val ElectricVioletGradientColors = listOf(ElectricBlue, Violet)
    val DarkBackgroundGradientColors = listOf(NavyAbyss, DeepNavy, Charcoal)
    val LightBackgroundGradientColors = listOf(Color(0xFFF8FAFF), LightBackground, Color(0xFFE9F0FA))
}

/**
 * Ready-to-use Compose [Brush] gradients tailored to the JARVIS visual identity.
 */
object MaximGradients {

    val PrimaryAction: Brush = Brush.linearGradient(
        colors = MaximColors.CyanElectricGradientColors,
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    val JarvisSpectrum: Brush = Brush.linearGradient(
        colors = MaximColors.JarvisSpectrumColors,
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    val ElectricViolet: Brush = Brush.linearGradient(
        colors = MaximColors.ElectricVioletGradientColors,
    )

    val DarkBackdrop: Brush = Brush.verticalGradient(
        colors = MaximColors.DarkBackgroundGradientColors,
    )

    val LightBackdrop: Brush = Brush.verticalGradient(
        colors = MaximColors.LightBackgroundGradientColors,
    )

    val GlassSheenDark: Brush = Brush.linearGradient(
        colors = listOf(
            Color(0x28FFFFFF),
            Color(0x0A00E5FF),
            Color(0x0D7C4DFF),
        ),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    val GlassSheenLight: Brush = Brush.linearGradient(
        colors = listOf(
            Color(0xCCFFFFFF),
            Color(0x70E6F7FF),
            Color(0x88EEF3FB),
        ),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    fun glassBorder(
        primaryBorder: Color = MaximColors.Cyan.copy(alpha = 0.45f),
        secondaryBorder: Color = MaximColors.Violet.copy(alpha = 0.28f),
        highlightColor: Color = Color.White.copy(alpha = 0.22f),
    ): Brush = Brush.linearGradient(
        colors = listOf(
            primaryBorder,
            highlightColor,
            secondaryBorder,
        ),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    fun radialGlow(
        centerColor: Color = MaximColors.Cyan.copy(alpha = 0.35f),
        edgeColor: Color = Color.Transparent,
    ): Brush = Brush.radialGradient(
        colors = listOf(centerColor, edgeColor),
    )
}
