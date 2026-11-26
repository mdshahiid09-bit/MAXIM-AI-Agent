package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.settings.SettingsCategoryId
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.SettingsViewModel
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector
import com.maxim.jarvis.feature.settings.component.SettingsToggle
import com.maxim.jarvis.feature.settings.formatByteSize

@Composable
fun PerformanceSection(
    uiState: SettingsUiState,
    onUpdateExtra: (String, String, String) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val extra = uiState.settings.extraPreferences
    val reducedMotion = extra[SettingsViewModel.EXTRA_REDUCED_MOTION]?.toBooleanStrictOrNull() ?: false
    val animationQuality = extra[SettingsViewModel.EXTRA_ANIMATION_QUALITY] ?: "high"
    val batterySaverAi = extra[SettingsViewModel.EXTRA_BATTERY_SAVER_AI]?.toBooleanStrictOrNull() ?: false

    val runtimeInfo = remember {
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val maxMb = rt.maxMemory() / (1024 * 1024)
        usedMb to maxMb
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Graphics, Battery & Diagnostics",
            subtitle = "Balance JARVIS visual fidelity with battery longevity and memory usage",
        )

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = extendedColors.cyan.copy(alpha = 0.4f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = "Live Runtime Diagnostics",
                style = MaximTheme.typography.titleSmall,
                color = extendedColors.cyan,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "JVM Heap Used: ${runtimeInfo.first} MB / ${runtimeInfo.second} MB",
                style = MaximTheme.typography.bodyMedium,
                color = extendedColors.textPrimary,
            )
            Text(
                text = "Disk Cache Size: ${formatByteSize(uiState.storageStats.cacheBytes)}",
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            MaximSecondaryButton(
                text = "Trim Cache (${formatByteSize(uiState.storageStats.cacheBytes)})",
                leadingIcon = MaximIcons.Delete,
                onClick = onClearCache,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SettingsSelector(
            title = "Animation Quality",
            subtitle = "Controls orb particle density, blur passes, and waveform frame rate",
            options = listOf(
                SettingsOption("low", "Battery"),
                SettingsOption("balanced", "Balanced"),
                SettingsOption("high", "Full HUD"),
            ),
            selectedValue = animationQuality,
            onSelect = {
                onUpdateExtra(SettingsCategoryId.PERFORMANCE, SettingsViewModel.EXTRA_ANIMATION_QUALITY, it)
            },
            icon = MaximIcons.Speed,
        )

        SettingsToggle(
            title = "Reduced Motion",
            subtitle = "Disable continuous orb animations and decorative transitions",
            checked = reducedMotion,
            onCheckedChange = {
                onUpdateExtra(SettingsCategoryId.PERFORMANCE, SettingsViewModel.EXTRA_REDUCED_MOTION, it.toString())
            },
            icon = MaximIcons.Speed,
        )

        SettingsToggle(
            title = "Battery-Aware Background Sync",
            subtitle = "Defer non-urgent update checks and indexing while on battery saver",
            checked = batterySaverAi,
            onCheckedChange = {
                onUpdateExtra(SettingsCategoryId.PERFORMANCE, SettingsViewModel.EXTRA_BATTERY_SAVER_AI, it.toString())
            },
            icon = MaximIcons.Battery,
        )
    }
}
