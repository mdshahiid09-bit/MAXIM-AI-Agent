package com.maxim.jarvis.feature.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.maxim.jarvis.feature.terminal.component.TerminalOutput
import kotlinx.coroutines.launch

@Composable
fun TerminalScreen(
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: TerminalViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeSession = uiState.activeSession
    val extendedColors = MaximTheme.extendedColors
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingExportContent by remember { mutableStateOf<String?>(null) }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val text = pendingExportContent
        pendingExportContent = null
        if (uri != null && text != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(text.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Terminal log exported") }
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Failed to export terminal log") }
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
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MaximTopBar(
                title = "Terminal",
                subtitle = activeSession?.let { "${it.shell.label} • ${it.workingDirectory}" },
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = activeSession?.isRunning == true,
                statusColor = extendedColors.cyan,
                actions = {
                    MaximIconButton(
                        icon = MaximIcons.Add,
                        contentDescription = "New session",
                        onClick = viewModel::createNewSession,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MaximIconButton(
                        icon = MaximIcons.Copy,
                        contentDescription = "Copy logs",
                        onClick = {
                            val logText = viewModel.buildExportLogText()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("MAXIM Terminal Log", logText))
                            scope.launch { snackbarHostState.showSnackbar("Terminal logs copied") }
                        },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MaximIconButton(
                        icon = MaximIcons.Share,
                        contentDescription = "Export logs",
                        onClick = {
                            val logText = viewModel.buildExportLogText()
                            pendingExportContent = logText
                            exportDocumentLauncher.launch("maxim-terminal-log.txt")
                        },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MaximIconButton(
                        icon = MaximIcons.Delete,
                        contentDescription = "Clear logs",
                        onClick = viewModel::clearActiveSessionLogs,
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
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Session tabs and Shell selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                uiState.sessions.forEach { session ->
                    val selected = session.id == activeSession?.id
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectSession(session.id) },
                        label = { Text(session.title) },
                        leadingIcon = {
                            Icon(
                                imageVector = MaximIcons.Terminal,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        trailingIcon = if (uiState.sessions.size > 1) {
                            {
                                Icon(
                                    imageVector = MaximIcons.Close,
                                    contentDescription = "Close ${session.title}",
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { viewModel.closeSession(session.id) },
                                )
                            }
                        } else {
                            null
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                            selectedLabelColor = extendedColors.cyan,
                        ),
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                TerminalShell.entries.forEach { shell ->
                    val isShellSelected = activeSession?.shell == shell
                    FilterChip(
                        selected = isShellSelected,
                        onClick = { viewModel.selectShell(shell) },
                        label = { Text(shell.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extendedColors.violet.copy(alpha = 0.22f),
                            selectedLabelColor = extendedColors.violetLight,
                        ),
                    )
                }
            }

            // Working directory & status bar
            if (activeSession != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaximShapeTokens.Pill)
                        .background(extendedColors.glassSurface)
                        .border(1.dp, extendedColors.glassBorder, MaximShapeTokens.Pill)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = MaximIcons.Folder,
                            contentDescription = null,
                            tint = extendedColors.cyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = activeSession.workingDirectory,
                            style = MaximTheme.typography.codeInline,
                            color = extendedColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (activeSession.isRunning) {
                        MaximSecondaryButton(
                            text = "Stop",
                            onClick = viewModel::cancelRunningCommand,
                            leadingIcon = MaximIcons.Stop,
                            borderColor = MaximTheme.colorScheme.error,
                        )
                    } else if (activeSession.lastExitCode != null) {
                        Text(
                            text = "exit ${activeSession.lastExitCode}",
                            style = MaximTheme.typography.hudLabel,
                            color = if (activeSession.lastExitCode == 0) {
                                extendedColors.success
                            } else {
                                extendedColors.warning
                            },
                        )
                    }
                }
            }

            // Streaming terminal output
            TerminalOutput(
                lines = activeSession?.lines.orEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            // Quick commands & history navigation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val quickCommands = listOf("pwd", "ls -la", "uname -a", "df -h", "ps", "id")
                quickCommands.forEach { cmd ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.submitCommand(cmd) },
                        label = {
                            Text(
                                text = cmd,
                                style = MaximTheme.typography.codeInline,
                            )
                        },
                    )
                }
            }

            // Command input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MaximIconButton(
                    icon = MaximIcons.History,
                    contentDescription = "Previous command",
                    onClick = viewModel::navigateHistoryUp,
                )

                MaximTextField(
                    value = uiState.commandInput,
                    onValueChange = viewModel::onCommandInputChanged,
                    placeholder = "Enter shell command...",
                    singleLine = true,
                    imeAction = ImeAction.Send,
                    capitalization = KeyboardCapitalization.None,
                    textStyle = MaximTheme.typography.codeBlock,
                    onImeAction = { viewModel.submitCommand() },
                    modifier = Modifier.weight(1f),
                )

                if (activeSession?.isRunning == true) {
                    MaximIconButton(
                        icon = MaximIcons.Stop,
                        contentDescription = "Cancel command",
                        onClick = viewModel::cancelRunningCommand,
                        selected = true,
                    )
                } else {
                    MaximIconButton(
                        icon = MaximIcons.Play,
                        contentDescription = "Run command",
                        onClick = { viewModel.submitCommand() },
                        enabled = uiState.commandInput.isNotBlank(),
                        selected = uiState.commandInput.isNotBlank(),
                    )
                }
            }
        }
    }

    val pending = uiState.pendingConfirmation
    if (pending != null) {
        val riskColor = when (pending.assessment.level) {
            CommandRiskLevel.DANGEROUS -> MaximTheme.colorScheme.error
            CommandRiskLevel.CAUTION -> extendedColors.warning
            CommandRiskLevel.SAFE -> extendedColors.cyan
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingCommand,
            icon = {
                Icon(
                    imageVector = MaximIcons.Warning,
                    contentDescription = null,
                    tint = riskColor,
                )
            },
            title = {
                Text(
                    text = if (pending.assessment.isAiSuggested) {
                        "Confirm AI-Suggested Command (${pending.assessment.level.label})"
                    } else {
                        "Confirm ${pending.assessment.level.label} Command"
                    },
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = pending.assessment.reason,
                        style = MaximTheme.typography.bodyMedium,
                        color = extendedColors.textSecondary,
                    )
                    GlassmorphicCard(
                        borderColor = riskColor,
                    ) {
                        Text(
                            text = pending.command,
                            style = MaximTheme.typography.codeBlock.copy(fontWeight = FontWeight.SemiBold),
                            color = extendedColors.textPrimary,
                        )
                    }
                    if (pending.assessment.matchedRules.isNotEmpty()) {
                        Text(
                            text = "Matched checks: ${pending.assessment.matchedRules.joinToString(", ")}",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textTertiary,
                        )
                    }
                }
            },
            confirmButton = {
                MaximPrimaryButton(
                    text = "Execute",
                    onClick = viewModel::confirmPendingCommand,
                )
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingCommand) {
                    Text("Cancel")
                }
            },
        )
    }
}
