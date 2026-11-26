package com.maxim.jarvis.feature.downloads

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.isValidHttpUrl
import com.maxim.jarvis.core.downloads.DownloadManager
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.repository.DownloadRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import java.net.URI
import javax.inject.Inject

/**
 * Filter tabs on the Downloads screen.
 */
enum class DownloadTab(val label: String) {
    Active("Active"),
    Completed("Completed"),
    Failed("Failed"),
}

/**
 * Immutable UI state for [DownloadsScreen].
 */
data class DownloadsUiState(
    val selectedTab: DownloadTab = DownloadTab.Active,
    val activeDownloads: List<Download> = emptyList(),
    val completedDownloads: List<Download> = emptyList(),
    val failedDownloads: List<Download> = emptyList(),
    val rangeSupportNotice: String? = null,
    val isLoading: Boolean = true,
    val isEnqueueDialogVisible: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val currentTabItems: List<Download>
        get() = when (selectedTab) {
            DownloadTab.Active -> activeDownloads
            DownloadTab.Completed -> completedDownloads
            DownloadTab.Failed -> failedDownloads
        }

    val hasFinishedItems: Boolean
        get() = completedDownloads.isNotEmpty() || failedDownloads.isNotEmpty()
}

/**
 * Coordinates download queue observation, lifecycle actions (pause, resume, cancel, retry, delete,
 * clear finished), manual URL enqueueing, and opening completed files via [FileProvider].
 */
@HiltViewModel
class DownloadsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadManager: DownloadManager,
    private val downloadRepository: DownloadRepository,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(DownloadTab.Active)
    private val isEnqueueDialogVisible = MutableStateFlow(false)
    private val snackbarMessage = MutableStateFlow<String?>(null)
    private val dismissedRangeNotice = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DownloadsUiState> = combine(
        downloadManager.observeAllDownloads(),
        downloadManager.rangeSupportNotice,
        selectedTab,
        isEnqueueDialogVisible,
        snackbarMessage,
        dismissedRangeNotice,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allDownloads = values[0] as List<Download>
        val rangeNotice = values[1] as String?
        val tab = values[2] as DownloadTab
        val dialogVisible = values[3] as Boolean
        val snackbar = values[4] as String?
        val dismissedNotice = values[5] as String?

        val active = allDownloads.filter { it.status.isActive }
        val completed = allDownloads.filter { it.status == DownloadStatus.Completed }
        val failed = allDownloads.filter {
            it.status == DownloadStatus.Failed || it.status == DownloadStatus.Cancelled
        }

        DownloadsUiState(
            selectedTab = tab,
            activeDownloads = active,
            completedDownloads = completed,
            failedDownloads = failed,
            rangeSupportNotice = rangeNotice?.takeIf { it != dismissedNotice },
            isLoading = false,
            isEnqueueDialogVisible = dialogVisible,
            snackbarMessage = snackbar,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DownloadsUiState(),
    )

    fun selectTab(tab: DownloadTab) {
        selectedTab.value = tab
    }

    fun showEnqueueDialog() {
        isEnqueueDialogVisible.value = true
    }

    fun hideEnqueueDialog() {
        isEnqueueDialogVisible.value = false
    }

    fun dismissRangeNotice() {
        dismissedRangeNotice.value = downloadManager.rangeSupportNotice.value
    }

    fun clearSnackbar() {
        snackbarMessage.value = null
    }

    fun enqueueManualDownload(rawUrl: String, customFileName: String?) {
        val trimmedUrl = rawUrl.trim()
        if (!trimmedUrl.isValidHttpUrl()) {
            snackbarMessage.value = "Please enter a valid HTTP or HTTPS URL."
            return
        }

        val resolvedName = customFileName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: deriveFileNameFromUrl(trimmedUrl)

        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        downloadsDir.mkdirs()
        val destinationFile = resolveUniqueDestination(downloadsDir, resolvedName)
        val mimeType = resolveMimeType(destinationFile.name)

        viewModelScope.launch {
            runCatching {
                downloadManager.startDownload(
                    url = trimmedUrl,
                    fileName = destinationFile.name,
                    destinationPath = destinationFile.absolutePath,
                    mimeType = mimeType,
                )
            }.onSuccess {
                isEnqueueDialogVisible.value = false
                selectedTab.value = DownloadTab.Active
                snackbarMessage.value = "Started downloading ${destinationFile.name}"
            }.onFailure { error ->
                Timber.e(error, "Failed to enqueue manual download")
                snackbarMessage.value = error.message ?: "Failed to start download."
            }
        }
    }

    fun pauseDownload(downloadId: String) {
        viewModelScope.launch {
            runCatching {
                downloadManager.pauseDownload(downloadId)
            }.onFailure { error ->
                Timber.e(error, "Failed to pause download %s", downloadId)
                snackbarMessage.value = error.message ?: "Unable to pause download."
            }
        }
    }

    fun resumeDownload(downloadId: String) {
        viewModelScope.launch {
            runCatching {
                downloadManager.resumeDownload(downloadId)
            }.onFailure { error ->
                Timber.e(error, "Failed to resume download %s", downloadId)
                snackbarMessage.value = error.message ?: "Unable to resume download."
            }
        }
    }

    fun cancelDownload(downloadId: String) {
        viewModelScope.launch {
            runCatching {
                downloadManager.cancelDownload(downloadId)
                snackbarMessage.value = "Download cancelled"
            }.onFailure { error ->
                Timber.e(error, "Failed to cancel download %s", downloadId)
                snackbarMessage.value = error.message ?: "Unable to cancel download."
            }
        }
    }

    fun retryDownload(downloadId: String) {
        viewModelScope.launch {
            runCatching {
                downloadManager.retryDownload(downloadId)
                selectedTab.value = DownloadTab.Active
            }.onFailure { error ->
                Timber.e(error, "Failed to retry download %s", downloadId)
                snackbarMessage.value = error.message ?: "Unable to retry download."
            }
        }
    }

    fun deleteDownload(download: Download) {
        viewModelScope.launch {
            runCatching {
                if (download.status.isActive) {
                    downloadManager.cancelDownload(download.id)
                }
                downloadRepository.deleteById(download.id)
                runCatching { File(download.filePath).delete() }
                snackbarMessage.value = "Removed ${download.fileName}"
            }.onFailure { error ->
                Timber.e(error, "Failed to delete download %s", download.id)
                snackbarMessage.value = error.message ?: "Unable to delete download."
            }
        }
    }

    fun clearFinished() {
        viewModelScope.launch {
            runCatching {
                downloadRepository.clearFinished()
                snackbarMessage.value = "Cleared finished downloads"
            }.onFailure { error ->
                Timber.e(error, "Failed to clear finished downloads")
                snackbarMessage.value = error.message ?: "Unable to clear finished downloads."
            }
        }
    }

    fun openDownload(download: Download) {
        val file = File(download.filePath)
        if (!file.exists() || !file.isFile) {
            snackbarMessage.value = "File no longer exists on device: ${download.fileName}"
            return
        }

        try {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val mimeType = download.mimeType
                ?.takeIf { it.isNotBlank() }
                ?: resolveMimeType(file.name)
                ?: "*/*"

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "No app found to open %s", download.fileName)
            snackbarMessage.value = "No installed app can open ${download.fileName}"
        } catch (t: Throwable) {
            Timber.e(t, "Failed to open downloaded file %s", download.fileName)
            snackbarMessage.value = t.message ?: "Unable to open file."
        }
    }

    private fun deriveFileNameFromUrl(url: String): String {
        val pathSegment = runCatching {
            URI(url).path
                ?.substringAfterLast('/')
                ?.substringBefore('?')
                ?.trim()
        }.getOrNull()

        val sanitized = pathSegment
            ?.takeIf { it.isNotBlank() && it != "/" }
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?: "download_${System.currentTimeMillis()}.bin"
        return sanitized
    }

    private fun resolveUniqueDestination(directory: File, desiredName: String): File {
        var candidate = File(directory, desiredName)
        if (!candidate.exists()) return candidate

        val dotIndex = desiredName.lastIndexOf('.')
        val baseName = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
        val extension = if (dotIndex > 0) desiredName.substring(dotIndex) else ""

        var counter = 1
        while (candidate.exists()) {
            candidate = File(directory, "${baseName}_$counter$extension")
            counter++
        }
        return candidate
    }

    private fun resolveMimeType(fileName: String): String? {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        if (extension.isBlank()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    }
}
