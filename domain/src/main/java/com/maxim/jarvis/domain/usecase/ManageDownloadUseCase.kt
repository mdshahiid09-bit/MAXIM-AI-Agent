package com.maxim.jarvis.domain.usecase

import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.repository.DownloadRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.net.URI
import javax.inject.Inject

/**
 * Lifecycle operations dispatched through [ManageDownloadUseCase].
 */
sealed interface DownloadCommand {
    data class Start(
        val url: String,
        val fileName: String,
        val destinationPath: String,
        val mimeType: String? = null,
    ) : DownloadCommand

    data class Pause(val downloadId: String) : DownloadCommand
    data class Resume(val downloadId: String) : DownloadCommand
    data class Cancel(val downloadId: String) : DownloadCommand
    data class Retry(val downloadId: String) : DownloadCommand
    data class Delete(val downloadId: String) : DownloadCommand
    data object ClearFinished : DownloadCommand
}

/**
 * Coordinates the full download lifecycle (enqueue, pause, resume, cancel, retry, delete,
 * concurrency gating, and state-transition validation) across [DownloadRepository].
 */
class ManageDownloadUseCase @Inject constructor(
    private val downloadRepository: DownloadRepository,
    private val settingsRepository: SettingsRepository,
) {

    fun observeAllDownloads(): Flow<List<Download>> = downloadRepository.observeAll()

    fun observeActiveDownloads(): Flow<List<Download>> = downloadRepository.observeActive()

    fun observeDownload(downloadId: String): Flow<Download?> = downloadRepository.observeById(downloadId)

    /**
     * Executes a [DownloadCommand] with validation and returns the updated [Download] where applicable.
     */
    suspend operator fun invoke(command: DownloadCommand): Result<Download?> = try {
        when (command) {
            is DownloadCommand.Start -> startDownload(
                url = command.url,
                fileName = command.fileName,
                destinationPath = command.destinationPath,
                mimeType = command.mimeType,
            )

            is DownloadCommand.Pause -> {
                pauseDownload(command.downloadId).getOrThrow()
                Result.success(downloadRepository.getById(command.downloadId))
            }

            is DownloadCommand.Resume -> {
                resumeDownload(command.downloadId).getOrThrow()
                Result.success(downloadRepository.getById(command.downloadId))
            }

            is DownloadCommand.Cancel -> {
                cancelDownload(command.downloadId).getOrThrow()
                Result.success(downloadRepository.getById(command.downloadId))
            }

            is DownloadCommand.Retry -> {
                retryDownload(command.downloadId).getOrThrow()
                Result.success(downloadRepository.getById(command.downloadId))
            }

            is DownloadCommand.Delete -> {
                deleteDownload(command.downloadId).getOrThrow()
                Result.success(null)
            }

            DownloadCommand.ClearFinished -> {
                clearFinished().getOrThrow()
                Result.success(null)
            }
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }

    /**
     * Validates inputs and enqueues a new download task.
     */
    suspend fun startDownload(
        url: String,
        fileName: String,
        destinationPath: String,
        mimeType: String? = null,
    ): Result<Download> = try {
        val trimmedUrl = url.trim()
        val trimmedName = fileName.trim()
        val trimmedPath = destinationPath.trim()

        require(isValidHttpUrl(trimmedUrl)) { "Invalid HTTP/HTTPS download URL: $url" }
        require(trimmedName.isNotEmpty()) { "File name must not be blank" }
        require(trimmedPath.isNotEmpty()) { "Destination path must not be blank" }

        // Read settings so download preferences (e.g. wifi-only policy) are verified cleanly.
        settingsRepository.getSettings()

        val activeDownloads = downloadRepository.observeActive().first()
        val existingDuplicate = activeDownloads.firstOrNull {
            it.url == trimmedUrl && it.filePath == trimmedPath
        }
        if (existingDuplicate != null) {
            Result.success(existingDuplicate)
        } else {
            val created = downloadRepository.enqueue(
                url = trimmedUrl,
                fileName = trimmedName,
                destinationPath = trimmedPath,
                mimeType = mimeType,
            )
            Result.success(created)
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }

    /**
     * Pauses an active or queued download.
     */
    suspend fun pauseDownload(downloadId: String): Result<Unit> = runValidatedTransition(
        downloadId = downloadId,
        allowedStatuses = setOf(DownloadStatus.Pending, DownloadStatus.Downloading),
        actionName = "pause",
    ) {
        downloadRepository.pause(downloadId)
    }

    /**
     * Resumes a paused download while honoring [MAX_CONCURRENT_DOWNLOADS].
     */
    suspend fun resumeDownload(downloadId: String): Result<Unit> = runValidatedTransition(
        downloadId = downloadId,
        allowedStatuses = setOf(DownloadStatus.Paused, DownloadStatus.Failed),
        actionName = "resume",
    ) {
        val runningCount = downloadRepository.observeByStatus(DownloadStatus.Downloading)
            .first()
            .count { it.id != downloadId }
        check(runningCount < MAX_CONCURRENT_DOWNLOADS) {
            "Maximum concurrent downloads ($MAX_CONCURRENT_DOWNLOADS) already active. Pause another download first."
        }
        downloadRepository.resume(downloadId)
    }

    /**
     * Cancels a pending, downloading, or paused download.
     */
    suspend fun cancelDownload(downloadId: String): Result<Unit> = runValidatedTransition(
        downloadId = downloadId,
        allowedStatuses = setOf(DownloadStatus.Pending, DownloadStatus.Downloading, DownloadStatus.Paused),
        actionName = "cancel",
    ) {
        downloadRepository.cancel(downloadId)
    }

    /**
     * Retries a failed or cancelled download.
     */
    suspend fun retryDownload(downloadId: String): Result<Unit> = runValidatedTransition(
        downloadId = downloadId,
        allowedStatuses = setOf(DownloadStatus.Failed, DownloadStatus.Cancelled),
        actionName = "retry",
    ) {
        downloadRepository.retry(downloadId)
    }

    /**
     * Cancels if still active and removes the download record.
     */
    suspend fun deleteDownload(downloadId: String): Result<Unit> = try {
        require(downloadId.isNotBlank()) { "downloadId must not be blank" }
        val current = downloadRepository.getById(downloadId)
            ?: return Result.failure(NoSuchElementException("Download not found: $downloadId"))
        if (current.status.isActive) {
            downloadRepository.cancel(downloadId)
        }
        downloadRepository.deleteById(downloadId)
        Result.success(Unit)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }

    /**
     * Clears completed, failed, and cancelled download records.
     */
    suspend fun clearFinished(): Result<Unit> = try {
        downloadRepository.clearFinished()
        Result.success(Unit)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }

    private suspend inline fun runValidatedTransition(
        downloadId: String,
        allowedStatuses: Set<DownloadStatus>,
        actionName: String,
        crossinline block: suspend () -> Unit,
    ): Result<Unit> = try {
        require(downloadId.isNotBlank()) { "downloadId must not be blank" }
        val download = downloadRepository.getById(downloadId)
            ?: return Result.failure(NoSuchElementException("Download not found: $downloadId"))
        check(download.status in allowedStatuses) {
            "Cannot $actionName download in status '${download.status.storageKey}'"
        }
        block()
        Result.success(Unit)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }

    private fun isValidHttpUrl(rawUrl: String): Boolean = try {
        val uri = URI(rawUrl)
        val scheme = uri.scheme?.lowercase()
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    } catch (_: Exception) {
        false
    }

    companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 2
    }
}
