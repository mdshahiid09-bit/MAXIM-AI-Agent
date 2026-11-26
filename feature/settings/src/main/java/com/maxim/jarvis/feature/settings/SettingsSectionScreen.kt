package com.maxim.jarvis.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.permissions.PermissionScreen
import com.maxim.jarvis.feature.settings.section.AboutSection
import com.maxim.jarvis.feature.settings.section.AccessibilitySection
import com.maxim.jarvis.feature.settings.section.AiBehaviourSection
import com.maxim.jarvis.feature.settings.section.AppearanceSection
import com.maxim.jarvis.feature.settings.section.CustomInstructionsSection
import com.maxim.jarvis.feature.settings.section.DataStorageSection
import com.maxim.jarvis.feature.settings.section.IntegrationsSection
import com.maxim.jarvis.feature.settings.section.LanguageSection
import com.maxim.jarvis.feature.settings.section.NotificationsAndAutomationSection
import com.maxim.jarvis.feature.settings.section.PerformanceSection
import com.maxim.jarvis.feature.settings.section.PersonalInfoSection
import com.maxim.jarvis.feature.settings.section.SecuritySection
import com.maxim.jarvis.feature.settings.section.VoiceSettingsSection

/**
 * Detail host screen for any settings section identifier passed via `MaximRoute.SettingsSection`.
 */
@Composable
fun SettingsSectionScreen(
    section: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToProviders: (() -> Unit)? = null,
    onNavigateToPersonas: (() -> Unit)? = null,
    onNavigateToMemory: (() -> Unit)? = null,
    onNavigateToTerminal: (() -> Unit)? = null,
    onNavigateToActivity: (() -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    val normalizedSection = remember(section) { normalizeSectionId(section) }

    if (normalizedSection == SettingsCategoryId.PERMISSIONS) {
        PermissionScreen(
            permissionManager = viewModel.permissionManager,
            onNavigateBack = onNavigateBack,
            modifier = modifier,
        )
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaximTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            MaximTopBar(
                title = sectionTitle(normalizedSection),
                subtitle = "SETTINGS",
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = normalizedSection) {
                when (normalizedSection) {
                    SettingsCategoryId.PERSONAL_INFO -> PersonalInfoSection(
                        uiState = uiState,
                        onSaveProfile = viewModel::updateUserProfile,
                    )

                    SettingsCategoryId.CUSTOM_INSTRUCTIONS -> CustomInstructionsSection(
                        uiState = uiState,
                        onUpdateExtra = viewModel::updateExtraPreference,
                        onUpdateMaxContext = { count ->
                            viewModel.updateSettings(SettingsCategoryId.CUSTOM_INSTRUCTIONS) {
                                it.copy(maxContextMessages = count)
                            }
                        },
                        onToggleAutoSaveMemory = { enabled ->
                            viewModel.updateSettings(SettingsCategoryId.CUSTOM_INSTRUCTIONS) {
                                it.copy(autoSaveMemory = enabled)
                            }
                        },
                    )

                    SettingsCategoryId.APPEARANCE -> AppearanceSection(
                        uiState = uiState,
                        onSetThemeMode = viewModel::setThemeMode,
                        onToggleDynamicColor = { enabled ->
                            viewModel.updateSettings(SettingsCategoryId.APPEARANCE) {
                                it.copy(dynamicColorEnabled = enabled)
                            }
                        },
                        onUpdateExtra = viewModel::updateExtraPreference,
                    )

                    SettingsCategoryId.LANGUAGE -> LanguageSection(
                        uiState = uiState,
                        onUpdateExtra = viewModel::updateExtraPreference,
                        onUpdateProfile = viewModel::updateUserProfile,
                    )

                    SettingsCategoryId.VOICE -> VoiceSettingsSection(
                        uiState = uiState,
                        onSetVoiceConfig = viewModel::setVoiceConfig,
                        onToggleVoiceEnabled = { enabled ->
                            viewModel.updateSettings(SettingsCategoryId.VOICE) {
                                it.copy(voiceEnabled = enabled)
                            }
                        },
                        onPreviewVoice = viewModel::previewVoice,
                        onStopPreview = viewModel::stopVoicePreview,
                    )

                    SettingsCategoryId.SECURITY -> SecuritySection(
                        uiState = uiState,
                        biometricHelper = viewModel.biometricHelper,
                        onSetPin = viewModel::setPinLock,
                        onSetPassword = viewModel::setPasswordLock,
                        onSetBiometric = viewModel::setBiometricLock,
                        onSetLockTimeoutMs = viewModel::setLockTimeoutMs,
                        onClearAllLocks = viewModel::clearAllLocks,
                    )

                    SettingsCategoryId.NOTIFICATIONS,
                    SettingsCategoryId.AUTOMATION,
                    -> NotificationsAndAutomationSection(
                        uiState = uiState,
                        permissionManager = viewModel.permissionManager,
                        onSetAllowedPackages = viewModel::setNotificationAllowedPackages,
                        onSetQuietHours = viewModel::setQuietHours,
                        onSetSensitiveRedaction = viewModel::setSensitiveRedaction,
                        onSetIgnoreOngoing = viewModel::setIgnoreOngoingNotifications,
                        onSaveRoutine = viewModel::saveRoutine,
                        onToggleRoutine = viewModel::toggleRoutine,
                        onDeleteRoutine = viewModel::deleteRoutine,
                    )

                    SettingsCategoryId.INTEGRATIONS -> IntegrationsSection(
                        uiState = uiState,
                        onUpdateExtra = viewModel::updateExtraPreference,
                    )

                    SettingsCategoryId.AI_BEHAVIOUR -> AiBehaviourSection(
                        uiState = uiState,
                        onUpdateExtra = viewModel::updateExtraPreference,
                        onToggleStreaming = { enabled ->
                            viewModel.updateSettings(SettingsCategoryId.AI_BEHAVIOUR) {
                                it.copy(streamingEnabled = enabled)
                            }
                        },
                    )

                    SettingsCategoryId.PERFORMANCE -> PerformanceSection(
                        uiState = uiState,
                        onUpdateExtra = viewModel::updateExtraPreference,
                        onClearCache = viewModel::clearCache,
                    )

                    SettingsCategoryId.ACCESSIBILITY -> AccessibilitySection(
                        uiState = uiState,
                        onUpdateExtra = viewModel::updateExtraPreference,
                        onToggleHaptics = { enabled ->
                            viewModel.updateSettings(SettingsCategoryId.ACCESSIBILITY) {
                                it.copy(hapticFeedbackEnabled = enabled)
                            }
                        },
                    )

                    SettingsCategoryId.DATA_STORAGE -> DataStorageSection(
                        uiState = uiState,
                        onRefreshStats = viewModel::refreshStorageStats,
                        onClearCache = viewModel::clearCache,
                        onExportBackup = viewModel::exportBackupJson,
                        onImportBackup = viewModel::importBackupJson,
                        onClearExportedBackup = viewModel::clearExportedBackup,
                        onDeleteAllData = viewModel::deleteAllData,
                    )

                    SettingsCategoryId.ABOUT -> AboutSection(
                        uiState = uiState,
                        onCheckForUpdates = viewModel::checkForUpdates,
                        onDownloadUpdate = viewModel::downloadUpdate,
                        onToggleAutoCheckUpdates = { enabled ->
                            viewModel.updateSettings(SettingsCategoryId.ABOUT) {
                                it.copy(autoCheckUpdates = enabled)
                            }
                        },
                        onTogglePreRelease = { enabled ->
                            viewModel.updateSettings(SettingsCategoryId.ABOUT) {
                                it.copy(allowPreReleaseUpdates = enabled)
                            }
                        },
                    )

                    SettingsCategoryId.PROVIDERS -> FeatureRedirectCard(
                        title = "AI & Providers",
                        description = "Configure API keys, test live connections, discover models, and assign task routing.",
                        buttonLabel = "Open AI Providers",
                        onOpen = { onNavigateToProviders?.invoke() },
                    )

                    SettingsCategoryId.PERSONAS -> FeatureRedirectCard(
                        title = "Personas",
                        description = "Switch between MAXIM, KELLY, and custom personas with tailored prompts and voice profiles.",
                        buttonLabel = "Open Personas",
                        onOpen = { onNavigateToPersonas?.invoke() },
                    )

                    SettingsCategoryId.MEMORY -> FeatureRedirectCard(
                        title = "Memory Management",
                        description = "Inspect, search, pin, or delete stored long-term facts.",
                        buttonLabel = "Open Memory Manager",
                        onOpen = { onNavigateToMemory?.invoke() },
                    )

                    SettingsCategoryId.TERMINAL -> FeatureRedirectCard(
                        title = "Terminal & Dev Tools",
                        description = "Run local shell commands and inspect device diagnostics.",
                        buttonLabel = "Open Terminal",
                        onOpen = { onNavigateToTerminal?.invoke() },
                    )

                    SettingsCategoryId.ACTIVITY -> FeatureRedirectCard(
                        title = "Activity & Agent History",
                        description = "Review autonomous tool executions, timings, and outcomes.",
                        buttonLabel = "Open Activity Log",
                        onOpen = { onNavigateToActivity?.invoke() },
                    )

                    else -> PersonalInfoSection(
                        uiState = uiState,
                        onSaveProfile = viewModel::updateUserProfile,
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun FeatureRedirectCard(
    title: String,
    description: String,
    buttonLabel: String,
    onOpen: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = extendedColors.cyan.copy(alpha = 0.45f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                style = MaximTheme.typography.titleMedium,
                color = extendedColors.textPrimary,
            )
            Text(
                text = description,
                style = MaximTheme.typography.bodyMedium,
                color = extendedColors.textSecondary,
            )
            MaximPrimaryButton(
                text = buttonLabel,
                leadingIcon = MaximIcons.ArrowForward,
                onClick = onOpen,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun normalizeSectionId(raw: String): String = when (raw.lowercase()) {
    Constants.SettingsSections.GENERAL -> SettingsCategoryId.PERSONAL_INFO
    Constants.SettingsSections.PRIVACY -> SettingsCategoryId.SECURITY
    Constants.SettingsSections.UPDATES -> SettingsCategoryId.ABOUT
    else -> raw.lowercase()
}

private fun sectionTitle(sectionId: String): String =
    buildSettingsCategories().firstOrNull { it.id == sectionId }?.title ?: "Settings"
