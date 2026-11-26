package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.MemoryDao
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.repository.MemoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MemoryRepositoryImpl @Inject constructor(
    private val memoryDao: MemoryDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MemoryRepository {

    override fun observeAll(): Flow<List<Memory>> =
        memoryDao.getAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeById(id: String): Flow<Memory?> =
        memoryDao.getById(id)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getById(id: String): Memory? = withContext(ioDispatcher) {
        memoryDao.getByIdOnce(id)?.toDomain()
    }

    override fun observeByPersonaId(personaId: String): Flow<List<Memory>> =
        memoryDao.getByPersonaId(personaId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeForPersonaOrGlobal(personaId: String): Flow<List<Memory>> =
        memoryDao.getForPersonaOrGlobal(personaId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeByCategory(category: MemoryCategory): Flow<List<Memory>> =
        memoryDao.getByCategory(category.storageKey)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun search(query: String): Flow<List<Memory>> =
        memoryDao.search(query.trim())
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getRelevant(query: String, limit: Int): List<Memory> =
        withContext(ioDispatcher) {
            val normalizedQuery = query.trim()
            memoryDao.getRelevant(normalizedQuery, limit).map { entity ->
                entity.toDomain().withRelevanceScore(normalizedQuery)
            }
        }

    override fun observeRelevant(query: String, limit: Int): Flow<List<Memory>> {
        val normalizedQuery = query.trim()
        return memoryDao.observeRelevant(normalizedQuery, limit)
            .map { entities ->
                entities.map { entity ->
                    entity.toDomain().withRelevanceScore(normalizedQuery)
                }
            }
            .flowOn(ioDispatcher)
    }

    override suspend fun getTopImportant(limit: Int): List<Memory> = withContext(ioDispatcher) {
        memoryDao.getTopImportant(limit).map { it.toDomain() }
    }

    override suspend fun insert(memory: Memory) = withContext(ioDispatcher) {
        memoryDao.insert(memory.toEntity())
    }

    override suspend fun insertAll(memories: List<Memory>) = withContext(ioDispatcher) {
        memoryDao.insertAll(memories.map { it.toEntity() })
    }

    override suspend fun update(memory: Memory) = withContext(ioDispatcher) {
        memoryDao.update(memory.toEntity())
    }

    override suspend fun delete(memory: Memory) = withContext(ioDispatcher) {
        memoryDao.delete(memory.toEntity())
    }

    override suspend fun deleteById(id: String) = withContext(ioDispatcher) {
        memoryDao.deleteById(id)
    }

    override suspend fun clearByPersonaId(personaId: String) = withContext(ioDispatcher) {
        memoryDao.clearByPersonaId(personaId)
    }

    override suspend fun recordAccess(id: String, accessedAt: Long) = withContext(ioDispatcher) {
        memoryDao.recordAccess(id = id, accessedAt = accessedAt)
    }

    override suspend fun deleteAll() = withContext(ioDispatcher) {
        memoryDao.deleteAll()
    }

    private fun Memory.withRelevanceScore(query: String): Memory {
        val importanceScore = (importance.coerceIn(1, 10) / 10f) * 0.5f
        val queryScore = if (query.isBlank()) {
            0.25f
        } else {
            val contentMatch = if (content.contains(query, ignoreCase = true)) 0.35f else 0f
            val tagMatch = if (tags.any { it.contains(query, ignoreCase = true) }) 0.15f else 0f
            contentMatch + tagMatch
        }
        return copy(relevanceScore = (importanceScore + queryScore).coerceIn(0f, 1f))
    }
}
