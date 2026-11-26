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
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector
import com.maxim.jarvis.feature.settings.component.SettingsSlider
import com.maxim.jarvis.feature.settings.component.SettingsToggle
import kotlin.math.roundToInt

@Composable
fun AiBehaviourSection(
    uiState: SettingsUiState,
    onUpdateExtra: (String, String, String) -> Unit,
    onToggleStreaming: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = uiState.settings.extraPreferences
    var creativity by remember(extra[SettingsViewModel.EXTRA_AI_CREATIVITY]) {
        mutableFloatStateOf(extra[SettingsViewModel.EXTRA_AI_CREATIVITY]?.toFloatOrNull() ?: 0.7f)
    }
    val detailLevel = extra[SettingsViewModel.EXTRA_AI_DETAIL] ?: "balanced"
    val reasoningEffort = extra[SettingsViewModel.EXTRA_AI_REASONING_EFFORT] ?: "medium"
    val proactiveMode = extra[SettingsViewModel.EXTRA_AI_PROACTIVE_MODE]?.toBooleanStrictOrNull() ?: false
    val commandOnly = extra[SettingsViewModel.EXTRA_AI_COMMAND_ONLY]?.toBooleanStrictOrNull() ?: false
    var humour by remember(extra[SettingsViewModel.EXTRA_AI_HUMOUR]) {
        mutableFloatStateOf(extra[SettingsViewModel.EXTRA_AI_HUMOUR]?.toFloatOrNull() ?: 0.35f)
    }
    val autonomyLevel = extra[SettingsViewModel.EXTRA_AI_AUTONOMY] ?: "confirm_risky"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Reasoning & Autonomy",
            subtitle = "Tune how MAXIM thinks, responds, and executes agentic actions",
        )

        SettingsSlider(
            title = "Creativity (Temperature Bias)",
            subtitle = "Lower is deterministic & factual; higher is imaginative",
            value = creativity,
            onValueChange = { creativity = it },
            onValueChangeFinished = {
                onUpdateExtra(
                    SettingsCategoryId.AI_BEHAVIOUR,
                    SettingsViewModel.EXTRA_AI_CREATIVITY,
                    "%.2f".format(creativity),
                )
            },
            valueRange = 0f..1.2f,
            valueLabel = "%.2f".format(creativity),
            icon = MaximIcons.Brain,
        )

        SettingsSelector(
            title = "Response Detail",
            options = listOf(
                SettingsOption("concise", "Concise"),
                SettingsOption("balanced", "Balanced"),
                SettingsOption("comprehensive", "Comprehensive"),
            ),
            selectedValue = detailLevel,
            onSelect = {
                onUpdateExtra(SettingsCategoryId.AI_BEHAVIOUR, SettingsViewModel.EXTRA_AI_DETAIL, it)
            },
            icon = MaximIcons.Chat,
        )

        SettingsSelector(
            title = "Reasoning Effort",
            subtitle = "Depth of multi-step planning before answering",
            options = listOf(
                SettingsOption("low", "Low (Fast)"),
                SettingsOption("medium", "Medium"),
                SettingsOption("high", "High (Deep)"),
            ),
            selectedValue = reasoningEffort,
            onSelect = {
                onUpdateExtra(SettingsCategoryId.AI_BEHAVIOUR, SettingsViewModel.EXTRA_AI_REASONING_EFFORT, it)
            },
            icon = MaximIcons.PsychologyIconFallback,
        )

        SettingsSlider(
            title = "Humour & Wit",
            subtitle = "JARVIS-style dry wit in casual conversation",
            value = humour,
            onValueChange = { humour = it },
            onValueChangeFinished = {
                onUpdateExtra(
                    SettingsCategoryId.AI_BEHAVIOUR,
                    SettingsViewModel.EXTRA_AI_HUMOUR,
                    "%.2f".format(humour),
                )
            },
            valueRange = 0f..1f,
            valueLabel = "${(humour * 100).roundToInt()}%",
            icon = MaximIcons.Star,
        )

        SettingsToggle(
            title = "Proactive Suggestions",
            subtitle = "Offer follow-up actions and reminders automatically",
            checked = proactiveMode,
            onCheckedChange = {
                onUpdateExtra(SettingsCategoryId.AI_BEHAVIOUR, SettingsViewModel.EXTRA_AI_PROACTIVE_MODE, it.toString())
            },
            icon = MaximIcons.Robot,
        )

        SettingsToggle(
            title = "Command-Only Mode",
            subtitle = "Skip conversational filler and execute direct commands",
            checked = commandOnly,
            onCheckedChange = {
                onUpdateExtra(SettingsCategoryId.AI_BEHAVIOUR, SettingsViewModel.EXTRA_AI_COMMAND_ONLY, it.toString())
            },
            icon = MaximIcons.Terminal,
        )

        SettingsToggle(
            title = "Stream Responses",
            subtitle = "Display tokens live as they arrive from the provider",
            checked = uiState.settings.streamingEnabled,
            onCheckedChange = onToggleStreaming,
            icon = MaximIcons.Speed,
        )

        SettingsSelector(
            title = "Agent Autonomy Level",
            subtitle = "Controls when MAXIM asks confirmation before tool execution",
            options = listOf(
                SettingsOption("ask_all", "Ask Every Tool"),
                SettingsOption("confirm_risky", "Confirm Risky Only"),
                SettingsOption("autonomous", "Full Autonomy"),
            ),
            selectedValue = autonomyLevel,
            onSelect = {
                onUpdateExtra(SettingsCategoryId.AI_BEHAVIOUR, SettingsViewModel.EXTRA_AI_AUTONOMY, it)
            },
            icon = MaximIcons.Security,
        )
    }
}

private val MaximIcons.PsychologyIconFallback
    get() = MaximIcons.Brain
