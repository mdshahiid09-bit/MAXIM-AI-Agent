package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.ModelConfigEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [ModelConfigEntity].
 */
@Dao
interface ModelConfigDao {

    @Query("SELECT * FROM model_configs ORDER BY isDefault DESC, displayName ASC")
    fun getAll(): Flow<List<ModelConfigEntity>>

    @Query("SELECT * FROM model_configs WHERE isActive = 1 ORDER BY isDefault DESC, displayName ASC")
    fun getActive(): Flow<List<ModelConfigEntity>>

    @Query("SELECT * FROM model_configs WHERE id = :id")
    fun getById(id: String): Flow<ModelConfigEntity?>

    @Query("SELECT * FROM model_configs WHERE id = :id")
    suspend fun getByIdOnce(id: String): ModelConfigEntity?

    @Query("SELECT * FROM model_configs WHERE providerId = :providerId ORDER BY isDefault DESC, displayName ASC")
    fun getByProvider(providerId: String): Flow<List<ModelConfigEntity>>

    @Query("SELECT * FROM model_configs WHERE providerId = :providerId AND isActive = 1 ORDER BY isDefault DESC, displayName ASC")
    suspend fun getActiveByProviderOnce(providerId: String): List<ModelConfigEntity>

    @Query("SELECT * FROM model_configs WHERE taskType = :taskType AND isActive = 1 ORDER BY isDefault DESC, displayName ASC")
    fun getByTaskType(taskType: String): Flow<List<ModelConfigEntity>>

    @Query("SELECT * FROM model_configs WHERE taskType = :taskType AND isActive = 1 ORDER BY isDefault DESC, displayName ASC LIMIT 1")
    suspend fun getPreferredForTaskType(taskType: String): ModelConfigEntity?

    @Query("SELECT * FROM model_configs WHERE isDefault = 1 AND isActive = 1 LIMIT 1")
    fun getDefault(): Flow<ModelConfigEntity?>

    @Query("SELECT * FROM model_configs WHERE isDefault = 1 AND isActive = 1 LIMIT 1")
    suspend fun getDefaultOnce(): ModelConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(modelConfig: ModelConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(modelConfigs: List<ModelConfigEntity>)

    @Update
    suspend fun update(modelConfig: ModelConfigEntity)

    @Delete
    suspend fun delete(modelConfig: ModelConfigEntity)

    @Query("DELETE FROM model_configs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM model_configs WHERE providerId = :providerId")
    suspend fun deleteByProvider(providerId: String)

    @Query("UPDATE model_configs SET isDefault = 0 WHERE isDefault = 1")
    suspend fun clearDefault()

    @Query("UPDATE model_configs SET isDefault = 1, isActive = 1 WHERE id = :id")
    suspend fun markAsDefault(id: String)

    @Transaction
    suspend fun setDefaultModel(id: String) {
        clearDefault()
        markAsDefault(id)
    }

    @Query("DELETE FROM model_configs")
    suspend fun deleteAll()
}
