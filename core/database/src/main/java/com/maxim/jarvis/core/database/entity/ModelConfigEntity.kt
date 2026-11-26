package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity representing a model configuration mapped to a provider and specialized task type.
 */
@Entity(
    tableName = "model_configs",
    indices = [
        Index(value = ["providerId"]),
        Index(value = ["modelId"]),
        Index(value = ["taskType"]),
        Index(value = ["isDefault"]),
        Index(value = ["isActive"]),
    ],
)
data class ModelConfigEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val taskType: String = TASK_GENERAL,
    val contextLength: Int = 8192,
    val maxTokens: Int = 4096,
    val temperature: Float = 0.7f,
    val supportsStreaming: Boolean = true,
    val supportsToolCalls: Boolean = false,
    val supportsVision: Boolean = false,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
) {
    companion object {
        const val TASK_GENERAL = "general"
        const val TASK_CODING = "coding"
        const val TASK_REASONING = "reasoning"
        const val TASK_RESEARCH = "research"
        const val TASK_AGENT = "agent"
        const val TASK_VISION = "vision"
        const val TASK_FAST = "fast"
        const val TASK_BACKUP = "backup"
    }
}
