package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.ModelConfigDao
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelConfigRepositoryImpl @Inject constructor(
    private val modelConfigDao: ModelConfigDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ModelConfigRepository {

    override fun observeAll(): Flow<List<ModelConfig>> =
        modelConfigDao.getAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeActive(): Flow<List<ModelConfig>> =
        modelConfigDao.getActive()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeById(id: String): Flow<ModelConfig?> =
        modelConfigDao.getById(id)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getById(id: String): ModelConfig? = withContext(ioDispatcher) {
        modelConfigDao.getByIdOnce(id)?.toDomain()
    }

    override fun observeByProvider(providerId: String): Flow<List<ModelConfig>> =
        modelConfigDao.getByProvider(providerId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getActiveByProvider(providerId: String): List<ModelConfig> =
        withContext(ioDispatcher) {
            modelConfigDao.getActiveByProviderOnce(providerId).map { it.toDomain() }
        }

    override fun observeByTaskType(taskType: TaskType): Flow<List<ModelConfig>> =
        modelConfigDao.getByTaskType(taskType.storageKey)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getForTask(taskType: TaskType): ModelConfig? =
        withContext(ioDispatcher) {
            (modelConfigDao.getPreferredForTaskType(taskType.storageKey)
                ?: modelConfigDao.getPreferredForTaskType(TaskType.General.storageKey)
                ?: modelConfigDao.getDefaultOnce())
                ?.toDomain()
        }

    override fun observeForTask(taskType: TaskType): Flow<ModelConfig?> =
        modelConfigDao.getByTaskType(taskType.storageKey)
            .map { entities -> entities.firstOrNull()?.toDomain() }
            .flowOn(ioDispatcher)

    override fun observeDefault(): Flow<ModelConfig?> =
        modelConfigDao.getDefault()
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getDefault(): ModelConfig? = withContext(ioDispatcher) {
        modelConfigDao.getDefaultOnce()?.toDomain()
    }

    override suspend fun insert(modelConfig: ModelConfig) = withContext(ioDispatcher) {
        modelConfigDao.insert(modelConfig.toEntity())
    }

    override suspend fun insertAll(modelConfigs: List<ModelConfig>) = withContext(ioDispatcher) {
        modelConfigDao.insertAll(modelConfigs.map { it.toEntity() })
    }

    override suspend fun update(modelConfig: ModelConfig) = withContext(ioDispatcher) {
        modelConfigDao.update(modelConfig.toEntity())
    }

    override suspend fun delete(modelConfig: ModelConfig) = withContext(ioDispatcher) {
        modelConfigDao.delete(modelConfig.toEntity())
    }

    override suspend fun deleteById(id: String) = withContext(ioDispatcher) {
        modelConfigDao.deleteById(id)
    }

    override suspend fun deleteByProvider(providerId: String) = withContext(ioDispatcher) {
        modelConfigDao.deleteByProvider(providerId)
    }

    override suspend fun setDefaultModel(id: String) = withContext(ioDispatcher) {
        modelConfigDao.setDefaultModel(id)
    }

    override suspend fun deleteAll() = withContext(ioDispatcher) {
        modelConfigDao.deleteAll()
    }
}
