package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Groq OpenAI-compatible provider client (`https://api.groq.com/openai/v1`).
 */
class GroqClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
    override val baseUrl: String = ProviderType.GROQ.defaultBaseUrl,
) : OpenAiCompatibleClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    override val providerType: ProviderType = ProviderType.GROQ
}
