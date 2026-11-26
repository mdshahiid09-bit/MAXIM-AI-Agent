package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.UpdateHistoryEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [UpdateHistoryEntity].
 */
@Dao
interface UpdateHistoryDao {

    @Query("SELECT * FROM update_history ORDER BY COALESCE(installedAt, downloadedAt, 0) DESC")
    fun getAll(): Flow<List<UpdateHistoryEntity>>

    @Query("SELECT * FROM update_history WHERE id = :id")
    fun getById(id: String): Flow<UpdateHistoryEntity?>

    @Query("SELECT * FROM update_history WHERE version = :version LIMIT 1")
    suspend fun getByVersion(version: String): UpdateHistoryEntity?

    @Query("SELECT * FROM update_history WHERE status = :status ORDER BY COALESCE(downloadedAt, 0) DESC")
    fun getByStatus(status: String): Flow<List<UpdateHistoryEntity>>

    @Query("SELECT * FROM update_history ORDER BY COALESCE(installedAt, downloadedAt, 0) DESC LIMIT 1")
    fun getLatest(): Flow<UpdateHistoryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(update: UpdateHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(updates: List<UpdateHistoryEntity>)

    @Update
    suspend fun update(update: UpdateHistoryEntity)

    @Delete
    suspend fun delete(update: UpdateHistoryEntity)

    @Query("DELETE FROM update_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM update_history")
    suspend fun deleteAll()
}
