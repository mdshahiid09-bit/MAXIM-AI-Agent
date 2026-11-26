package com.maxim.jarvis.core.memory

import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.common.normalizeWhitespace
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.model.MemorySource
import com.maxim.jarvis.domain.repository.MemoryRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class MemoryExportPayload(
    val version: Int = 1,
    val exportedAt: Long,
    val memories: List<MemoryExportItem>,
)

@Serializable
internal data class MemoryExportItem(
    val id: String,
    val personaId: String? = null,
    val category: String,
    val content: String,
    val source: String,
    val importance: Int = 5,
    val createdAt: Long,
    val lastAccessedAt: Long,
    val accessCount: Int = 0,
    val isActive: Boolean = true,
    val tags: List<String> = emptyList(),
)

/**
 * Coordinates long-term memory persistence, persona-scoped recall, JSON import/export,
 * and privacy toggles backed by [MemoryRepository] and [SettingsRepository].
 */
@Singleton
class MemoryManager @Inject constructor(
    private val memoryRepository: MemoryRepository,
    private val settingsRepository: SettingsRepository,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    /**
     * Returns `true` if memory capture and recall are enabled globally and for [personaId].
     */
    suspend fun isMemoryEnabled(personaId: String? = null): Boolean = withContext(ioDispatcher) {
        val settings = settingsRepository.getSettings()
        isMemoryEnabledForSettings(settings, personaId)
    }

    /**
     * Updates the per-persona memory toggle inside [AppSettings.extraPreferences].
     */
    suspend fun setPersonaMemoryEnabled(personaId: String, enabled: Boolean) = withContext(ioDispatcher) {
        val key = personaMemoryPreferenceKey(personaId)
        settingsRepository.updateSettings { current ->
            current.copy(
                extraPreferences = current.extraPreferences + (key to enabled.toString()),
                updatedAt = DateTimeUtil.nowEpochMillis(),
            )
        }
    }

    /**
     * Saves a new memory item if memory is enabled globally and for [personaId].
     * When memory is disabled, existing memories remain untouched and `null` is returned.
     */
    suspend fun saveMemory(
        content: String,
        personaId: String? = null,
        category: MemoryCategory = MemoryCategory.Fact,
        source: MemorySource = MemorySource.Conversation,
        importance: Int = 5,
        tags: List<String> = emptyList(),
    ): Memory? = withContext(ioDispatcher) {
        val trimmedContent = content.normalizeWhitespace()
        if (trimmedContent.isEmpty()) {
            return@withContext null
        }

        val settings = settingsRepository.getSettings()
        if (!isMemoryEnabledForSettings(settings, personaId)) {
            Timber.d("Memory saving skipped because memory is disabled (personaId=%s)", personaId)
            return@withContext null
        }

        val now = DateTimeUtil.nowEpochMillis()
        val normalizedTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val clampedImportance = importance.coerceIn(1, 10)

        val existing = memoryRepository.getRelevant(trimmedContent, limit = 10)
            .firstOrNull { candidate ->
                candidate.personaId == personaId &&
                    candidate.content.normalizeWhitespace().equals(trimmedContent, ignoreCase = true)
            }

        if (existing != null) {
            val updated = existing.copy(
                importance = maxOf(existing.importance, clampedImportance),
                lastAccessedAt = now,
                tags = (existing.tags + normalizedTags).distinct(),
            )
            memoryRepository.update(updated)
            return@withContext updated
        }

        val memory = Memory(
            id = UUID.randomUUID().toString(),
            personaId = personaId,
            category = category,
            content = trimmedContent,
            source = source,
            importance = clampedImportance,
            createdAt = now,
            lastAccessedAt = now,
            accessCount = 0,
            isActive = true,
            tags = normalizedTags,
        )
        memoryRepository.insert(memory)
        memory
    }

    /**
     * Retrieves up to [limit] relevant active memories for [query] and optional [personaId].
     * Returns an empty list if memory is disabled in settings.
     */
    suspend fun getRelevantMemories(
        query: String,
        personaId: String? = null,
        limit: Int = Constants.MAX_MEMORY_ITEMS_IN_CONTEXT,
    ): List<Memory> = withContext(ioDispatcher) {
        val settings = settingsRepository.getSettings()
        if (!isMemoryEnabledForSettings(settings, personaId)) {
            return@withContext emptyList()
        }

        val safeLimit = limit.coerceAtLeast(1)
        val normalizedQuery = query.trim()
        val candidates = if (normalizedQuery.isEmpty()) {
            memoryRepository.getTopImportant(limit = safeLimit * 2)
        } else {
            val searched = memoryRepository.getRelevant(normalizedQuery, limit = safeLimit * 3)
            if (searched.isNotEmpty()) searched else memoryRepository.getTopImportant(limit = safeLimit * 2)
        }

        val now = DateTimeUtil.nowEpochMillis()
        val queryTokens = tokenize(normalizedQuery)

        val ranked = candidates
            .asSequence()
            .filter { it.isActive }
            .filter { personaId == null || it.personaId == null || it.personaId == personaId }
            .map { memory ->
                val score = computeRelevanceScore(memory, queryTokens, personaId)
                memory.copy(relevanceScore = score)
            }
            .sortedByDescending { it.relevanceScore }
            .take(safeLimit)
            .toList()

        ranked.forEach { memory ->
            memoryRepository.recordAccess(memory.id, now)
        }
        ranked
    }

    /**
     * Searches stored memories regardless of whether auto-memory capture is currently enabled,
     * allowing users to inspect and manage preserved memories at any time.
     */
    fun searchMemories(query: String): Flow<List<Memory>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) {
            memoryRepository.observeAll()
        } else {
            memoryRepository.search(trimmed)
        }
    }

    fun observeMemories(personaId: String? = null): Flow<List<Memory>> =
        if (personaId.isNullOrBlank()) {
            memoryRepository.observeAll()
        } else {
            memoryRepository.observeForPersonaOrGlobal(personaId)
        }

    suspend fun deleteMemory(id: String) = withContext(ioDispatcher) {
        memoryRepository.deleteById(id)
    }

    suspend fun clearPersonaMemories(personaId: String) = withContext(ioDispatcher) {
        memoryRepository.clearByPersonaId(personaId)
    }

    /**
     * Exports all stored memories as a portable JSON string.
     */
    suspend fun exportMemoriesJson(): String = withContext(ioDispatcher) {
        val memories = memoryRepository.observeAll().first()
        val payload = MemoryExportPayload(
            exportedAt = DateTimeUtil.nowEpochMillis(),
            memories = memories.map { memory ->
                MemoryExportItem(
                    id = memory.id,
                    personaId = memory.personaId,
                    category = memory.category.storageKey,
                    content = memory.content,
                    source = memory.source.storageKey,
                    importance = memory.importance,
                    createdAt = memory.createdAt,
                    lastAccessedAt = memory.lastAccessedAt,
                    accessCount = memory.accessCount,
                    isActive = memory.isActive,
                    tags = memory.tags,
                )
            },
        )
        json.encodeToString(payload)
    }

    /**
     * Imports memories from a JSON string produced by [exportMemoriesJson].
     *
     * @return number of valid memories imported.
     */
    suspend fun importMemoriesJson(jsonString: String): Int = withContext(ioDispatcher) {
        val payload = json.decodeFromString<MemoryExportPayload>(jsonString)
        val validMemories = payload.memories
            .filter { it.content.isNotBlank() }
            .map { item ->
                Memory(
                    id = item.id.ifBlank { UUID.randomUUID().toString() },
                    personaId = item.personaId,
                    category = MemoryCategory.fromStorageKey(item.category),
                    content = item.content.normalizeWhitespace(),
                    source = MemorySource.fromStorageKey(item.source),
                    importance = item.importance.coerceIn(1, 10),
                    createdAt = item.createdAt,
                    lastAccessedAt = item.lastAccessedAt,
                    accessCount = item.accessCount.coerceAtLeast(0),
                    isActive = item.isActive,
                    tags = item.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                )
            }
        if (validMemories.isNotEmpty()) {
            memoryRepository.insertAll(validMemories)
        }
        validMemories.size
    }

    /**
     * Builds a formatted prompt context block from relevant memories for [query] and [personaId].
     */
    suspend fun buildMemoryContext(
        query: String,
        personaId: String? = null,
        limit: Int = Constants.MAX_MEMORY_ITEMS_IN_CONTEXT,
    ): String {
        val memories = getRelevantMemories(query = query, personaId = personaId, limit = limit)
        if (memories.isEmpty()) return ""

        return buildString {
            appendLine("Relevant Long-Term Memories:")
            memories.forEach { memory ->
                append("- [")
                append(memory.category.displayName)
                append("] ")
                appendLine(memory.content)
            }
        }.trimEnd()
    }

    private fun computeRelevanceScore(
        memory: Memory,
        queryTokens: Set<String>,
        personaId: String?,
    ): Float {
        val contentTokens = tokenize(memory.content) + memory.tags.flatMap(::tokenize)
        val overlap = if (queryTokens.isEmpty()) {
            0.3f
        } else {
            val matches = queryTokens.count { token ->
                contentTokens.any { it.contains(token) || token.contains(it) }
            }
            matches.toFloat() / queryTokens.size.toFloat()
        }
        val importanceBoost = memory.importance / 10f * 0.35f
        val personaBoost = if (personaId != null && memory.personaId == personaId) 0.15f else 0f
        return overlap + importanceBoost + personaBoost
    }

    private fun tokenize(text: String): Set<String> =
        text.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .toSet()

    companion object {
        private const val PERSONA_MEMORY_PREF_PREFIX = "memory_persona_enabled_"

        fun personaMemoryPreferenceKey(personaId: String): String =
            "$PERSONA_MEMORY_PREF_PREFIX${personaId.trim()}"

        fun isMemoryEnabledForSettings(settings: AppSettings, personaId: String?): Boolean {
            if (!settings.memoryEnabled) return false
            if (personaId.isNullOrBlank()) return true
            val override = settings.extraPreferences[personaMemoryPreferenceKey(personaId)]
            return override?.toBooleanStrictOrNull() ?: true
        }
    }
}
