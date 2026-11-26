package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.AiProviderEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [AiProviderEntity].
 */
@Dao
interface AiProviderDao {

    @Query("SELECT * FROM ai_providers ORDER BY isConnected DESC, name ASC")
    fun getAll(): Flow<List<AiProviderEntity>>

    @Query("SELECT * FROM ai_providers ORDER BY isConnected DESC, name ASC")
    suspend fun getAllOnce(): List<AiProviderEntity>

    @Query("SELECT * FROM ai_providers WHERE id = :id")
    fun getById(id: String): Flow<AiProviderEntity?>

    @Query("SELECT * FROM ai_providers WHERE id = :id")
    suspend fun getByIdOnce(id: String): AiProviderEntity?

    @Query("SELECT * FROM ai_providers WHERE isActive = 1 ORDER BY isConnected DESC, name ASC")
    fun getActive(): Flow<List<AiProviderEntity>>

    @Query("SELECT * FROM ai_providers WHERE isConnected = 1 AND isActive = 1 ORDER BY name ASC")
    fun getConnected(): Flow<List<AiProviderEntity>>

    @Query("SELECT * FROM ai_providers WHERE type = :type ORDER BY name ASC")
    fun getByType(type: String): Flow<List<AiProviderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(provider: AiProviderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(providers: List<AiProviderEntity>)

    @Update
    suspend fun update(provider: AiProviderEntity)

    @Delete
    suspend fun delete(provider: AiProviderEntity)

    @Query("DELETE FROM ai_providers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        """
        UPDATE ai_providers
        SET isConnected = :isConnected,
            lastTestedAt = :lastTestedAt,
            errorMessage = :errorMessage
        WHERE id = :id
        """,
    )
    suspend fun updateConnectionStatus(
        id: String,
        isConnected: Boolean,
        lastTestedAt: Long,
        errorMessage: String?,
    )

    @Query(
        """
        UPDATE ai_providers
        SET rateLimitRemaining = :rateLimitRemaining,
            rateLimitResetAt = :rateLimitResetAt
        WHERE id = :id
        """,
    )
    suspend fun updateRateLimit(
        id: String,
        rateLimitRemaining: Int?,
        rateLimitResetAt: Long?,
    )

    @Query("DELETE FROM ai_providers")
    suspend fun deleteAll()
}
