package com.maxim.jarvis.core.network.provider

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
import com.maxim.jarvis.core.network.model.GeminiModelListResponse
import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderAuthTag
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.model.TokenUsage
import com.maxim.jarvis.core.network.model.ToolCall
import com.maxim.jarvis.core.network.model.ToolDefinition
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber

/**
 * Google Gemini REST `v1beta` provider client (`https://generativelanguage.googleapis.com/v1beta`).
 *
 * Adapts MAXIM's unified OpenAI-style chat messages, tool definitions, and SSE chunks to and from
 * Gemini's native `generateContent` / `streamGenerateContent?alt=sse` and `/models` APIs.
 */
class GeminiClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
    override val baseUrl: String = ProviderType.GEMINI.defaultBaseUrl,
) : AiProviderClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    override val providerType: ProviderType = ProviderType.GEMINI

    override fun buildRequest(
        messages: List<ChatMessage>,
        model: String,
        config: AiRequestConfig,
    ): Request {
        val normalizedModel = model.trim().removePrefix("models/")
        require(normalizedModel.isNotEmpty()) { "Gemini model ID must not be blank" }

        val effectiveBaseUrl = resolveBaseUrl(config.baseUrl)
        val endpoint = if (config.stream) {
            "$effectiveBaseUrl/models/$normalizedModel:streamGenerateContent?alt=sse"
        } else {
            "$effectiveBaseUrl/models/$normalizedModel:generateContent"
        }

        val payload = toGeminiRequest(messages, config)
        val requestBodyJson = json.encodeToString(GeminiGenerateContentRequest.serializer(), payload)

        val builder = Request.Builder()
            .url(endpoint)
            .post(requestBodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Accept", if (config.stream) "text/event-stream" else "application/json")
            .tag(ProviderAuthTag::class.java, ProviderAuthTag(providerType, config.apiKey))

        applyProviderHeaders(builder, config.apiKey, config.customHeaders)
        return builder.build()
    }

    override fun parseStreamChunk(line: String): ChatCompletionChunk? {
        val payload = extractSseDataOrNull(line) ?: return null

        val parsed = runCatching {
            json.decodeFromString(GeminiGenerateContentResponse.serializer(), payload)
        }.onFailure { throwable ->
            Timber.tag(TAG).w(throwable, "Failed to parse Gemini SSE chunk")
        }.getOrNull() ?: return null

        parsed.error?.let { apiError ->
            return ChatCompletionChunk(
                id = parsed.responseId.orEmpty(),
                model = parsed.modelVersion.orEmpty(),
                error = apiError,
            )
        }

        val candidate = parsed.candidates.firstOrNull()
        val (text, reasoning, toolCalls) = extractCandidateContent(candidate)
        val mappedFinishReason = mapFinishReason(candidate?.finishReason, toolCalls.isNotEmpty())

        return ChatCompletionChunk(
            id = parsed.responseId.orEmpty(),
            objectType = "chat.completion.chunk",
            model = parsed.modelVersion.orEmpty(),
            choices = listOf(
                ChunkChoice(
                    index = candidate?.index ?: 0,
                    delta = ChunkDelta(
                        role = ChatMessage.ROLE_ASSISTANT,
                        content = text,
                        reasoningContent = reasoning,
                        toolCalls = toolCalls.takeIf { it.isNotEmpty() },
                    ),
                    finishReason = mappedFinishReason,
                ),
            ),
            usage = parsed.usageMetadata?.toTokenUsage(),
        )
    }

    override fun parseCompletionResponse(body: String): ChatCompletionResponse {
        val parsed = json.decodeFromString(GeminiGenerateContentResponse.serializer(), body)
        parsed.error?.let { apiError ->
            throw AiApiException(
                statusCode = 500,
                message = apiError.message ?: "Gemini completion error",
                providerType = providerType,
                errorCode = apiError.status ?: apiError.code,
                rawBody = body,
            )
        }

        val choices = parsed.candidates.mapIndexed { idx, candidate ->
            val (text, reasoning, toolCalls) = extractCandidateContent(candidate)
            ChatChoice(
                index = candidate.index ?: idx,
                message = ChatMessage(
                    role = ChatMessage.ROLE_ASSISTANT,
                    content = text,
                    toolCalls = toolCalls.takeIf { it.isNotEmpty() },
                ),
                finishReason = mapFinishReason(candidate.finishReason, toolCalls.isNotEmpty()),
                reasoningContent = reasoning,
            )
        }

        return ChatCompletionResponse(
            id = parsed.responseId.orEmpty(),
            objectType = "chat.completion",
            model = parsed.modelVersion.orEmpty(),
            choices = choices,
            usage = parsed.usageMetadata?.toTokenUsage(),
        )
    }

    override fun parseModelsResponse(body: String): List<ModelInfo> {
        val response = json.decodeFromString(GeminiModelListResponse.serializer(), body)
        return response.models
            .filter { dto ->
                dto.supportedGenerationMethods.isEmpty() ||
                    dto.supportedGenerationMethods.any { method ->
                        method.equals("generateContent", ignoreCase = true) ||
                            method.equals("bidiGenerateContent", ignoreCase = true)
                    }
            }
            .map { it.toModelInfo() }
    }

    override fun applyProviderHeaders(
        builder: Request.Builder,
        apiKey: String,
        customHeaders: Map<String, String>,
    ) {
        if (apiKey.isNotBlank()) {
            builder.header(HEADER_API_KEY, apiKey)
        }
        customHeaders.forEach { (key, value) ->
            if (key.isNotBlank()) {
                builder.header(key, value)
            }
        }
    }

    internal fun toGeminiRequest(
        messages: List<ChatMessage>,
        config: AiRequestConfig,
    ): GeminiGenerateContentRequest {
        val systemText = messages
            .filter { it.role == ChatMessage.ROLE_SYSTEM }
            .mapNotNull { it.content?.takeIf { text -> text.isNotBlank() } }
            .joinToString("\n\n")

        val systemInstruction = systemText.takeIf { it.isNotBlank() }?.let { text ->
            GeminiContent(role = null, parts = listOf(GeminiPart(text = text)))
        }

        val toolCallNamesById = messages
            .asSequence()
            .flatMap { it.toolCalls.orEmpty().asSequence() }
            .mapNotNull { call ->
                val id = call.id?.takeIf { it.isNotBlank() }
                val name = call.function.name?.takeIf { it.isNotBlank() }
                if (id != null && name != null) id to name else null
            }
            .toMap()

        val nonSystemMessages = messages.filter { it.role != ChatMessage.ROLE_SYSTEM }
        val contents = mutableListOf<GeminiContent>()
        var index = 0
        while (index < nonSystemMessages.size) {
            val current = nonSystemMessages[index]
            if (current.role == ChatMessage.ROLE_TOOL) {
                // Merge consecutive tool responses into a single Gemini user turn.
                val toolResponseParts = mutableListOf<GeminiPart>()
                while (index < nonSystemMessages.size &&
                    nonSystemMessages[index].role == ChatMessage.ROLE_TOOL
                ) {
                    toolResponseParts += createToolResponsePart(nonSystemMessages[index], toolCallNamesById)
                    index++
                }
                contents += GeminiContent(role = "user", parts = toolResponseParts)
            } else {
                contents += mapMessageToGeminiContent(current, toolCallNamesById)
                index++
            }
        }

        val geminiTools = config.tools
            ?.takeIf { it.isNotEmpty() }
            ?.let { tools ->
                listOf(
                    GeminiTool(
                        functionDeclarations = tools.map { tool ->
                            GeminiFunctionDeclaration(
                                name = tool.function.name,
                                description = tool.function.description,
                                parameters = tool.function.parameters,
                            )
                        },
                    ),
                )
            }

        val hasGenConfig = config.temperature != null ||
            config.maxTokens != null ||
            config.topP != null ||
            !config.stop.isNullOrEmpty()

        val generationConfig = if (hasGenConfig) {
            GeminiGenerationConfig(
                temperature = config.temperature,
                maxOutputTokens = config.maxTokens,
                topP = config.topP,
                stopSequences = config.stop?.takeIf { it.isNotEmpty() },
            )
        } else {
            null
        }

        return GeminiGenerateContentRequest(
            contents = contents,
            systemInstruction = systemInstruction,
            tools = geminiTools,
            generationConfig = generationConfig,
        )
    }

    private fun mapMessageToGeminiContent(
        message: ChatMessage,
        toolCallNamesById: Map<String, String>,
    ): GeminiContent {
        return when (message.role) {
            ChatMessage.ROLE_ASSISTANT -> {
                val parts = buildList {
                    if (!message.content.isNullOrBlank()) {
                        add(GeminiPart(text = message.content))
                    }
                    message.toolCalls.orEmpty().forEach { call ->
                        add(
                            GeminiPart(
                                functionCall = GeminiFunctionCall(
                                    name = call.function.name.orEmpty(),
                                    args = call.function.parseArgumentsOrNull(json) ?: buildJsonObject {},
                                ),
                            ),
                        )
                    }
                    if (isEmpty()) {
                        add(GeminiPart(text = ""))
                    }
                }
                GeminiContent(role = "model", parts = parts)
            }

            ChatMessage.ROLE_TOOL -> GeminiContent(
                role = "user",
                parts = listOf(createToolResponsePart(message, toolCallNamesById)),
            )

            else -> {
                GeminiContent(
                    role = "user",
                    parts = listOf(GeminiPart(text = message.content.orEmpty())),
                )
            }
        }
    }

    private fun createToolResponsePart(
        message: ChatMessage,
        toolCallNamesById: Map<String, String>,
    ): GeminiPart {
        val responsePayload = parseToolResponseJsonObject(message.content.orEmpty())
        val resolvedName = message.name
            ?: message.toolCallId?.let { toolCallNamesById[it] }
            ?: message.toolCallId
            ?: "tool_function"
        return GeminiPart(
            functionResponse = GeminiFunctionResponse(
                name = resolvedName,
                response = responsePayload,
            ),
        )
    }

    private fun parseToolResponseJsonObject(rawContent: String): JsonObject {
        val parsed = runCatching {
            if (rawContent.isBlank()) null else json.parseToJsonElement(rawContent).jsonObject
        }.getOrNull()
        return parsed ?: buildJsonObject {
            put("result", rawContent)
        }
    }

    private fun extractCandidateContent(
        candidate: GeminiCandidate?,
    ): Triple<String?, String?, List<ToolCall>> {
        val parts = candidate?.content?.parts.orEmpty()
        if (parts.isEmpty()) return Triple(null, null, emptyList())

        val textBuilder = StringBuilder()
        val reasoningBuilder = StringBuilder()
        val toolCalls = mutableListOf<ToolCall>()

        parts.forEach { part ->
            val partText = part.text
            if (!partText.isNullOrEmpty()) {
                if (part.thought == true) {
                    reasoningBuilder.append(partText)
                } else {
                    textBuilder.append(partText)
                }
            }
            part.functionCall?.let { fnCall ->
                val callIndex = toolCalls.size
                toolCalls += ToolCall(
                    id = "call_${fnCall.name}_$callIndex",
                    type = ToolDefinition.TYPE_FUNCTION,
                    function = FunctionCall(
                        name = fnCall.name,
                        arguments = fnCall.args?.toString() ?: "{}",
                    ),
                    index = callIndex,
                )
            }
        }

        return Triple(
            textBuilder.toString().takeIf { it.isNotEmpty() },
            reasoningBuilder.toString().takeIf { it.isNotEmpty() },
            toolCalls,
        )
    }

    private fun mapFinishReason(rawReason: String?, hasToolCalls: Boolean): String? {
        if (rawReason == null) return null
        return when (rawReason.uppercase()) {
            "STOP" -> if (hasToolCalls) "tool_calls" else "stop"
            "MAX_TOKENS" -> "length"
            "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII" -> "content_filter"
            else -> rawReason.lowercase()
        }
    }

    @Serializable
    internal data class GeminiGenerateContentRequest(
        val contents: List<GeminiContent>,
        val systemInstruction: GeminiContent? = null,
        val tools: List<GeminiTool>? = null,
        val generationConfig: GeminiGenerationConfig? = null,
    )

    @Serializable
    internal data class GeminiContent(
        val role: String? = null,
        val parts: List<GeminiPart> = emptyList(),
    )

    @Serializable
    internal data class GeminiPart(
        val text: String? = null,
        val thought: Boolean? = null,
        val functionCall: GeminiFunctionCall? = null,
        val functionResponse: GeminiFunctionResponse? = null,
    )

    @Serializable
    internal data class GeminiFunctionCall(
        val name: String,
        val args: JsonObject? = null,
    )

    @Serializable
    internal data class GeminiFunctionResponse(
        val name: String,
        val response: JsonObject,
    )

    @Serializable
    internal data class GeminiTool(
        val functionDeclarations: List<GeminiFunctionDeclaration>,
    )

    @Serializable
    internal data class GeminiFunctionDeclaration(
        val name: String,
        val description: String? = null,
        val parameters: JsonObject? = null,
    )

    @Serializable
    internal data class GeminiGenerationConfig(
        val temperature: Double? = null,
        val maxOutputTokens: Int? = null,
        val topP: Double? = null,
        val stopSequences: List<String>? = null,
    )

    @Serializable
    internal data class GeminiGenerateContentResponse(
        val candidates: List<GeminiCandidate> = emptyList(),
        val usageMetadata: GeminiUsageMetadata? = null,
        val modelVersion: String? = null,
        val responseId: String? = null,
        val error: ApiErrorDetail? = null,
    )

    @Serializable
    internal data class GeminiCandidate(
        val index: Int? = null,
        val content: GeminiContent? = null,
        val finishReason: String? = null,
    )

    @Serializable
    internal data class GeminiUsageMetadata(
        val promptTokenCount: Int? = null,
        val candidatesTokenCount: Int? = null,
        val totalTokenCount: Int? = null,
    ) {
        fun toTokenUsage(): TokenUsage {
            val prompt = promptTokenCount ?: 0
            val completion = candidatesTokenCount ?: 0
            val total = totalTokenCount ?: (prompt + completion)
            return TokenUsage(
                promptTokens = prompt,
                completionTokens = completion,
                totalTokens = total,
            )
        }
    }

    companion object {
        private const val TAG = "GeminiClient"
        const val HEADER_API_KEY = "x-goog-api-key"
    }
}
