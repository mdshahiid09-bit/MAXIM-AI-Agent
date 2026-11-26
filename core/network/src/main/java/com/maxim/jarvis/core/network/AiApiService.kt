package com.maxim.jarvis.core.network

import com.maxim.jarvis.core.network.model.AiProviderConfig
import com.maxim.jarvis.core.network.model.ChatCompletionChunk
import com.maxim.jarvis.core.network.model.ChatCompletionRequest
import com.maxim.jarvis.core.network.model.ChatCompletionResponse
import com.maxim.jarvis.core.network.model.ModelInfo
import kotlinx.coroutines.flow.Flow

/**
 * Resolves the currently active [AiProviderConfig] when callers invoke [AiApiService]
 * without specifying an explicit provider configuration.
 */
fun interface AiProviderConfigResolver {
    suspend fun resolveActiveProvider(): AiProviderConfig?
}

/**
 * Primary interface for AI provider chat completions, model discovery, and connectivity verification.
 */
interface AiApiService {

    /**
     * Streams chat completion chunks using the currently active configured provider.
     */
    fun sendChatCompletion(request: ChatCompletionRequest): Flow<ChatCompletionChunk>

    /**
     * Streams chat completion chunks against an explicit [provider] configuration.
     */
    fun sendChatCompletion(
        request: ChatCompletionRequest,
        provider: AiProviderConfig,
    ): Flow<ChatCompletionChunk>

    /**
     * Executes a non-streaming chat completion request using the currently active configured provider.
     */
    suspend fun sendChatCompletionSync(request: ChatCompletionRequest): ChatCompletionResponse

    /**
     * Executes a non-streaming chat completion request against an explicit [provider] configuration.
     */
    suspend fun sendChatCompletionSync(
        request: ChatCompletionRequest,
        provider: AiProviderConfig,
    ): ChatCompletionResponse

    /**
     * Retrieves available models from [provider]'s model discovery endpoint.
     */
    suspend fun listModels(provider: AiProviderConfig): List<ModelInfo>

    /**
     * Tests connectivity and credential validity for [provider].
     */
    suspend fun testConnection(provider: AiProviderConfig): Boolean
}
