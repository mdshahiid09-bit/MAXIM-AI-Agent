package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity representing a persistent long-term memory entry for personalized recall.
 */
@Entity(
    tableName = "memories",
    indices = [
        Index(value = ["personaId"]),
        Index(value = ["category"]),
        Index(value = ["importance"]),
        Index(value = ["isActive"]),
        Index(value = ["lastAccessedAt"]),
    ],
)
data class MemoryEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val personaId: String? = null,
    val category: String = CATEGORY_FACT,
    val content: String,
    val source: String = SOURCE_CONVERSATION,
    val importance: Int = 5,
    val createdAt: Long = System.currentTimeMillis(),
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val accessCount: Int = 0,
    val isActive: Boolean = true,
    val tags: String = "[]",
) {
    companion object {
        const val CATEGORY_PREFERENCE = "preference"
        const val CATEGORY_FACT = "fact"
        const val CATEGORY_INSTRUCTION = "instruction"
        const val CATEGORY_PERSONAL = "personal"
        const val CATEGORY_CONTEXT = "context"

        const val SOURCE_CONVERSATION = "conversation"
        const val SOURCE_USER = "user"
        const val SOURCE_SYSTEM = "system"
    }
}
