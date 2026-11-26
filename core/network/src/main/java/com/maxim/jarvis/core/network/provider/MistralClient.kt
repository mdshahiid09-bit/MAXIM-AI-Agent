package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Mistral AI provider client (`https://api.mistral.ai/v1`).
 */
class MistralClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
    override val baseUrl: String = ProviderType.MISTRAL.defaultBaseUrl,
) : OpenAiCompatibleClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    override val providerType: ProviderType = ProviderType.MISTRAL
}
