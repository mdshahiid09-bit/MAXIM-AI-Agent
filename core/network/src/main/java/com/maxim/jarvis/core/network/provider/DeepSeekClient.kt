package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * DeepSeek OpenAI-compatible provider client (`https://api.deepseek.com/v1`).
 */
class DeepSeekClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
    override val baseUrl: String = ProviderType.DEEPSEEK.defaultBaseUrl,
) : OpenAiCompatibleClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    override val providerType: ProviderType = ProviderType.DEEPSEEK
}
