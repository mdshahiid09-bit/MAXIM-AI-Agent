package com.maxim.jarvis.feature.memory

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.designsystem.component.CircularLoading
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.ErrorState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun MemoryRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MemoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val json = pendingExportJson
        pendingExportJson = null
        if (uri != null && json != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Backup exported to file") }
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Unable to write backup file") }
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { content ->
                if (!content.isNullOrBlank()) {
                    viewModel.importBackupJson(content)
                }
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Unable to read backup file") }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is MemoryEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is MemoryEvent.ExportJsonReady -> {
                    pendingExportJson = event.json
                }
            }
        }
    }

    MemoryScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onLongTermToggle = viewModel::setLongTermMemoryEnabled,
        onShortTermToggle = viewModel::setShortTermMemoryEnabled,
        onPersonaMemoryToggle = viewModel::setPersonaMemoryEnabled,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onSelectCategory = viewModel::selectCategory,
        onAddMemory = viewModel::openAddMemoryDialog,
        onEditMemory = viewModel::openEditMemoryDialog,
        onDismissMemoryDialog = viewModel::dismissMemoryDialog,
        onSaveMemory = viewModel::saveManualMemory,
        onDeleteMemory = viewModel::deleteMemory,
        onRequestClearCategory = viewModel::requestClearCategory,
        onConfirmClearCategory = viewModel::confirmClearCategory,
        onDismissClearCategory = viewModel::dismissClearCategoryDialog,
        onExportBackup = viewModel::exportBackupJson,
        onSaveBackupToFile = { json ->
            pendingExportJson = json
            createDocumentLauncher.launch("maxim_memories_backup.json")
        },
        onCopyBackup = { json ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("MAXIM Memory Backup", json))
            scope.launch { snackbarHostState.showSnackbar("Backup JSON copied to clipboard") }
        },
        onDismissExportPreview = viewModel::dismissExportPreview,
        onImportBackupFromFile = { openDocumentLauncher.launch(arrayOf("application/json", "text/plain")) },
        onImportBackupJson = viewModel::importBackupJson,
        onRetry = viewModel::clearError,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryScreen(
    uiState: MemoryUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onLongTermToggle: (Boolean) -> Unit,
    onShortTermToggle: (Boolean) -> Unit,
    onPersonaMemoryToggle: (String, Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (MemoryCategory?) -> Unit,
    onAddMemory: () -> Unit,
    onEditMemory: (Memory) -> Unit,
    onDismissMemoryDialog: () -> Unit,
    onSaveMemory: (String?, String, MemoryCategory, Int, String?, List<String>, Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onRequestClearCategory: (MemoryCategory) -> Unit,
    onConfirmClearCategory: () -> Unit,
    onDismissClearCategory: () -> Unit,
    onExportBackup: () -> Unit,
    onSaveBackupToFile: (String) -> Unit,
    onCopyBackup: (String) -> Unit,
    onDismissExportPreview: () -> Unit,
    onImportBackupFromFile: () -> Unit,
    onImportBackupJson: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val backdrop = if (extendedColors.isDark) MaximGradients.DarkBackdrop else MaximGradients.LightBackdrop
    var showImportDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MaximTopBar(
                title = "Memory Vault",
                subtitle = "${uiState.allMemories.size} MEMORIES STORED",
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = uiState.longTermMemoryEnabled,
                statusColor = if (uiState.longTermMemoryEnabled) extendedColors.success else extendedColors.warning,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddMemory,
                modifier = Modifier.navigationBarsPadding(),
                containerColor = extendedColors.cyan,
                contentColor = MaximColors.TextOnCyan,
                shape = MaximShapeTokens.Button,
            ) {
                Icon(
                    imageVector = MaximIcons.Add,
                    contentDescription = "Add manual memory",
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdrop)
                .padding(innerPadding),
        ) {
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularLoading(label = "Loading memory vault")
                    }
                }

                uiState.errorMessage != null && uiState.allMemories.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ErrorState(
                            message = uiState.errorMessage,
                            onRetry = onRetry,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Memory Controls Card
                        item(key = "memory_controls") {
                            GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Memory Controls",
                                    style = MaximTheme.typography.titleMedium,
                                    color = extendedColors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                MemoryToggleRow(
                                    title = "Long-Term Memory",
                                    description = "Save and recall persistent facts across conversations. Turning OFF pauses capture without deleting existing items.",
                                    checked = uiState.longTermMemoryEnabled,
                                    onCheckedChange = onLongTermToggle,
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                MemoryToggleRow(
                                    title = "Short-Term Conversation Memory",
                                    description = "Maintain active thread context window during multi-turn sessions.",
                                    checked = uiState.shortTermMemoryEnabled,
                                    onCheckedChange = onShortTermToggle,
                                )

                                if (uiState.personaToggles.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Per-Persona Memory",
                                        style = MaximTheme.typography.labelMedium,
                                        color = extendedColors.textSecondary,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        uiState.personaToggles.forEach { toggle ->
                                            FilterChip(
                                                selected = toggle.enabled,
                                                onClick = {
                                                    onPersonaMemoryToggle(toggle.personaId, !toggle.enabled)
                                                },
                                                label = { Text(toggle.displayName) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (toggle.enabled) MaximIcons.Check else MaximIcons.Close,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                                                    selectedLabelColor = extendedColors.cyan,
                                                ),
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MaximSecondaryButton(
                                        text = "Export JSON",
                                        onClick = onExportBackup,
                                        leadingIcon = MaximIcons.Share,
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    )
                                    MaximSecondaryButton(
                                        text = "Import JSON",
                                        onClick = { showImportDialog = true },
                                        leadingIcon = MaximIcons.Download,
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }

                        // Search Bar
                        item(key = "memory_search") {
                            MaximTextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = "Search memories or tags...",
                                leadingIcon = MaximIcons.Search,
                                trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                                    {
                                        MaximIconButton(
                                            icon = MaximIcons.Close,
                                            contentDescription = "Clear search",
                                            onClick = { onSearchQueryChange("") },
                                            size = 48.dp,
                                            iconSize = 18.dp,
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }

                        // Category Tabs
                        item(key = "memory_categories") {
                            val tabs = listOf<MemoryCategory?>(null) + MemoryCategory.entries
                            val selectedIndex = tabs.indexOf(uiState.selectedCategory).coerceAtLeast(0)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ScrollableTabRow(
                                    selectedTabIndex = selectedIndex,
                                    containerColor = Color.Transparent,
                                    contentColor = extendedColors.cyan,
                                    edgePadding = 0.dp,
                                    divider = {},
                                ) {
                                    tabs.forEachIndexed { index, category ->
                                        Tab(
                                            selected = index == selectedIndex,
                                            onClick = { onSelectCategory(category) },
                                            text = {
                                                Text(
                                                    text = category?.displayName ?: "All",
                                                    color = if (index == selectedIndex) {
                                                        extendedColors.cyan
                                                    } else {
                                                        extendedColors.textSecondary
                                                    },
                                                )
                                            },
                                        )
                                    }
                                }

                                uiState.selectedCategory?.let { activeCat ->
                                    if (uiState.filteredMemories.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            TextButton(onClick = { onRequestClearCategory(activeCat) }) {
                                                Text(
                                                    text = "Clear ${activeCat.displayName}",
                                                    color = MaximTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.filteredMemories.isEmpty()) {
                            item(key = "empty_memories") {
                                EmptyState(
                                    title = "No memories found",
                                    description = if (uiState.searchQuery.isNotBlank()) {
                                        "No stored memories match \"${uiState.searchQuery}\"."
                                    } else {
                                        "Add a manual memory or chat with MAXIM to build personalized recall."
                                    },
                                    icon = MaximIcons.Outlined.Memory,
                                    actionLabel = "Add Memory",
                                    onAction = onAddMemory,
                                    actionIcon = MaximIcons.Add,
                                )
                            }
                        } else {
                            items(
                                items = uiState.filteredMemories,
                                key = { it.id },
                            ) { memory ->
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { value ->
                                        if (value == SwipeToDismissBoxValue.EndToStart) {
                                            onDeleteMemory(memory.id)
                                            true
                                        } else {
                                            false
                                        }
                                    },
                                )
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    backgroundContent = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(MaximShapeTokens.GlassCard)
                                                .background(MaximTheme.colorScheme.error.copy(alpha = 0.2f))
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.CenterEnd,
                                        ) {
                                            Icon(
                                                imageVector = MaximIcons.Delete,
                                                contentDescription = "Delete memory",
                                                tint = MaximTheme.colorScheme.error,
                                            )
                                        }
                                    },
                                ) {
                                    MemoryItemCard(
                                        memory = memory,
                                        onClick = { onEditMemory(memory) },
                                        onDelete = { onDeleteMemory(memory.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.isAddingMemory || uiState.editingMemory != null) {
        MemoryDetailDialog(
            initialMemory = uiState.editingMemory,
            personas = uiState.personas,
            onDismiss = onDismissMemoryDialog,
            onSave = onSaveMemory,
        )
    }

    uiState.pendingClearCategory?.let { category ->
        AlertDialog(
            onDismissRequest = onDismissClearCategory,
            title = { Text("Clear ${category.displayName} Memories") },
            text = {
                Text(
                    "Permanently delete all memories in the ${category.displayName} category? This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmClearCategory) {
                    Text("Clear All", color = MaximTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissClearCategory) {
                    Text("Cancel")
                }
            },
        )
    }

    uiState.exportedJsonPreview?.let { json ->
        AlertDialog(
            onDismissRequest = onDismissExportPreview,
            title = { Text("Memory Backup JSON") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(MaximShapeTokens.CodeBlock)
                        .background(extendedColors.surfaceLevel1)
                        .padding(10.dp),
                ) {
                    Text(
                        text = json,
                        style = MaximTheme.typography.codeInline,
                        color = extendedColors.textSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onSaveBackupToFile(json) }) {
                    Text("Save File", color = extendedColors.cyan)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { onCopyBackup(json) }) {
                        Text("Copy")
                    }
                    TextButton(onClick = onDismissExportPreview) {
                        Text("Close")
                    }
                }
            },
        )
    }

    if (showImportDialog) {
        var pastedJson by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Memory Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MaximSecondaryButton(
                        text = "Choose JSON File",
                        onClick = {
                            showImportDialog = false
                            onImportBackupFromFile()
                        },
                        leadingIcon = MaximIcons.Folder,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MaximTextField(
                        value = pastedJson,
                        onValueChange = { pastedJson = it },
                        label = "Or Paste Backup JSON",
                        placeholder = "{\"version\":1,\"memories\":[...]}",
                        singleLine = false,
                        minLines = 4,
                        maxLines = 8,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onImportBackupJson(pastedJson)
                        showImportDialog = false
                    },
                    enabled = pastedJson.isNotBlank(),
                ) {
                    Text("Import", color = extendedColors.cyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun MemoryToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                style = MaximTheme.typography.titleSmall,
                color = extendedColors.textPrimary,
            )
            Text(
                text = description,
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = extendedColors.cyan,
            ),
        )
    }
}

@Composable
private fun MemoryItemCard(
    memory: Memory,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val categoryAccent = when (memory.category) {
        MemoryCategory.Preference -> extendedColors.cyan
        MemoryCategory.Fact -> extendedColors.electricBlue
        MemoryCategory.Instruction -> extendedColors.violet
        MemoryCategory.Personal -> extendedColors.success
        MemoryCategory.Context -> extendedColors.warning
    }

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        borderColor = categoryAccent.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(MaximShapeTokens.Badge)
                        .background(categoryAccent.copy(alpha = 0.18f))
                        .border(1.dp, categoryAccent.copy(alpha = 0.45f), MaximShapeTokens.Badge)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = memory.category.displayName,
                        style = MaximTheme.typography.labelSmall,
                        color = categoryAccent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Text(
                    text = "IMP ${memory.importance}/10",
                    style = MaximTheme.typography.hudLabel,
                    color = extendedColors.textSecondary,
                )

                Text(
                    text = memory.source.storageKey.uppercase(),
                    style = MaximTheme.typography.hudLabel,
                    color = extendedColors.textTertiary,
                )
            }

            MaximIconButton(
                icon = MaximIcons.Delete,
                contentDescription = "Delete memory",
                onClick = onDelete,
                contentColor = MaximTheme.colorScheme.error,
                size = 48.dp,
                iconSize = 18.dp,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = memory.content,
            style = MaximTheme.typography.bodyMedium,
            color = extendedColors.textPrimary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = DateTimeUtil.formatDate(memory.createdAt),
                style = MaximTheme.typography.labelSmall,
                color = extendedColors.textTertiary,
            )
            if (memory.tags.isNotEmpty()) {
                Text(
                    text = memory.tags.joinToString(" • "),
                    style = MaximTheme.typography.labelSmall,
                    color = extendedColors.cyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
