package com.maxim.jarvis.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.maxim.jarvis.R
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.notifications.NotificationHelper
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.repository.DownloadRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Foreground service tracking active model, plugin, and APK update downloads
 * with persistent progress notifications.
 */
@AndroidEntryPoint
class DownloadForegroundService : Service() {

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var downloadRepository: DownloadRepository

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private var serviceScope: CoroutineScope? = null
    private var observerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        serviceScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceGracefully()
                return START_NOT_STICKY
            }

            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.download_progress_notification_title)
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0) ?: 0
                val maxProgress = intent?.getIntExtra(EXTRA_MAX_PROGRESS, 100) ?: 100
                val indeterminate = intent?.getBooleanExtra(EXTRA_INDETERMINATE, true) ?: true
                val statusText = intent?.getStringExtra(EXTRA_STATUS_TEXT)

                promoteToForeground(
                    title = title,
                    progress = progress,
                    maxProgress = maxProgress,
                    indeterminate = indeterminate,
                    statusText = statusText,
                )
                startObservingActiveDownloads()
            }
        }
        return START_NOT_STICKY
    }

    private fun startObservingActiveDownloads() {
        if (observerJob?.isActive == true) return
        val scope = serviceScope ?: return
        observerJob = scope.launch {
            var hadActiveDownloads = false
            downloadRepository.observeActive()
                .catch { error ->
                    Timber.e(error, "Error observing active downloads in DownloadForegroundService")
                }
                .collectLatest { activeDownloads ->
                    _activeDownloadCount.value = activeDownloads.size
                    if (activeDownloads.isNotEmpty()) {
                        hadActiveDownloads = true
                        updateNotificationForDownloads(activeDownloads)
                    } else if (hadActiveDownloads) {
                        Timber.i("All downloads finished; stopping DownloadForegroundService")
                        stopServiceGracefully()
                    }
                }
        }
    }

    private fun updateNotificationForDownloads(activeDownloads: List<Download>) {
        val primary = activeDownloads.first()
        val title = if (activeDownloads.size == 1) {
            primary.fileName
        } else {
            "${activeDownloads.size} active downloads"
        }

        val totalBytes = activeDownloads.sumOf { it.totalBytes.coerceAtLeast(0L) }
        val downloadedBytes = activeDownloads.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
        val indeterminate = totalBytes <= 0L
        val progress = if (!indeterminate) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val statusText = if (indeterminate) {
            "Downloading ${primary.fileName}..."
        } else {
            "$progress% (${activeDownloads.size} active)"
        }

        promoteToForeground(
            title = title,
            progress = progress,
            maxProgress = 100,
            indeterminate = indeterminate,
            statusText = statusText,
        )
    }

    private fun promoteToForeground(
        title: String,
        progress: Int,
        maxProgress: Int,
        indeterminate: Boolean,
        statusText: String?,
    ) {
        val notification = notificationHelper.buildDownloadNotification(
            title = title,
            progress = progress,
            maxProgress = maxProgress,
            indeterminate = indeterminate,
            statusText = statusText,
        )
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            Constants.NotificationIds.DOWNLOAD_SERVICE,
            notification,
            foregroundType,
        )
        _isRunning.value = true
    }

    private fun stopServiceGracefully() {
        observerJob?.cancel()
        observerJob = null
        _activeDownloadCount.value = 0
        _isRunning.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope?.cancel()
        serviceScope = null
        _activeDownloadCount.value = 0
        _isRunning.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.maxim.jarvis.action.DOWNLOAD_START"
        const val ACTION_UPDATE_PROGRESS = "com.maxim.jarvis.action.DOWNLOAD_UPDATE_PROGRESS"
        const val ACTION_STOP = "com.maxim.jarvis.action.DOWNLOAD_STOP"

        const val EXTRA_TITLE = "extra_download_title"
        const val EXTRA_PROGRESS = "extra_download_progress"
        const val EXTRA_MAX_PROGRESS = "extra_download_max_progress"
        const val EXTRA_INDETERMINATE = "extra_download_indeterminate"
        const val EXTRA_STATUS_TEXT = "extra_download_status_text"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _activeDownloadCount = MutableStateFlow(0)
        val activeDownloadCount: StateFlow<Int> = _activeDownloadCount.asStateFlow()

        fun startIntent(
            context: Context,
            title: String? = null,
            progress: Int = 0,
            maxProgress: Int = 100,
            indeterminate: Boolean = true,
            statusText: String? = null,
        ): Intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = ACTION_START
            if (title != null) putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_PROGRESS, progress)
            putExtra(EXTRA_MAX_PROGRESS, maxProgress)
            putExtra(EXTRA_INDETERMINATE, indeterminate)
            if (statusText != null) putExtra(EXTRA_STATUS_TEXT, statusText)
        }

        fun updateProgressIntent(
            context: Context,
            title: String,
            progress: Int,
            maxProgress: Int = 100,
            indeterminate: Boolean = false,
            statusText: String? = null,
        ): Intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = ACTION_UPDATE_PROGRESS
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_PROGRESS, progress)
            putExtra(EXTRA_MAX_PROGRESS, maxProgress)
            putExtra(EXTRA_INDETERMINATE, indeterminate)
            if (statusText != null) putExtra(EXTRA_STATUS_TEXT, statusText)
        }

        fun stopIntent(context: Context): Intent =
            Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_STOP
            }
    }
}
