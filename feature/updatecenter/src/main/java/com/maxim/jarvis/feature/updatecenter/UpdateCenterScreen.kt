package com.maxim.jarvis.feature.updatecenter

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.formatFileSize
import com.maxim.jarvis.core.designsystem.component.ErrorState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.updates.UpdateChannel
import com.maxim.jarvis.core.updates.UpdateFlowState
import com.maxim.jarvis.domain.model.UpdateInfo
import com.mikepenz.markdown.m3.Markdown
import java.io.File

/**
 * Update Center screen displaying installed version, release channel selector, configurable
 * GitHub owner/repo source, release notes, SHA-256 status, animated APK download progress,
 * and install permission handling.
 */
@Composable
fun UpdateCenterScreen(
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: UpdateViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshInstallPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    UpdateCenterScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onCheckForUpdates = viewModel::checkForUpdates,
        onSelectChannel = viewModel::selectChannel,
        onShowRepoDialog = viewModel::showRepoDialog,
        onHideRepoDialog = viewModel::hideRepoDialog,
        onSaveRepo = viewModel::saveGithubRepository,
        onResetRepo = viewModel::resetGithubRepositoryToDefault,
        onDownloadUpdate = viewModel::downloadUpdate,
        onInstallUpdate = viewModel::installUpdate,
        onOpenInstallPermission = viewModel::openInstallPermissionSettings,
        onDismissOptional = viewModel::dismissOptionalUpdate,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

@Composable
fun UpdateCenterScreenContent(
    uiState: UpdateCenterUiState,
    onCheckForUpdates: () -> Unit,
    onSelectChannel: (UpdateChannel) -> Unit,
    onShowRepoDialog: () -> Unit,
    onHideRepoDialog: () -> Unit,
    onSaveRepo: (owner: String, repo: String) -> Unit,
    onResetRepo: () -> Unit,
    onDownloadUpdate: (UpdateInfo) -> Unit,
    onInstallUpdate: (UpdateInfo, File) -> Unit,
    onOpenInstallPermission: () -> Unit,
    onDismissOptional: (String) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val backdrop = if (extendedColors.isDark) MaximGradients.DarkBackdrop else MaximGradients.LightBackdrop

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MaximTopBar(
                title = "Update Center",
                subtitle = "v${uiState.currentVersion} (${uiState.currentVersionCode})",
                navigationIcon = if (onNavigateBack != null) MaximIcons.ArrowBack else null,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                actions = {
                    MaximIconButton(
                        icon = MaximIcons.Refresh,
                        contentDescription = "Check for updates",
                        onClick = onCheckForUpdates,
                    )
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "version_source_card") {
                CurrentVersionCard(
                    currentVersion = uiState.currentVersion,
                    currentVersionCode = uiState.currentVersionCode,
                    githubOwner = uiState.githubOwner,
                    githubRepo = uiState.githubRepo,
                    onConfigureRepo = onShowRepoDialog,
                )
            }

            item(key = "channel_selector") {
                ChannelSelectorCard(
                    selectedChannel = uiState.selectedChannel,
                    onSelectChannel = onSelectChannel,
                )
            }

            item(key = "update_flow_state") {
                UpdateFlowStateCard(
                    flowState = uiState.flowState,
                    currentVersion = uiState.currentVersion,
                    dismissedOptionalVersion = uiState.dismissedOptionalVersion,
                    canRequestPackageInstalls = uiState.canRequestPackageInstalls,
                    onCheckForUpdates = onCheckForUpdates,
                    onDownloadUpdate = onDownloadUpdate,
                    onInstallUpdate = onInstallUpdate,
                    onOpenInstallPermission = onOpenInstallPermission,
                    onDismissOptional = onDismissOptional,
                )
            }

            if (uiState.updateHistory.isNotEmpty()) {
                item(key = "history_header") {
                    Text(
                        text = "Release History",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                items(
                    items = uiState.updateHistory,
                    key = { it.id },
                ) { historyItem ->
                    UpdateHistoryCard(updateInfo = historyItem)
                }
            }
        }
    }

    if (uiState.isRepoDialogVisible) {
        GithubRepoConfigDialog(
            initialOwner = uiState.githubOwner,
            initialRepo = uiState.githubRepo,
            onDismiss = onHideRepoDialog,
            onSave = onSaveRepo,
            onReset = onResetRepo,
        )
    }
}

@Composable
private fun CurrentVersionCard(
    currentVersion: String,
    currentVersionCode: Int,
    githubOwner: String,
    githubRepo: String,
    onConfigureRepo: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Installed Version",
                    style = MaximTheme.typography.labelMedium,
                    color = extendedColors.textSecondary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "MAXIM v$currentVersion",
                    style = MaximTheme.typography.headlineSmall,
                    color = extendedColors.cyan,
                )
                Text(
                    text = "Build $currentVersionCode",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textTertiary,
                )
            }
            Icon(
                imageVector = MaximIcons.Update,
                contentDescription = null,
                tint = extendedColors.cyan,
                modifier = Modifier.size(32.dp),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "GitHub Release Source",
                    style = MaximTheme.typography.labelSmall,
                    color = extendedColors.textTertiary,
                )
                Text(
                    text = "$githubOwner/$githubRepo",
                    style = MaximTheme.typography.bodyMedium,
                    color = extendedColors.textPrimary,
                )
            }
            MaximSecondaryButton(
                text = "Configure",
                onClick = onConfigureRepo,
                leadingIcon = MaximIcons.Edit,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun ChannelSelectorCard(
    selectedChannel: UpdateChannel,
    onSelectChannel: (UpdateChannel) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = "Release Channel",
            style = MaximTheme.typography.titleSmall,
            color = extendedColors.textPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Choose between vetted stable builds or early beta/experimental releases.",
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UpdateChannel.entries.forEach { channel ->
                val selected = channel == selectedChannel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(MaximShapeTokens.Chip)
                        .background(
                            if (selected) {
                                extendedColors.cyan.copy(alpha = 0.18f)
                            } else {
                                extendedColors.surfaceLevel2.copy(alpha = 0.6f)
                            },
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) extendedColors.cyan else extendedColors.glassBorder,
                            shape = MaximShapeTokens.Chip,
                        )
                        .clickable { onSelectChannel(channel) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = channel.displayName,
                        style = MaximTheme.typography.labelMedium,
                        color = if (selected) extendedColors.cyan else extendedColors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateFlowStateCard(
    flowState: UpdateFlowState,
    currentVersion: String,
    dismissedOptionalVersion: String?,
    canRequestPackageInstalls: Boolean,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (UpdateInfo) -> Unit,
    onInstallUpdate: (UpdateInfo, File) -> Unit,
    onOpenInstallPermission: () -> Unit,
    onDismissOptional: (String) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors

    when (flowState) {
        UpdateFlowState.Idle -> {
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Ready to Check for Updates",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Query GitHub Releases for newer verified MAXIM APK builds.",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    MaximPrimaryButton(
                        text = "Check for Updates",
                        onClick = onCheckForUpdates,
                        leadingIcon = MaximIcons.Refresh,
                    )
                }
            }
        }

        UpdateFlowState.Checking -> {
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(28.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    OrbPulseLoading(label = "Checking GitHub releases...")
                }
            }
        }

        is UpdateFlowState.UpToDate -> {
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = extendedColors.success.copy(alpha = 0.55f),
                glowColor = extendedColors.successGlow,
                contentPadding = PaddingValues(20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = MaximIcons.Check,
                        contentDescription = null,
                        tint = extendedColors.success,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "You're up to date",
                            style = MaximTheme.typography.titleMedium,
                            color = extendedColors.textPrimary,
                        )
                        Text(
                            text = "MAXIM v${flowState.currentVersion} is the latest release on this channel.",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                MaximSecondaryButton(
                    text = "Check Again",
                    onClick = onCheckForUpdates,
                    leadingIcon = MaximIcons.Refresh,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        is UpdateFlowState.Available -> {
            val info = flowState.updateInfo
            if (!flowState.isMandatory && dismissedOptionalVersion == info.version) {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update v${info.version} deferred",
                                style = MaximTheme.typography.titleSmall,
                                color = extendedColors.textPrimary,
                            )
                            Text(
                                text = "Tap Check Again whenever you're ready to install.",
                                style = MaximTheme.typography.bodySmall,
                                color = extendedColors.textSecondary,
                            )
                        }
                        MaximSecondaryButton(
                            text = "View",
                            onClick = onCheckForUpdates,
                        )
                    }
                }
            } else {
                AvailableUpdateCard(
                    updateInfo = info,
                    channel = flowState.channel,
                    currentVersion = currentVersion,
                    isMandatory = flowState.isMandatory,
                    onDownload = { onDownloadUpdate(info) },
                    onLater = { onDismissOptional(info.version) },
                )
            }
        }

        is UpdateFlowState.Downloading -> {
            val animatedProgress by animateFloatAsState(
                targetValue = (flowState.progressPercent / 100f).coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                label = "updateDownloadProgress",
            )
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = extendedColors.cyan.copy(alpha = 0.65f),
                contentPadding = PaddingValues(20.dp),
            ) {
                Text(
                    text = "Downloading MAXIM v${flowState.updateInfo.version}",
                    style = MaximTheme.typography.titleMedium,
                    color = extendedColors.textPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (flowState.updateInfo.fileSizeBytes > 0L) {
                        "Package size: ${flowState.updateInfo.fileSizeBytes.formatFileSize()}"
                    } else {
                        "Downloading signed APK..."
                    },
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(MaximShapeTokens.Pill)
                        .background(extendedColors.surfaceLevel2),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
                            .clip(MaximShapeTokens.Pill)
                            .background(Brush.horizontalGradient(MaximColors.CyanElectricGradientColors)),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${flowState.progressPercent}% complete",
                    style = MaximTheme.typography.hudLabel,
                    color = extendedColors.cyan,
                )
            }
        }

        is UpdateFlowState.ReadyToInstall -> {
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = extendedColors.success.copy(alpha = 0.65f),
                glowColor = extendedColors.successGlow,
                contentPadding = PaddingValues(20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = MaximIcons.Security,
                        contentDescription = null,
                        tint = extendedColors.success,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "APK Verified & Ready",
                            style = MaximTheme.typography.titleMedium,
                            color = extendedColors.textPrimary,
                        )
                        Text(
                            text = "Signature & integrity checks passed for v${flowState.updateInfo.version}.",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                MaximPrimaryButton(
                    text = "Install Update",
                    onClick = { onInstallUpdate(flowState.updateInfo, flowState.apkFile) },
                    leadingIcon = MaximIcons.Download,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        is UpdateFlowState.PermissionRequired -> {
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = extendedColors.warning.copy(alpha = 0.65f),
                glowColor = extendedColors.warningGlow,
                contentPadding = PaddingValues(20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = MaximIcons.Security,
                        contentDescription = null,
                        tint = extendedColors.warning,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Install Permission Required",
                            style = MaximTheme.typography.titleMedium,
                            color = extendedColors.textPrimary,
                        )
                        Text(
                            text = "Android requires 'Allow from this source' permission to launch the package installer for verified MAXIM updates.",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                if (!canRequestPackageInstalls) {
                    MaximPrimaryButton(
                        text = "Open Install Settings",
                        onClick = onOpenInstallPermission,
                        leadingIcon = MaximIcons.Settings,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
                MaximSecondaryButton(
                    text = "Install Now",
                    onClick = { onInstallUpdate(flowState.updateInfo, flowState.apkFile) },
                    leadingIcon = MaximIcons.Check,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        is UpdateFlowState.Error -> {
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaximTheme.colorScheme.error.copy(alpha = 0.6f),
                glowColor = extendedColors.errorGlow,
                contentPadding = PaddingValues(16.dp),
            ) {
                ErrorState(
                    title = "Update Check Failed",
                    message = flowState.message,
                    onRetry = onCheckForUpdates,
                )
            }
        }
    }
}

@Composable
private fun AvailableUpdateCard(
    updateInfo: UpdateInfo,
    channel: UpdateChannel,
    currentVersion: String,
    isMandatory: Boolean,
    onDownload: () -> Unit,
    onLater: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = extendedColors.cyan.copy(alpha = 0.65f),
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Update Available",
                    style = MaximTheme.typography.hudLabel,
                    color = extendedColors.cyan,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "v${updateInfo.version}",
                    style = MaximTheme.typography.headlineMedium,
                    color = extendedColors.textPrimary,
                )
                Text(
                    text = "From v$currentVersion • ${channel.displayName} channel",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }

            Box(
                modifier = Modifier
                    .clip(MaximShapeTokens.Badge)
                    .background(extendedColors.cyan.copy(alpha = 0.16f))
                    .border(1.dp, extendedColors.cyan.copy(alpha = 0.5f), MaximShapeTokens.Badge)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = channel.displayName,
                    style = MaximTheme.typography.labelSmall,
                    color = extendedColors.cyan,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (updateInfo.fileSizeBytes > 0L) {
                MetadataPill(
                    label = "APK Size",
                    value = updateInfo.fileSizeBytes.formatFileSize(),
                    modifier = Modifier.weight(1f),
                )
            }
            MetadataPill(
                label = "Verification",
                value = if (!updateInfo.sha256.isNullOrBlank()) "SHA-256 + Signer" else "Signer Verified",
                modifier = Modifier.weight(1f),
            )
        }

        if (updateInfo.releaseNotes.isNotBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Release Notes",
                style = MaximTheme.typography.titleSmall,
                color = extendedColors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaximShapeTokens.Card)
                    .background(extendedColors.surfaceLevel1.copy(alpha = 0.7f))
                    .padding(12.dp),
            ) {
                Markdown(
                    content = updateInfo.releaseNotes,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isMandatory) {
                MaximSecondaryButton(
                    text = "Later",
                    onClick = onLater,
                    modifier = Modifier.weight(1f),
                )
            }
            MaximPrimaryButton(
                text = "Download & Install",
                onClick = onDownload,
                leadingIcon = MaximIcons.Download,
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}

@Composable
private fun MetadataPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    Column(
        modifier = modifier
            .clip(MaximShapeTokens.Chip)
            .background(extendedColors.surfaceLevel2.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaximTheme.typography.labelSmall,
            color = extendedColors.textTertiary,
        )
        Text(
            text = value,
            style = MaximTheme.typography.labelMedium,
            color = extendedColors.textPrimary,
        )
    }
}

@Composable
private fun UpdateHistoryCard(updateInfo: UpdateInfo) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = updateInfo.releaseName.ifBlank { "MAXIM v${updateInfo.version}" },
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                )
                val ts = updateInfo.installedAt ?: updateInfo.downloadedAt ?: updateInfo.publishedAt
                if (ts != null) {
                    Text(
                        text = DateTimeUtil.formatDate(ts),
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textTertiary,
                    )
                }
            }
            Text(
                text = updateInfo.status.name,
                style = MaximTheme.typography.labelSmall,
                color = extendedColors.cyan,
            )
        }
    }
}

@Composable
private fun GithubRepoConfigDialog(
    initialOwner: String,
    initialRepo: String,
    onDismiss: () -> Unit,
    onSave: (owner: String, repo: String) -> Unit,
    onReset: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    var ownerText by remember(initialOwner) { mutableStateOf(initialOwner) }
    var repoText by remember(initialRepo) { mutableStateOf(initialRepo) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = extendedColors.surfaceLevel1,
        title = {
            Text(
                text = "GitHub Release Source",
                style = MaximTheme.typography.titleLarge,
                color = extendedColors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MaximTextField(
                    value = ownerText,
                    onValueChange = { ownerText = it },
                    label = "Repository Owner",
                    placeholder = "mdshahiid09-bit",
                    imeAction = ImeAction.Next,
                )
                MaximTextField(
                    value = repoText,
                    onValueChange = { repoText = it },
                    label = "Repository Name",
                    placeholder = "MAXIM-AI-Agent",
                    imeAction = ImeAction.Done,
                )
                MaximTextButton(
                    text = "Reset to Default",
                    onClick = onReset,
                )
            }
        },
        confirmButton = {
            MaximPrimaryButton(
                text = "Save & Check",
                onClick = { onSave(ownerText, repoText) },
                enabled = ownerText.isNotBlank() && repoText.isNotBlank(),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = extendedColors.textSecondary,
                )
            }
        },
    )
}
