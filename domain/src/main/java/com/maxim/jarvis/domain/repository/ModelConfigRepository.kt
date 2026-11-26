package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.TaskType
import kotlinx.coroutines.flow.Flow

/**
 * Contract for managing model configurations, provider bindings, and task-based model routing.
 */
interface ModelConfigRepository {

    fun observeAll(): Flow<List<ModelConfig>>

    fun observeActive(): Flow<List<ModelConfig>>

    fun observeById(id: String): Flow<ModelConfig?>

    suspend fun getById(id: String): ModelConfig?

    fun observeByProvider(providerId: String): Flow<List<ModelConfig>>

    suspend fun getActiveByProvider(providerId: String): List<ModelConfig>

    fun observeByTaskType(taskType: TaskType): Flow<List<ModelConfig>>

    suspend fun getForTask(taskType: TaskType): ModelConfig?

    fun observeForTask(taskType: TaskType): Flow<ModelConfig?>

    fun observeDefault(): Flow<ModelConfig?>

    suspend fun getDefault(): ModelConfig?

    suspend fun insert(modelConfig: ModelConfig)

    suspend fun insertAll(modelConfigs: List<ModelConfig>)

    suspend fun update(modelConfig: ModelConfig)

    suspend fun delete(modelConfig: ModelConfig)

    suspend fun deleteById(id: String)

    suspend fun deleteByProvider(providerId: String)

    suspend fun setDefaultModel(id: String)

    suspend fun deleteAll()
}
