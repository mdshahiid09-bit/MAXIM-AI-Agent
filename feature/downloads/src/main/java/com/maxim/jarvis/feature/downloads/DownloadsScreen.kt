package com.maxim.jarvis.feature.downloads

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.common.isValidHttpUrl
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.feature.downloads.component.DownloadCard

/**
 * Full-featured Downloads Manager screen with Active / Completed / Failed tabs,
 * real-time progress, HTTP range-support notices, FileProvider opening, and manual URL enqueueing.
 */
@Composable
fun DownloadsScreen(
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    DownloadsScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSelectTab = viewModel::selectTab,
        onShowEnqueueDialog = viewModel::showEnqueueDialog,
        onHideEnqueueDialog = viewModel::hideEnqueueDialog,
        onEnqueueDownload = viewModel::enqueueManualDownload,
        onPause = viewModel::pauseDownload,
        onResume = viewModel::resumeDownload,
        onCancel = viewModel::cancelDownload,
        onRetry = viewModel::retryDownload,
        onOpen = viewModel::openDownload,
        onDelete = viewModel::deleteDownload,
        onClearFinished = viewModel::clearFinished,
        onDismissRangeNotice = viewModel::dismissRangeNotice,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

@Composable
fun DownloadsScreenContent(
    uiState: DownloadsUiState,
    onSelectTab: (DownloadTab) -> Unit,
    onShowEnqueueDialog: () -> Unit,
    onHideEnqueueDialog: () -> Unit,
    onEnqueueDownload: (url: String, customFileName: String?) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onOpen: (Download) -> Unit,
    onDelete: (Download) -> Unit,
    onClearFinished: () -> Unit,
    onDismissRangeNotice: () -> Unit,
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
                title = "Downloads",
                subtitle = "${uiState.activeDownloads.size} active",
                navigationIcon = if (onNavigateBack != null) MaximIcons.ArrowBack else null,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                actions = {
                    if (uiState.hasFinishedItems) {
                        MaximIconButton(
                            icon = MaximIcons.Outlined.Delete,
                            contentDescription = "Clear finished downloads",
                            onClick = onClearFinished,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    MaximIconButton(
                        icon = MaximIcons.Add,
                        contentDescription = "Add download URL",
                        onClick = onShowEnqueueDialog,
                    )
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onShowEnqueueDialog,
                modifier = Modifier.navigationBarsPadding(),
                containerColor = extendedColors.cyan,
                contentColor = MaximColors.TextOnCyan,
            ) {
                Icon(
                    imageVector = MaximIcons.Add,
                    contentDescription = "New download",
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            DownloadTabRow(
                selectedTab = uiState.selectedTab,
                counts = mapOf(
                    DownloadTab.Active to uiState.activeDownloads.size,
                    DownloadTab.Completed to uiState.completedDownloads.size,
                    DownloadTab.Failed to uiState.failedDownloads.size,
                ),
                onSelectTab = onSelectTab,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )

            AnimatedVisibility(visible = !uiState.rangeSupportNotice.isNullOrBlank()) {
                GlassmorphicCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    borderColor = extendedColors.warning.copy(alpha = 0.6f),
                    glowColor = extendedColors.warningGlow,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = MaximIcons.Warning,
                            contentDescription = null,
                            tint = extendedColors.warning,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = uiState.rangeSupportNotice.orEmpty(),
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        MaximIconButton(
                            icon = MaximIcons.Close,
                            contentDescription = "Dismiss notice",
                            onClick = onDismissRangeNotice,
                            size = 48.dp,
                            iconSize = 16.dp,
                        )
                    }
                }
            }

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    OrbPulseLoading(label = "Loading downloads...")
                }
            } else {
                val items = uiState.currentTabItems
                if (items.isEmpty()) {
                    val (emptyTitle, emptyDesc) = when (uiState.selectedTab) {
                        DownloadTab.Active -> "No active downloads" to
                            "Tap + to download a file, model asset, or release directly."
                        DownloadTab.Completed -> "No completed downloads" to
                            "Files you finish downloading will appear here for quick access."
                        DownloadTab.Failed -> "No failed downloads" to
                            "Interrupted or cancelled downloads will appear here so you can retry."
                    }
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            title = emptyTitle,
                            description = emptyDesc,
                            icon = MaximIcons.Outlined.Download,
                            actionLabel = if (uiState.selectedTab == DownloadTab.Active) "Add Download URL" else null,
                            onAction = if (uiState.selectedTab == DownloadTab.Active) onShowEnqueueDialog else null,
                            actionIcon = MaximIcons.Add,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = items,
                            key = { it.id },
                        ) { download ->
                            DownloadCard(
                                download = download,
                                onPause = { onPause(download.id) },
                                onResume = { onResume(download.id) },
                                onCancel = { onCancel(download.id) },
                                onRetry = { onRetry(download.id) },
                                onOpen = { onOpen(download) },
                                onDelete = { onDelete(download) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.isEnqueueDialogVisible) {
        EnqueueDownloadDialog(
            onDismiss = onHideEnqueueDialog,
            onConfirm = onEnqueueDownload,
        )
    }
}

@Composable
private fun DownloadTabRow(
    selectedTab: DownloadTab,
    counts: Map<DownloadTab, Int>,
    onSelectTab: (DownloadTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DownloadTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val count = counts[tab] ?: 0
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(MaximShapeTokens.Chip)
                    .background(
                        if (selected) {
                            extendedColors.cyan.copy(alpha = 0.18f)
                        } else {
                            extendedColors.glassSurface.copy(alpha = 0.5f)
                        },
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) extendedColors.cyan else extendedColors.glassBorder,
                        shape = MaximShapeTokens.Chip,
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${tab.label} ($count)",
                    style = MaximTheme.typography.labelMedium,
                    color = if (selected) extendedColors.cyan else extendedColors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun EnqueueDownloadDialog(
    onDismiss: () -> Unit,
    onConfirm: (url: String, customFileName: String?) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    var urlText by remember { mutableStateOf("") }
    var fileNameText by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = extendedColors.surfaceLevel1,
        title = {
            Text(
                text = "New Download",
                style = MaximTheme.typography.titleLarge,
                color = extendedColors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MaximTextField(
                    value = urlText,
                    onValueChange = {
                        urlText = it
                        urlError = null
                    },
                    label = "Download URL",
                    placeholder = "https://example.com/file.zip",
                    errorText = urlError,
                    leadingIcon = MaximIcons.Globe,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                )
                MaximTextField(
                    value = fileNameText,
                    onValueChange = { fileNameText = it },
                    label = "File Name (optional)",
                    placeholder = "Auto-detected from URL",
                    leadingIcon = MaximIcons.File,
                    imeAction = ImeAction.Done,
                )
            }
        },
        confirmButton = {
            MaximPrimaryButton(
                text = "Download",
                onClick = {
                    val trimmed = urlText.trim()
                    if (!trimmed.isValidHttpUrl()) {
                        urlError = "Enter a valid http:// or https:// URL"
                    } else {
                        onConfirm(trimmed, fileNameText.trim().ifBlank { null })
                    }
                },
                leadingIcon = MaximIcons.Download,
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
