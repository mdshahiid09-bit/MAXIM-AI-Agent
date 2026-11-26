package com.maxim.jarvis.core.network.interceptor

import com.maxim.jarvis.core.network.model.ProviderAuthTag
import com.maxim.jarvis.core.network.model.ProviderType
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Resolves an API key at request dispatch time when a request does not already embed one.
 */
fun interface ApiKeyResolver {
    fun resolveApiKey(providerType: ProviderType?, host: String): String?
}

/**
 * OkHttp interceptor that attaches the provider-appropriate API key header if missing.
 *
 * Supports Bearer authorization for OpenAI-compatible providers, `x-api-key` for Anthropic,
 * and `x-goog-api-key` for Google Gemini.
 */
class AuthInterceptor(
    private val apiKeyResolver: ApiKeyResolver = ApiKeyResolver { _, _ -> null },
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val authTag = original.tag(ProviderAuthTag::class.java)

        val apiKey = authTag?.apiKey?.takeIf { it.isNotBlank() }
            ?: apiKeyResolver.resolveApiKey(authTag?.providerType, original.url.host)
                ?.takeIf { it.isNotBlank() }
            ?: return chain.proceed(original)

        val builder = original.newBuilder()
        when (authTag?.providerType) {
            ProviderType.ANTHROPIC -> {
                if (original.header(HEADER_ANTHROPIC_KEY) == null) {
                    builder.header(HEADER_ANTHROPIC_KEY, apiKey)
                }
                if (original.header(HEADER_ANTHROPIC_VERSION) == null) {
                    builder.header(HEADER_ANTHROPIC_VERSION, DEFAULT_ANTHROPIC_VERSION)
                }
            }

            ProviderType.GEMINI -> {
                if (original.header(HEADER_GEMINI_KEY) == null) {
                    builder.header(HEADER_GEMINI_KEY, apiKey)
                }
            }

            else -> {
                if (original.header(HEADER_AUTHORIZATION) == null) {
                    builder.header(HEADER_AUTHORIZATION, "$BEARER_PREFIX$apiKey")
                }
            }
        }

        return chain.proceed(builder.build())
    }

    companion object {
        const val HEADER_AUTHORIZATION = "Authorization"
        const val HEADER_ANTHROPIC_KEY = "x-api-key"
        const val HEADER_ANTHROPIC_VERSION = "anthropic-version"
        const val HEADER_GEMINI_KEY = "x-goog-api-key"
        const val BEARER_PREFIX = "Bearer "
        const val DEFAULT_ANTHROPIC_VERSION = "2023-06-01"
    }
}
