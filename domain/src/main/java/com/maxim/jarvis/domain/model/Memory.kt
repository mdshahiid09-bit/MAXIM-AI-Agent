package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock
import java.util.UUID

/**
 * Semantic category for long-term persistent memories.
 */
enum class MemoryCategory(
    val storageKey: String,
    val displayName: String,
) {
    Preference("preference", "Preference"),
    Fact("fact", "Fact"),
    Instruction("instruction", "Instruction"),
    Personal("personal", "Personal"),
    Context("context", "Context");

    companion object {
        fun fromStorageKey(key: String?): MemoryCategory =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Fact
    }
}

/**
 * Origin of a stored memory item.
 */
enum class MemorySource(val storageKey: String) {
    Conversation("conversation"),
    User("user"),
    System("system");

    companion object {
        fun fromStorageKey(key: String?): MemorySource =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Conversation
    }
}

/**
 * Domain model representing a persistent long-term memory entry used for personalized context recall.
 */
data class Memory(
    val id: String = UUID.randomUUID().toString(),
    val personaId: String? = null,
    val category: MemoryCategory = MemoryCategory.Fact,
    val content: String,
    val source: MemorySource = MemorySource.Conversation,
    val importance: Int = 5,
    val createdAt: Long = Clock.System.now().toEpochMilliseconds(),
    val lastAccessedAt: Long = createdAt,
    val accessCount: Int = 0,
    val isActive: Boolean = true,
    val tags: List<String> = emptyList(),
    val relevanceScore: Float = 0f,
)
