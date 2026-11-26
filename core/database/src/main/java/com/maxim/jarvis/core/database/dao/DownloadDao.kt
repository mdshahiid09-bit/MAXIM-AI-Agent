package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.DownloadEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [DownloadEntity] with status filtering and progress updates.
 */
@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY startedAt DESC")
    fun getAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    fun getById(id: String): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getByIdOnce(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status = :status ORDER BY startedAt DESC")
    fun getByStatus(status: String): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status IN (:statuses) ORDER BY startedAt DESC")
    fun getByStatuses(statuses: List<String>): Flow<List<DownloadEntity>>

    @Query(
        """
        SELECT * FROM downloads
        WHERE status IN ('pending', 'downloading', 'paused')
        ORDER BY startedAt DESC
        """,
    )
    fun getActive(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'completed' ORDER BY COALESCE(completedAt, startedAt) DESC")
    fun getCompleted(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'failed' ORDER BY startedAt DESC")
    fun getFailed(): Flow<List<DownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(downloads: List<DownloadEntity>)

    @Update
    suspend fun update(download: DownloadEntity)

    @Delete
    suspend fun delete(download: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        """
        UPDATE downloads
        SET downloadedBytes = :downloadedBytes,
            totalBytes = :totalBytes,
            speed = :speed,
            status = :status
        WHERE id = :id
        """,
    )
    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speed: Long,
        status: String,
    )

    @Query(
        """
        UPDATE downloads
        SET status = 'completed',
            downloadedBytes = :totalBytes,
            totalBytes = :totalBytes,
            speed = 0,
            completedAt = :completedAt,
            errorMessage = NULL
        WHERE id = :id
        """,
    )
    suspend fun markCompleted(id: String, totalBytes: Long, completedAt: Long)

    @Query(
        """
        UPDATE downloads
        SET status = 'failed',
            speed = 0,
            errorMessage = :errorMessage
        WHERE id = :id
        """,
    )
    suspend fun markFailed(id: String, errorMessage: String?)

    @Query("DELETE FROM downloads WHERE status IN ('completed', 'cancelled', 'failed')")
    suspend fun clearFinished()

    @Query("DELETE FROM downloads")
    suspend fun deleteAll()
}
