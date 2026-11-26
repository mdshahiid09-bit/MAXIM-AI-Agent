package com.maxim.jarvis.domain.usecase

import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.repository.MemoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import javax.inject.Inject
import kotlin.math.min

/**
 * Searches, scores, and ranks persistent long-term [Memory] items relevant to a query
 * and active persona, optionally recording recall telemetry and formatting prompt context.
 */
class SearchMemoryUseCase @Inject constructor(
    private val memoryRepository: MemoryRepository,
) {

    /**
     * Retrieves up to [limit] active memories ranked by keyword match, importance, recency,
     * and access frequency.
     */
    suspend operator fun invoke(
        query: String,
        personaId: String? = null,
        category: MemoryCategory? = null,
        limit: Int = DEFAULT_LIMIT,
        recordAccess: Boolean = true,
    ): List<Memory> {
        val safeLimit = limit.coerceAtLeast(1)
        val normalizedQuery = query.trim()
        val nowMs = Clock.System.now().toEpochMilliseconds()

        val candidates = LinkedHashMap<String, Memory>()
        if (normalizedQuery.isBlank()) {
            memoryRepository.getTopImportant(safeLimit * CANDIDATE_MULTIPLIER)
                .forEach { candidates[it.id] = it }
        } else {
            memoryRepository.getRelevant(normalizedQuery, safeLimit * CANDIDATE_MULTIPLIER)
                .forEach { candidates[it.id] = it }

            val tokens = tokenize(normalizedQuery)
            if (tokens.size > 1) {
                for (token in tokens.take(MAX_TOKEN_FANOUT)) {
                    memoryRepository.getRelevant(token, safeLimit * 2)
                        .forEach { candidates.putIfAbsent(it.id, it) }
                }
            }
        }

        val ranked = rankMemories(
            candidates = candidates.values.toList(),
            normalizedQuery = normalizedQuery,
            personaId = personaId,
            category = category,
            limit = safeLimit,
            nowMs = nowMs,
        )

        if (recordAccess && ranked.isNotEmpty()) {
            for (memory in ranked) {
                memoryRepository.recordAccess(memory.id, nowMs)
            }
        }

        return ranked
    }

    /**
     * Observes reactive memory recall updates matching [query] and optional filters.
     */
    fun observe(
        query: String,
        personaId: String? = null,
        category: MemoryCategory? = null,
        limit: Int = DEFAULT_LIMIT,
    ): Flow<List<Memory>> {
        val safeLimit = limit.coerceAtLeast(1)
        val normalizedQuery = query.trim()
        val sourceFlow = if (normalizedQuery.isBlank()) {
            memoryRepository.observeAll()
        } else {
            memoryRepository.observeRelevant(normalizedQuery, safeLimit * CANDIDATE_MULTIPLIER)
        }
        return sourceFlow.map { memories ->
            rankMemories(
                candidates = memories,
                normalizedQuery = normalizedQuery,
                personaId = personaId,
                category = category,
                limit = safeLimit,
                nowMs = Clock.System.now().toEpochMilliseconds(),
            )
        }
    }

    /**
     * Searches relevant memories and formats them into a compact system prompt context block.
     */
    suspend fun formatContextBlock(
        query: String,
        personaId: String? = null,
        limit: Int = DEFAULT_LIMIT,
    ): String {
        val memories = invoke(
            query = query,
            personaId = personaId,
            limit = limit,
            recordAccess = true,
        )
        if (memories.isEmpty()) return ""
        return buildString {
            appendLine("Relevant Long-Term Memories:")
            memories.forEach { memory ->
                append("- [")
                append(memory.category.displayName)
                append("] ")
                appendLine(memory.content.trim())
            }
        }.trim()
    }

    private fun rankMemories(
        candidates: List<Memory>,
        normalizedQuery: String,
        personaId: String?,
        category: MemoryCategory?,
        limit: Int,
        nowMs: Long,
    ): List<Memory> {
        val tokens = tokenize(normalizedQuery)
        return candidates
            .asSequence()
            .filter { it.isActive }
            .filter { category == null || it.category == category }
            .filter { personaId == null || it.personaId == null || it.personaId == personaId }
            .map { memory ->
                val score = computeRelevanceScore(
                    memory = memory,
                    normalizedQuery = normalizedQuery,
                    queryTokens = tokens,
                    personaId = personaId,
                    nowMs = nowMs,
                )
                memory.copy(relevanceScore = score)
            }
            .sortedWith(
                compareByDescending<Memory> { it.relevanceScore }
                    .thenByDescending { it.importance }
                    .thenByDescending { it.lastAccessedAt },
            )
            .take(limit)
            .toList()
    }

    private fun computeRelevanceScore(
        memory: Memory,
        normalizedQuery: String,
        queryTokens: List<String>,
        personaId: String?,
        nowMs: Long,
    ): Float {
        val importanceNorm = memory.importance.coerceIn(1, 10) / 10f
        val ageHours = ((nowMs - memory.lastAccessedAt).coerceAtLeast(0L)) / MILLIS_PER_HOUR
        val recencyNorm = 1f / (1f + (ageHours / RECENCY_HALF_LIFE_HOURS))
        val frequencyNorm = min(memory.accessCount, MAX_ACCESS_COUNT_FOR_BOOST) /
            MAX_ACCESS_COUNT_FOR_BOOST.toFloat()
        val personaBonus = if (personaId != null && memory.personaId == personaId) 0.05f else 0f

        if (normalizedQuery.isBlank()) {
            return (importanceNorm * 0.60f + recencyNorm * 0.25f + frequencyNorm * 0.15f + personaBonus)
                .coerceIn(0f, 1f)
        }

        val contentLower = memory.content.lowercase()
        val tagsLower = memory.tags.joinToString(" ").lowercase()
        val combinedText = "$contentLower $tagsLower"

        val exactContentBonus = if (contentLower.contains(normalizedQuery.lowercase())) 0.40f else 0f
        val exactTagBonus = if (memory.tags.any { it.equals(normalizedQuery, ignoreCase = true) }) 0.15f else 0f

        val tokenOverlap = if (queryTokens.isEmpty()) {
            0f
        } else {
            val matched = queryTokens.count { token -> combinedText.contains(token) }
            (matched.toFloat() / queryTokens.size.toFloat()) * 0.35f
        }

        val metadataScore = importanceNorm * 0.15f + recencyNorm * 0.05f + frequencyNorm * 0.05f
        return (exactContentBonus + exactTagBonus + tokenOverlap + metadataScore + personaBonus)
            .coerceIn(0f, 1f)
    }

    private fun tokenize(text: String): List<String> = text
        .lowercase()
        .split(TOKEN_SPLIT_REGEX)
        .filter { it.length >= MIN_TOKEN_LENGTH }
        .distinct()

    companion object {
        const val DEFAULT_LIMIT = 12
        private const val CANDIDATE_MULTIPLIER = 3
        private const val MAX_TOKEN_FANOUT = 4
        private const val MIN_TOKEN_LENGTH = 2
        private const val MILLIS_PER_HOUR = 3_600_000f
        private const val RECENCY_HALF_LIFE_HOURS = 168f
        private const val MAX_ACCESS_COUNT_FOR_BOOST = 20
        private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9_]+")
    }
}
