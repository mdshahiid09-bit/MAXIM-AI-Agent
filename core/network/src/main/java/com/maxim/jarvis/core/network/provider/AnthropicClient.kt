package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.network.model.AiApiException
import com.maxim.jarvis.core.network.model.AiRequestConfig
import com.maxim.jarvis.core.network.model.ApiErrorDetail
import com.maxim.jarvis.core.network.model.ChatChoice
import com.maxim.jarvis.core.network.model.ChatCompletionChunk
import com.maxim.jarvis.core.network.model.ChatCompletionResponse
import com.maxim.jarvis.core.network.model.ChatMessage
import com.maxim.jarvis.core.network.model.ChunkChoice
import com.maxim.jarvis.core.network.model.ChunkDelta
import com.maxim.jarvis.core.network.model.FunctionCall
import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.core.network.model.ModelListResponse
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderAuthTag
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.model.TokenUsage
import com.maxim.jarvis.core.network.model.ToolCall
import com.maxim.jarvis.core.network.model.ToolDefinition
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber

/**
 * Anthropic Messages API provider client (`https://api.anthropic.com/v1`).
 *
 * Handles `x-api-key` and `anthropic-version` headers, system prompt extraction, tool_use /
 * tool_result block conversion, Anthropic SSE events, and `/v1/models` discovery.
 */
class AnthropicClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
    override val baseUrl: String = ProviderType.ANTHROPIC.defaultBaseUrl,
    private val anthropicVersion: String = DEFAULT_ANTHROPIC_VERSION,
) : AiProviderClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    override val providerType: ProviderType = ProviderType.ANTHROPIC

    override fun buildRequest(
        messages: List<ChatMessage>,
        model: String,
        config: AiRequestConfig,
    ): Request {
        val effectiveBaseUrl = resolveBaseUrl(config.baseUrl)
        val payload = toAnthropicRequest(messages, model, config)
        val requestBodyJson = json.encodeToString(AnthropicMessagesRequest.serializer(), payload)

        val builder = Request.Builder()
            .url("$effectiveBaseUrl/messages")
            .post(requestBodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Accept", if (config.stream) "text/event-stream" else "application/json")
            .tag(ProviderAuthTag::class.java, ProviderAuthTag(providerType, config.apiKey))

        applyProviderHeaders(builder, config.apiKey, config.customHeaders)
        return builder.build()
    }

    override fun parseStreamChunk(line: String): ChatCompletionChunk? {
        val payload = extractSseDataOrNull(line) ?: return null

        val event = runCatching {
            json.decodeFromString(AnthropicStreamEvent.serializer(), payload)
        }.onFailure { throwable ->
            Timber.tag(TAG).w(throwable, "Failed to parse Anthropic SSE event")
        }.getOrNull() ?: return null

        return when (event.type) {
            "error" -> ChatCompletionChunk(
                error = event.error ?: ApiErrorDetail(message = "Anthropic streaming error"),
            )

            "message_start" -> {
                val msg = event.message
                ChatCompletionChunk(
                    id = msg?.id.orEmpty(),
                    objectType = "chat.completion.chunk",
                    model = msg?.model.orEmpty(),
                    choices = listOf(
                        ChunkChoice(
                            index = 0,
                            delta = ChunkDelta(role = ChatMessage.ROLE_ASSISTANT),
                        ),
                    ),
                    usage = msg?.usage?.toTokenUsage(),
                )
            }

            "content_block_start" -> {
                val block = event.contentBlock
                if (block?.type == "tool_use") {
                    val idx = event.index ?: 0
                    ChatCompletionChunk(
                        objectType = "chat.completion.chunk",
                        choices = listOf(
                            ChunkChoice(
                                index = 0,
                                delta = ChunkDelta(
                                    toolCalls = listOf(
                                        ToolCall(
                                            id = block.id,
                                            type = ToolDefinition.TYPE_FUNCTION,
                                            function = FunctionCall(
                                                name = block.name,
                                                arguments = "",
                                            ),
                                            index = idx,
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )
                } else {
                    null
                }
            }

            "content_block_delta" -> {
                val delta = event.delta ?: return null
                val chunkDelta = when (delta.type) {
                    "text_delta" -> ChunkDelta(content = delta.text)
                    "thinking_delta" -> ChunkDelta(reasoningContent = delta.thinking)
                    "input_json_delta" -> ChunkDelta(
                        toolCalls = listOf(
                            ToolCall(
                                id = null,
                                type = ToolDefinition.TYPE_FUNCTION,
                                function = FunctionCall(
                                    name = null,
                                    arguments = delta.partialJson.orEmpty(),
                                ),
                                index = event.index ?: 0,
                            ),
                        ),
                    )

                    else -> return null
                }
                ChatCompletionChunk(
                    objectType = "chat.completion.chunk",
                    choices = listOf(ChunkChoice(index = 0, delta = chunkDelta)),
                )
            }

            "message_delta" -> {
                val stopReason = mapStopReason(event.delta?.stopReason)
                val usage = event.usage?.toTokenUsage()
                if (stopReason == null && usage == null) {
                    null
                } else {
                    ChatCompletionChunk(
                        objectType = "chat.completion.chunk",
                        choices = listOf(
                            ChunkChoice(
                                index = 0,
                                delta = ChunkDelta(),
                                finishReason = stopReason,
                            ),
                        ),
                        usage = usage,
                    )
                }
            }

            else -> null // ping, content_block_stop, message_stop
        }
    }

    override fun parseCompletionResponse(body: String): ChatCompletionResponse {
        val parsed = json.decodeFromString(AnthropicMessagesResponse.serializer(), body)
        if (parsed.type == "error" || parsed.error != null) {
            throw AiApiException(
                statusCode = 500,
                message = parsed.error?.message ?: "Anthropic API error",
                providerType = providerType,
                errorCode = parsed.error?.type ?: parsed.error?.code,
                rawBody = body,
            )
        }

        val textBuilder = StringBuilder()
        val reasoningBuilder = StringBuilder()
        val toolCalls = mutableListOf<ToolCall>()

        parsed.content.forEach { block ->
            when (block.type) {
                "text" -> block.text?.let { textBuilder.append(it) }
                "thinking" -> block.thinking?.let { reasoningBuilder.append(it) }
                "tool_use" -> {
                    val idx = toolCalls.size
                    toolCalls += ToolCall(
                        id = block.id,
                        type = ToolDefinition.TYPE_FUNCTION,
                        function = FunctionCall(
                            name = block.name,
                            arguments = block.input?.toString() ?: "{}",
                        ),
                        index = idx,
                    )
                }
            }
        }

        val message = ChatMessage(
            role = ChatMessage.ROLE_ASSISTANT,
            content = textBuilder.toString().takeIf { it.isNotEmpty() },
            toolCalls = toolCalls.takeIf { it.isNotEmpty() },
        )

        return ChatCompletionResponse(
            id = parsed.id,
            objectType = "chat.completion",
            model = parsed.model,
            choices = listOf(
                ChatChoice(
                    index = 0,
                    message = message,
                    finishReason = mapStopReason(parsed.stopReason),
                    reasoningContent = reasoningBuilder.toString().takeIf { it.isNotEmpty() },
                ),
            ),
            usage = parsed.usage?.toTokenUsage(),
        )
    }

    override fun parseModelsResponse(body: String): List<ModelInfo> {
        val response = json.decodeFromString(ModelListResponse.serializer(), body)
        return response.data.map { dto ->
            dto.toModelInfo(providerType).copy(
                supportsToolCalls = true,
                supportsVision = dto.id.contains("claude-3", ignoreCase = true) ||
                    dto.id.contains("claude-sonnet-4", ignoreCase = true) ||
                    dto.id.contains("claude-opus-4", ignoreCase = true) ||
                    dto.id.contains("claude-haiku-4", ignoreCase = true),
            )
        }
    }

    override fun applyProviderHeaders(
        builder: Request.Builder,
        apiKey: String,
        customHeaders: Map<String, String>,
    ) {
        if (apiKey.isNotBlank()) {
            builder.header(HEADER_X_API_KEY, apiKey)
        }
        if (customHeaders.keys.none { it.equals(HEADER_ANTHROPIC_VERSION, ignoreCase = true) }) {
            builder.header(HEADER_ANTHROPIC_VERSION, anthropicVersion)
        }
        customHeaders.forEach { (key, value) ->
            if (key.isNotBlank()) {
                builder.header(key, value)
            }
        }
    }

    internal fun toAnthropicRequest(
        messages: List<ChatMessage>,
        model: String,
        config: AiRequestConfig,
    ): AnthropicMessagesRequest {
        val systemPrompt = messages
            .filter { it.role == ChatMessage.ROLE_SYSTEM }
            .mapNotNull { it.content?.takeIf { text -> text.isNotBlank() } }
            .joinToString("\n\n")
            .takeIf { it.isNotBlank() }

        val mappedMessages = convertMessages(
            messages.filter { it.role != ChatMessage.ROLE_SYSTEM },
        )

        val anthropicTools = config.tools
            ?.takeIf { it.isNotEmpty() }
            ?.map { tool ->
                AnthropicTool(
                    name = tool.function.name,
                    description = tool.function.description,
                    inputSchema = tool.function.parameters ?: buildJsonObject {
                        put("type", "object")
                        putJsonObject("properties") {}
                    },
                )
            }

        return AnthropicMessagesRequest(
            model = model,
            maxTokens = config.maxTokens ?: Constants.DEFAULT_MAX_TOKENS,
            system = systemPrompt,
            messages = mappedMessages,
            temperature = config.temperature,
            topP = config.topP,
            stopSequences = config.stop?.takeIf { it.isNotEmpty() },
            stream = config.stream,
            tools = anthropicTools,
        )
    }

    private fun convertMessages(nonSystemMessages: List<ChatMessage>): List<AnthropicMessage> {
        val result = mutableListOf<AnthropicMessage>()
        var index = 0

        while (index < nonSystemMessages.size) {
            val current = nonSystemMessages[index]
            when (current.role) {
                ChatMessage.ROLE_TOOL -> {
                    // Merge consecutive tool result messages into a single Anthropic "user" message.
                    val toolBlocks = buildJsonArray {
                        while (index < nonSystemMessages.size &&
                            nonSystemMessages[index].role == ChatMessage.ROLE_TOOL
                        ) {
                            val toolMsg = nonSystemMessages[index]
                            add(
                                buildJsonObject {
                                    put("type", "tool_result")
                                    put("tool_use_id", toolMsg.toolCallId.orEmpty())
                                    put("content", toolMsg.content.orEmpty())
                                },
                            )
                            index++
                        }
                    }
                    result += AnthropicMessage(role = "user", content = toolBlocks)
                }

                ChatMessage.ROLE_ASSISTANT -> {
                    val toolCalls = current.toolCalls.orEmpty()
                    val contentElement: JsonElement = if (toolCalls.isEmpty()) {
                        JsonPrimitive(current.content.orEmpty())
                    } else {
                        buildJsonArray {
                            if (!current.content.isNullOrBlank()) {
                                add(
                                    buildJsonObject {
                                        put("type", "text")
                                        put("text", current.content)
                                    },
                                )
                            }
                            toolCalls.forEach { call ->
                                add(
                                    buildJsonObject {
                                        put("type", "tool_use")
                                        put("id", call.id.orEmpty())
                                        put("name", call.function.name.orEmpty())
                                        put(
                                            "input",
                                            call.function.parseArgumentsOrNull(json) ?: buildJsonObject {},
                                        )
                                    },
                                )
                            }
                        }
                    }
                    result += AnthropicMessage(role = "assistant", content = contentElement)
                    index++
                }

                else -> {
                    result += AnthropicMessage(
                        role = "user",
                        content = JsonPrimitive(current.content.orEmpty()),
                    )
                    index++
                }
            }
        }
        return result
    }

    private fun mapStopReason(stopReason: String?): String? = when (stopReason) {
        null -> null
        "end_turn", "stop_sequence" -> "stop"
        "max_tokens" -> "length"
        "tool_use" -> "tool_calls"
        else -> stopReason
    }

    @Serializable
    internal data class AnthropicMessagesRequest(
        val model: String,
        @SerialName("max_tokens") val maxTokens: Int,
        val system: String? = null,
        val messages: List<AnthropicMessage>,
        val temperature: Double? = null,
        @SerialName("top_p") val topP: Double? = null,
        @SerialName("stop_sequences") val stopSequences: List<String>? = null,
        val stream: Boolean = true,
        val tools: List<AnthropicTool>? = null,
    )

    @Serializable
    internal data class AnthropicMessage(
        val role: String,
        val content: JsonElement,
    )

    @Serializable
    internal data class AnthropicTool(
        val name: String,
        val description: String? = null,
        @SerialName("input_schema") val inputSchema: JsonObject,
    )

    @Serializable
    internal data class AnthropicMessagesResponse(
        val id: String = "",
        val type: String = "message",
        val role: String = "assistant",
        val model: String = "",
        val content: List<AnthropicContentBlock> = emptyList(),
        @SerialName("stop_reason") val stopReason: String? = null,
        val usage: AnthropicUsage? = null,
        val error: ApiErrorDetail? = null,
    )

    @Serializable
    internal data class AnthropicContentBlock(
        val type: String,
        val text: String? = null,
        val thinking: String? = null,
        val id: String? = null,
        val name: String? = null,
        val input: JsonObject? = null,
    )

    @Serializable
    internal data class AnthropicUsage(
        @SerialName("input_tokens") val inputTokens: Int = 0,
        @SerialName("output_tokens") val outputTokens: Int = 0,
    ) {
        fun toTokenUsage(): TokenUsage = TokenUsage(
            promptTokens = inputTokens,
            completionTokens = outputTokens,
            totalTokens = inputTokens + outputTokens,
        )
    }

    @Serializable
    internal data class AnthropicStreamEvent(
        val type: String,
        val index: Int? = null,
        val message: AnthropicMessagesResponse? = null,
        @SerialName("content_block") val contentBlock: AnthropicContentBlock? = null,
        val delta: AnthropicStreamDelta? = null,
        val usage: AnthropicUsage? = null,
        val error: ApiErrorDetail? = null,
    )

    @Serializable
    internal data class AnthropicStreamDelta(
        val type: String? = null,
        val text: String? = null,
        val thinking: String? = null,
        @SerialName("partial_json") val partialJson: String? = null,
        @SerialName("stop_reason") val stopReason: String? = null,
    )

    companion object {
        private const val TAG = "AnthropicClient"
        const val HEADER_X_API_KEY = "x-api-key"
        const val HEADER_ANTHROPIC_VERSION = "anthropic-version"
        const val DEFAULT_ANTHROPIC_VERSION = "2023-06-01"
    }
}
