package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock
import java.util.UUID

/**
 * Domain model representing a conversation thread and its optional message history.
 */
data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val createdAt: Long = Clock.System.now().toEpochMilliseconds(),
    val updatedAt: Long = createdAt,
    val lastMessagePreview: String? = null,
    val personaId: String? = null,
    val modelId: String? = null,
    val providerId: String? = null,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val chatMode: ChatMode = ChatMode.General,
    val messageCount: Int = 0,
    val tokenCount: Int = 0,
    val messages: List<Message> = emptyList(),
)
