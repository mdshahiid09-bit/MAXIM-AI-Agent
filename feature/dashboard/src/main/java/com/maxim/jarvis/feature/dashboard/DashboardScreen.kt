package com.maxim.jarvis.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.AiOrbState
import com.maxim.jarvis.core.designsystem.component.AnimatedAiOrb
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.ErrorState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.feature.dashboard.component.CommandInput
import com.maxim.jarvis.feature.dashboard.component.QuickActionCard
import com.maxim.jarvis.feature.dashboard.component.RecentChatCard
import com.maxim.jarvis.feature.dashboard.component.SystemStatusBar

private data class QuickActionItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentColor: Color,
    val badgeText: String? = null,
    val onClick: () -> Unit,
)

@Composable
fun DashboardScreen(
    onNavigateToChatDetail: (String) -> Unit,
    onNavigateToVoiceAssistant: () -> Unit,
    onNavigateToCoding: () -> Unit,
    onNavigateToResearch: () -> Unit,
    onNavigateToTerminal: () -> Unit,
    onNavigateToFiles: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToDeviceControl: () -> Unit,
    onNavigateToPersonas: () -> Unit,
    onNavigateToMemory: () -> Unit,
    onNavigateToUpdates: () -> Unit,
    onNavigateToActivity: () -> Unit,
    onNavigateToProviders: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val commandInput by viewModel.commandInput.collectAsStateWithLifecycle()
    val isSubmittingCommand by viewModel.isSubmittingCommand.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is DashboardEvent.NavigateToChatDetail -> onNavigateToChatDetail(event.conversationId)
                is DashboardEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    val extendedColors = MaximTheme.extendedColors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            val subtitle = when (val state = uiState) {
                is DashboardUiState.Success ->
                    state.data.activePersona?.displayName ?: "SYSTEM ONLINE"
                else -> "INITIALIZING"
            }
            val hasUpdate = (uiState as? DashboardUiState.Success)?.data?.availableUpdate != null

            MaximTopBar(
                title = "MAXIM",
                subtitle = subtitle,
                showStatusIndicator = true,
                statusColor = if (uiState is DashboardUiState.Error) {
                    MaximTheme.colorScheme.error
                } else {
                    extendedColors.success
                },
                actions = {
                    if (hasUpdate) {
                        MaximIconButton(
                            icon = MaximIcons.Filled.Update,
                            contentDescription = "Update Available",
                            onClick = onNavigateToUpdates,
                            selected = true,
                            hasGlow = true,
                            size = 48.dp,
                            contentColor = extendedColors.warning,
                            borderColor = extendedColors.warning.copy(alpha = 0.7f),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    MaximIconButton(
                        icon = MaximIcons.Filled.Refresh,
                        contentDescription = "Refresh dashboard",
                        onClick = viewModel::refresh,
                        size = 48.dp,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    MaximIconButton(
                        icon = MaximIcons.Filled.Settings,
                        contentDescription = "Settings",
                        onClick = onNavigateToSettings,
                        size = 48.dp,
                    )
                },
            )
        },
    ) { innerPadding ->
        when (val state = uiState) {
            is DashboardUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    OrbPulseLoading(label = "Synchronizing MAXIM Core...")
                }
            }

            is DashboardUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = state.message,
                        onRetry = viewModel::refresh,
                    )
                }
            }

            is DashboardUiState.Success -> {
                DashboardSuccessContent(
                    data = state.data,
                    commandInput = commandInput,
                    isSubmittingCommand = isSubmittingCommand,
                    onCommandInputChanged = viewModel::onCommandInputChanged,
                    onSubmitCommand = viewModel::submitQuickCommand,
                    onNewChat = { viewModel.startNewChat(ChatMode.General) },
                    onNavigateToChatDetail = onNavigateToChatDetail,
                    onNavigateToVoiceAssistant = onNavigateToVoiceAssistant,
                    onNavigateToCoding = onNavigateToCoding,
                    onNavigateToResearch = onNavigateToResearch,
                    onNavigateToTerminal = onNavigateToTerminal,
                    onNavigateToFiles = onNavigateToFiles,
                    onNavigateToDownloads = onNavigateToDownloads,
                    onNavigateToDeviceControl = onNavigateToDeviceControl,
                    onNavigateToPersonas = onNavigateToPersonas,
                    onNavigateToMemory = onNavigateToMemory,
                    onNavigateToUpdates = onNavigateToUpdates,
                    onNavigateToActivity = onNavigateToActivity,
                    onNavigateToProviders = onNavigateToProviders,
                    contentPadding = innerPadding,
                )
            }
        }
    }
}

@Composable
private fun DashboardSuccessContent(
    data: DashboardContent,
    commandInput: String,
    isSubmittingCommand: Boolean,
    onCommandInputChanged: (String) -> Unit,
    onSubmitCommand: () -> Unit,
    onNewChat: () -> Unit,
    onNavigateToChatDetail: (String) -> Unit,
    onNavigateToVoiceAssistant: () -> Unit,
    onNavigateToCoding: () -> Unit,
    onNavigateToResearch: () -> Unit,
    onNavigateToTerminal: () -> Unit,
    onNavigateToFiles: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToDeviceControl: () -> Unit,
    onNavigateToPersonas: () -> Unit,
    onNavigateToMemory: () -> Unit,
    onNavigateToUpdates: () -> Unit,
    onNavigateToActivity: () -> Unit,
    onNavigateToProviders: () -> Unit,
    contentPadding: PaddingValues,
) {
    val extendedColors = MaximTheme.extendedColors

    val quickActions = remember(data.availableUpdate) {
        listOf(
            QuickActionItem(
                title = "New Chat",
                subtitle = "Start conversation",
                icon = MaximIcons.Filled.Add,
                accentColor = extendedColors.cyan,
                onClick = onNewChat,
            ),
            QuickActionItem(
                title = "Voice Mode",
                subtitle = "Hands-free AI",
                icon = MaximIcons.Filled.Mic,
                accentColor = extendedColors.electricBlueLight,
                onClick = onNavigateToVoiceAssistant,
            ),
            QuickActionItem(
                title = "Coding",
                subtitle = "Code & debug",
                icon = MaximIcons.Filled.Code,
                accentColor = extendedColors.violetLight,
                onClick = onNavigateToCoding,
            ),
            QuickActionItem(
                title = "Research",
                subtitle = "Deep synthesis",
                icon = MaximIcons.Filled.Search,
                accentColor = extendedColors.info,
                onClick = onNavigateToResearch,
            ),
            QuickActionItem(
                title = "Terminal",
                subtitle = "Shell & tools",
                icon = MaximIcons.Filled.Terminal,
                accentColor = extendedColors.success,
                onClick = onNavigateToTerminal,
            ),
            QuickActionItem(
                title = "Files",
                subtitle = "Browse storage",
                icon = MaximIcons.Filled.Folder,
                accentColor = extendedColors.cyanLight,
                onClick = onNavigateToFiles,
            ),
            QuickActionItem(
                title = "Downloads",
                subtitle = "Models & files",
                icon = MaximIcons.Filled.Download,
                accentColor = extendedColors.electricBlue,
                onClick = onNavigateToDownloads,
            ),
            QuickActionItem(
                title = "Device Control",
                subtitle = "System actions",
                icon = MaximIcons.Filled.Phone,
                accentColor = extendedColors.violet,
                onClick = onNavigateToDeviceControl,
            ),
            QuickActionItem(
                title = "Personas",
                subtitle = "Switch identity",
                icon = MaximIcons.Filled.Person,
                accentColor = extendedColors.cyan,
                onClick = onNavigateToPersonas,
            ),
            QuickActionItem(
                title = "Memory",
                subtitle = "Long-term facts",
                icon = MaximIcons.Filled.Memory,
                accentColor = extendedColors.info,
                onClick = onNavigateToMemory,
            ),
            QuickActionItem(
                title = "Updates",
                subtitle = data.availableUpdate?.version ?: "Release center",
                icon = MaximIcons.Filled.Update,
                accentColor = if (data.availableUpdate != null) extendedColors.warning else extendedColors.textSecondary,
                badgeText = if (data.availableUpdate != null) "NEW" else null,
                onClick = onNavigateToUpdates,
            ),
            QuickActionItem(
                title = "Activity",
                subtitle = "Task history",
                icon = MaximIcons.Filled.History,
                accentColor = extendedColors.electricBlueLight,
                onClick = onNavigateToActivity,
            ),
        )
    }

    val actionRows = remember(quickActions) { quickActions.chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "hero_header") {
                HeroGreetingCard(
                    greeting = data.greeting,
                    userName = data.userName,
                    personaName = data.activePersona?.displayName ?: "MAXIM Core",
                    isThinking = isSubmittingCommand || data.activeTasks.isNotEmpty(),
                    onOrbClick = onNavigateToVoiceAssistant,
                    onPersonaClick = onNavigateToPersonas,
                )
            }

            item(key = "system_status_bar") {
                SystemStatusBar(
                    providerSummary = data.providerSummary,
                    settings = data.settings,
                    activeDownloadsCount = data.activeDownloads.size,
                    availableUpdate = data.availableUpdate,
                    onProvidersClick = onNavigateToProviders,
                    onMemoryClick = onNavigateToMemory,
                    onVoiceClick = onNavigateToVoiceAssistant,
                    onDownloadsClick = onNavigateToDownloads,
                    onUpdateClick = onNavigateToUpdates,
                )
            }

            if (data.activeTasks.isNotEmpty() || data.activeDownloads.isNotEmpty()) {
                item(key = "active_operations_header") {
                    SectionHeader(
                        title = "Active Operations",
                        trailingLabel = "${data.activeTasks.size + data.activeDownloads.size} running",
                    )
                }

                items(
                    items = data.activeTasks,
                    key = { "task_${it.taskId}" },
                ) { task ->
                    ActiveTaskCard(
                        task = task,
                        onClick = onNavigateToActivity,
                    )
                }

                items(
                    items = data.activeDownloads,
                    key = { "download_${it.id}" },
                ) { download ->
                    ActiveDownloadCard(
                        download = download,
                        onClick = onNavigateToDownloads,
                    )
                }
            }

            item(key = "quick_actions_header") {
                SectionHeader(title = "Command Center")
            }

            items(
                items = actionRows,
                key = { row -> row.joinToString("_") { it.title } },
            ) { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowItems.forEach { action ->
                        QuickActionCard(
                            title = action.title,
                            subtitle = action.subtitle,
                            icon = action.icon,
                            accentColor = action.accentColor,
                            badgeText = action.badgeText,
                            onClick = action.onClick,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item(key = "recent_chats_header") {
                SectionHeader(
                    title = "Recent Conversations",
                    trailingLabel = if (data.recentConversations.isNotEmpty()) {
                        "${data.recentConversations.size} recent"
                    } else {
                        null
                    },
                )
            }

            if (data.recentConversations.isEmpty()) {
                item(key = "recent_chats_empty") {
                    EmptyState(
                        title = "No conversations yet",
                        description = "Start a new chat or type a quick command below to begin.",
                        icon = MaximIcons.Outlined.Chat,
                        actionLabel = "Start Chat",
                        actionIcon = MaximIcons.Filled.Add,
                        onAction = onNewChat,
                    )
                }
            } else {
                items(
                    items = data.recentConversations,
                    key = { "chat_${it.id}" },
                ) { conversation ->
                    RecentChatCard(
                        conversation = conversation,
                        onClick = { onNavigateToChatDetail(conversation.id) },
                    )
                }
            }
        }

        CommandInput(
            value = commandInput,
            onValueChange = onCommandInputChanged,
            onSubmit = onSubmitCommand,
            onVoiceClick = onNavigateToVoiceAssistant,
            isSubmitting = isSubmittingCommand,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun HeroGreetingCard(
    greeting: String,
    userName: String,
    personaName: String,
    isThinking: Boolean,
    onOrbClick: () -> Unit,
    onPersonaClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaximShapeTokens.GlassCard,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$greeting, $userName",
                    style = MaximTheme.typography.headlineMedium,
                    color = extendedColors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .clip(MaximShapeTokens.Pill)
                        .background(extendedColors.cyan.copy(alpha = 0.14f))
                        .border(
                            width = 1.dp,
                            color = extendedColors.cyan.copy(alpha = 0.45f),
                            shape = MaximShapeTokens.Pill,
                        )
                        .clickable(onClick = onPersonaClick)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MaximIcons.Filled.Person,
                        contentDescription = null,
                        tint = extendedColors.cyan,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = personaName,
                        style = MaximTheme.typography.labelMedium,
                        color = extendedColors.cyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Tap the orb for voice mode or issue a command below.",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            AnimatedAiOrb(
                state = if (isThinking) AiOrbState.Thinking else AiOrbState.Idle,
                size = 88.dp,
                onClick = onOrbClick,
                contentDescription = "Launch Voice Assistant",
            )
        }
    }
}

@Composable
private fun ActiveTaskCard(
    task: TaskResult,
    onClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val completedSteps = task.steps.count { it.status == com.maxim.jarvis.domain.model.TaskStatus.Completed }
    val totalSteps = task.steps.size.coerceAtLeast(1)

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaximShapeTokens.Card,
        glowColor = extendedColors.violet,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(extendedColors.violet.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MaximIcons.Filled.Brain,
                    contentDescription = null,
                    tint = extendedColors.violetLight,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.taskDescription,
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${task.agentType.displayName} • Step $completedSteps/$totalSteps",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun ActiveDownloadCard(
    download: Download,
    onClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaximShapeTokens.Card,
        glowColor = extendedColors.info,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MaximIcons.Filled.Download,
                contentDescription = null,
                tint = extendedColors.info,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = download.fileName,
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${download.progressPercent}%",
                        style = MaximTheme.typography.labelSmall,
                        color = extendedColors.info,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { download.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = extendedColors.info,
                    trackColor = extendedColors.surfaceLevel3,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    trailingLabel: String? = null,
) {
    val extendedColors = MaximTheme.extendedColors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaximTheme.typography.titleMedium,
            color = extendedColors.textPrimary,
        )
        if (!trailingLabel.isNullOrBlank()) {
            Text(
                text = trailingLabel,
                style = MaximTheme.typography.labelSmall,
                color = extendedColors.textTertiary,
            )
        }
    }
}
