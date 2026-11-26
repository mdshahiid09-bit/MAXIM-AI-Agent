package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity representing a configured LLM API provider and its connection state.
 */
@Entity(
    tableName = "ai_providers",
    indices = [
        Index(value = ["type"]),
        Index(value = ["isActive"]),
        Index(value = ["isConnected"]),
    ],
)
data class AiProviderEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String,
    val baseUrl: String,
    val isActive: Boolean = true,
    val isConnected: Boolean = false,
    val lastTestedAt: Long? = null,
    val errorMessage: String? = null,
    val supportsStreaming: Boolean = true,
    val supportsToolCalls: Boolean = false,
    val supportsVision: Boolean = false,
    val rateLimitRemaining: Int? = null,
    val rateLimitResetAt: Long? = null,
) {
    companion object {
        const val TYPE_OPENROUTER = "openrouter"
        const val TYPE_GROQ = "groq"
        const val TYPE_GEMINI = "gemini"
        const val TYPE_OPENAI = "openai"
        const val TYPE_ANTHROPIC = "anthropic"
        const val TYPE_MISTRAL = "mistral"
        const val TYPE_DEEPSEEK = "deepseek"
        const val TYPE_TOGETHERAI = "togetherai"
        const val TYPE_CEREBRAS = "cerebras"
        const val TYPE_CUSTOM = "custom"
    }
}
