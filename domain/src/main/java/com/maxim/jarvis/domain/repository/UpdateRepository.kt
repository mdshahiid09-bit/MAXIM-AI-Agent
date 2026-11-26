package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.model.UpdateStatus
import kotlinx.coroutines.flow.Flow

/**
 * Contract for querying GitHub releases and tracking local application update history.
 */
interface UpdateRepository {

    suspend fun checkLatestRelease(includePreReleases: Boolean = false): UpdateInfo?

    fun observeUpdateHistory(): Flow<List<UpdateInfo>>

    fun observeLatestStoredUpdate(): Flow<UpdateInfo?>

    suspend fun getByVersion(version: String): UpdateInfo?

    fun observeByStatus(status: UpdateStatus): Flow<List<UpdateInfo>>

    suspend fun saveUpdateInfo(updateInfo: UpdateInfo)

    suspend fun updateStatus(
        id: String,
        status: UpdateStatus,
        downloadedAt: Long? = null,
        installedAt: Long? = null,
    )

    suspend fun getCurrentAppVersion(): String

    suspend fun getCurrentVersionCode(): Int

    suspend fun clearHistory()
}
