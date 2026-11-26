package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity representing a conversation thread in MAXIM.
 */
@Entity(
    tableName = "conversations",
    indices = [
        Index(value = ["updatedAt"]),
        Index(value = ["isPinned"]),
        Index(value = ["isArchived"]),
        Index(value = ["personaId"]),
        Index(value = ["chatMode"]),
    ],
)
data class ConversationEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastMessagePreview: String? = null,
    val personaId: String? = null,
    val modelId: String? = null,
    val providerId: String? = null,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val chatMode: String = MODE_GENERAL,
    val messageCount: Int = 0,
    val tokenCount: Int = 0,
) {
    companion object {
        const val MODE_GENERAL = "general"
        const val MODE_CODING = "coding"
        const val MODE_RESEARCH = "research"
        const val MODE_REASONING = "reasoning"
        const val MODE_AGENT = "agent"
        const val MODE_VOICE = "voice"
    }
}
