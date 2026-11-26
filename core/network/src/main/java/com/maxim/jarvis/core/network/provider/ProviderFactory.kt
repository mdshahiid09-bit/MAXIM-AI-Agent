package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.di.AiHttpClient
import com.maxim.jarvis.core.network.model.AiProviderConfig
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Factory creating the appropriate [AiProviderClient] implementation for a given [ProviderType].
 */
@Singleton
class ProviderFactory @Inject constructor(
    @AiHttpClient private val okHttpClient: OkHttpClient,
    private val sseReader: SseReader,
    private val json: Json = NetworkJson.default,
) {

    /**
     * Creates an [AiProviderClient] for [providerType], optionally overriding its base URL.
     */
    fun create(
        providerType: ProviderType,
        baseUrl: String? = null,
    ): AiProviderClient {
        val normalizedBaseUrl = baseUrl?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }
        return when (providerType) {
            ProviderType.OPENROUTER -> OpenRouterClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.OPENROUTER.defaultBaseUrl,
            )

            ProviderType.GROQ -> GroqClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.GROQ.defaultBaseUrl,
            )

            ProviderType.GEMINI -> GeminiClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.GEMINI.defaultBaseUrl,
            )

            ProviderType.OPENAI -> OpenAiClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.OPENAI.defaultBaseUrl,
            )

            ProviderType.ANTHROPIC -> AnthropicClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.ANTHROPIC.defaultBaseUrl,
            )

            ProviderType.MISTRAL -> MistralClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.MISTRAL.defaultBaseUrl,
            )

            ProviderType.DEEPSEEK -> DeepSeekClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.DEEPSEEK.defaultBaseUrl,
            )

            ProviderType.TOGETHER_AI -> TogetherAiClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.TOGETHER_AI.defaultBaseUrl,
            )

            ProviderType.CEREBRAS -> CerebrasClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: ProviderType.CEREBRAS.defaultBaseUrl,
            )

            ProviderType.CUSTOM -> CustomProviderClient(
                okHttpClient = okHttpClient,
                sseReader = sseReader,
                json = json,
                baseUrl = normalizedBaseUrl ?: CustomProviderClient.DEFAULT_LOCAL_BASE_URL,
            )
        }
    }

    /**
     * Creates an [AiProviderClient] configured from [providerConfig].
     */
    fun create(providerConfig: AiProviderConfig): AiProviderClient =
        create(
            providerType = providerConfig.type,
            baseUrl = providerConfig.resolvedBaseUrl(),
        )

    /**
     * Creates an [AiProviderClient] from a string identifier (matching [ProviderType.fromId]).
     */
    fun create(typeId: String, baseUrl: String? = null): AiProviderClient =
        create(
            providerType = ProviderType.fromId(typeId),
            baseUrl = baseUrl,
        )
}
