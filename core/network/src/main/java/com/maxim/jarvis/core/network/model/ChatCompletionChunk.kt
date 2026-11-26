package com.maxim.jarvis.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Server-Sent Events streaming chunk normalized across AI providers.
 */
@Serializable
data class ChatCompletionChunk(
    val id: String = "",
    @SerialName("object") val objectType: String? = null,
    val created: Long? = null,
    val model: String = "",
    val choices: List<ChunkChoice> = emptyList(),
    val usage: TokenUsage? = null,
    @SerialName("system_fingerprint") val systemFingerprint: String? = null,
    val error: ApiErrorDetail? = null,
) {
    val contentDelta: String?
        get() = choices.firstOrNull()?.delta?.content

    val reasoningDelta: String?
        get() = choices.firstOrNull()?.delta?.let { it.reasoningContent ?: it.reasoning }

    val toolCallDeltas: List<ToolCall>
        get() = choices.firstOrNull()?.delta?.toolCalls.orEmpty()

    val finishReason: String?
        get() = choices.firstOrNull()?.finishReason

    val isFinished: Boolean
        get() = finishReason != null
}

/**
 * Incremental choice delta inside [ChatCompletionChunk].
 */
@Serializable
data class ChunkChoice(
    val index: Int = 0,
    val delta: ChunkDelta = ChunkDelta(),
    @SerialName("finish_reason") val finishReason: String? = null,
)

/**
 * Incremental message payload emitted within an SSE chunk.
 */
@Serializable
data class ChunkDelta(
    val role: String? = null,
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    val reasoning: String? = null,
    @SerialName("tool_calls") val toolCalls: List<ToolCall>? = null,
)
