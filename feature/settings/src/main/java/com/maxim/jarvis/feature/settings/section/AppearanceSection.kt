package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.domain.model.ThemeMode
import com.maxim.jarvis.feature.settings.SettingsCategoryId
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.SettingsViewModel
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector
import com.maxim.jarvis.feature.settings.component.SettingsSlider
import com.maxim.jarvis.feature.settings.component.SettingsToggle
import kotlin.math.roundToInt

@Composable
fun AppearanceSection(
    uiState: SettingsUiState,
    onSetThemeMode: (ThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onUpdateExtra: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = uiState.settings.extraPreferences
    val accentHue = extra[SettingsViewModel.EXTRA_ACCENT_HUE] ?: "cyan"
    val reducedMotion = extra[SettingsViewModel.EXTRA_REDUCED_MOTION]?.toBooleanStrictOrNull() ?: false
    var glassIntensity by remember(extra[SettingsViewModel.EXTRA_GLASS_INTENSITY]) {
        mutableFloatStateOf(extra[SettingsViewModel.EXTRA_GLASS_INTENSITY]?.toFloatOrNull() ?: 0.75f)
    }
    var fontScale by remember(extra[SettingsViewModel.EXTRA_FONT_SCALE]) {
        mutableFloatStateOf(extra[SettingsViewModel.EXTRA_FONT_SCALE]?.toFloatOrNull() ?: 1.0f)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Theme & Visuals",
            subtitle = "Customize MAXIM's JARVIS surface, glow intensity, and typography scale",
        )

        SettingsSelector(
            title = "Theme Mode",
            options = ThemeMode.entries.map { SettingsOption(it, it.displayName) },
            selectedValue = uiState.settings.themeMode,
            onSelect = onSetThemeMode,
            icon = MaximIcons.DarkMode,
        )

        SettingsSelector(
            title = "Accent Hue",
            subtitle = "Primary HUD highlight color",
            options = listOf(
                SettingsOption("cyan", "JARVIS Cyan"),
                SettingsOption("electric_blue", "Electric Blue"),
                SettingsOption("violet", "Neural Violet"),
                SettingsOption("emerald", "Emerald Matrix"),
            ),
            selectedValue = accentHue,
            onSelect = {
                onUpdateExtra(SettingsCategoryId.APPEARANCE, SettingsViewModel.EXTRA_ACCENT_HUE, it)
            },
            icon = MaximIcons.Palette,
        )

        SettingsToggle(
            title = "Material You Dynamic Color",
            subtitle = "Blend system wallpaper palette on Android 12+",
            checked = uiState.settings.dynamicColorEnabled,
            onCheckedChange = onToggleDynamicColor,
            icon = MaximIcons.Palette,
        )

        SettingsSlider(
            title = "Glassmorphism & Glow Intensity",
            subtitle = "Controls backdrop blur strength and border luminance",
            value = glassIntensity,
            onValueChange = { glassIntensity = it },
            onValueChangeFinished = {
                onUpdateExtra(
                    SettingsCategoryId.APPEARANCE,
                    SettingsViewModel.EXTRA_GLASS_INTENSITY,
                    "%.2f".format(glassIntensity),
                )
            },
            valueRange = 0f..1f,
            valueLabel = "${(glassIntensity * 100).roundToInt()}%",
            icon = MaximIcons.Star,
        )

        SettingsSlider(
            title = "Interface Font Scale",
            subtitle = "Scale body and label typography across MAXIM",
            value = fontScale,
            onValueChange = { fontScale = it },
            onValueChangeFinished = {
                onUpdateExtra(
                    SettingsCategoryId.APPEARANCE,
                    SettingsViewModel.EXTRA_FONT_SCALE,
                    "%.2f".format(fontScale),
                )
            },
            valueRange = 0.85f..1.35f,
            steps = 9,
            valueLabel = "%.2fx".format(fontScale),
            icon = MaximIcons.Edit,
        )

        SettingsToggle(
            title = "Reduced Motion",
            subtitle = "Minimize orb pulses, spring scales, and slide transitions",
            checked = reducedMotion,
            onCheckedChange = {
                onUpdateExtra(
                    SettingsCategoryId.APPEARANCE,
                    SettingsViewModel.EXTRA_REDUCED_MOTION,
                    it.toString(),
                )
            },
            icon = MaximIcons.Speed,
        )
    }
}
