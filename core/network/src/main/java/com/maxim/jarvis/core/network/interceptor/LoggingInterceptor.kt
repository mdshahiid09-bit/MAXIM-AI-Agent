package com.maxim.jarvis.core.network.interceptor

import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Custom OkHttp logging interceptor that logs sanitized request metadata and timing
 * while strictly redacting API keys, authorization headers, and sensitive query parameters.
 *
 * Never consumes response bodies so SSE streaming remains unbuffered and real-time.
 */
@Singleton
class LoggingInterceptor(
    private val isDebugProvider: () -> Boolean,
    private val logger: (String) -> Unit = { message -> Timber.tag(TAG).d(message) },
) : Interceptor {

    constructor(
        isDebug: Boolean = false,
        logger: (String) -> Unit = { message -> Timber.tag(TAG).d(message) },
    ) : this(
        isDebugProvider = { isDebug },
        logger = logger,
    )

    @Inject
    constructor() : this(
        isDebugProvider = { Timber.forest().any { it is Timber.DebugTree } },
    )

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val sanitizedUrl = sanitizeUrl(request.url)
        val debugEnabled = isDebugProvider()

        if (debugEnabled) {
            logger("--> ${request.method} $sanitizedUrl")
            logHeaders(request.headers, prefix = "-->")
        }

        val startNs = System.nanoTime()
        val response = try {
            chain.proceed(request)
        } catch (ioe: IOException) {
            val elapsedMs = (System.nanoTime() - startNs) / NANOS_PER_MS
            logger("<-- HTTP FAILED (${elapsedMs}ms): ${request.method} $sanitizedUrl (${ioe.javaClass.simpleName})")
            throw ioe
        }

        val elapsedMs = (System.nanoTime() - startNs) / NANOS_PER_MS
        val contentType = response.header("Content-Type") ?: "unknown"
        if (debugEnabled || !response.isSuccessful) {
            logger("<-- ${response.code} ${request.method} $sanitizedUrl (${elapsedMs}ms, type=$contentType)")
        }
        if (debugEnabled) {
            logHeaders(response.headers, prefix = "<--")
        }

        return response
    }

    private fun logHeaders(headers: Headers, prefix: String) {
        for (i in 0 until headers.size) {
            val name = headers.name(i)
            val value = if (isSensitiveHeader(name)) {
                REDACTED_PLACEHOLDER
            } else {
                scrubPotentialSecrets(headers.value(i))
            }
            logger("$prefix $name: $value")
        }
    }

    internal fun sanitizeUrl(url: HttpUrl): String {
        if (url.querySize == 0) return url.toString()

        val builder = url.newBuilder()
        val queryNames = url.queryParameterNames
        for (paramName in queryNames) {
            if (isSensitiveQueryParam(paramName)) {
                builder.removeAllQueryParameters(paramName)
                builder.addQueryParameter(paramName, REDACTED_PLACEHOLDER)
            }
        }
        return builder.build().toString()
    }

    internal fun isSensitiveHeader(name: String): Boolean =
        SENSITIVE_HEADERS.contains(name.lowercase(Locale.ROOT))

    private fun isSensitiveQueryParam(name: String): Boolean =
        SENSITIVE_QUERY_PARAMS.contains(name.lowercase(Locale.ROOT))

    private fun scrubPotentialSecrets(value: String): String =
        BEARER_OR_KEY_REGEX.replace(value) { match ->
            "${match.groupValues[1]}$REDACTED_PLACEHOLDER"
        }

    companion object {
        private const val TAG = "MaximHttp"
        private const val NANOS_PER_MS = 1_000_000L
        const val REDACTED_PLACEHOLDER = "[REDACTED]"

        private val SENSITIVE_HEADERS = setOf(
            "authorization",
            "proxy-authorization",
            "x-api-key",
            "x-goog-api-key",
            "api-key",
            "x-auth-token",
            "cookie",
            "set-cookie",
        )

        private val SENSITIVE_QUERY_PARAMS = setOf(
            "key",
            "api_key",
            "apikey",
            "token",
            "access_token",
            "secret",
        )

        private val BEARER_OR_KEY_REGEX =
            Regex("""((?:Bearer\s+)|(?:sk-[a-zA-Z0-9_-]{4}))\S+""", RegexOption.IGNORE_CASE)
    }
}
