package com.maxim.jarvis.core.downloads

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.maxim.jarvis.core.common.ApplicationScope
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.notifications.NotificationHelper
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.repository.DownloadRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages HTTP file downloads with [OkHttpClient], persistent state via [DownloadRepository],
 * WorkManager scheduling via [DownloadWorker], real-time speed/progress tracking, and honest
 * `Accept-Ranges: bytes` pause/resume detection.
 */
@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val downloadRepository: DownloadRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val rangeSupportMap = ConcurrentHashMap<String, Boolean>()

    private val _rangeSupportNotice = MutableStateFlow<String?>(null)
    val rangeSupportNotice: StateFlow<String?> = _rangeSupportNotice.asStateFlow()

    fun observeAllDownloads(): Flow<List<Download>> = downloadRepository.observeAll()

    fun observeActiveDownloads(): Flow<List<Download>> = downloadRepository.observeActive()

    fun observeDownload(id: String): Flow<Download?> = downloadRepository.observeById(id)

    /**
     * Enqueues a new download and schedules [DownloadWorker] for resilient background execution.
     */
    suspend fun startDownload(
        url: String,
        fileName: String,
        destinationPath: String,
        mimeType: String? = null,
    ): Download {
        val download = downloadRepository.enqueue(
            url = url.trim(),
            fileName = fileName.trim(),
            destinationPath = destinationPath.trim(),
            mimeType = mimeType,
        )
        enqueueWorker(download.id)
        return download
    }

    /**
     * Pauses an active download. Checks whether the server advertised `Accept-Ranges: bytes`
     * and updates [rangeSupportNotice] if range-based resume is unsupported.
     */
    suspend fun pauseDownload(downloadId: String) {
        activeJobs.remove(downloadId)?.cancel()
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(downloadId))

        val current = downloadRepository.getById(downloadId) ?: return
        val supportsRanges = rangeSupportMap[downloadId] ?: probeAcceptRanges(current.url)
        rangeSupportMap[downloadId] = supportsRanges

        _rangeSupportNotice.value = if (!supportsRanges) {
            "Server for '${current.fileName}' does not advertise 'Accept-Ranges: bytes'; resuming later will restart from 0%."
        } else {
            null
        }

        downloadRepository.pause(downloadId)
    }

    /**
     * Resumes a paused or failed download. Uses HTTP `Range` if supported, otherwise restarts cleanly.
     */
    suspend fun resumeDownload(downloadId: String) {
        val current = downloadRepository.getById(downloadId) ?: return
        val supportsRanges = rangeSupportMap[downloadId] ?: probeAcceptRanges(current.url)
        rangeSupportMap[downloadId] = supportsRanges
        if (!supportsRanges && current.downloadedBytes > 0L) {
            _rangeSupportNotice.value =
                "Server for '${current.fileName}' does not support byte-range resume; restarting download from the beginning."
        }
        downloadRepository.resume(downloadId)
        enqueueWorker(downloadId)
    }

    /**
     * Cancels an active or paused download and removes any partial temporary file.
     */
    suspend fun cancelDownload(downloadId: String) {
        activeJobs.remove(downloadId)?.cancel()
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(downloadId))
        val current = downloadRepository.getById(downloadId)
        downloadRepository.cancel(downloadId)
        if (current != null) {
            runCatching { File(current.filePath).delete() }
        }
    }

    /**
     * Retries a failed or cancelled download.
     */
    suspend fun retryDownload(downloadId: String) {
        downloadRepository.retry(downloadId)
        enqueueWorker(downloadId)
    }

    /**
     * Executes the actual streaming HTTP download for [downloadId]. Called by [DownloadWorker]
     * or directly in-process.
     */
    suspend fun executeDownload(downloadId: String): Boolean = withContext(ioDispatcher) {
        val download = downloadRepository.getById(downloadId) ?: return@withContext false
        if (download.status == DownloadStatus.Cancelled) return@withContext false

        val job = coroutineContext[Job]
        if (job != null) {
            activeJobs[downloadId] = job
        }

        val targetFile = File(download.filePath).apply {
            parentFile?.mkdirs()
        }

        val existingBytes = if (targetFile.exists()) targetFile.length() else 0L
        val supportsRanges = rangeSupportMap[downloadId] ?: probeAcceptRanges(download.url)
        rangeSupportMap[downloadId] = supportsRanges

        val shouldResume = existingBytes > 0L && supportsRanges
        val startingBytes = if (shouldResume) existingBytes else 0L
        if (!shouldResume && targetFile.exists()) {
            targetFile.delete()
        }

        val requestBuilder = Request.Builder()
            .url(download.url)
            .header("User-Agent", "${Constants.USER_AGENT_PREFIX}/1.0")
        if (shouldResume) {
            requestBuilder.header("Range", "bytes=$startingBytes-")
        }

        try {
            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorMsg = "HTTP ${response.code}: ${response.message}"
                    downloadRepository.markFailed(downloadId, errorMsg)
                    return@withContext false
                }

                val acceptRangesHeader = response.header("Accept-Ranges")
                val serverSupportsRange = acceptRangesHeader.equals("bytes", ignoreCase = true) ||
                    response.code == 206
                rangeSupportMap[downloadId] = serverSupportsRange

                val body = response.body ?: run {
                    downloadRepository.markFailed(downloadId, "Empty response body")
                    return@withContext false
                }

                val contentLength = body.contentLength()
                val totalBytes = when {
                    response.code == 206 && contentLength > 0L -> startingBytes + contentLength
                    contentLength > 0L -> contentLength
                    else -> download.totalBytes
                }

                var downloadedBytes = if (response.code == 206) startingBytes else 0L
                val append = response.code == 206 && shouldResume

                downloadRepository.updateProgress(
                    id = downloadId,
                    downloadedBytes = downloadedBytes,
                    totalBytes = totalBytes,
                    speed = 0L,
                    status = DownloadStatus.Downloading,
                )

                val buffer = ByteArray(Constants.DOWNLOAD_BUFFER_SIZE_BYTES)
                var lastReportTimeMs = System.currentTimeMillis()
                var bytesSinceLastReport = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetFile, append).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            bytesSinceLastReport += read

                            val nowMs = System.currentTimeMillis()
                            val elapsedMs = nowMs - lastReportTimeMs
                            if (elapsedMs >= PROGRESS_UPDATE_INTERVAL_MS) {
                                val speedBytesPerSec = computeSpeedBytesPerSec(bytesSinceLastReport, elapsedMs)
                                downloadRepository.updateProgress(
                                    id = downloadId,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes,
                                    speed = speedBytesPerSec,
                                    status = DownloadStatus.Downloading,
                                )
                                postProgressNotification(download, downloadedBytes, totalBytes)
                                lastReportTimeMs = nowMs
                                bytesSinceLastReport = 0L
                            }
                        }
                        output.flush()
                    }
                }

                val finalTotal = if (totalBytes > 0L) totalBytes else downloadedBytes
                downloadRepository.markCompleted(
                    id = downloadId,
                    totalBytes = finalTotal,
                    completedAt = DateTimeUtil.nowEpochMillis(),
                )
                notificationHelper.cancelNotification(notificationIdFor(downloadId))
                true
            }
        } catch (cancellation: CancellationException) {
            Timber.d("Download %s cancelled/paused", downloadId)
            throw cancellation
        } catch (t: Throwable) {
            Timber.e(t, "Download %s failed", downloadId)
            downloadRepository.markFailed(downloadId, t.message ?: "Download failed")
            false
        } finally {
            activeJobs.remove(downloadId)
        }
    }

    private fun enqueueWorker(downloadId: String) {
        scope.launch {
            val wifiOnly = runCatching { settingsRepository.getSettings().wifiOnlyDownloads }
                .getOrDefault(false)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(DownloadWorker.KEY_DOWNLOAD_ID to downloadId))
                .addTag(TAG_DOWNLOAD)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueWorkName(downloadId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    private suspend fun probeAcceptRanges(url: String): Boolean = withContext(ioDispatcher) {
        try {
            val headRequest = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "${Constants.USER_AGENT_PREFIX}/1.0")
                .build()
            okHttpClient.newCall(headRequest).execute().use { response ->
                response.header("Accept-Ranges").equals("bytes", ignoreCase = true)
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun postProgressNotification(
        download: Download,
        downloadedBytes: Long,
        totalBytes: Long,
    ) {
        val progress = if (totalBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
        notificationHelper.showDownloadProgressNotification(
            notificationId = notificationIdFor(download.id),
            title = download.fileName,
            progress = progress,
            indeterminate = totalBytes <= 0L,
        )
    }

    companion object {
        private const val TAG_DOWNLOAD = "maxim_download"
        private const val PROGRESS_UPDATE_INTERVAL_MS = 400L

        fun uniqueWorkName(downloadId: String): String = "maxim_download_$downloadId"

        fun notificationIdFor(downloadId: String): Int =
            Constants.NotificationIds.DOWNLOAD_SERVICE + (downloadId.hashCode() and 0x0FFF)

        internal fun computeSpeedBytesPerSec(bytesTransferred: Long, elapsedMs: Long): Long {
            if (bytesTransferred <= 0L || elapsedMs <= 0L) return 0L
            return (bytesTransferred * 1000L) / elapsedMs
        }
    }
}
