package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.IntegrationEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [IntegrationEntity].
 */
@Dao
interface IntegrationDao {

    @Query("SELECT * FROM integrations ORDER BY isEnabled DESC, name ASC")
    fun getAll(): Flow<List<IntegrationEntity>>

    @Query("SELECT * FROM integrations WHERE id = :id")
    fun getById(id: String): Flow<IntegrationEntity?>

    @Query("SELECT * FROM integrations WHERE id = :id")
    suspend fun getByIdOnce(id: String): IntegrationEntity?

    @Query("SELECT * FROM integrations WHERE isEnabled = 1 ORDER BY name ASC")
    fun getEnabled(): Flow<List<IntegrationEntity>>

    @Query("SELECT * FROM integrations WHERE isConnected = 1 AND isEnabled = 1 ORDER BY name ASC")
    fun getConnected(): Flow<List<IntegrationEntity>>

    @Query("SELECT * FROM integrations WHERE type = :type ORDER BY name ASC")
    fun getByType(type: String): Flow<List<IntegrationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(integration: IntegrationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(integrations: List<IntegrationEntity>)

    @Update
    suspend fun update(integration: IntegrationEntity)

    @Delete
    suspend fun delete(integration: IntegrationEntity)

    @Query("DELETE FROM integrations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE integrations SET isEnabled = :isEnabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: String, isEnabled: Boolean, updatedAt: Long)

    @Query(
        """
        UPDATE integrations
        SET isConnected = :isConnected,
            lastSyncedAt = :lastSyncedAt,
            lastError = :lastError,
            updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    suspend fun updateConnectionStatus(
        id: String,
        isConnected: Boolean,
        lastSyncedAt: Long?,
        lastError: String?,
        updatedAt: Long,
    )

    @Query("DELETE FROM integrations")
    suspend fun deleteAll()
}
