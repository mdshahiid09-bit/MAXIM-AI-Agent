package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

/**
 * Contract for scheduling, observing, and controlling file, model, and update downloads.
 */
interface DownloadRepository {

    fun observeAll(): Flow<List<Download>>

    fun observeById(id: String): Flow<Download?>

    suspend fun getById(id: String): Download?

    fun observeByStatus(status: DownloadStatus): Flow<List<Download>>

    fun observeActive(): Flow<List<Download>>

    fun observeCompleted(): Flow<List<Download>>

    fun observeFailed(): Flow<List<Download>>

    suspend fun enqueue(
        url: String,
        fileName: String,
        destinationPath: String,
        mimeType: String? = null,
    ): Download

    suspend fun pause(id: String)

    suspend fun resume(id: String)

    suspend fun cancel(id: String)

    suspend fun retry(id: String)

    suspend fun insert(download: Download)

    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speed: Long,
        status: DownloadStatus,
    )

    suspend fun markCompleted(id: String, totalBytes: Long, completedAt: Long)

    suspend fun markFailed(id: String, errorMessage: String?)

    suspend fun delete(download: Download)

    suspend fun deleteById(id: String)

    suspend fun clearFinished()

    suspend fun deleteAll()
}
