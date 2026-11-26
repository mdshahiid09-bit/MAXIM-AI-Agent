package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.database.entity.ModelConfigEntity
import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.TaskType

fun ModelConfigEntity.toDomain(): ModelConfig = ModelConfig(
    id = id,
    providerId = providerId,
    modelId = modelId,
    displayName = displayName,
    taskType = TaskType.fromStorageKey(taskType),
    contextLength = contextLength,
    maxTokens = maxTokens,
    temperature = temperature,
    supportsStreaming = supportsStreaming,
    supportsToolCalls = supportsToolCalls,
    supportsVision = supportsVision,
    isDefault = isDefault,
    isActive = isActive,
)

fun ModelConfig.toEntity(): ModelConfigEntity = ModelConfigEntity(
    id = id,
    providerId = providerId,
    modelId = modelId,
    displayName = displayName,
    taskType = taskType.storageKey,
    contextLength = contextLength,
    maxTokens = maxTokens,
    temperature = temperature,
    supportsStreaming = supportsStreaming,
    supportsToolCalls = supportsToolCalls,
    supportsVision = supportsVision,
    isDefault = isDefault,
    isActive = isActive,
)

fun ModelInfo.toDomainModelConfig(providerId: String): ModelConfig = ModelConfig(
    id = "${providerId}_$id",
    providerId = providerId,
    modelId = id,
    displayName = name.ifBlank { id },
    taskType = inferTaskType(id),
    contextLength = contextLength ?: 8192,
    maxTokens = maxOutputTokens ?: 4096,
    supportsStreaming = supportsStreaming,
    supportsToolCalls = supportsToolCalls,
    supportsVision = supportsVision,
    isDefault = false,
    isActive = true,
)

private fun inferTaskType(modelId: String): TaskType {
    val lower = modelId.lowercase()
    return when {
        "coder" in lower || "code" in lower || "codestral" in lower -> TaskType.Coding
        "reason" in lower || "r1" in lower || "o1" in lower || "o3" in lower || "thinking" in lower -> TaskType.Reasoning
        "vision" in lower || "vl" in lower -> TaskType.Vision
        "mini" in lower || "flash" in lower || "haiku" in lower || "8b" in lower || "instant" in lower -> TaskType.Fast
        else -> TaskType.General
    }
}
