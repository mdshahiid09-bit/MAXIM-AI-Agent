package com.maxim.jarvis.feature.coding

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.DotsLoading
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import kotlinx.coroutines.launch

@Composable
fun CodingScreen(
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: CodingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = MaximTheme.extendedColors
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val fileName = resolveDisplayName(context, uri) ?: "untitled.txt"
                val content = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                viewModel.loadFile(fileName, content)
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Unable to open selected file") }
            }
        }
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(uiState.codeContent.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Saved ${uiState.fileName}") }
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Failed to save file") }
            }
        }
    }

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
                title = "Coding Studio",
                subtitle = "${uiState.fileName} • ${uiState.language.displayName}",
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = uiState.isGenerating,
                statusColor = extendedColors.cyan,
                actions = {
                    MaximIconButton(
                        icon = MaximIcons.Folder,
                        contentDescription = "Open file",
                        onClick = { openDocumentLauncher.launch(arrayOf("text/*", "application/json", "*/*")) },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MaximIconButton(
                        icon = MaximIcons.Download,
                        contentDescription = "Save file",
                        onClick = { saveDocumentLauncher.launch(uiState.fileName) },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MaximIconButton(
                        icon = MaximIcons.Share,
                        contentDescription = "Share code",
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, uiState.fileName)
                                putExtra(Intent.EXTRA_TEXT, uiState.codeContent)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share ${uiState.fileName}"))
                        },
                    )
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Language selector bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CodingLanguage.entries.forEach { language ->
                    FilterChip(
                        selected = uiState.language == language,
                        onClick = { viewModel.onLanguageSelected(language) },
                        label = { Text(language.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                            selectedLabelColor = extendedColors.cyan,
                        ),
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val isWide = maxWidth >= 720.dp
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CodeEditorPane(
                            uiState = uiState,
                            onCodeChanged = viewModel::onCodeChanged,
                            onTogglePreview = viewModel::toggleHighlightedPreview,
                            onCopyCode = {
                                copyText(context, "Code", uiState.codeContent)
                                scope.launch { snackbarHostState.showSnackbar("Code copied") }
                            },
                            onClearCode = viewModel::clearCode,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        CodingAssistantPane(
                            uiState = uiState,
                            onActionClick = viewModel::runAction,
                            onPromptChanged = viewModel::onPromptChanged,
                            onSendPrompt = { viewModel.sendPrompt() },
                            onStopGeneration = viewModel::stopGeneration,
                            onPreviewDiff = viewModel::previewDiff,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TabRow(
                            selectedTabIndex = uiState.activeTab.ordinal,
                            containerColor = extendedColors.glassSurface,
                            contentColor = extendedColors.cyan,
                        ) {
                            CodingTab.entries.forEach { tab ->
                                Tab(
                                    selected = uiState.activeTab == tab,
                                    onClick = { viewModel.onTabSelected(tab) },
                                    text = { Text(tab.label) },
                                )
                            }
                        }

                        when (uiState.activeTab) {
                            CodingTab.EDITOR -> {
                                CodeEditorPane(
                                    uiState = uiState,
                                    onCodeChanged = viewModel::onCodeChanged,
                                    onTogglePreview = viewModel::toggleHighlightedPreview,
                                    onCopyCode = {
                                        copyText(context, "Code", uiState.codeContent)
                                        scope.launch { snackbarHostState.showSnackbar("Code copied") }
                                    },
                                    onClearCode = viewModel::clearCode,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                )
                            }
                            CodingTab.ASSISTANT -> {
                                CodingAssistantPane(
                                    uiState = uiState,
                                    onActionClick = viewModel::runAction,
                                    onPromptChanged = viewModel::onPromptChanged,
                                    onSendPrompt = { viewModel.sendPrompt() },
                                    onStopGeneration = viewModel::stopGeneration,
                                    onPreviewDiff = viewModel::previewDiff,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingDiff = uiState.pendingDiff
    if (pendingDiff != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDiffPreview,
            title = { Text("Preview Code Changes") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .clip(MaximShapeTokens.GlassCard)
                        .background(extendedColors.surfaceLevel0)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    pendingDiff.diffLines.forEach { line ->
                        val (prefix, bg, fg) = when (line.type) {
                            DiffLineType.ADDED -> Triple("+ ", extendedColors.success.copy(alpha = 0.14f), extendedColors.success)
                            DiffLineType.REMOVED -> Triple("- ", MaximTheme.colorScheme.error.copy(alpha = 0.14f), MaximTheme.colorScheme.error)
                            DiffLineType.UNCHANGED -> Triple("  ", Color.Transparent, extendedColors.textSecondary)
                        }
                        Text(
                            text = "$prefix${line.text}",
                            style = MaximTheme.typography.codeBlock,
                            color = fg,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            },
            confirmButton = {
                MaximPrimaryButton(
                    text = "Apply Edit",
                    onClick = viewModel::confirmApplyDiff,
                )
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDiffPreview) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun CodeEditorPane(
    uiState: CodingUiState,
    onCodeChanged: (String) -> Unit,
    onTogglePreview: () -> Unit,
    onCopyCode: () -> Unit,
    onClearCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val highlighted = remember(uiState.codeContent, uiState.language, extendedColors) {
        SyntaxHighlighter.highlight(uiState.codeContent, uiState.language, extendedColors)
    }
    val lineNumbers = remember(uiState.codeContent) {
        val count = uiState.codeContent.lines().size.coerceAtLeast(1)
        (1..count).joinToString("\n")
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = uiState.showHighlightedPreview,
                onClick = onTogglePreview,
                label = { Text(if (uiState.showHighlightedPreview) "Highlighted View" else "Edit Mode") },
                leadingIcon = {
                    Icon(
                        imageVector = if (uiState.showHighlightedPreview) MaximIcons.Visibility else MaximIcons.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MaximIconButton(
                    icon = MaximIcons.Copy,
                    contentDescription = "Copy code",
                    onClick = onCopyCode,
                )
                MaximIconButton(
                    icon = MaximIcons.Delete,
                    contentDescription = "Clear editor",
                    onClick = onClearCode,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(MaximShapeTokens.GlassCard)
                .background(extendedColors.surfaceLevel0.copy(alpha = 0.92f))
                .border(1.dp, extendedColors.glassBorder, MaximShapeTokens.GlassCard)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = lineNumbers,
                    style = MaximTheme.typography.codeBlock,
                    color = extendedColors.textTertiary,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                ) {
                    if (uiState.showHighlightedPreview) {
                        SelectionContainer {
                            Text(
                                text = highlighted,
                                style = MaximTheme.typography.codeBlock,
                                softWrap = false,
                            )
                        }
                    } else {
                        BasicTextField(
                            value = uiState.codeContent,
                            onValueChange = onCodeChanged,
                            textStyle = MaximTheme.typography.codeBlock.copy(color = extendedColors.textPrimary),
                            cursorBrush = SolidColor(extendedColors.cyan),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodingAssistantPane(
    uiState: CodingUiState,
    onActionClick: (CodingAction) -> Unit,
    onPromptChanged: (String) -> Unit,
    onSendPrompt: () -> Unit,
    onStopGeneration: () -> Unit,
    onPreviewDiff: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Action chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CodingAction.entries.forEach { action ->
                FilterChip(
                    selected = false,
                    enabled = !uiState.isGenerating,
                    onClick = { onActionClick(action) },
                    label = { Text(action.label) },
                )
            }
        }

        // Messages list
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (uiState.messages.isEmpty()) {
                EmptyState(
                    title = "AI Coding Assistant",
                    description = "Use an action chip above or ask a question about your ${uiState.language.displayName} code.",
                    icon = MaximIcons.Outlined.Code,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.messages, key = { it.id }) { message ->
                        GlassmorphicCard(
                            borderColor = when {
                                message.isError -> MaximTheme.colorScheme.error
                                message.isUser -> extendedColors.cyan
                                else -> extendedColors.glassBorder
                            },
                        ) {
                            Text(
                                text = if (message.isUser) "You" else "MAXIM Coding",
                                style = MaximTheme.typography.hudLabel,
                                color = if (message.isUser) extendedColors.cyan else extendedColors.violetLight,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (message.isStreaming && message.content.isEmpty()) {
                                DotsLoading()
                            } else {
                                SelectionContainer {
                                    Text(
                                        text = message.content,
                                        style = MaximTheme.typography.bodyMedium,
                                        color = if (message.isError) MaximTheme.colorScheme.error else extendedColors.textPrimary,
                                    )
                                }
                            }
                            if (!message.isUser && !message.isStreaming && !message.extractedCode.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                MaximSecondaryButton(
                                    text = "Preview & Apply Edit",
                                    leadingIcon = MaximIcons.Edit,
                                    onClick = { onPreviewDiff(message.extractedCode) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Prompt input bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MaximTextField(
                value = uiState.promptInput,
                onValueChange = onPromptChanged,
                placeholder = "Ask about code, bugs, or tests...",
                singleLine = true,
                imeAction = ImeAction.Send,
                onImeAction = onSendPrompt,
                modifier = Modifier.weight(1f),
            )
            if (uiState.isGenerating) {
                MaximIconButton(
                    icon = MaximIcons.Stop,
                    contentDescription = "Stop",
                    onClick = onStopGeneration,
                    selected = true,
                )
            } else {
                MaximIconButton(
                    icon = MaximIcons.Send,
                    contentDescription = "Send",
                    onClick = onSendPrompt,
                    enabled = uiState.promptInput.isNotBlank(),
                    selected = uiState.promptInput.isNotBlank(),
                )
            }
        }
    }
}

private fun resolveDisplayName(context: Context, uri: android.net.Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) return cursor.getString(index)
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
}

private fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
