package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.updates.UpdateFlowState
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsToggle

@Composable
fun AboutSection(
    uiState: SettingsUiState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (UpdateInfo) -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onTogglePreRelease: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val uriHandler = LocalUriHandler.current
    var activeInfoDialog by remember { mutableStateOf<String?>(null) }

    val repoSlug = "${Constants.DEFAULT_GITHUB_OWNER}/${Constants.DEFAULT_GITHUB_REPO}"
    val repoUrl = "https://github.com/$repoSlug"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "MAXIM AI Agent",
            subtitle = "Version, OTA GitHub Releases, legal notices, and source repository",
        )

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = extendedColors.cyan.copy(alpha = 0.45f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = Constants.APP_NAME,
                style = MaximTheme.typography.headlineSmall,
                color = extendedColors.cyan,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Version ${uiState.currentAppVersion} (Build ${uiState.currentVersionCode})",
                style = MaximTheme.typography.bodyMedium,
                color = extendedColors.textPrimary,
            )
            Text(
                text = "Repository: $repoSlug",
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))

            when (val updateState = uiState.updateFlowState) {
                UpdateFlowState.Idle -> {
                    MaximPrimaryButton(
                        text = "Check for Updates",
                        leadingIcon = MaximIcons.Update,
                        onClick = onCheckForUpdates,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                UpdateFlowState.Checking -> {
                    MaximPrimaryButton(
                        text = "Checking GitHub Releases...",
                        isLoading = true,
                        enabled = false,
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is UpdateFlowState.UpToDate -> {
                    Text(
                        text = "You are on the latest version (${updateState.currentVersion}).",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.success,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MaximSecondaryButton(
                        text = "Check Again",
                        leadingIcon = MaximIcons.Refresh,
                        onClick = onCheckForUpdates,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is UpdateFlowState.Available -> {
                    Text(
                        text = "Update available: ${updateState.updateInfo.releaseName}",
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.cyan,
                    )
                    if (updateState.updateInfo.releaseNotes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = updateState.updateInfo.releaseNotes.take(240),
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    MaximPrimaryButton(
                        text = "Download & Install v${updateState.updateInfo.version}",
                        leadingIcon = MaximIcons.Download,
                        onClick = { onDownloadUpdate(updateState.updateInfo) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is UpdateFlowState.Downloading -> {
                    Text(
                        text = "Downloading v${updateState.updateInfo.version}: ${updateState.progressPercent}%",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.cyan,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (updateState.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is UpdateFlowState.ReadyToInstall -> {
                    Text(
                        text = "APK verified and ready for installation.",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.success,
                    )
                }

                is UpdateFlowState.PermissionRequired -> {
                    Text(
                        text = "Grant 'Install Unknown Apps' permission in Android Settings to finish updating.",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.warning,
                    )
                }

                is UpdateFlowState.Error -> {
                    Text(
                        text = updateState.message,
                        style = MaximTheme.typography.bodySmall,
                        color = MaximTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MaximSecondaryButton(
                        text = "Retry Update Check",
                        leadingIcon = MaximIcons.Refresh,
                        onClick = onCheckForUpdates,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        SettingsToggle(
            title = "Automatic Update Checks",
            subtitle = "Check GitHub Releases periodically in the background",
            checked = uiState.settings.autoCheckUpdates,
            onCheckedChange = onToggleAutoCheckUpdates,
            icon = MaximIcons.Update,
        )

        SettingsToggle(
            title = "Include Pre-Release Builds",
            subtitle = "Opt in to beta and release-candidate builds",
            checked = uiState.settings.allowPreReleaseUpdates,
            onCheckedChange = onTogglePreRelease,
            icon = MaximIcons.Code,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MaximSecondaryButton(
                text = "Changelog",
                leadingIcon = MaximIcons.History,
                onClick = { activeInfoDialog = "changelog" },
                modifier = Modifier.weight(1f),
            )
            MaximSecondaryButton(
                text = "Licenses",
                leadingIcon = MaximIcons.Info,
                onClick = { activeInfoDialog = "licenses" },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MaximSecondaryButton(
                text = "Privacy & Terms",
                leadingIcon = MaximIcons.Security,
                onClick = { activeInfoDialog = "privacy" },
                modifier = Modifier.weight(1f),
            )
            MaximSecondaryButton(
                text = "GitHub Repo",
                leadingIcon = MaximIcons.Globe,
                onClick = { uriHandler.openUri(repoUrl) },
                modifier = Modifier.weight(1f),
            )
        }
    }

    activeInfoDialog?.let { dialogType ->
        AlertDialog(
            onDismissRequest = { activeInfoDialog = null },
            title = {
                Text(
                    when (dialogType) {
                        "changelog" -> "Changelog — v${uiState.currentAppVersion}"
                        "licenses" -> "Open-Source Licenses"
                        else -> "Privacy & Terms"
                    },
                )
            },
            text = {
                Text(
                    when (dialogType) {
                        "changelog" -> "• Multi-provider LLM routing (OpenRouter, Groq, Gemini, OpenAI, Anthropic, Mistral, DeepSeek, Together AI, Cerebras, Custom)\n• Encrypted API key storage & PBKDF2 App Lock\n• Voice pipeline with MAXIM & KELLY prosody\n• Notification filtering & Automation routines"
                        "licenses" -> "Built with Kotlin, Jetpack Compose, Material 3, Room, Hilt, Ktor, OkHttp, Retrofit, Coil, Timber, and AndroidX Security/Biometric libraries under Apache-2.0 / MIT licenses."
                        else -> "MAXIM stores your conversations, memories, and API keys locally on your device using Android Keystore-backed encryption. Prompts are sent only to the AI providers you explicitly configure."
                    },
                    style = MaximTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { activeInfoDialog = null }) {
                    Text("Close")
                }
            },
        )
    }
}
