package com.maxim.jarvis.feature.files

import android.content.Context
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.permissions.MaximPermission
import com.maxim.jarvis.core.permissions.PermissionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject

enum class FileWorkspaceRoot(val label: String) {
    APP_FILES("App Workspace"),
    EXTERNAL_FILES("External Workspace"),
}

enum class FileSortBy(val label: String) {
    NAME("Name"),
    DATE("Date"),
    SIZE("Size"),
    TYPE("Type"),
}

data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val extension: String,
    val mimeType: String,
    val isTextEditable: Boolean,
)

data class BreadcrumbSegment(
    val label: String,
    val path: String,
)

data class FileEditorState(
    val entry: FileEntry,
    val content: String,
    val isReadOnly: Boolean,
    val notice: String? = null,
)

data class FilesUiState(
    val selectedRoot: FileWorkspaceRoot = FileWorkspaceRoot.APP_FILES,
    val currentDirectoryPath: String = "",
    val rootDirectoryPath: String = "",
    val breadcrumbs: List<BreadcrumbSegment> = emptyList(),
    val entries: List<FileEntry> = emptyList(),
    val searchQuery: String = "",
    val sortBy: FileSortBy = FileSortBy.NAME,
    val sortAscending: Boolean = true,
    val isGridMode: Boolean = false,
    val isLoading: Boolean = false,
    val hasStoragePermission: Boolean = true,
    val requiredStoragePermissions: List<String> = emptyList(),
    val editorState: FileEditorState? = null,
    val pendingDeleteEntry: FileEntry? = null,
    val pendingRenameEntry: FileEntry? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class FilesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionManager: PermissionManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FilesUiState())
    val uiState: StateFlow<FilesUiState> = _uiState.asStateFlow()

    init {
        refreshStoragePermissionState()
        switchRoot(FileWorkspaceRoot.APP_FILES)
    }

    fun refreshStoragePermissionState() {
        val granted = permissionManager.isGranted(MaximPermission.Storage)
        val perms = permissionManager.getRuntimePermissions(MaximPermission.Storage)
        _uiState.update {
            it.copy(
                hasStoragePermission = granted,
                requiredStoragePermissions = perms,
            )
        }
    }

    fun openStoragePermissionSettings() {
        permissionManager.openSettings(MaximPermission.Storage)
    }

    fun switchRoot(root: FileWorkspaceRoot) {
        val rootDir = resolveRootDirectory(root)
        if (rootDir == null) {
            _uiState.update { it.copy(statusMessage = "${root.label} is unavailable on this device.") }
            return
        }
        if (!rootDir.exists()) {
            rootDir.mkdirs()
        }
        _uiState.update {
            it.copy(
                selectedRoot = root,
                rootDirectoryPath = rootDir.absolutePath,
                currentDirectoryPath = rootDir.absolutePath,
            )
        }
        loadDirectory(rootDir.absolutePath)
    }

    fun navigateTo(path: String) {
        loadDirectory(path)
    }

    fun navigateUp(): Boolean {
        val state = _uiState.value
        val current = File(state.currentDirectoryPath)
        val root = File(state.rootDirectoryPath)
        if (current.canonicalPath == root.canonicalPath) return false
        val parent = current.parentFile ?: return false
        loadDirectory(parent.absolutePath)
        return true
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        loadDirectory(_uiState.value.currentDirectoryPath)
    }

    fun onSortSelected(sortBy: FileSortBy) {
        _uiState.update { state ->
            val ascending = if (state.sortBy == sortBy) !state.sortAscending else true
            state.copy(sortBy = sortBy, sortAscending = ascending)
        }
        loadDirectory(_uiState.value.currentDirectoryPath)
    }

    fun toggleViewMode() {
        _uiState.update { it.copy(isGridMode = !it.isGridMode) }
    }

    fun createFile(name: String, initialContent: String = "") {
        val sanitized = sanitizeName(name)
        if (sanitized.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "Invalid file name") }
            return
        }
        val dirPath = _uiState.value.currentDirectoryPath
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                val target = File(dirPath, sanitized)
                if (target.exists()) error("A file or folder named '$sanitized' already exists.")
                target.writeText(initialContent, Charsets.UTF_8)
            }.onSuccess {
                _uiState.update { it.copy(statusMessage = "Created $sanitized") }
                loadDirectory(dirPath)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Failed to create file") }
            }
        }
    }

    fun createFolder(name: String) {
        val sanitized = sanitizeName(name)
        if (sanitized.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "Invalid folder name") }
            return
        }
        val dirPath = _uiState.value.currentDirectoryPath
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                val target = File(dirPath, sanitized)
                if (target.exists()) error("A file or folder named '$sanitized' already exists.")
                if (!target.mkdirs()) error("Unable to create folder '$sanitized'.")
            }.onSuccess {
                _uiState.update { it.copy(statusMessage = "Created folder $sanitized") }
                loadDirectory(dirPath)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Failed to create folder") }
            }
        }
    }

    fun importExternalFile(fileName: String, bytes: ByteArray) {
        val sanitized = sanitizeName(fileName).ifEmpty { "imported_file_${System.currentTimeMillis()}" }
        val dirPath = _uiState.value.currentDirectoryPath
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                val target = File(dirPath, sanitized)
                target.writeBytes(bytes)
            }.onSuccess {
                _uiState.update { it.copy(statusMessage = "Imported $sanitized") }
                loadDirectory(dirPath)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Import failed") }
            }
        }
    }

    fun requestRename(entry: FileEntry) {
        _uiState.update { it.copy(pendingRenameEntry = entry) }
    }

    fun dismissRename() {
        _uiState.update { it.copy(pendingRenameEntry = null) }
    }

    fun confirmRename(newName: String) {
        val entry = _uiState.value.pendingRenameEntry ?: return
        val sanitized = sanitizeName(newName)
        if (sanitized.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "Invalid name") }
            return
        }
        _uiState.update { it.copy(pendingRenameEntry = null) }
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                val source = File(entry.path)
                val dest = File(source.parentFile, sanitized)
                if (dest.exists()) error("Target name '$sanitized' already exists.")
                if (!source.renameTo(dest)) error("Unable to rename '${entry.name}'.")
            }.onSuccess {
                _uiState.update { it.copy(statusMessage = "Renamed to $sanitized") }
                loadDirectory(_uiState.value.currentDirectoryPath)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Rename failed") }
            }
        }
    }

    fun openEntry(entry: FileEntry) {
        if (entry.isDirectory) {
            loadDirectory(entry.path)
            return
        }
        viewModelScope.launch(ioDispatcher) {
            val file = File(entry.path)
            if (!file.exists()) {
                _uiState.update { it.copy(statusMessage = "File no longer exists") }
                return@launch
            }
            if (!entry.isTextEditable) {
                _uiState.update {
                    it.copy(
                        editorState = FileEditorState(
                            entry = entry,
                            content = "Binary file (${entry.mimeType})\nSize: ${formatBytes(entry.sizeBytes)}\nPath: ${entry.path}",
                            isReadOnly = true,
                            notice = "Binary files open in read-only metadata preview. Use Share to open externally.",
                        ),
                    )
                }
                return@launch
            }
            if (file.length() > MAX_PREVIEW_BYTES) {
                _uiState.update {
                    it.copy(
                        editorState = FileEditorState(
                            entry = entry,
                            content = file.inputStream().bufferedReader().use { reader ->
                                val buf = CharArray(32_768)
                                val read = reader.read(buf)
                                if (read > 0) String(buf, 0, read) else ""
                            },
                            isReadOnly = true,
                            notice = "File exceeds 512 KB and is shown as a read-only excerpt.",
                        ),
                    )
                }
                return@launch
            }
            runCatching {
                file.readText(Charsets.UTF_8)
            }.onSuccess { text ->
                _uiState.update {
                    it.copy(
                        editorState = FileEditorState(
                            entry = entry,
                            content = text,
                            isReadOnly = !file.canWrite(),
                        ),
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Failed to read file") }
            }
        }
    }

    fun onEditorContentChanged(newContent: String) {
        _uiState.update { state ->
            val current = state.editorState ?: return@update state
            if (current.isReadOnly) state else state.copy(editorState = current.copy(content = newContent))
        }
    }

    fun saveEditorChanges() {
        val editor = _uiState.value.editorState ?: return
        if (editor.isReadOnly) return
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                File(editor.entry.path).writeText(editor.content, Charsets.UTF_8)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        editorState = null,
                        statusMessage = "Saved ${editor.entry.name}",
                    )
                }
                loadDirectory(_uiState.value.currentDirectoryPath)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Save failed") }
            }
        }
    }

    fun dismissEditor() {
        _uiState.update { it.copy(editorState = null) }
    }

    fun requestDelete(entry: FileEntry) {
        _uiState.update { it.copy(pendingDeleteEntry = entry) }
    }

    fun dismissDelete() {
        _uiState.update { it.copy(pendingDeleteEntry = null) }
    }

    fun confirmDelete() {
        val entry = _uiState.value.pendingDeleteEntry ?: return
        _uiState.update { it.copy(pendingDeleteEntry = null) }
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                val target = File(entry.path)
                val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
                if (!deleted) error("Unable to delete '${entry.name}'.")
            }.onSuccess {
                _uiState.update { it.copy(statusMessage = "Deleted ${entry.name}") }
                loadDirectory(_uiState.value.currentDirectoryPath)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Delete failed") }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun refresh() {
        loadDirectory(_uiState.value.currentDirectoryPath)
    }

    private fun loadDirectory(path: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val stateSnapshot = _uiState.value
                val entries = withContext(ioDispatcher) {
                    val dir = File(path)
                    if (!dir.exists() || !dir.isDirectory) {
                        error("Directory not found: $path")
                    }
                    val rawList = dir.listFiles().orEmpty().map { file ->
                        val ext = if (file.isDirectory) "" else file.extension.lowercase()
                        FileEntry(
                            name = file.name,
                            path = file.absolutePath,
                            isDirectory = file.isDirectory,
                            sizeBytes = if (file.isDirectory) 0L else file.length(),
                            lastModifiedMillis = file.lastModified(),
                            extension = ext,
                            mimeType = resolveMimeType(file, ext),
                            isTextEditable = !file.isDirectory && ext in TEXT_EXTENSIONS,
                        )
                    }

                    val query = stateSnapshot.searchQuery.trim()
                    val filtered = if (query.isEmpty()) {
                        rawList
                    } else {
                        rawList.filter { it.name.contains(query, ignoreCase = true) }
                    }

                    val comparator = when (stateSnapshot.sortBy) {
                        FileSortBy.NAME -> compareBy<FileEntry> { !it.isDirectory }.thenBy { it.name.lowercase() }
                        FileSortBy.DATE -> compareBy<FileEntry> { !it.isDirectory }.thenBy { it.lastModifiedMillis }
                        FileSortBy.SIZE -> compareBy<FileEntry> { !it.isDirectory }.thenBy { it.sizeBytes }
                        FileSortBy.TYPE -> compareBy<FileEntry> { !it.isDirectory }.thenBy { it.extension }
                    }

                    val sorted = filtered.sortedWith(comparator)
                    if (stateSnapshot.sortAscending) sorted else {
                        val dirs = sorted.filter { it.isDirectory }.reversed()
                        val files = sorted.filterNot { it.isDirectory }.reversed()
                        dirs + files
                    }
                }

                val breadcrumbs = buildBreadcrumbs(
                    rootPath = stateSnapshot.rootDirectoryPath,
                    rootLabel = stateSnapshot.selectedRoot.label,
                    currentPath = path,
                )

                _uiState.update {
                    it.copy(
                        currentDirectoryPath = path,
                        breadcrumbs = breadcrumbs,
                        entries = entries,
                        isLoading = false,
                    )
                }
            } catch (t: Throwable) {
                Timber.w(t, "Failed to load directory %s", path)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = t.message ?: "Unable to read directory",
                    )
                }
            }
        }
    }

    private fun resolveRootDirectory(root: FileWorkspaceRoot): File? = when (root) {
        FileWorkspaceRoot.APP_FILES -> context.filesDir
        FileWorkspaceRoot.EXTERNAL_FILES -> context.getExternalFilesDir(null)
    }

    private fun buildBreadcrumbs(
        rootPath: String,
        rootLabel: String,
        currentPath: String,
    ): List<BreadcrumbSegment> {
        val rootCanonical = File(rootPath).canonicalPath
        val currentCanonical = File(currentPath).canonicalPath
        val segments = mutableListOf(BreadcrumbSegment(label = rootLabel, path = rootCanonical))
        if (currentCanonical.startsWith(rootCanonical) && currentCanonical.length > rootCanonical.length) {
            val relative = currentCanonical.removePrefix(rootCanonical).trimStart(File.separatorChar)
            var running = rootCanonical
            relative.split(File.separatorChar).filter { it.isNotEmpty() }.forEach { part ->
                running = "$running${File.separator}$part"
                segments += BreadcrumbSegment(label = part, path = running)
            }
        }
        return segments
    }

    private fun resolveMimeType(file: File, ext: String): String {
        if (file.isDirectory) return "inode/directory"
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (ext in TEXT_EXTENSIONS) "text/plain" else "application/octet-stream"
    }

    private fun sanitizeName(raw: String): String =
        raw.trim().replace("/", "").replace("\\", "").take(120)

    companion object {
        private const val MAX_PREVIEW_BYTES = 512L * 1024L
        private val TEXT_EXTENSIONS = setOf(
            "txt", "md", "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx",
            "json", "xml", "html", "css", "sh", "bash", "log", "csv", "yaml",
            "yml", "properties", "gradle", "toml", "ini", "conf",
        )

        fun formatBytes(bytes: Long): String = when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            bytes < 1024L * 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}
