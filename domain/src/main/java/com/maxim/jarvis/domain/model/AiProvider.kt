package com.maxim.jarvis.domain.model

import java.util.UUID

/**
 * Supported LLM API provider backends.
 */
enum class ProviderType(
    val storageKey: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val requiresApiKey: Boolean = true,
) {
    OpenRouter(
        storageKey = "openrouter",
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
    ),
    Groq(
        storageKey = "groq",
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
    ),
    Gemini(
        storageKey = "gemini",
        displayName = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
    ),
    OpenAI(
        storageKey = "openai",
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
    ),
    Anthropic(
        storageKey = "anthropic",
        displayName = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
    ),
    Mistral(
        storageKey = "mistral",
        displayName = "Mistral AI",
        defaultBaseUrl = "https://api.mistral.ai/v1",
    ),
    DeepSeek(
        storageKey = "deepseek",
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
    ),
    TogetherAI(
        storageKey = "togetherai",
        displayName = "Together AI",
        defaultBaseUrl = "https://api.together.xyz/v1",
    ),
    Cerebras(
        storageKey = "cerebras",
        displayName = "Cerebras",
        defaultBaseUrl = "https://api.cerebras.ai/v1",
    ),
    Custom(
        storageKey = "custom",
        displayName = "Custom (OpenAI-Compatible)",
        defaultBaseUrl = "",
        requiresApiKey = false,
    );

    companion object {
        fun fromStorageKey(key: String?): ProviderType =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Custom
    }
}

/**
 * Domain model representing a configured AI API provider and its live connection state.
 * Raw API keys are stored securely outside this model and queried via [AiProviderRepository].
 */
data class AiProvider(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ProviderType,
    val baseUrl: String = type.defaultBaseUrl,
    val isActive: Boolean = true,
    val isConnected: Boolean = false,
    val hasApiKey: Boolean = false,
    val lastTestedAt: Long? = null,
    val errorMessage: String? = null,
    val supportsStreaming: Boolean = true,
    val supportsToolCalls: Boolean = false,
    val supportsVision: Boolean = false,
    val rateLimitRemaining: Int? = null,
    val rateLimitResetAt: Long? = null,
    val models: List<ModelConfig> = emptyList(),
)
