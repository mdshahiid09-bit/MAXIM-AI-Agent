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
import com.maxim.jarvis.feature.settings.SettingsCategoryId
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.SettingsViewModel
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSlider
import com.maxim.jarvis.feature.settings.component.SettingsToggle

@Composable
fun AccessibilitySection(
    uiState: SettingsUiState,
    onUpdateExtra: (String, String, String) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = uiState.settings.extraPreferences
    var fontScale by remember(extra[SettingsViewModel.EXTRA_FONT_SCALE]) {
        mutableFloatStateOf(extra[SettingsViewModel.EXTRA_FONT_SCALE]?.toFloatOrNull() ?: 1.0f)
    }
    val highContrast = extra[SettingsViewModel.EXTRA_HIGH_CONTRAST]?.toBooleanStrictOrNull() ?: false
    val reducedMotion = extra[SettingsViewModel.EXTRA_REDUCED_MOTION]?.toBooleanStrictOrNull() ?: false
    val largeTouchTargets = extra[SettingsViewModel.EXTRA_LARGE_TOUCH_TARGETS]?.toBooleanStrictOrNull() ?: false

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Readability & Interaction",
            subtitle = "Tailor contrast, motion, haptics, and touch ergonomics",
        )

        SettingsSlider(
            title = "Text Scaling",
            subtitle = "Adjust reading size across chats, menus, and cards",
            value = fontScale,
            onValueChange = { fontScale = it },
            onValueChangeFinished = {
                onUpdateExtra(
                    SettingsCategoryId.ACCESSIBILITY,
                    SettingsViewModel.EXTRA_FONT_SCALE,
                    "%.2f".format(fontScale),
                )
            },
            valueRange = 0.85f..1.5f,
            steps = 12,
            valueLabel = "%.2fx".format(fontScale),
            icon = MaximIcons.Edit,
        )

        SettingsToggle(
            title = "High-Contrast Borders & Text",
            subtitle = "Increase glass border opacity and primary text contrast",
            checked = highContrast,
            onCheckedChange = {
                onUpdateExtra(SettingsCategoryId.ACCESSIBILITY, SettingsViewModel.EXTRA_HIGH_CONTRAST, it.toString())
            },
            icon = MaximIcons.Visibility,
        )

        SettingsToggle(
            title = "Reduced Motion",
            subtitle = "Replace spring and slide animations with simple fades",
            checked = reducedMotion,
            onCheckedChange = {
                onUpdateExtra(SettingsCategoryId.ACCESSIBILITY, SettingsViewModel.EXTRA_REDUCED_MOTION, it.toString())
            },
            icon = MaximIcons.Speed,
        )

        SettingsToggle(
            title = "Haptic Feedback",
            subtitle = "Tactile vibration on voice triggers and key actions",
            checked = uiState.settings.hapticFeedbackEnabled,
            onCheckedChange = onToggleHaptics,
            icon = MaximIcons.Phone,
        )

        SettingsToggle(
            title = "Expanded Touch Targets (56dp+)",
            subtitle = "Add extra vertical padding to interactive rows and buttons",
            checked = largeTouchTargets,
            onCheckedChange = {
                onUpdateExtra(
                    SettingsCategoryId.ACCESSIBILITY,
                    SettingsViewModel.EXTRA_LARGE_TOUCH_TARGETS,
                    it.toString(),
                )
            },
            icon = MaximIcons.Check,
        )
    }
}
