package com.maxim.jarvis.core.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Extended JARVIS-specific color tokens exposed via [LocalMaximExtendedColors]
 * for glow effects, glassmorphic surfaces, tonal elevation, and status accents.
 */
@Immutable
data class MaximExtendedColors(
    val isDark: Boolean,
    val cyan: Color,
    val cyanLight: Color,
    val cyanDark: Color,
    val electricBlue: Color,
    val electricBlueLight: Color,
    val violet: Color,
    val violetLight: Color,
    val cyanGlow: Color,
    val cyanGlowSoft: Color,
    val electricBlueGlow: Color,
    val violetGlow: Color,
    val glassSurface: Color,
    val glassSurfaceFallback: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val surfaceLevel0: Color,
    val surfaceLevel1: Color,
    val surfaceLevel2: Color,
    val surfaceLevel3: Color,
    val surfaceLevel4: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textDisabled: Color,
    val success: Color,
    val successContainer: Color,
    val successGlow: Color,
    val warning: Color,
    val warningContainer: Color,
    val warningGlow: Color,
    val info: Color,
    val infoContainer: Color,
    val errorGlow: Color,
)

private val DarkExtendedColors = MaximExtendedColors(
    isDark = true,
    cyan = MaximColors.Cyan,
    cyanLight = MaximColors.CyanLight,
    cyanDark = MaximColors.CyanDark,
    electricBlue = MaximColors.ElectricBlue,
    electricBlueLight = MaximColors.ElectricBlueLight,
    violet = MaximColors.Violet,
    violetLight = MaximColors.VioletLight,
    cyanGlow = MaximColors.GlowCyan,
    cyanGlowSoft = MaximColors.GlowCyanSoft,
    electricBlueGlow = MaximColors.GlowElectricBlue,
    violetGlow = MaximColors.GlowViolet,
    glassSurface = MaximColors.GlassSurfaceDark,
    glassSurfaceFallback = MaximColors.GlassSurfaceDarkFallback,
    glassBorder = MaximColors.GlassBorderDark,
    glassHighlight = MaximColors.GlassHighlightDark,
    surfaceLevel0 = MaximColors.SurfaceElevation0,
    surfaceLevel1 = MaximColors.SurfaceElevation1,
    surfaceLevel2 = MaximColors.SurfaceElevation2,
    surfaceLevel3 = MaximColors.SurfaceElevation3,
    surfaceLevel4 = MaximColors.SurfaceElevation4,
    textPrimary = MaximColors.TextPrimaryDark,
    textSecondary = MaximColors.TextSecondaryDark,
    textTertiary = MaximColors.TextTertiaryDark,
    textDisabled = MaximColors.TextDisabledDark,
    success = MaximColors.Success,
    successContainer = MaximColors.SuccessContainerDark,
    successGlow = MaximColors.GlowSuccess,
    warning = MaximColors.Warning,
    warningContainer = MaximColors.WarningContainerDark,
    warningGlow = MaximColors.GlowWarning,
    info = MaximColors.Info,
    infoContainer = MaximColors.InfoContainerDark,
    errorGlow = MaximColors.GlowError,
)

private val LightExtendedColors = MaximExtendedColors(
    isDark = false,
    cyan = MaximColors.CyanLightTheme,
    cyanLight = MaximColors.Cyan,
    cyanDark = MaximColors.CyanMuted,
    electricBlue = MaximColors.ElectricBlueLightTheme,
    electricBlueLight = MaximColors.ElectricBlueLight,
    violet = MaximColors.VioletLightTheme,
    violetLight = MaximColors.VioletLight,
    cyanGlow = Color(0x40007E91),
    cyanGlowSoft = Color(0x1F007E91),
    electricBlueGlow = Color(0x3D1A5FD6),
    violetGlow = Color(0x3D6236E8),
    glassSurface = MaximColors.GlassSurfaceLight,
    glassSurfaceFallback = MaximColors.GlassSurfaceLightFallback,
    glassBorder = MaximColors.GlassBorderLight,
    glassHighlight = MaximColors.GlassHighlightLight,
    surfaceLevel0 = MaximColors.LightSurfaceElevation0,
    surfaceLevel1 = MaximColors.LightSurfaceElevation1,
    surfaceLevel2 = MaximColors.LightSurfaceElevation2,
    surfaceLevel3 = MaximColors.LightSurfaceElevation3,
    surfaceLevel4 = MaximColors.LightSurfaceElevation4,
    textPrimary = MaximColors.TextPrimaryLight,
    textSecondary = MaximColors.TextSecondaryLight,
    textTertiary = MaximColors.TextTertiaryLight,
    textDisabled = MaximColors.TextDisabledLight,
    success = MaximColors.SuccessDark,
    successContainer = MaximColors.SuccessContainerLight,
    successGlow = Color(0x3D059669),
    warning = MaximColors.WarningDark,
    warningContainer = MaximColors.WarningContainerLight,
    warningGlow = Color(0x3DD97706),
    info = MaximColors.InfoDark,
    infoContainer = MaximColors.InfoContainerLight,
    errorGlow = Color(0x3DDC2626),
)

val MaximDarkColorScheme: ColorScheme = darkColorScheme(
    primary = MaximColors.Cyan,
    onPrimary = MaximColors.TextOnCyan,
    primaryContainer = MaximColors.CyanContainerDark,
    onPrimaryContainer = MaximColors.CyanOnContainerDark,
    secondary = MaximColors.ElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = MaximColors.ElectricBlueContainerDark,
    onSecondaryContainer = MaximColors.ElectricBlueOnContainerDark,
    tertiary = MaximColors.Violet,
    onTertiary = Color.White,
    tertiaryContainer = MaximColors.VioletContainerDark,
    onTertiaryContainer = MaximColors.VioletOnContainerDark,
    background = MaximColors.DeepNavy,
    onBackground = MaximColors.TextPrimaryDark,
    surface = MaximColors.Charcoal,
    onSurface = MaximColors.TextPrimaryDark,
    surfaceVariant = MaximColors.SurfaceVariantDark,
    onSurfaceVariant = MaximColors.TextSecondaryDark,
    surfaceDim = MaximColors.NavyAbyss,
    surfaceBright = MaximColors.SurfaceElevation4,
    surfaceContainerLowest = MaximColors.NavyAbyss,
    surfaceContainerLow = MaximColors.Charcoal,
    surfaceContainer = MaximColors.SurfaceElevation2,
    surfaceContainerHigh = MaximColors.SurfaceElevation3,
    surfaceContainerHighest = MaximColors.SurfaceElevation4,
    outline = MaximColors.OutlineDark,
    outlineVariant = MaximColors.OutlineVariantDark,
    error = MaximColors.Error,
    onError = MaximColors.OnErrorDark,
    errorContainer = MaximColors.ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDADA),
    scrim = Color(0xCC040710),
    inverseSurface = MaximColors.TextPrimaryDark,
    inverseOnSurface = MaximColors.DeepNavy,
    inversePrimary = MaximColors.CyanLightTheme,
    surfaceTint = MaximColors.Cyan,
)

val MaximLightColorScheme: ColorScheme = lightColorScheme(
    primary = MaximColors.CyanLightTheme,
    onPrimary = Color.White,
    primaryContainer = MaximColors.CyanContainerLight,
    onPrimaryContainer = MaximColors.CyanOnContainerLight,
    secondary = MaximColors.ElectricBlueLightTheme,
    onSecondary = Color.White,
    secondaryContainer = MaximColors.ElectricBlueContainerLight,
    onSecondaryContainer = MaximColors.ElectricBlueOnContainerLight,
    tertiary = MaximColors.VioletLightTheme,
    onTertiary = Color.White,
    tertiaryContainer = MaximColors.VioletContainerLight,
    onTertiaryContainer = MaximColors.VioletOnContainerLight,
    background = MaximColors.LightBackground,
    onBackground = MaximColors.TextPrimaryLight,
    surface = MaximColors.LightSurface,
    onSurface = MaximColors.TextPrimaryLight,
    surfaceVariant = MaximColors.LightSurfaceVariant,
    onSurfaceVariant = MaximColors.TextSecondaryLight,
    surfaceDim = MaximColors.LightSurfaceElevation3,
    surfaceBright = MaximColors.LightSurface,
    surfaceContainerLowest = MaximColors.LightSurface,
    surfaceContainerLow = MaximColors.LightSurfaceElevation0,
    surfaceContainer = MaximColors.LightSurfaceElevation2,
    surfaceContainerHigh = MaximColors.LightSurfaceElevation3,
    surfaceContainerHighest = MaximColors.LightSurfaceElevation4,
    outline = MaximColors.LightOutline,
    outlineVariant = MaximColors.LightOutlineVariant,
    error = MaximColors.ErrorLightTheme,
    onError = Color.White,
    errorContainer = MaximColors.ErrorContainerLight,
    onErrorContainer = Color(0xFF410002),
    scrim = Color(0x990F172A),
    inverseSurface = MaximColors.DeepNavy,
    inverseOnSurface = MaximColors.TextPrimaryDark,
    inversePrimary = MaximColors.Cyan,
    surfaceTint = MaximColors.CyanLightTheme,
)

val LocalMaximExtendedColors = staticCompositionLocalOf { DarkExtendedColors }

/**
 * Convenience accessor for MAXIM theme tokens inside Composable scope.
 */
object MaximTheme {
    val extendedColors: MaximExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMaximExtendedColors.current

    val typography: MaximTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalMaximTypography.current

    val colorScheme: ColorScheme
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme

    val shapes: Shapes
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.shapes
}

/**
 * Applies the MAXIM Material 3 theme, extended JARVIS glow/glassmorphism tokens,
 * typography, shapes, and system bar icon contrast.
 */
@Composable
fun MaximTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    configureSystemBars: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MaximDarkColorScheme else MaximLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (configureSystemBars && !view.isInEditMode) {
        SideEffect {
            val window = view.context.findWindow()
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalMaximExtendedColors provides extendedColors,
        LocalMaximTypography provides MaximTypography.Default,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MaximMaterialTypography,
            shapes = MaximShapes,
            content = content,
        )
    }
}

private tailrec fun Context.findWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findWindow()
    else -> null
}
