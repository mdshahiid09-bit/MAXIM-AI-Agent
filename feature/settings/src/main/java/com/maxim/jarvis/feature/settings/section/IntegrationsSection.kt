package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.settings.SettingsCategoryId
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.SettingsViewModel
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsToggle

@Composable
fun IntegrationsSection(
    uiState: SettingsUiState,
    onUpdateExtra: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val extra = uiState.settings.extraPreferences
    val googleConnected = extra[SettingsViewModel.EXTRA_CONN_GOOGLE]?.toBooleanStrictOrNull() ?: false
    val calendarConnected = extra[SettingsViewModel.EXTRA_CONN_CALENDAR]?.toBooleanStrictOrNull() ?: false
    val browserConnected = extra[SettingsViewModel.EXTRA_CONN_BROWSER]?.toBooleanStrictOrNull() ?: true

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "System & External Bridges",
            subtitle = "Inspect privileged Android bridges and external service connectors",
        )

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (uiState.shizukuInstalled) {
                extendedColors.success.copy(alpha = 0.5f)
            } else {
                extendedColors.glassBorder
            },
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Shizuku Privileged Bridge",
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (uiState.shizukuInstalled) {
                            "Shizuku package detected on device"
                        } else {
                            "Shizuku app not installed; using standard Accessibility & Intents"
                        },
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                }
                Text(
                    text = if (uiState.shizukuInstalled) "Detected" else "Unavailable",
                    style = MaximTheme.typography.labelMedium,
                    color = if (uiState.shizukuInstalled) extendedColors.success else extendedColors.textTertiary,
                )
            }
        }

        ConnectorCard(
            title = "Google Workspace Connector",
            description = "Allow assistant tools to query connected account context",
            connected = googleConnected,
            onToggle = {
                onUpdateExtra(SettingsCategoryId.INTEGRATIONS, SettingsViewModel.EXTRA_CONN_GOOGLE, it.toString())
            },
        )

        ConnectorCard(
            title = "Calendar & Reminders Sync",
            description = "Read upcoming events and schedule reminders via local calendar provider",
            connected = calendarConnected,
            onToggle = {
                onUpdateExtra(SettingsCategoryId.INTEGRATIONS, SettingsViewModel.EXTRA_CONN_CALENDAR, it.toString())
            },
        )

        SettingsToggle(
            title = "In-App Browser & Web Search Tool",
            subtitle = "Enable live web lookup and URL inspection for Research mode",
            checked = browserConnected,
            onCheckedChange = {
                onUpdateExtra(SettingsCategoryId.INTEGRATIONS, SettingsViewModel.EXTRA_CONN_BROWSER, it.toString())
            },
            icon = MaximIcons.Globe,
        )
    }
}

@Composable
private fun ConnectorCard(
    title: String,
    description: String,
    connected: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (connected) extendedColors.cyan.copy(alpha = 0.45f) else extendedColors.glassBorder,
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = title,
            style = MaximTheme.typography.titleSmall,
            color = extendedColors.textPrimary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = description,
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        MaximSecondaryButton(
            text = if (connected) "Disconnect" else "Connect",
            leadingIcon = if (connected) MaximIcons.Close else MaximIcons.Check,
            borderColor = if (connected) MaximTheme.colorScheme.error else extendedColors.cyan,
            onClick = { onToggle(!connected) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
