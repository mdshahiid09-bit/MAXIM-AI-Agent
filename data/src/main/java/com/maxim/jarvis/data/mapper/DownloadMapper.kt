package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.database.entity.DownloadEntity
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus

fun DownloadEntity.toDomain(): Download = Download(
    id = id,
    url = url,
    fileName = fileName,
    filePath = filePath,
    mimeType = mimeType,
    totalBytes = totalBytes,
    downloadedBytes = downloadedBytes,
    status = DownloadStatus.fromStorageKey(status),
    speed = speed,
    startedAt = startedAt,
    completedAt = completedAt,
    errorMessage = errorMessage,
    notificationId = notificationId,
)

fun Download.toEntity(): DownloadEntity = DownloadEntity(
    id = id,
    url = url,
    fileName = fileName,
    filePath = filePath,
    mimeType = mimeType,
    totalBytes = totalBytes,
    downloadedBytes = downloadedBytes,
    status = status.storageKey,
    speed = speed,
    startedAt = startedAt,
    completedAt = completedAt,
    errorMessage = errorMessage,
    notificationId = notificationId,
)
