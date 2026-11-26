package com.maxim.jarvis.data.repository

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.UpdateHistoryDao
import com.maxim.jarvis.data.datasource.remote.GithubRemoteDataSource
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.model.UpdateStatus
import com.maxim.jarvis.domain.repository.UpdateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val githubRemoteDataSource: GithubRemoteDataSource,
    private val updateHistoryDao: UpdateHistoryDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : UpdateRepository {

    override suspend fun checkLatestRelease(includePreReleases: Boolean): UpdateInfo? =
        withContext(ioDispatcher) {
            val remoteRelease = githubRemoteDataSource.fetchLatestRelease(includePreReleases)
                ?: return@withContext null
            val currentVersion = getCurrentAppVersion()
            val resolvedStatus = if (isNewerVersion(remoteRelease.version, currentVersion)) {
                UpdateStatus.Available
            } else {
                UpdateStatus.UpToDate
            }
            val result = remoteRelease.copy(status = resolvedStatus)
            if (resolvedStatus == UpdateStatus.Available) {
                val existing = updateHistoryDao.getByVersion(result.version)
                if (existing == null) {
                    updateHistoryDao.insert(result.toEntity())
                }
            }
            result
        }

    override fun observeUpdateHistory(): Flow<List<UpdateInfo>> =
        updateHistoryDao.getAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeLatestStoredUpdate(): Flow<UpdateInfo?> =
        updateHistoryDao.getLatest()
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getByVersion(version: String): UpdateInfo? = withContext(ioDispatcher) {
        updateHistoryDao.getByVersion(version)?.toDomain()
    }

    override fun observeByStatus(status: UpdateStatus): Flow<List<UpdateInfo>> =
        updateHistoryDao.getByStatus(status.storageKey)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun saveUpdateInfo(updateInfo: UpdateInfo) = withContext(ioDispatcher) {
        updateHistoryDao.insert(updateInfo.toEntity())
    }

    override suspend fun updateStatus(
        id: String,
        status: UpdateStatus,
        downloadedAt: Long?,
        installedAt: Long?,
    ) = withContext(ioDispatcher) {
        val current = updateHistoryDao.getById(id).firstOrNull() ?: return@withContext
        updateHistoryDao.update(
            current.copy(
                status = status.storageKey,
                downloadedAt = downloadedAt ?: current.downloadedAt,
                installedAt = installedAt ?: current.installedAt,
            ),
        )
    }

    override suspend fun getCurrentAppVersion(): String = withContext(ioDispatcher) {
        getPackageInfoOrNull()?.versionName?.takeIf { it.isNotBlank() } ?: DEFAULT_VERSION_NAME
    }

    override suspend fun getCurrentVersionCode(): Int = withContext(ioDispatcher) {
        getPackageInfoOrNull()?.let { info ->
            PackageInfoCompat.getLongVersionCode(info).toInt()
        } ?: 1
    }

    override suspend fun clearHistory() = withContext(ioDispatcher) {
        updateHistoryDao.deleteAll()
    }

    private fun getPackageInfoOrNull(): PackageInfo? = try {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
    } catch (throwable: Throwable) {
        Timber.w(throwable, "Unable to read PackageInfo for %s", context.packageName)
        null
    }

    private fun isNewerVersion(candidate: String, current: String): Boolean {
        val candidateParts = parseSemVerParts(candidate)
        val currentParts = parseSemVerParts(current)
        val maxLen = maxOf(candidateParts.size, currentParts.size)
        for (index in 0 until maxLen) {
            val c = candidateParts.getOrElse(index) { 0 }
            val cur = currentParts.getOrElse(index) { 0 }
            if (c != cur) return c > cur
        }
        return false
    }

    private fun parseSemVerParts(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }

    companion object {
        private const val DEFAULT_VERSION_NAME = "1.0.1"
    }
}
