package com.maxim.jarvis.feature.files

import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.designsystem.component.CircularLoading
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.ErrorState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun FilesScreen(
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: FilesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = MaximTheme.extendedColors
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showCreateFileDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newEntryName by remember { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }

    LaunchedEffect(uiState.pendingRenameEntry) {
        renameInput = uiState.pendingRenameEntry?.name.orEmpty()
    }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusMessage()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshStoragePermissionState()
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val name = resolveFileName(context, uri) ?: "imported.txt"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Empty stream")
                viewModel.importExternalFile(name, bytes)
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Failed to import file") }
            }
        }
    }

    val openTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            scope.launch { snackbarHostState.showSnackbar("External folder access granted") }
        }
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
                title = "Files",
                subtitle = uiState.selectedRoot.label,
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = {
                    if (!viewModel.navigateUp()) {
                        onNavigateBack()
                    }
                },
                navigationContentDescription = "Back",
                actions = {
                    MaximIconButton(
                        icon = MaximIcons.Attachment,
                        contentDescription = "Import file",
                        onClick = { importDocumentLauncher.launch(arrayOf("*/*")) },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MaximIconButton(
                        icon = MaximIcons.Folder,
                        contentDescription = "New folder",
                        onClick = {
                            newEntryName = ""
                            showCreateFolderDialog = true
                        },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MaximIconButton(
                        icon = MaximIcons.Add,
                        contentDescription = "New file",
                        onClick = {
                            newEntryName = ""
                            showCreateFileDialog = true
                        },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    MaximIconButton(
                        icon = if (uiState.isGridMode) MaximIcons.Menu else MaximIcons.Dashboard,
                        contentDescription = "Toggle list or grid",
                        onClick = viewModel::toggleViewMode,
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
            // Permission-aware banner when Storage permission is missing
            if (!uiState.hasStoragePermission) {
                GlassmorphicCard(borderColor = extendedColors.warning) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Shared Storage Permission",
                                style = MaximTheme.typography.titleSmall,
                                color = extendedColors.warning,
                            )
                            Text(
                                text = "Grant media/storage access to browse shared device files, or use SAF picker.",
                                style = MaximTheme.typography.bodySmall,
                                color = extendedColors.textSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        MaximSecondaryButton(
                            text = "Grant",
                            onClick = {
                                if (uiState.requiredStoragePermissions.isNotEmpty()) {
                                    permissionLauncher.launch(uiState.requiredStoragePermissions.toTypedArray())
                                } else {
                                    viewModel.openStoragePermissionSettings()
                                }
                            },
                        )
                    }
                }
            }

            // Root switcher & SAF tree picker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FileWorkspaceRoot.entries.forEach { root ->
                    FilterChip(
                        selected = uiState.selectedRoot == root,
                        onClick = { viewModel.switchRoot(root) },
                        label = { Text(root.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                            selectedLabelColor = extendedColors.cyan,
                        ),
                    )
                }

                FilterChip(
                    selected = false,
                    onClick = { openTreeLauncher.launch(null) },
                    label = { Text("SAF Folder") },
                    leadingIcon = {
                        Icon(
                            imageVector = MaximIcons.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )

                Box {
                    FilterChip(
                        selected = true,
                        onClick = { showSortMenu = true },
                        label = {
                            Text("${uiState.sortBy.label} ${if (uiState.sortAscending) "↑" else "↓"}")
                        },
                    )
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                    ) {
                        FileSortBy.entries.forEach { sortOption ->
                            DropdownMenuItem(
                                text = { Text(sortOption.label) },
                                onClick = {
                                    showSortMenu = false
                                    viewModel.onSortSelected(sortOption)
                                },
                            )
                        }
                    }
                }
            }

            // Breadcrumbs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                uiState.breadcrumbs.forEachIndexed { index, segment ->
                    if (index > 0) {
                        Text(
                            text = "/",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textTertiary,
                        )
                    }
                    Text(
                        text = segment.label,
                        style = MaximTheme.typography.labelMedium,
                        color = if (index == uiState.breadcrumbs.lastIndex) {
                            extendedColors.cyan
                        } else {
                            extendedColors.textSecondary
                        },
                        modifier = Modifier
                            .clickable { viewModel.navigateTo(segment.path) }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }

            // Search bar
            MaximTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = "Search files and folders...",
                leadingIcon = MaximIcons.Search,
                singleLine = true,
            )

            // File list / grid
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularLoading(label = "Loading files...")
                    }
                }

                uiState.errorMessage != null -> {
                    ErrorState(
                        title = "Unable to Open Directory",
                        message = uiState.errorMessage.orEmpty(),
                        onRetry = viewModel::refresh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }

                uiState.entries.isEmpty() -> {
                    EmptyState(
                        title = "Empty Directory",
                        description = "Create a new file or folder, or import a document from your device.",
                        icon = MaximIcons.Outlined.Folder,
                        actionLabel = "Create File",
                        onAction = {
                            newEntryName = ""
                            showCreateFileDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }

                uiState.isGridMode -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(uiState.entries, key = { it.path }) { entry ->
                            FileEntryCard(
                                entry = entry,
                                isGrid = true,
                                onOpen = { viewModel.openEntry(entry) },
                                onRename = { viewModel.requestRename(entry) },
                                onShare = { shareFileWithProvider(context, entry, snackbarHostState, scope) },
                                onDelete = { viewModel.requestDelete(entry) },
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(uiState.entries, key = { it.path }) { entry ->
                            FileEntryCard(
                                entry = entry,
                                isGrid = false,
                                onOpen = { viewModel.openEntry(entry) },
                                onRename = { viewModel.requestRename(entry) },
                                onShare = { shareFileWithProvider(context, entry, snackbarHostState, scope) },
                                onDelete = { viewModel.requestDelete(entry) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Create File dialog
    if (showCreateFileDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFileDialog = false },
            title = { Text("Create File") },
            text = {
                MaximTextField(
                    value = newEntryName,
                    onValueChange = { newEntryName = it },
                    placeholder = "notes.md",
                    singleLine = true,
                )
            },
            confirmButton = {
                MaximPrimaryButton(
                    text = "Create",
                    onClick = {
                        viewModel.createFile(newEntryName)
                        showCreateFileDialog = false
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showCreateFileDialog = false }) { Text("Cancel") }
            },
        )
    }

    // Create Folder dialog
    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                MaximTextField(
                    value = newEntryName,
                    onValueChange = { newEntryName = it },
                    placeholder = "projects",
                    singleLine = true,
                )
            },
            confirmButton = {
                MaximPrimaryButton(
                    text = "Create",
                    onClick = {
                        viewModel.createFolder(newEntryName)
                        showCreateFolderDialog = false
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") }
            },
        )
    }

    // Rename dialog
    val renameTarget = uiState.pendingRenameEntry
    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissRename,
            title = { Text("Rename ${renameTarget.name}") },
            text = {
                MaximTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                MaximPrimaryButton(
                    text = "Rename",
                    onClick = { viewModel.confirmRename(renameInput) },
                )
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRename) { Text("Cancel") }
            },
        )
    }

    // Delete confirmation dialog
    val deleteTarget = uiState.pendingDeleteEntry
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            icon = {
                Icon(
                    imageVector = MaximIcons.Delete,
                    contentDescription = null,
                    tint = MaximTheme.colorScheme.error,
                )
            },
            title = { Text("Delete ${if (deleteTarget.isDirectory) "Folder" else "File"}?") },
            text = {
                Text("Are you sure you want to permanently delete '${deleteTarget.name}'?")
            },
            confirmButton = {
                MaximPrimaryButton(
                    text = "Delete",
                    onClick = viewModel::confirmDelete,
                )
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDelete) { Text("Cancel") }
            },
        )
    }

    // Text File Preview/Editor dialog
    val editor = uiState.editorState
    if (editor != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissEditor,
            title = { Text(editor.entry.name) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!editor.notice.isNullOrBlank()) {
                        Text(
                            text = editor.notice,
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.warning,
                        )
                    }
                    MaximTextField(
                        value = editor.content,
                        onValueChange = viewModel::onEditorContentChanged,
                        readOnly = editor.isReadOnly,
                        singleLine = false,
                        minLines = 10,
                        textStyle = MaximTheme.typography.codeBlock,
                    )
                }
            },
            confirmButton = {
                if (!editor.isReadOnly) {
                    MaximPrimaryButton(
                        text = "Save",
                        onClick = viewModel::saveEditorChanges,
                    )
                } else {
                    MaximPrimaryButton(
                        text = "Close",
                        onClick = viewModel::dismissEditor,
                    )
                }
            },
            dismissButton = {
                if (!editor.isReadOnly) {
                    TextButton(onClick = viewModel::dismissEditor) { Text("Cancel") }
                }
            },
        )
    }
}

@Composable
private fun FileEntryCard(
    entry: FileEntry,
    isGrid: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    var menuExpanded by remember { mutableStateOf(false) }

    val icon = when {
        entry.isDirectory -> MaximIcons.Folder
        entry.mimeType.startsWith("image/") -> MaximIcons.Image
        entry.extension in setOf("kt", "kts", "java", "py", "js", "ts", "json", "xml", "sh") -> MaximIcons.Code
        else -> MaximIcons.File
    }
    val iconTint = if (entry.isDirectory) extendedColors.cyan else extendedColors.violetLight

    GlassmorphicCard(
        onClick = onOpen,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(if (isGrid) 28.dp else 24.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name,
                        style = MaximTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = extendedColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = if (entry.isDirectory) {
                        "Folder • ${DateTimeUtil.formatRelativeTime(entry.lastModifiedMillis)}"
                    } else {
                        "${FilesViewModel.formatBytes(entry.sizeBytes)} • ${DateTimeUtil.formatRelativeTime(entry.lastModifiedMillis)}"
                    }
                    Text(
                        text = meta,
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box {
                MaximIconButton(
                    icon = MaximIcons.MoreVert,
                    contentDescription = "File options",
                    onClick = { menuExpanded = true },
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (entry.isDirectory) "Open" else "Preview / Edit") },
                        onClick = {
                            menuExpanded = false
                            onOpen()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                    if (!entry.isDirectory) {
                        DropdownMenuItem(
                            text = { Text("Share") },
                            onClick = {
                                menuExpanded = false
                                onShare()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

private fun shareFileWithProvider(
    context: Context,
    entry: FileEntry,
    snackbarHostState: SnackbarHostState,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    runCatching {
        val file = File(entry.path)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = entry.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${entry.name}"))
    }.onFailure { err ->
        scope.launch {
            snackbarHostState.showSnackbar(err.message ?: "Unable to share this file")
        }
    }
}

private fun resolveFileName(context: Context, uri: android.net.Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return cursor.getString(idx)
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
}
