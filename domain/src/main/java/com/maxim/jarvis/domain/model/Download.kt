package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock
import java.util.UUID

/**
 * Lifecycle status of a managed file, model, or release download.
 */
enum class DownloadStatus(val storageKey: String) {
    Pending("pending"),
    Downloading("downloading"),
    Paused("paused"),
    Completed("completed"),
    Failed("failed"),
    Cancelled("cancelled");

    val isActive: Boolean
        get() = this == Pending || this == Downloading || this == Paused

    val isTerminal: Boolean
        get() = this == Completed || this == Failed || this == Cancelled

    companion object {
        fun fromStorageKey(key: String?): DownloadStatus =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Pending
    }
}

/**
 * Domain model representing a downloadable file, local AI model asset, or APK update.
 */
data class Download(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val fileName: String,
    val filePath: String,
    val mimeType: String? = null,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.Pending,
    val speed: Long = 0L,
    val startedAt: Long = Clock.System.now().toEpochMilliseconds(),
    val completedAt: Long? = null,
    val errorMessage: String? = null,
    val notificationId: Int? = null,
) {
    val progress: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val progressPercent: Int
        get() = (progress * 100f).toInt().coerceIn(0, 100)

    val isFinished: Boolean
        get() = status.isTerminal
}
