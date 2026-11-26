package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * OpenRouter provider client (`https://openrouter.ai/api/v1`) with required attribution headers
 * (`HTTP-Referer`, `X-Title`) and `/models` discovery.
 */
class OpenRouterClient(
    okHttpClient: OkHttpClient,
    sseReader: SseReader,
    json: Json = NetworkJson.default,
    override val baseUrl: String = ProviderType.OPENROUTER.defaultBaseUrl,
    private val httpReferer: String = DEFAULT_HTTP_REFERER,
    private val appTitle: String = Constants.APP_NAME,
) : OpenAiCompatibleClient(okHttpClient = okHttpClient, sseReader = sseReader, json = json) {

    override val providerType: ProviderType = ProviderType.OPENROUTER

    override fun applyProviderHeaders(
        builder: Request.Builder,
        apiKey: String,
        customHeaders: Map<String, String>,
    ) {
        super.applyProviderHeaders(builder, apiKey, customHeaders)
        if (customHeaders.keys.none { it.equals(HEADER_REFERER, ignoreCase = true) }) {
            builder.header(HEADER_REFERER, httpReferer)
        }
        if (customHeaders.keys.none { it.equals(HEADER_TITLE, ignoreCase = true) }) {
            builder.header(HEADER_TITLE, appTitle)
        }
    }

    companion object {
        const val HEADER_REFERER = "HTTP-Referer"
        const val HEADER_TITLE = "X-Title"
        const val DEFAULT_HTTP_REFERER = "https://github.com/maxim-jarvis/maxim-android"
    }
}
