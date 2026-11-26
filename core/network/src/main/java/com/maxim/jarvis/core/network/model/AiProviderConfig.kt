package com.maxim.jarvis.core.network.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Runtime configuration describing an AI provider endpoint and credentials.
 */
@Serializable
data class AiProviderConfig(
    val id: String = "",
    val type: ProviderType,
    val name: String = type.displayName,
    val baseUrl: String = type.defaultBaseUrl,
    val apiKey: String = "",
    val defaultModel: String? = null,
    val customHeaders: Map<String, String> = emptyMap(),
) {
    /**
     * Returns the effective base URL without a trailing slash, falling back to [ProviderType.defaultBaseUrl].
     */
    fun resolvedBaseUrl(): String =
        baseUrl.ifBlank { type.defaultBaseUrl }.trim().trimEnd('/')
}

/**
 * Generation and transport configuration supplied when building a provider HTTP request.
 */
@Serializable
data class AiRequestConfig(
    val apiKey: String = "",
    val baseUrl: String? = null,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
    val stream: Boolean = true,
    val tools: List<ToolDefinition>? = null,
    val topP: Double? = null,
    val frequencyPenalty: Double? = null,
    val presencePenalty: Double? = null,
    val stop: List<String>? = null,
    val customHeaders: Map<String, String> = emptyMap(),
) {
    companion object {
        /**
         * Creates an [AiRequestConfig] combining parameters from [request] and [provider].
         */
        fun from(
            request: ChatCompletionRequest,
            provider: AiProviderConfig,
            streamOverride: Boolean = request.stream,
        ): AiRequestConfig = AiRequestConfig(
            apiKey = provider.apiKey,
            baseUrl = provider.resolvedBaseUrl().takeIf { it.isNotBlank() },
            temperature = request.temperature,
            maxTokens = request.maxTokens,
            stream = streamOverride,
            tools = request.tools,
            topP = request.topP,
            frequencyPenalty = request.frequencyPenalty,
            presencePenalty = request.presencePenalty,
            stop = request.stop,
            customHeaders = provider.customHeaders,
        )
    }
}

/**
 * OkHttp request tag carrying provider identity and optional per-request API key for [AuthInterceptor].
 */
data class ProviderAuthTag(
    val providerType: ProviderType,
    val apiKey: String = "",
)

/**
 * Structured error payload returned by OpenAI-compatible, Anthropic, or Gemini APIs.
 */
@Serializable
data class ApiErrorDetail(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null,
    val status: String? = null,
    val param: String? = null,
)

/**
 * Wrapper used by providers that return `{"error": {...}}`.
 */
@Serializable
data class ApiErrorEnvelope(
    val error: ApiErrorDetail? = null,
    val message: String? = null,
)

/**
 * Exception representing an HTTP or protocol-level AI provider failure.
 */
class AiApiException(
    val statusCode: Int,
    override val message: String,
    val providerType: ProviderType? = null,
    val errorCode: String? = null,
    val rawBody: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause) {
    val isRateLimited: Boolean get() = statusCode == 429
    val isUnauthorized: Boolean get() = statusCode == 401 || statusCode == 403
    val isServerError: Boolean get() = statusCode in 500..599
}

/**
 * Shared lenient [Json] serializer configuration matching MAXIM network serialization rules.
 */
object NetworkJson {
    @OptIn(ExperimentalSerializationApi::class)
    val default: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
    }
}
