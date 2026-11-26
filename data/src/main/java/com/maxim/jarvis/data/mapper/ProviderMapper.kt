package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.database.entity.AiProviderEntity
import com.maxim.jarvis.core.network.model.AiProviderConfig
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.ProviderType as DomainProviderType
import com.maxim.jarvis.core.network.model.ProviderType as NetworkProviderType

fun AiProviderEntity.toDomain(
    hasApiKey: Boolean = false,
    models: List<ModelConfig> = emptyList(),
): AiProvider = AiProvider(
    id = id,
    name = name,
    type = DomainProviderType.fromStorageKey(type),
    baseUrl = baseUrl,
    isActive = isActive,
    isConnected = isConnected,
    hasApiKey = hasApiKey,
    lastTestedAt = lastTestedAt,
    errorMessage = errorMessage,
    supportsStreaming = supportsStreaming,
    supportsToolCalls = supportsToolCalls,
    supportsVision = supportsVision,
    rateLimitRemaining = rateLimitRemaining,
    rateLimitResetAt = rateLimitResetAt,
    models = models,
)

fun AiProvider.toEntity(): AiProviderEntity = AiProviderEntity(
    id = id,
    name = name,
    type = type.storageKey,
    baseUrl = baseUrl,
    isActive = isActive,
    isConnected = isConnected,
    lastTestedAt = lastTestedAt,
    errorMessage = errorMessage,
    supportsStreaming = supportsStreaming,
    supportsToolCalls = supportsToolCalls,
    supportsVision = supportsVision,
    rateLimitRemaining = rateLimitRemaining,
    rateLimitResetAt = rateLimitResetAt,
)

fun DomainProviderType.toNetworkProviderType(): NetworkProviderType = when (this) {
    DomainProviderType.OpenRouter -> NetworkProviderType.OPENROUTER
    DomainProviderType.Groq -> NetworkProviderType.GROQ
    DomainProviderType.Gemini -> NetworkProviderType.GEMINI
    DomainProviderType.OpenAI -> NetworkProviderType.OPENAI
    DomainProviderType.Anthropic -> NetworkProviderType.ANTHROPIC
    DomainProviderType.Mistral -> NetworkProviderType.MISTRAL
    DomainProviderType.DeepSeek -> NetworkProviderType.DEEPSEEK
    DomainProviderType.TogetherAI -> NetworkProviderType.TOGETHER_AI
    DomainProviderType.Cerebras -> NetworkProviderType.CEREBRAS
    DomainProviderType.Custom -> NetworkProviderType.CUSTOM
}

fun NetworkProviderType.toDomainProviderType(): DomainProviderType = when (this) {
    NetworkProviderType.OPENROUTER -> DomainProviderType.OpenRouter
    NetworkProviderType.GROQ -> DomainProviderType.Groq
    NetworkProviderType.GEMINI -> DomainProviderType.Gemini
    NetworkProviderType.OPENAI -> DomainProviderType.OpenAI
    NetworkProviderType.ANTHROPIC -> DomainProviderType.Anthropic
    NetworkProviderType.MISTRAL -> DomainProviderType.Mistral
    NetworkProviderType.DEEPSEEK -> DomainProviderType.DeepSeek
    NetworkProviderType.TOGETHER_AI -> DomainProviderType.TogetherAI
    NetworkProviderType.CEREBRAS -> DomainProviderType.Cerebras
    NetworkProviderType.CUSTOM -> DomainProviderType.Custom
}

fun AiProvider.toNetworkConfig(
    apiKey: String = "",
    defaultModel: String? = null,
): AiProviderConfig = AiProviderConfig(
    id = id,
    type = type.toNetworkProviderType(),
    name = name,
    baseUrl = baseUrl.ifBlank { type.defaultBaseUrl },
    apiKey = apiKey,
    defaultModel = defaultModel
        ?: models.firstOrNull { it.isDefault }?.modelId
        ?: models.firstOrNull()?.modelId,
)
