package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock
import java.util.UUID

/**
 * Participant role for a message within a conversation history.
 */
enum class Role(val storageKey: String) {
    User("user"),
    Assistant("assistant"),
    System("system"),
    Tool("tool");

    companion object {
        fun fromStorageKey(key: String?): Role =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: User
    }
}

/**
 * Domain model representing a single message node in a MAXIM conversation.
 */
data class Message(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val role: Role,
    val content: String,
    val timestamp: Long = Clock.System.now().toEpochMilliseconds(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val attachmentPaths: List<String> = emptyList(),
    val modelUsed: String? = null,
    val providerId: String? = null,
    val tokenCount: Int = 0,
    val generationTimeMs: Long = 0L,
    val parentMessageId: String? = null,
    val emotion: Emotion? = null,
    val toolCallName: String? = null,
    val toolCallArgs: String? = null,
)
