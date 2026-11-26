package com.maxim.jarvis.domain.model

import java.util.UUID

/**
 * Specialized task routing categories for model selection.
 */
enum class TaskType(
    val storageKey: String,
    val displayName: String,
) {
    General("general", "General"),
    Coding("coding", "Coding"),
    Reasoning("reasoning", "Reasoning"),
    Research("research", "Research"),
    Agent("agent", "Agent"),
    Vision("vision", "Vision"),
    Fast("fast", "Fast"),
    Backup("backup", "Backup");

    companion object {
        fun fromStorageKey(key: String?): TaskType =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: General
    }
}

/**
 * Domain model representing a configured AI model bound to an [AiProvider] and [TaskType].
 */
data class ModelConfig(
    val id: String = UUID.randomUUID().toString(),
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val taskType: TaskType = TaskType.General,
    val contextLength: Int = 8192,
    val maxTokens: Int = 4096,
    val temperature: Float = 0.7f,
    val topP: Float = 1.0f,
    val supportsStreaming: Boolean = true,
    val supportsToolCalls: Boolean = false,
    val supportsVision: Boolean = false,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
)
