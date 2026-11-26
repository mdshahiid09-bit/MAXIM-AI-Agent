package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.feature.settings.SettingsCategoryId
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.SettingsViewModel
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector
import com.maxim.jarvis.feature.settings.component.SettingsSlider
import com.maxim.jarvis.feature.settings.component.SettingsTextField
import com.maxim.jarvis.feature.settings.component.SettingsToggle
import kotlin.math.roundToInt

@Composable
fun CustomInstructionsSection(
    uiState: SettingsUiState,
    onUpdateExtra: (String, String, String) -> Unit,
    onUpdateMaxContext: (Int) -> Unit,
    onToggleAutoSaveMemory: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val savedInstructions = uiState.settings.extraPreferences[SettingsViewModel.EXTRA_CUSTOM_INSTRUCTIONS].orEmpty()
    val savedStyle = uiState.settings.extraPreferences[SettingsViewModel.EXTRA_CUSTOM_RESPONSE_STYLE] ?: "balanced"

    var instructions by remember(savedInstructions) { mutableStateOf(savedInstructions) }
    var responseFormat by remember(savedStyle) { mutableStateOf(savedStyle) }
    var contextWindow by remember(uiState.settings.maxContextMessages) {
        mutableStateOf(uiState.settings.maxContextMessages.toFloat())
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Persistent System Prompt",
            subtitle = "Appended to every conversation alongside your active persona",
        )

        SettingsTextField(
            value = instructions,
            onValueChange = { instructions = it },
            label = "Custom Instructions",
            placeholder = "e.g., Always show concise Kotlin examples first, prefer bullet points, and verify edge cases.",
            supportingText = "${instructions.length} / 2000 characters",
            singleLine = false,
            minLines = 5,
            maxLines = 10,
            leadingIcon = MaximIcons.Edit,
        )

        SettingsSelector(
            title = "Default Formatting Preference",
            options = listOf(
                SettingsOption("balanced", "Balanced"),
                SettingsOption("bullet_points", "Bullet Points"),
                SettingsOption("step_by_step", "Step-by-Step"),
                SettingsOption("code_first", "Code First"),
            ),
            selectedValue = responseFormat,
            onSelect = {
                responseFormat = it
                onUpdateExtra(
                    SettingsCategoryId.CUSTOM_INSTRUCTIONS,
                    SettingsViewModel.EXTRA_CUSTOM_RESPONSE_STYLE,
                    it,
                )
            },
            icon = MaximIcons.Code,
        )

        SettingsSlider(
            title = "Context Memory Window",
            subtitle = "Maximum recent messages included in each prompt",
            value = contextWindow,
            onValueChange = { contextWindow = it },
            onValueChangeFinished = { onUpdateMaxContext(contextWindow.roundToInt()) },
            valueRange = 4f..60f,
            steps = 13,
            valueLabel = "${contextWindow.roundToInt()} msgs",
            icon = MaximIcons.History,
        )

        SettingsToggle(
            title = "Auto-Save Useful Facts",
            subtitle = "Automatically extract preferences and facts into long-term memory",
            checked = uiState.settings.autoSaveMemory,
            onCheckedChange = onToggleAutoSaveMemory,
            icon = MaximIcons.Memory,
        )

        MaximPrimaryButton(
            text = "Save Custom Instructions",
            leadingIcon = MaximIcons.Check,
            onClick = {
                onUpdateExtra(
                    SettingsCategoryId.CUSTOM_INSTRUCTIONS,
                    SettingsViewModel.EXTRA_CUSTOM_INSTRUCTIONS,
                    instructions.take(2000).trim(),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
