package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.core.network.model.ModelListResponse
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.model.RawModelDto
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Together AI provider client (`https://api.together.xyz/v1`).
 *
 * Handles both raw JSON array responses and `{ "data": [...] }` envelopes from `/models`.
 */
class TogetherAiClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
    override val baseUrl: String = ProviderType.TOGETHER_AI.defaultBaseUrl,
) : OpenAiCompatibleClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    override val providerType: ProviderType = ProviderType.TOGETHER_AI

    override fun parseModelsResponse(body: String): List<ModelInfo> {
        val trimmed = body.trim()
        return if (trimmed.startsWith("[")) {
            json.decodeFromString(ListSerializer(RawModelDto.serializer()), trimmed)
                .map { it.toModelInfo(providerType) }
        } else {
            json.decodeFromString(ModelListResponse.serializer(), trimmed)
                .data
                .map { it.toModelInfo(providerType) }
        }
    }
}
