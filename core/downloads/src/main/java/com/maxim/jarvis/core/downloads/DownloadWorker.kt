package com.maxim.jarvis.core.downloads

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.notifications.NotificationHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber

/**
 * WorkManager [CoroutineWorker] that executes resilient file, model, and APK downloads
 * via [DownloadManager].
 */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val downloadManager: DownloadManager,
    private val notificationHelper: NotificationHelper,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID)
        if (downloadId.isNullOrBlank()) {
            Timber.w("DownloadWorker invoked without %s", KEY_DOWNLOAD_ID)
            return Result.failure()
        }

        try {
            setForeground(createForegroundInfo(downloadId))
        } catch (t: Throwable) {
            Timber.d(t, "Proceeding without foreground promotion for download %s", downloadId)
        }

        val succeeded = downloadManager.executeDownload(downloadId)
        return if (succeeded) {
            Result.success()
        } else if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    private fun createForegroundInfo(downloadId: String): ForegroundInfo {
        val notification = notificationHelper.buildDownloadNotification(
            title = "Downloading file",
            progress = 0,
            indeterminate = true,
            statusText = "Preparing download...",
        )
        val notificationId = DownloadManager.notificationIdFor(downloadId)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        private const val MAX_RETRY_ATTEMPTS = Constants.MAX_RETRY_ATTEMPTS
    }
}
