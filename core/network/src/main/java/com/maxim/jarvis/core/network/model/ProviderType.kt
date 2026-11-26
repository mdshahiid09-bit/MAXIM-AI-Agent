package com.maxim.jarvis.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Supported AI model provider types in MAXIM.
 */
@Serializable
enum class ProviderType(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
) {
    @SerialName("openrouter")
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
    ),

    @SerialName("groq")
    GROQ(
        id = "groq",
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
    ),

    @SerialName("gemini")
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
    ),

    @SerialName("openai")
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
    ),

    @SerialName("anthropic")
    ANTHROPIC(
        id = "anthropic",
        displayName = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
    ),

    @SerialName("mistral")
    MISTRAL(
        id = "mistral",
        displayName = "Mistral AI",
        defaultBaseUrl = "https://api.mistral.ai/v1",
    ),

    @SerialName("deepseek")
    DEEPSEEK(
        id = "deepseek",
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
    ),

    @SerialName("togetherai")
    TOGETHER_AI(
        id = "togetherai",
        displayName = "Together AI",
        defaultBaseUrl = "https://api.together.xyz/v1",
    ),

    @SerialName("cerebras")
    CEREBRAS(
        id = "cerebras",
        displayName = "Cerebras",
        defaultBaseUrl = "https://api.cerebras.ai/v1",
    ),

    @SerialName("custom")
    CUSTOM(
        id = "custom",
        displayName = "Custom OpenAI-Compatible",
        defaultBaseUrl = "",
    ),
    ;

    companion object {
        /**
         * Resolves a [ProviderType] from its persisted identifier string, falling back to [CUSTOM]
         * when an unknown identifier is supplied.
         */
        fun fromId(id: String): ProviderType {
            val normalized = id.trim().lowercase()
            return when (normalized) {
                "openrouter", "open_router", "open-router" -> OPENROUTER
                "groq" -> GROQ
                "gemini", "google", "google_gemini", "google-gemini" -> GEMINI
                "openai", "open_ai", "open-ai" -> OPENAI
                "anthropic", "claude" -> ANTHROPIC
                "mistral", "mistralai", "mistral_ai" -> MISTRAL
                "deepseek", "deep_seek" -> DEEPSEEK
                "togetherai", "together_ai", "together-ai", "together" -> TOGETHER_AI
                "cerebras" -> CEREBRAS
                "custom" -> CUSTOM
                else -> entries.firstOrNull { it.id == normalized } ?: CUSTOM
            }
        }
    }
}
