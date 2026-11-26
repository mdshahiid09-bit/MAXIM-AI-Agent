package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import kotlinx.coroutines.flow.Flow

/**
 * Contract for long-term memory persistence, semantic/keyword search, and relevance recall.
 */
interface MemoryRepository {

    fun observeAll(): Flow<List<Memory>>

    fun observeById(id: String): Flow<Memory?>

    suspend fun getById(id: String): Memory?

    fun observeByPersonaId(personaId: String): Flow<List<Memory>>

    fun observeForPersonaOrGlobal(personaId: String): Flow<List<Memory>>

    fun observeByCategory(category: MemoryCategory): Flow<List<Memory>>

    fun search(query: String): Flow<List<Memory>>

    suspend fun getRelevant(query: String, limit: Int = 12): List<Memory>

    fun observeRelevant(query: String, limit: Int = 12): Flow<List<Memory>>

    suspend fun getTopImportant(limit: Int = 12): List<Memory>

    suspend fun insert(memory: Memory)

    suspend fun insertAll(memories: List<Memory>)

    suspend fun update(memory: Memory)

    suspend fun delete(memory: Memory)

    suspend fun deleteById(id: String)

    suspend fun clearByPersonaId(personaId: String)

    suspend fun recordAccess(id: String, accessedAt: Long)

    suspend fun deleteAll()
}
