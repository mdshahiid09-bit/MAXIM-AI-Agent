package com.maxim.jarvis.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Full non-streaming chat completion response normalized across AI providers.
 */
@Serializable
data class ChatCompletionResponse(
    val id: String = "",
    @SerialName("object") val objectType: String? = null,
    val created: Long? = null,
    val model: String = "",
    val choices: List<ChatChoice> = emptyList(),
    val usage: TokenUsage? = null,
    @SerialName("system_fingerprint") val systemFingerprint: String? = null,
    val error: ApiErrorDetail? = null,
) {
    val content: String?
        get() = choices.firstOrNull()?.message?.content

    val reasoningContent: String?
        get() = choices.firstOrNull()?.let { it.reasoningContent ?: it.reasoning }

    val toolCalls: List<ToolCall>
        get() = choices.firstOrNull()?.message?.toolCalls.orEmpty()

    val finishReason: String?
        get() = choices.firstOrNull()?.finishReason
}

/**
 * Single completion candidate inside [ChatCompletionResponse].
 */
@Serializable
data class ChatChoice(
    val index: Int = 0,
    val message: ChatMessage? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    val reasoning: String? = null,
)

/**
 * Token accounting metadata returned by AI providers.
 */
@Serializable
data class TokenUsage(
    @SerialName("prompt_tokens") val promptTokens: Int = 0,
    @SerialName("completion_tokens") val completionTokens: Int = 0,
    @SerialName("total_tokens") val totalTokens: Int = promptTokens + completionTokens,
    @SerialName("prompt_tokens_details") val promptTokensDetails: PromptTokensDetails? = null,
    @SerialName("completion_tokens_details") val completionTokensDetails: CompletionTokensDetails? = null,
)

@Serializable
data class PromptTokensDetails(
    @SerialName("cached_tokens") val cachedTokens: Int = 0,
)

@Serializable
data class CompletionTokensDetails(
    @SerialName("reasoning_tokens") val reasoningTokens: Int = 0,
)
