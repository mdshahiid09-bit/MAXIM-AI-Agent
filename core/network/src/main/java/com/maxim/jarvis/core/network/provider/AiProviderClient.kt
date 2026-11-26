package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.model.AiApiException
import com.maxim.jarvis.core.network.model.AiProviderConfig
import com.maxim.jarvis.core.network.model.AiRequestConfig
import com.maxim.jarvis.core.network.model.ApiErrorEnvelope
import com.maxim.jarvis.core.network.model.ChatCompletionChunk
import com.maxim.jarvis.core.network.model.ChatCompletionRequest
import com.maxim.jarvis.core.network.model.ChatCompletionResponse
import com.maxim.jarvis.core.network.model.ChatMessage
import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderAuthTag
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Abstract base class for all AI provider HTTP clients.
 *
 * Encapsulates request building, SSE streaming via [SseReader], synchronous completion calls,
 * model discovery, and connection validation.
 */
abstract class AiProviderClient(
    protected val okHttpClient: OkHttpClient,
    protected val sseReader: SseReader,
    protected val json: Json = NetworkJson.default,
) {
    abstract val providerType: ProviderType
    abstract val baseUrl: String

    /**
     * Builds an OkHttp [Request] for chat completion using [messages], [model], and [config].
     */
    abstract fun buildRequest(
        messages: List<ChatMessage>,
        model: String,
        config: AiRequestConfig,
    ): Request

    /**
     * Parses a single SSE `data` line/payload into a normalized [ChatCompletionChunk], or returns
     * null for control/keepalive/terminal lines such as `[DONE]`.
     */
    abstract fun parseStreamChunk(line: String): ChatCompletionChunk?

    /**
     * Parses a non-streaming completion HTTP response body into a normalized [ChatCompletionResponse].
     */
    abstract fun parseCompletionResponse(body: String): ChatCompletionResponse

    /**
     * Parses a provider `/models` response body into a list of [ModelInfo].
     */
    abstract fun parseModelsResponse(body: String): List<ModelInfo>

    /**
     * Returns the full model discovery endpoint URL for this provider.
     */
    open fun getModelsEndpoint(): String = "${baseUrl.trimEnd('/')}/models"

    /**
     * Returns the full model discovery endpoint URL honoring any custom base URL override in [config].
     */
    open fun getModelsEndpoint(config: AiProviderConfig): String =
        "${resolveBaseUrl(config.baseUrl)}/models"

    /**
     * Streams raw SSE `data` payloads for [request] using OkHttp SSE.
     */
    fun streamCompletion(request: Request): Flow<String> = sseReader.stream(request)

    /**
     * Streams normalized [ChatCompletionChunk] emissions for [request] against [provider].
     */
    open fun streamChatCompletion(
        request: ChatCompletionRequest,
        provider: AiProviderConfig,
    ): Flow<ChatCompletionChunk> {
        val requestConfig = AiRequestConfig.from(request, provider, streamOverride = true)
        val httpRequest = buildRequest(request.messages, request.model, requestConfig)
        return streamCompletion(httpRequest)
            .mapNotNull { payload -> parseStreamChunk(payload) }
            .onEach { chunk ->
                chunk.error?.let { apiError ->
                    throw AiApiException(
                        statusCode = 500,
                        message = apiError.message ?: "Streaming error from ${providerType.displayName}",
                        providerType = providerType,
                        errorCode = apiError.code ?: apiError.type,
                    )
                }
            }
    }

    /**
     * Executes a non-streaming chat completion request and returns [ChatCompletionResponse].
     */
    open suspend fun sendChatCompletionSync(
        request: ChatCompletionRequest,
        provider: AiProviderConfig,
    ): ChatCompletionResponse {
        val requestConfig = AiRequestConfig.from(request, provider, streamOverride = false)
        val httpRequest = buildRequest(request.messages, request.model, requestConfig)
        return executeStringCall(httpRequest) { body ->
            parseCompletionResponse(body)
        }
    }

    /**
     * Builds the OkHttp [Request] used for model discovery and connection checks.
     */
    open fun buildModelsRequest(provider: AiProviderConfig): Request {
        val builder = Request.Builder()
            .url(getModelsEndpoint(provider))
            .get()
            .header("Accept", "application/json")
            .tag(ProviderAuthTag::class.java, ProviderAuthTag(providerType, provider.apiKey))

        applyProviderHeaders(builder, provider.apiKey, provider.customHeaders)
        return builder.build()
    }

    /**
     * Queries the provider's model discovery endpoint and returns available [ModelInfo] entries.
     */
    open suspend fun listModels(provider: AiProviderConfig): List<ModelInfo> {
        val request = buildModelsRequest(provider)
        return executeStringCall(request) { body ->
            parseModelsResponse(body)
        }
    }

    /**
     * Verifies connectivity and credentials against the provider's models endpoint.
     */
    open suspend fun testConnection(provider: AiProviderConfig): Boolean = try {
        val request = buildModelsRequest(provider)
        okHttpClient.newCall(request).awaitResponse().use { response ->
            response.isSuccessful
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Timber.tag(TAG).w(throwable, "Connection test failed for %s", providerType.id)
        false
    }

    /**
     * Applies provider-specific authentication and metadata headers to [builder].
     */
    protected open fun applyProviderHeaders(
        builder: Request.Builder,
        apiKey: String,
        customHeaders: Map<String, String> = emptyMap(),
    ) {
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        customHeaders.forEach { (key, value) ->
            if (key.isNotBlank()) {
                builder.header(key, value)
            }
        }
    }

    protected fun resolveBaseUrl(overrideUrl: String?): String {
        val resolved = overrideUrl?.trim()?.trimEnd('/').takeIf { !it.isNullOrEmpty() }
            ?: baseUrl.trim().trimEnd('/')
        require(resolved.isNotEmpty()) {
            "Base URL must be provided for ${providerType.displayName}"
        }
        return resolved
    }

    protected fun extractSseDataOrNull(line: String): String? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() ||
            trimmed.startsWith(":") ||
            trimmed.startsWith("event:", ignoreCase = true) ||
            trimmed.startsWith("id:", ignoreCase = true) ||
            trimmed.startsWith("retry:", ignoreCase = true)
        ) {
            return null
        }
        val payload = trimmed.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == DONE_SENTINEL || payload.startsWith(":")) {
            return null
        }
        return payload
    }

    protected suspend fun <T> executeStringCall(
        request: Request,
        parser: (String) -> T,
    ): T {
        okHttpClient.newCall(request).awaitResponse().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw AiApiException(
                    statusCode = response.code,
                    message = extractErrorMessage(rawBody, response.code),
                    providerType = providerType,
                    rawBody = rawBody.takeIf { it.isNotBlank() },
                )
            }
            return parser(rawBody)
        }
    }

    protected fun extractErrorMessage(rawBody: String?, statusCode: Int): String {
        if (!rawBody.isNullOrBlank()) {
            val parsed = runCatching {
                json.decodeFromString(ApiErrorEnvelope.serializer(), rawBody)
            }.getOrNull()
            val message = parsed?.error?.message ?: parsed?.message
            if (!message.isNullOrBlank()) {
                return message
            }
            return "HTTP $statusCode from ${providerType.displayName}: ${rawBody.take(MAX_ERROR_SNIPPET)}"
        }
        return "HTTP $statusCode from ${providerType.displayName}"
    }

    protected suspend fun Call.awaitResponse(): Response =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation {
                cancel()
            }
            enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(e)
                        }
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (continuation.isActive) {
                            continuation.resume(response)
                        } else {
                            response.close()
                        }
                    }
                },
            )
        }

    companion object {
        private const val TAG = "AiProviderClient"
        private const val MAX_ERROR_SNIPPET = 400
        const val DONE_SENTINEL = "[DONE]"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
