package com.maxim.jarvis.feature.chat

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.ErrorState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.Conversation

@Composable
fun ChatListScreen(
    onNavigateToChatDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChatListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var conversationToRename by remember { mutableStateOf<Conversation?>(null) }
    var renameText by remember { mutableStateOf("") }
    var conversationToDelete by remember { mutableStateOf<Conversation?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ChatListEvent.NavigateToChatDetail -> onNavigateToChatDetail(event.conversationId)
                is ChatListEvent.ShowUndoDeleteSnackbar -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "Deleted \"${event.conversation.title}\"",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoDelete()
                    }
                }
                is ChatListEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    val extendedColors = MaximTheme.extendedColors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MaximTopBar(
                title = "Conversations",
                subtitle = (uiState as? ChatListUiState.Success)?.let {
                    "${it.totalActiveCount} active • ${it.pinnedCount} pinned"
                },
                actions = {
                    MaximIconButton(
                        icon = MaximIcons.Filled.Add,
                        contentDescription = "New Chat",
                        onClick = { viewModel.createNewConversation() },
                        selected = true,
                        hasGlow = true,
                        size = 48.dp,
                    )
                },
            )
        },
    ) { innerPadding ->
        when (val state = uiState) {
            is ChatListUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    OrbPulseLoading(label = "Loading conversations...")
                }
            }

            is ChatListUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = state.message,
                        onRetry = { viewModel.selectTab(ChatListTab.All) },
                    )
                }
            }

            is ChatListUiState.Success -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                ) {
                    Spacer(modifier = Modifier.height(10.dp))

                    MaximTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        placeholder = "Search conversations...",
                        leadingIcon = MaximIcons.Filled.Search,
                        trailingIcon = if (state.searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                    Icon(
                                        imageVector = MaximIcons.Filled.Close,
                                        contentDescription = "Clear search",
                                        tint = extendedColors.textSecondary,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    ChatListTabRow(
                        selectedTab = state.selectedTab,
                        allCount = state.totalActiveCount,
                        pinnedCount = state.pinnedCount,
                        archivedCount = state.archivedCount,
                        onSelectTab = viewModel::selectTab,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    if (state.conversations.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            val (title, desc) = when {
                                state.searchQuery.isNotBlank() ->
                                    "No matching chats" to "Try a different search keyword."
                                state.selectedTab == ChatListTab.Pinned ->
                                    "No pinned conversations" to "Pin important conversations for quick access."
                                state.selectedTab == ChatListTab.Archived ->
                                    "No archived conversations" to "Archived chats will appear here."
                                else ->
                                    "No conversations yet" to "Start a new chat with MAXIM to begin."
                            }
                            EmptyState(
                                title = title,
                                description = desc,
                                icon = MaximIcons.Outlined.Chat,
                                actionLabel = if (state.selectedTab == ChatListTab.All && state.searchQuery.isBlank()) {
                                    "New Chat"
                                } else {
                                    null
                                },
                                actionIcon = MaximIcons.Filled.Add,
                                onAction = { viewModel.createNewConversation() },
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(
                                items = state.conversations,
                                key = { it.id },
                            ) { conversation ->
                                ConversationListItem(
                                    conversation = conversation,
                                    onClick = { onNavigateToChatDetail(conversation.id) },
                                    onTogglePin = { viewModel.togglePin(conversation) },
                                    onToggleArchive = { viewModel.toggleArchive(conversation) },
                                    onRenameClick = {
                                        conversationToRename = conversation
                                        renameText = conversation.title
                                    },
                                    onDeleteClick = {
                                        conversationToDelete = conversation
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    conversationToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { conversationToRename = null },
            title = { Text("Rename Conversation") },
            text = {
                MaximTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    placeholder = "Conversation title",
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameConversation(target, renameText)
                        conversationToRename = null
                    },
                    enabled = renameText.isNotBlank(),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { conversationToRename = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    conversationToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { conversationToDelete = null },
            title = { Text("Delete Conversation?") },
            text = {
                Text("Delete \"${target.title}\"? You can undo immediately after deleting.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteConversation(target)
                        conversationToDelete = null
                    },
                ) {
                    Text("Delete", color = MaximTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { conversationToDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ChatListTabRow(
    selectedTab: ChatListTab,
    allCount: Int,
    pinnedCount: Int,
    archivedCount: Int,
    onSelectTab: (ChatListTab) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChatListTab.entries.forEach { tab ->
            val count = when (tab) {
                ChatListTab.All -> allCount
                ChatListTab.Pinned -> pinnedCount
                ChatListTab.Archived -> archivedCount
            }
            val selected = tab == selectedTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaximShapeTokens.Pill)
                    .background(
                        if (selected) {
                            extendedColors.cyan.copy(alpha = 0.2f)
                        } else {
                            extendedColors.glassSurface.copy(alpha = 0.65f)
                        },
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) {
                            extendedColors.cyan.copy(alpha = 0.7f)
                        } else {
                            extendedColors.glassBorder
                        },
                        shape = MaximShapeTokens.Pill,
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${tab.label} ($count)",
                    style = MaximTheme.typography.labelMedium,
                    color = if (selected) extendedColors.cyan else extendedColors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ConversationListItem(
    conversation: Conversation,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    var menuExpanded by remember { mutableStateOf(false) }

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaximShapeTokens.Card,
        borderColor = if (conversation.isPinned) {
            extendedColors.cyan.copy(alpha = 0.55f)
        } else {
            extendedColors.glassBorder
        },
        contentPadding = PaddingValues(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (conversation.isPinned) {
                            extendedColors.cyan.copy(alpha = 0.2f)
                        } else {
                            extendedColors.surfaceLevel2
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (conversation.isPinned) {
                        MaximIcons.Filled.Pin
                    } else {
                        MaximIcons.Outlined.Chat
                    },
                    contentDescription = null,
                    tint = if (conversation.isPinned) extendedColors.cyan else extendedColors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = conversation.title.ifBlank { "Untitled Chat" },
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = DateTimeUtil.formatRelativeTime(conversation.updatedAt),
                        style = MaximTheme.typography.labelSmall,
                        color = extendedColors.textTertiary,
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = conversation.lastMessagePreview?.ifBlank { null }
                        ?: "${conversation.messageCount} messages",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(MaximShapeTokens.Badge)
                            .background(extendedColors.electricBlue.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = conversation.chatMode.displayName,
                            style = MaximTheme.typography.labelSmall,
                            color = extendedColors.electricBlueLight,
                        )
                    }

                    if (!conversation.modelId.isNullOrBlank()) {
                        Text(
                            text = conversation.modelId.orEmpty(),
                            style = MaximTheme.typography.labelSmall,
                            color = extendedColors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = MaximIcons.Filled.MoreVert,
                        contentDescription = "Conversation actions",
                        tint = extendedColors.textSecondary,
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (conversation.isPinned) "Unpin" else "Pin") },
                        leadingIcon = {
                            Icon(MaximIcons.Filled.Pin, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = {
                            Icon(MaximIcons.Filled.Edit, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onRenameClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (conversation.isArchived) "Unarchive" else "Archive") },
                        leadingIcon = {
                            Icon(MaximIcons.Filled.Archive, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleArchive()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaximTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                MaximIcons.Filled.Delete,
                                contentDescription = null,
                                tint = MaximTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteClick()
                        },
                    )
                }
            }
        }
    }
}
