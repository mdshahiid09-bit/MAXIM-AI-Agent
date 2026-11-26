package com.maxim.jarvis.feature.chat

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.ErrorState
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.feature.chat.component.ChatInput
import com.maxim.jarvis.feature.chat.component.MessageBubble

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    LaunchedEffect(conversationId) {
        viewModel.bindConversation(conversationId)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val attachments by viewModel.attachments.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var menuExpanded by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showInstructionsDialog by remember { mutableStateOf(false) }
    var instructionsDraft by remember { mutableStateOf("") }
    var editingMessage by remember { mutableStateOf<Message?>(null) }
    var editMessageDraft by remember { mutableStateOf("") }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        uri?.let { viewModel.addAttachment(it.toString()) }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val granted = permissions.values.any { it }
        viewModel.onMicrophonePermissionResult(granted)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ChatEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is ChatEvent.ShareText -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_SUBJECT, event.title)
                        putExtra(Intent.EXTRA_TEXT, event.content)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Conversation"))
                }
                is ChatEvent.RequestMicrophonePermission -> {
                    if (event.permissions.isNotEmpty()) {
                        micPermissionLauncher.launch(event.permissions.toTypedArray())
                    }
                }
            }
        }
    }

    val successState = uiState as? ChatDetailUiState.Success
    val messagesCount = successState?.messages?.size ?: 0
    val lastContentLength = successState?.messages?.lastOrNull()?.content?.length ?: 0
    LaunchedEffect(messagesCount, lastContentLength) {
        if (messagesCount > 0) {
            listState.animateScrollToItem(messagesCount - 1)
        }
    }

    val extendedColors = MaximTheme.extendedColors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            val conversation = successState?.conversation
            val subtitle = buildString {
                append(conversation?.chatMode?.displayName ?: ChatMode.General.displayName)
                if (!conversation?.modelId.isNullOrBlank()) {
                    append(" • ${conversation?.modelId}")
                }
            }
            MaximTopBar(
                title = conversation?.title?.ifBlank { "New Chat" } ?: "MAXIM Chat",
                subtitle = subtitle,
                navigationIcon = MaximIcons.Filled.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                actions = {
                    if (successState != null) {
                        MaximIconButton(
                            icon = if (successState.autoSpeakEnabled) {
                                MaximIcons.Filled.VolumeUp
                            } else {
                                MaximIcons.Filled.VolumeMute
                            },
                            contentDescription = "Toggle auto-speak",
                            onClick = viewModel::toggleAutoSpeak,
                            selected = successState.autoSpeakEnabled,
                            size = 48.dp,
                        )
                    }

                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = MaximIcons.Filled.MoreVert,
                                contentDescription = "Chat options",
                                tint = extendedColors.textPrimary,
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Chat Mode") },
                                leadingIcon = { Icon(MaximIcons.Filled.Brain, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    showModeSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Model & Provider") },
                                leadingIcon = { Icon(MaximIcons.Filled.Robot, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    showModelSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Custom Instructions") },
                                leadingIcon = { Icon(MaximIcons.Filled.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    instructionsDraft = successState?.customInstructions.orEmpty()
                                    showInstructionsDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export Markdown") },
                                leadingIcon = { Icon(MaximIcons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.exportConversation(ChatExportFormat.Markdown)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export JSON") },
                                leadingIcon = { Icon(MaximIcons.Filled.Code, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.exportConversation(ChatExportFormat.Json)
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        when (val state = uiState) {
            is ChatDetailUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    OrbPulseLoading(label = "Loading conversation...")
                }
            }

            is ChatDetailUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        message = state.message,
                        onRetry = { viewModel.bindConversation(conversationId) },
                    )
                }
            }

            is ChatDetailUiState.Success -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (state.messages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyState(
                                title = "Start the conversation",
                                description = "Mode: ${state.conversation?.chatMode?.displayName ?: "General"}. Send a message, attach a file, or use voice dictation.",
                                icon = MaximIcons.Outlined.Chat,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = state.messages,
                                key = { it.id },
                            ) { message ->
                                MessageBubble(
                                    message = message,
                                    streamingReasoningText = if (message.isStreaming) {
                                        state.streamingReasoningText
                                    } else {
                                        null
                                    },
                                    onCopy = { content ->
                                        clipboardManager.setText(AnnotatedString(content))
                                    },
                                    onShare = { content ->
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, content)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share Message"),
                                        )
                                    },
                                    onSpeak = viewModel::speakMessage,
                                    onRegenerate = viewModel::regenerateResponse,
                                    onRetry = viewModel::retryFailedMessage,
                                    onEdit = { msg ->
                                        editingMessage = msg
                                        editMessageDraft = msg.content
                                    },
                                )
                            }
                        }
                    }

                    ChatInput(
                        text = inputText,
                        attachments = attachments,
                        isGenerating = state.isGenerating,
                        isListening = state.isListening,
                        onTextChange = viewModel::onInputTextChanged,
                        onSend = viewModel::sendMessage,
                        onStopGeneration = viewModel::stopGeneration,
                        onPickAttachment = {
                            documentPicker.launch(arrayOf("*/*"))
                        },
                        onRemoveAttachment = viewModel::removeAttachment,
                        onToggleVoiceInput = viewModel::toggleVoiceInput,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }

    if (showModeSheet && successState != null) {
        val currentMode = successState.conversation?.chatMode ?: ChatMode.General
        ModalBottomSheet(onDismissRequest = { showModeSheet = false }) {
            ChatModeSelectorSheet(
                selectedMode = currentMode,
                onSelectMode = { mode ->
                    viewModel.selectChatMode(mode)
                    showModeSheet = false
                },
            )
        }
    }

    if (showModelSheet && successState != null) {
        ModalBottomSheet(onDismissRequest = { showModelSheet = false }) {
            ModelSwitcherSheet(
                providers = successState.providers,
                models = successState.models,
                selectedProviderId = successState.conversation?.providerId,
                selectedModelId = successState.conversation?.modelId,
                onSelect = { providerId, modelId ->
                    viewModel.selectProviderAndModel(providerId, modelId)
                    showModelSheet = false
                },
            )
        }
    }

    if (showInstructionsDialog) {
        AlertDialog(
            onDismissRequest = { showInstructionsDialog = false },
            title = { Text("Chat Custom Instructions") },
            text = {
                MaximTextField(
                    value = instructionsDraft,
                    onValueChange = { instructionsDraft = it },
                    placeholder = "Add instructions specific to this conversation...",
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateCustomInstructions(instructionsDraft)
                        showInstructionsDialog = false
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInstructionsDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    editingMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("Edit Message") },
            text = {
                MaximTextField(
                    value = editMessageDraft,
                    onValueChange = { editMessageDraft = it },
                    placeholder = "Update your prompt...",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.editUserMessage(target, editMessageDraft)
                        editingMessage = null
                    },
                    enabled = editMessageDraft.isNotBlank(),
                ) {
                    Text("Resend")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ChatModeSelectorSheet(
    selectedMode: ChatMode,
    onSelectMode: (ChatMode) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Select Chat Mode",
            style = MaximTheme.typography.titleLarge,
            color = extendedColors.textPrimary,
        )

        ChatMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaximShapeTokens.Card)
                    .background(
                        if (selected) extendedColors.cyan.copy(alpha = 0.16f) else extendedColors.surfaceLevel1,
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) extendedColors.cyan else extendedColors.glassBorder,
                        shape = MaximShapeTokens.Card,
                    )
                    .clickable { onSelectMode(mode) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mode.displayName,
                        style = MaximTheme.typography.titleSmall,
                        color = if (selected) extendedColors.cyan else extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = mode.description,
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = MaximIcons.Filled.Check,
                        contentDescription = "Selected",
                        tint = extendedColors.cyan,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ModelSwitcherSheet(
    providers: List<AiProvider>,
    models: List<ModelConfig>,
    selectedProviderId: String?,
    selectedModelId: String?,
    onSelect: (providerId: String?, modelId: String?) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val providerNames = remember(providers) { providers.associate { it.id to it.name } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Model & Provider",
            style = MaximTheme.typography.titleLarge,
            color = extendedColors.textPrimary,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaximShapeTokens.Card)
                .background(
                    if (selectedModelId == null) {
                        extendedColors.cyan.copy(alpha = 0.16f)
                    } else {
                        extendedColors.surfaceLevel1
                    },
                )
                .border(
                    width = 1.dp,
                    color = if (selectedModelId == null) extendedColors.cyan else extendedColors.glassBorder,
                    shape = MaximShapeTokens.Card,
                )
                .clickable { onSelect(null, null) }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-Route (Recommended)",
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                )
                Text(
                    text = "Automatically selects the best model for the active chat mode.",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }
            if (selectedModelId == null) {
                Icon(
                    imageVector = MaximIcons.Filled.Check,
                    contentDescription = "Selected",
                    tint = extendedColors.cyan,
                )
            }
        }

        models.forEach { model ->
            val selected = model.id == selectedModelId
            val providerLabel = providerNames[model.providerId] ?: "Provider"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaximShapeTokens.Card)
                    .background(
                        if (selected) extendedColors.cyan.copy(alpha = 0.16f) else extendedColors.surfaceLevel1,
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) extendedColors.cyan else extendedColors.glassBorder,
                        shape = MaximShapeTokens.Card,
                    )
                    .clickable { onSelect(model.providerId, model.id) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.displayName,
                        style = MaximTheme.typography.titleSmall,
                        color = if (selected) extendedColors.cyan else extendedColors.textPrimary,
                    )
                    Text(
                        text = "$providerLabel • ${model.taskType.displayName} • ${model.contextLength} ctx",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = MaximIcons.Filled.Check,
                        contentDescription = "Selected",
                        tint = extendedColors.cyan,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
