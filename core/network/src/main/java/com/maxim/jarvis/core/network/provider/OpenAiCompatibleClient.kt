package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.model.AiApiException
import com.maxim.jarvis.core.network.model.AiRequestConfig
import com.maxim.jarvis.core.network.model.ChatCompletionChunk
import com.maxim.jarvis.core.network.model.ChatCompletionRequest
import com.maxim.jarvis.core.network.model.ChatCompletionResponse
import com.maxim.jarvis.core.network.model.ChatMessage
import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.core.network.model.ModelListResponse
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderAuthTag
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber

/**
 * Shared base implementation for OpenAI-compatible chat completion providers.
 */
abstract class OpenAiCompatibleClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
) : AiProviderClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    protected open fun getChatCompletionsEndpoint(overrideBaseUrl: String?): String =
        "${resolveBaseUrl(overrideBaseUrl)}/chat/completions"

    override fun buildRequest(
        messages: List<ChatMessage>,
        model: String,
        config: AiRequestConfig,
    ): Request {
        val payload = ChatCompletionRequest(
            model = model,
            messages = messages,
            temperature = config.temperature,
            maxTokens = config.maxTokens,
            stream = config.stream,
            tools = config.tools,
            topP = config.topP,
            frequencyPenalty = config.frequencyPenalty,
            presencePenalty = config.presencePenalty,
            stop = config.stop?.takeIf { it.isNotEmpty() },
        )

        val requestBodyJson = json.encodeToString(ChatCompletionRequest.serializer(), payload)
        val builder = Request.Builder()
            .url(getChatCompletionsEndpoint(config.baseUrl))
            .post(requestBodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Accept", if (config.stream) "text/event-stream" else "application/json")
            .tag(ProviderAuthTag::class.java, ProviderAuthTag(providerType, config.apiKey))

        applyProviderHeaders(builder, config.apiKey, config.customHeaders)
        return builder.build()
    }

    override fun parseStreamChunk(line: String): ChatCompletionChunk? {
        val payload = extractSseDataOrNull(line) ?: return null

        return runCatching {
            json.decodeFromString(ChatCompletionChunk.serializer(), payload)
        }.onFailure { throwable ->
            Timber.tag(TAG).w(throwable, "Failed to parse %s SSE chunk", providerType.id)
        }.getOrNull()
    }

    override fun parseCompletionResponse(body: String): ChatCompletionResponse {
        val parsed = json.decodeFromString(ChatCompletionResponse.serializer(), body)
        parsed.error?.let { apiError ->
            throw AiApiException(
                statusCode = 500,
                message = apiError.message ?: "Completion error from ${providerType.displayName}",
                providerType = providerType,
                errorCode = apiError.code ?: apiError.type,
                rawBody = body,
            )
        }
        return parsed
    }

    override fun parseModelsResponse(body: String): List<ModelInfo> {
        val response = json.decodeFromString(ModelListResponse.serializer(), body)
        return response.data.map { it.toModelInfo(providerType) }
    }

    companion object {
        private const val TAG = "OpenAiCompatibleClient"
    }
}
