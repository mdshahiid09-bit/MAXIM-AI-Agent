package com.maxim.jarvis.data.datasource.remote

import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.database.converter.Converters
import com.maxim.jarvis.core.network.AiApiService
import com.maxim.jarvis.core.network.model.AiApiException
import com.maxim.jarvis.core.network.model.ChatCompletionRequest
import com.maxim.jarvis.core.network.model.ChatMessage
import com.maxim.jarvis.core.network.model.FunctionCall
import com.maxim.jarvis.core.network.model.FunctionDefinition
import com.maxim.jarvis.core.network.model.GeminiLiveConstants
import com.maxim.jarvis.core.network.model.ToolCall
import com.maxim.jarvis.core.network.model.ToolDefinition
import com.maxim.jarvis.core.security.SecureStorage
import com.maxim.jarvis.data.mapper.toDomainModelConfig
import com.maxim.jarvis.data.mapper.toNetworkConfig
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.ProviderType
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiCompletionRequest
import com.maxim.jarvis.domain.repository.AiCompletionResponse
import com.maxim.jarvis.domain.repository.AiStreamChunk
import com.maxim.jarvis.domain.repository.AiToolCall
import com.maxim.jarvis.domain.repository.AiToolDefinition
import com.maxim.jarvis.domain.repository.ProviderConnectionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiRemoteDataSource @Inject constructor(
    private val aiApiService: AiApiService,
    private val secureStorage: SecureStorage,
) {

    fun streamChatCompletion(request: AiCompletionRequest): Flow<AiStreamChunk> = flow {
        val startedAtMs = DateTimeUtil.nowEpochMillis()
        val apiKey = resolveApiKey(request.provider)
        val providerConfig = request.provider.toNetworkConfig(
            apiKey = apiKey,
            defaultModel = request.model.modelId,
        )
        val networkRequest = request.toNetworkRequest(streamOverride = true)

        emit(
            AiStreamChunk.Started(
                providerId = request.provider.id,
                modelId = request.model.modelId,
            ),
        )

        val contentBuilder = StringBuilder()
        val reasoningBuilder = StringBuilder()
        val toolCallBuilders = linkedMapOf<Int, MutableToolCallBuilder>()
        var modelUsed = request.model.modelId
        var promptTokens = 0
        var completionTokens = 0
        var totalTokens = 0
        var emittedTerminalError = false

        aiApiService.sendChatCompletion(networkRequest, providerConfig).collect { chunk ->
            if (chunk.model.isNotBlank()) {
                modelUsed = chunk.model
            }

            chunk.error?.let { apiError ->
                emittedTerminalError = true
                emit(
                    AiStreamChunk.Error(
                        message = apiError.message ?: "Provider returned an error",
                        code = apiError.code?.toIntOrNull(),
                        isRetryable = false,
                    ),
                )
                return@collect
            }

            chunk.reasoningDelta?.takeIf { it.isNotEmpty() }?.let { delta ->
                reasoningBuilder.append(delta)
                emit(AiStreamChunk.ReasoningDelta(delta))
            }

            chunk.contentDelta?.takeIf { it.isNotEmpty() }?.let { delta ->
                contentBuilder.append(delta)
                emit(AiStreamChunk.ContentDelta(delta))
            }

            chunk.toolCallDeltas.forEachIndexed { listIndex, toolCall ->
                val key = toolCall.index ?: listIndex
                val builder = toolCallBuilders.getOrPut(key) { MutableToolCallBuilder() }
                toolCall.id?.takeIf { it.isNotBlank() }?.let { builder.id = it }
                toolCall.function.name?.takeIf { it.isNotBlank() }?.let { builder.name = it }
                if (toolCall.function.arguments.isNotEmpty()) {
                    builder.arguments.append(toolCall.function.arguments)
                }
            }

            chunk.usage?.let { usage ->
                promptTokens = usage.promptTokens
                completionTokens = usage.completionTokens
                totalTokens = usage.totalTokens
            }
        }

        if (!emittedTerminalError) {
            val assembledToolCalls = toolCallBuilders.values
                .mapNotNull { it.buildOrNull() }
            assembledToolCalls.forEach { toolCall ->
                emit(AiStreamChunk.ToolCallReceived(toolCall))
            }

            val elapsedMs = (DateTimeUtil.nowEpochMillis() - startedAtMs).coerceAtLeast(0L)
            emit(
                AiStreamChunk.Completed(
                    fullContent = contentBuilder.toString(),
                    reasoningContent = reasoningBuilder.toString().takeIf { it.isNotBlank() },
                    modelUsed = modelUsed,
                    providerId = request.provider.id,
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    totalTokens = if (totalTokens > 0) totalTokens else promptTokens + completionTokens,
                    generationTimeMs = elapsedMs,
                    toolCalls = assembledToolCalls,
                ),
            )
        }
    }.catch { throwable ->
        if (throwable is CancellationException) throw throwable
        emit(mapToStreamError(throwable))
    }

    suspend fun completeChat(request: AiCompletionRequest): AiCompletionResponse {
        val startedAtMs = DateTimeUtil.nowEpochMillis()
        val apiKey = resolveApiKey(request.provider)
        val providerConfig = request.provider.toNetworkConfig(
            apiKey = apiKey,
            defaultModel = request.model.modelId,
        )
        val networkRequest = request.toNetworkRequest(streamOverride = false)
        val response = aiApiService.sendChatCompletionSync(networkRequest, providerConfig)
        val elapsedMs = (DateTimeUtil.nowEpochMillis() - startedAtMs).coerceAtLeast(0L)

        response.error?.let { apiError ->
            throw AiApiException(
                statusCode = apiError.code?.toIntOrNull() ?: 500,
                message = apiError.message ?: "Provider returned an error",
                errorCode = apiError.code,
            )
        }

        val promptTokens = response.usage?.promptTokens ?: 0
        val completionTokens = response.usage?.completionTokens ?: 0
        val totalTokens = response.usage?.totalTokens ?: (promptTokens + completionTokens)

        return AiCompletionResponse(
            content = response.content.orEmpty(),
            reasoningContent = response.reasoningContent,
            modelUsed = response.model.ifBlank { request.model.modelId },
            providerId = request.provider.id,
            promptTokens = promptTokens,
            completionTokens = completionTokens,
            totalTokens = totalTokens,
            generationTimeMs = elapsedMs,
            toolCalls = response.toolCalls.mapNotNull { it.toDomainOrNull() },
        )
    }

    suspend fun testConnection(provider: AiProvider): ProviderConnectionResult {
        val startedAtMs = DateTimeUtil.nowEpochMillis()
        return try {
            val apiKey = resolveApiKey(provider)
            val config = provider.toNetworkConfig(apiKey = apiKey)
            val connected = aiApiService.testConnection(config)
            val modelsCount = if (connected) {
                runCatching { aiApiService.listModels(config).size }.getOrDefault(0)
            } else {
                0
            }
            val now = DateTimeUtil.nowEpochMillis()
            ProviderConnectionResult(
                providerId = provider.id,
                isConnected = connected,
                latencyMs = (now - startedAtMs).coerceAtLeast(0L),
                availableModelsCount = modelsCount,
                errorMessage = if (connected) null else "Connection check returned false",
                testedAt = now,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            val now = DateTimeUtil.nowEpochMillis()
            ProviderConnectionResult(
                providerId = provider.id,
                isConnected = false,
                latencyMs = (now - startedAtMs).coerceAtLeast(0L),
                availableModelsCount = 0,
                errorMessage = throwable.message ?: "Connection failed",
                testedAt = now,
            )
        }
    }

    suspend fun fetchAvailableModels(provider: AiProvider): List<ModelConfig> {
        val apiKey = resolveApiKey(provider)
        val config = provider.toNetworkConfig(apiKey = apiKey)
        val discovered = aiApiService.listModels(config).map { it.toDomainModelConfig(provider.id) }
        if (provider.type != ProviderType.Gemini) {
            return discovered
        }
        val builtInLiveModels = listOf(
            ModelConfig(
                id = "${provider.id}_${GeminiLiveConstants.MODEL_GEMINI_3_8_LIVE}",
                providerId = provider.id,
                modelId = GeminiLiveConstants.MODEL_GEMINI_3_8_LIVE,
                displayName = "Gemini 3.8 Live (Audio & Bidi)",
                taskType = TaskType.Fast,
                contextLength = 1_048_576,
                maxOutputTokens = 8_192,
                supportsStreaming = true,
                supportsToolCalls = true,
                supportsVision = true,
            ),
            ModelConfig(
                id = "${provider.id}_${GeminiLiveConstants.MODEL_GEMINI_3_8_LIVE_THINKING}",
                providerId = provider.id,
                modelId = GeminiLiveConstants.MODEL_GEMINI_3_8_LIVE_THINKING,
                displayName = "Gemini 3.8 Live Extended Thinking",
                taskType = TaskType.Reasoning,
                contextLength = 1_048_576,
                maxOutputTokens = 16_384,
                supportsStreaming = true,
                supportsToolCalls = true,
                supportsVision = true,
            ),
        )
        val existingIds = discovered.map { it.modelId }.toSet()
        return discovered + builtInLiveModels.filterNot { it.modelId in existingIds }
    }

    private fun resolveApiKey(provider: AiProvider): String =
        secureStorage.getApiKey(provider.id)
            ?: secureStorage.getApiKey(provider.type.storageKey)
            ?: ""

    private fun AiCompletionRequest.toNetworkRequest(streamOverride: Boolean): ChatCompletionRequest {
        val mappedMessages = buildList {
            if (systemPrompt.isNotBlank()) {
                val hasMatchingSystem = messages.firstOrNull()?.role == Role.System &&
                    messages.firstOrNull()?.content == systemPrompt
                if (!hasMatchingSystem) {
                    add(ChatMessage.system(systemPrompt))
                }
            }
            messages.forEach { message ->
                add(message.toNetworkMessage())
            }
        }

        val mappedTools = tools
            .takeIf { it.isNotEmpty() }
            ?.map { it.toNetworkToolDefinition() }

        return ChatCompletionRequest(
            model = model.modelId,
            messages = mappedMessages,
            temperature = temperature.toDouble(),
            maxTokens = maxTokens,
            stream = streamOverride,
            tools = mappedTools,
            topP = topP.toDouble(),
        )
    }

    private fun Message.toNetworkMessage(): ChatMessage = when (role) {
        Role.System -> ChatMessage.system(content)
        Role.User -> ChatMessage.user(content)
        Role.Assistant -> {
            val calls = if (!toolCallName.isNullOrBlank()) {
                listOf(
                    ToolCall(
                        id = parentMessageId ?: id,
                        function = FunctionCall(
                            name = toolCallName,
                            arguments = toolCallArgs.orEmpty(),
                        ),
                    ),
                )
            } else {
                null
            }
            ChatMessage.assistant(
                content = content.takeIf { it.isNotEmpty() || calls == null },
                toolCalls = calls,
            )
        }
        Role.Tool -> ChatMessage.tool(
            toolCallId = parentMessageId ?: id,
            content = content,
            name = toolCallName,
        )
    }

    private fun AiToolDefinition.toNetworkToolDefinition(): ToolDefinition = ToolDefinition(
        type = ToolDefinition.TYPE_FUNCTION,
        function = FunctionDefinition(
            name = name,
            description = description,
            parameters = Converters.parseJsonObject(parametersSchemaJson),
        ),
    )

    private fun ToolCall.toDomainOrNull(): AiToolCall? {
        val functionName = function.name?.takeIf { it.isNotBlank() } ?: return null
        return AiToolCall(
            id = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
            name = functionName,
            argumentsJson = function.arguments,
        )
    }

    private fun mapToStreamError(throwable: Throwable): AiStreamChunk.Error = when (throwable) {
        is AiApiException -> AiStreamChunk.Error(
            message = throwable.message,
            code = throwable.statusCode,
            isRetryable = throwable.isRateLimited || throwable.isServerError,
            throwable = throwable,
        )
        is IOException -> AiStreamChunk.Error(
            message = throwable.message ?: "Network I/O error",
            code = null,
            isRetryable = true,
            throwable = throwable,
        )
        else -> AiStreamChunk.Error(
            message = throwable.message ?: "Unexpected AI streaming error",
            code = null,
            isRetryable = false,
            throwable = throwable,
        )
    }

    private class MutableToolCallBuilder {
        var id: String? = null
        var name: String? = null
        val arguments = StringBuilder()

        fun buildOrNull(): AiToolCall? {
            val resolvedName = name?.takeIf { it.isNotBlank() } ?: return null
            return AiToolCall(
                id = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                name = resolvedName,
                argumentsJson = arguments.toString(),
            )
        }
    }
}
