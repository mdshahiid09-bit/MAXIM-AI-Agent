package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.Emotion
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.ProviderType
import kotlinx.coroutines.flow.Flow

/**
 * Function/tool schema exposed to tool-capable LLMs during agent or chat completions.
 */
data class AiToolDefinition(
    val name: String,
    val description: String,
    val parametersSchemaJson: String,
)

/**
 * Structured tool invocation emitted by an LLM response.
 */
data class AiToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

/**
 * Provider-agnostic chat completion payload routed through [AiProviderRepository].
 */
data class AiCompletionRequest(
    val provider: AiProvider,
    val model: ModelConfig,
    val messages: List<Message>,
    val systemPrompt: String = "",
    val temperature: Float = model.temperature,
    val maxTokens: Int = model.maxTokens,
    val topP: Float = model.topP,
    val stream: Boolean = model.supportsStreaming && provider.supportsStreaming,
    val tools: List<AiToolDefinition> = emptyList(),
)

/**
 * Non-streaming chat completion output returned by an AI provider.
 */
data class AiCompletionResponse(
    val content: String,
    val reasoningContent: String? = null,
    val modelUsed: String,
    val providerId: String,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = promptTokens + completionTokens,
    val generationTimeMs: Long = 0L,
    val toolCalls: List<AiToolCall> = emptyList(),
    val detectedEmotion: Emotion? = null,
)

/**
 * Connection verification outcome for an [AiProvider].
 */
data class ProviderConnectionResult(
    val providerId: String,
    val isConnected: Boolean,
    val latencyMs: Long = 0L,
    val availableModelsCount: Int = 0,
    val errorMessage: String? = null,
    val testedAt: Long,
)

/**
 * Real-time streaming chunks emitted during LLM inference.
 */
sealed interface AiStreamChunk {
    data class Started(
        val providerId: String,
        val modelId: String,
    ) : AiStreamChunk

    data class ContentDelta(
        val text: String,
    ) : AiStreamChunk

    data class ReasoningDelta(
        val text: String,
    ) : AiStreamChunk

    data class ToolCallReceived(
        val toolCall: AiToolCall,
    ) : AiStreamChunk

    data class Completed(
        val fullContent: String,
        val reasoningContent: String? = null,
        val modelUsed: String,
        val providerId: String,
        val promptTokens: Int = 0,
        val completionTokens: Int = 0,
        val totalTokens: Int = promptTokens + completionTokens,
        val generationTimeMs: Long = 0L,
        val toolCalls: List<AiToolCall> = emptyList(),
        val detectedEmotion: Emotion? = null,
    ) : AiStreamChunk

    data class Error(
        val message: String,
        val code: Int? = null,
        val isRetryable: Boolean = false,
        val throwable: Throwable? = null,
    ) : AiStreamChunk
}

/**
 * Contract for managing LLM API providers, secure credentials, connection checks, and inference.
 */
interface AiProviderRepository {

    fun observeAll(): Flow<List<AiProvider>>

    suspend fun getAll(): List<AiProvider>

    fun observeById(id: String): Flow<AiProvider?>

    suspend fun getById(id: String): AiProvider?

    fun observeActive(): Flow<List<AiProvider>>

    fun observeConnected(): Flow<List<AiProvider>>

    fun observeByType(type: ProviderType): Flow<List<AiProvider>>

    suspend fun insert(provider: AiProvider)

    suspend fun insertAll(providers: List<AiProvider>)

    suspend fun update(provider: AiProvider)

    suspend fun delete(provider: AiProvider)

    suspend fun deleteById(id: String)

    suspend fun updateConnectionStatus(
        id: String,
        isConnected: Boolean,
        lastTestedAt: Long,
        errorMessage: String?,
    )

    suspend fun updateRateLimit(
        id: String,
        rateLimitRemaining: Int?,
        rateLimitResetAt: Long?,
    )

    suspend fun setApiKey(providerId: String, apiKey: String)

    suspend fun getApiKey(providerId: String): String?

    suspend fun clearApiKey(providerId: String)

    suspend fun hasApiKey(providerId: String): Boolean

    suspend fun testConnection(providerId: String): ProviderConnectionResult

    suspend fun fetchAvailableModels(providerId: String): List<ModelConfig>

    fun streamChatCompletion(request: AiCompletionRequest): Flow<AiStreamChunk>

    suspend fun completeChat(request: AiCompletionRequest): AiCompletionResponse

    suspend fun deleteAll()
}
