package com.maxim.jarvis.feature.activity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.designsystem.component.CircularLoading
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TaskStep
import com.maxim.jarvis.domain.model.UpdateStatus

@Composable
fun ActivityScreen(
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ActivityViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = MaximTheme.extendedColors
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusMessage()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = if (extendedColors.isDark) MaximGradients.DarkBackdrop else MaximGradients.LightBackdrop,
            ),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MaximTopBar(
                title = "Activity",
                subtitle = "${uiState.items.size} events",
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                actions = {
                    if (uiState.items.isNotEmpty()) {
                        MaximIconButton(
                            icon = MaximIcons.Delete,
                            contentDescription = "Clear history",
                            onClick = viewModel::requestClearHistory,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MaximTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = "Search tasks, tools, downloads, updates...",
                leadingIcon = MaximIcons.Search,
                singleLine = true,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActivityFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = uiState.selectedFilter == filter,
                        onClick = { viewModel.onFilterSelected(filter) },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                            selectedLabelColor = extendedColors.cyan,
                        ),
                    )
                }
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularLoading(label = "Loading activity timeline...")
                    }
                }

                uiState.items.isEmpty() -> {
                    EmptyState(
                        title = "No Activity Yet",
                        description = "Autonomous agent runs, downloads, and app updates will appear here.",
                        icon = MaximIcons.Outlined.History,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(uiState.items, key = { it.id }) { item ->
                            when (item) {
                                is ActivityTimelineItem.AgentTaskItem -> {
                                    AgentTaskTimelineCard(
                                        task = item.task,
                                        isExpanded = item.task.taskId in uiState.expandedTaskIds,
                                        onToggleExpand = { viewModel.toggleTaskExpanded(item.task.taskId) },
                                    )
                                }
                                is ActivityTimelineItem.DownloadItem -> {
                                    DownloadTimelineCard(item)
                                }
                                is ActivityTimelineItem.UpdateItem -> {
                                    UpdateTimelineCard(item)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showClearConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::dismissClearHistory,
            icon = {
                Icon(
                    imageVector = MaximIcons.Delete,
                    contentDescription = null,
                    tint = MaximTheme.colorScheme.error,
                )
            },
            title = { Text("Clear Activity History?") },
            text = {
                Text("This removes all recorded agent task traces, update logs, and finished download entries.")
            },
            confirmButton = {
                MaximPrimaryButton(
                    text = "Clear History",
                    onClick = viewModel::confirmClearHistory,
                )
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissClearHistory) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun AgentTaskTimelineCard(
    task: TaskResult,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val statusColor = statusColor(task.status)

    GlassmorphicCard(
        borderColor = statusColor.copy(alpha = 0.55f),
        onClick = onToggleExpand,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor),
                )
                Text(
                    text = task.agentType.displayName.uppercase(),
                    style = MaximTheme.typography.hudLabel,
                    color = extendedColors.cyan,
                )
            }
            Text(
                text = "${task.status.name.uppercase()} • ${formatDuration(task.durationMs)}",
                style = MaximTheme.typography.hudLabel,
                color = statusColor,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = task.taskDescription,
            style = MaximTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = extendedColors.textPrimary,
            maxLines = if (isExpanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (!task.summary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = task.summary.orEmpty(),
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
                maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${task.steps.size} steps • ${DateTimeUtil.formatRelativeTime(task.startedAt)}",
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textTertiary,
            )
            Text(
                text = if (isExpanded) "Hide Trace" else "View Trace",
                style = MaximTheme.typography.labelMedium,
                color = extendedColors.cyan,
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HorizontalDivider(color = extendedColors.glassBorder)

                if (!task.error.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaximShapeTokens.GlassCard)
                            .background(MaximTheme.colorScheme.error.copy(alpha = 0.12f))
                            .border(1.dp, MaximTheme.colorScheme.error.copy(alpha = 0.45f), MaximShapeTokens.GlassCard)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "Task Error: ${task.error}",
                            style = MaximTheme.typography.codeInline,
                            color = MaximTheme.colorScheme.error,
                        )
                    }
                }

                task.steps.forEach { step ->
                    TaskStepTraceRow(step = step)
                }
            }
        }
    }
}

@Composable
private fun TaskStepTraceRow(step: TaskStep) {
    val extendedColors = MaximTheme.extendedColors
    val stepColor = statusColor(step.status)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaximShapeTokens.GlassCard)
            .background(extendedColors.surfaceLevel1.copy(alpha = 0.7f))
            .border(1.dp, extendedColors.glassBorder.copy(alpha = 0.5f), MaximShapeTokens.GlassCard)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Step ${step.stepNumber}: ${step.title}",
                style = MaximTheme.typography.labelLarge,
                color = extendedColors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${step.status.name} • ${formatDuration(step.durationMs)}",
                style = MaximTheme.typography.hudLabel,
                color = stepColor,
            )
        }

        if (step.description.isNotBlank()) {
            Text(
                text = step.description,
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
        }

        if (!step.toolName.isNullOrBlank()) {
            Text(
                text = "Tool: ${step.toolName}",
                style = MaximTheme.typography.codeInline,
                color = extendedColors.cyan,
            )
        }

        if (!step.output.isNullOrBlank()) {
            Text(
                text = step.output.orEmpty(),
                style = MaximTheme.typography.codeBlock,
                color = extendedColors.textSecondary,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (!step.error.isNullOrBlank()) {
            Text(
                text = "Error: ${step.error}",
                style = MaximTheme.typography.codeInline,
                color = MaximTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun DownloadTimelineCard(item: ActivityTimelineItem.DownloadItem) {
    val download = item.download
    val extendedColors = MaximTheme.extendedColors
    val color = when (download.status) {
        DownloadStatus.Completed -> extendedColors.success
        DownloadStatus.Failed, DownloadStatus.Cancelled -> MaximTheme.colorScheme.error
        else -> extendedColors.cyan
    }

    GlassmorphicCard(borderColor = color.copy(alpha = 0.5f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = MaximIcons.Download,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "DOWNLOAD",
                    style = MaximTheme.typography.hudLabel,
                    color = color,
                )
            }
            Text(
                text = download.status.name.uppercase(),
                style = MaximTheme.typography.hudLabel,
                color = color,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = download.fileName,
            style = MaximTheme.typography.titleSmall,
            color = extendedColors.textPrimary,
        )
        Text(
            text = "${download.progressPercent}% • ${DateTimeUtil.formatRelativeTime(item.timestamp)}",
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.textTertiary,
        )
        if (!download.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = download.errorMessage.orEmpty(),
                style = MaximTheme.typography.bodySmall,
                color = MaximTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun UpdateTimelineCard(item: ActivityTimelineItem.UpdateItem) {
    val update = item.update
    val extendedColors = MaximTheme.extendedColors
    val color = when (update.status) {
        UpdateStatus.Installed, UpdateStatus.Downloaded, UpdateStatus.UpToDate -> extendedColors.success
        UpdateStatus.Failed -> MaximTheme.colorScheme.error
        else -> extendedColors.violetLight
    }

    GlassmorphicCard(borderColor = color.copy(alpha = 0.5f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = MaximIcons.Update,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "APP UPDATE",
                    style = MaximTheme.typography.hudLabel,
                    color = color,
                )
            }
            Text(
                text = update.status.name.uppercase(),
                style = MaximTheme.typography.hudLabel,
                color = color,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${update.releaseName} (${update.version})",
            style = MaximTheme.typography.titleSmall,
            color = extendedColors.textPrimary,
        )
        if (item.timestamp > 0L) {
            Text(
                text = DateTimeUtil.formatRelativeTime(item.timestamp),
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textTertiary,
            )
        }
    }
}

@Composable
private fun statusColor(status: TaskStatus): Color {
    val extendedColors = MaximTheme.extendedColors
    return when (status) {
        TaskStatus.Completed -> extendedColors.success
        TaskStatus.Failed, TaskStatus.Cancelled -> MaximTheme.colorScheme.error
        TaskStatus.Running -> extendedColors.cyan
        TaskStatus.Pending -> extendedColors.warning
    }
}

private fun formatDuration(durationMs: Long): String = when {
    durationMs < 1000L -> "${durationMs}ms"
    durationMs < 60_000L -> String.format("%.1fs", durationMs / 1000.0)
    else -> "${durationMs / 60_000L}m ${(durationMs % 60_000L) / 1000L}s"
}
