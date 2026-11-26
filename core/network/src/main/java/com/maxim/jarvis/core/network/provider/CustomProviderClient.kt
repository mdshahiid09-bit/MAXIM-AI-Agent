package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Custom OpenAI-compatible endpoint client (e.g., Ollama, LM Studio, vLLM, or self-hosted proxies).
 */
class CustomProviderClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
    override val baseUrl: String = DEFAULT_LOCAL_BASE_URL,
) : OpenAiCompatibleClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    override val providerType: ProviderType = ProviderType.CUSTOM

    companion object {
        const val DEFAULT_LOCAL_BASE_URL = "http://localhost:11434/v1"
    }
}
