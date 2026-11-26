package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.DownloadDao
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.repository.DownloadRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepositoryImpl @Inject constructor(
    private val downloadDao: DownloadDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : DownloadRepository {

    override fun observeAll(): Flow<List<Download>> =
        downloadDao.getAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeById(id: String): Flow<Download?> =
        downloadDao.getById(id)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getById(id: String): Download? = withContext(ioDispatcher) {
        downloadDao.getByIdOnce(id)?.toDomain()
    }

    override fun observeByStatus(status: DownloadStatus): Flow<List<Download>> =
        downloadDao.getByStatus(status.storageKey)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeActive(): Flow<List<Download>> =
        downloadDao.getActive()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeCompleted(): Flow<List<Download>> =
        downloadDao.getCompleted()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeFailed(): Flow<List<Download>> =
        downloadDao.getFailed()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun enqueue(
        url: String,
        fileName: String,
        destinationPath: String,
        mimeType: String?,
    ): Download = withContext(ioDispatcher) {
        val download = Download(
            id = UUID.randomUUID().toString(),
            url = url,
            fileName = fileName,
            filePath = destinationPath,
            mimeType = mimeType,
            status = DownloadStatus.Pending,
            startedAt = DateTimeUtil.nowEpochMillis(),
        )
        downloadDao.insert(download.toEntity())
        download
    }

    override suspend fun pause(id: String) = withContext(ioDispatcher) {
        val existing = downloadDao.getByIdOnce(id) ?: return@withContext
        downloadDao.update(
            existing.copy(
                status = DownloadStatus.Paused.storageKey,
                speed = 0L,
            ),
        )
    }

    override suspend fun resume(id: String) = withContext(ioDispatcher) {
        val existing = downloadDao.getByIdOnce(id) ?: return@withContext
        downloadDao.update(
            existing.copy(
                status = DownloadStatus.Downloading.storageKey,
                errorMessage = null,
            ),
        )
    }

    override suspend fun cancel(id: String) = withContext(ioDispatcher) {
        val existing = downloadDao.getByIdOnce(id) ?: return@withContext
        downloadDao.update(
            existing.copy(
                status = DownloadStatus.Cancelled.storageKey,
                speed = 0L,
            ),
        )
    }

    override suspend fun retry(id: String) = withContext(ioDispatcher) {
        val existing = downloadDao.getByIdOnce(id) ?: return@withContext
        downloadDao.update(
            existing.copy(
                status = DownloadStatus.Pending.storageKey,
                speed = 0L,
                errorMessage = null,
                startedAt = DateTimeUtil.nowEpochMillis(),
                completedAt = null,
            ),
        )
    }

    override suspend fun insert(download: Download) = withContext(ioDispatcher) {
        downloadDao.insert(download.toEntity())
    }

    override suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speed: Long,
        status: DownloadStatus,
    ) = withContext(ioDispatcher) {
        downloadDao.updateProgress(
            id = id,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            speed = speed,
            status = status.storageKey,
        )
    }

    override suspend fun markCompleted(id: String, totalBytes: Long, completedAt: Long) =
        withContext(ioDispatcher) {
            downloadDao.markCompleted(
                id = id,
                totalBytes = totalBytes,
                completedAt = completedAt,
            )
        }

    override suspend fun markFailed(id: String, errorMessage: String?) =
        withContext(ioDispatcher) {
            downloadDao.markFailed(id = id, errorMessage = errorMessage)
        }

    override suspend fun delete(download: Download) = withContext(ioDispatcher) {
        downloadDao.delete(download.toEntity())
    }

    override suspend fun deleteById(id: String) = withContext(ioDispatcher) {
        downloadDao.deleteById(id)
    }

    override suspend fun clearFinished() = withContext(ioDispatcher) {
        downloadDao.clearFinished()
    }

    override suspend fun deleteAll() = withContext(ioDispatcher) {
        downloadDao.deleteAll()
    }
}
