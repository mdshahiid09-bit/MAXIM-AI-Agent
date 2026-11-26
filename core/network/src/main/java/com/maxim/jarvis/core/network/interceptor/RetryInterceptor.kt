package com.maxim.jarvis.core.network.interceptor

import com.maxim.jarvis.core.common.Constants
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.io.InterruptedIOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * OkHttp interceptor implementing exponential backoff retries for HTTP `429` (rate limit),
 * `5xx` server errors, and transient [IOException]s.
 */
@Singleton
class RetryInterceptor(
    private val maxRetries: Int = Constants.MAX_RETRY_ATTEMPTS,
    private val initialDelayMs: Long = Constants.RETRY_INITIAL_DELAY_MS,
    private val maxDelayMs: Long = Constants.RETRY_MAX_DELAY_MS,
    private val backoffMultiplier: Double = Constants.RETRY_BACKOFF_MULTIPLIER,
    private val jitterRatio: Double = DEFAULT_JITTER_RATIO,
    private val random: Random = Random.Default,
    private val sleepFn: (Long) -> Unit = { millis -> Thread.sleep(millis) },
) : Interceptor {

    @Inject
    constructor() : this(
        maxRetries = Constants.MAX_RETRY_ATTEMPTS,
        initialDelayMs = Constants.RETRY_INITIAL_DELAY_MS,
        maxDelayMs = Constants.RETRY_MAX_DELAY_MS,
        backoffMultiplier = Constants.RETRY_BACKOFF_MULTIPLIER,
    )

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var attempt = 0
        var lastException: IOException? = null

        while (true) {
            if (chain.call().isCanceled()) {
                throw IOException("Request canceled before attempt ${attempt + 1}")
            }

            var response: Response? = null
            var shouldRetryResponse = false

            try {
                response = chain.proceed(request)
                if (!isRetryableStatusCode(response.code) || attempt >= maxRetries) {
                    return response
                }
                shouldRetryResponse = true
            } catch (ioe: IOException) {
                lastException = ioe
                if (chain.call().isCanceled() || attempt >= maxRetries) {
                    throw ioe
                }
                Timber.tag(TAG).w(
                    ioe,
                    "Transient network failure on %s %s (attempt %d/%d)",
                    request.method,
                    request.url.host,
                    attempt + 1,
                    maxRetries + 1,
                )
            }

            val delayMs = computeDelayMs(attempt = attempt, response = response)
            if (shouldRetryResponse) {
                Timber.tag(TAG).w(
                    "Retryable HTTP %d on %s %s; backing off %dms (attempt %d/%d)",
                    response?.code ?: 0,
                    request.method,
                    request.url.host,
                    delayMs,
                    attempt + 1,
                    maxRetries + 1,
                )
                response?.close()
            }

            sleepWithCancellationCheck(delayMs, chain, lastException)
            attempt++
        }
    }

    internal fun computeDelayMs(attempt: Int, response: Response?): Long {
        val retryAfterHeader = response?.header(HEADER_RETRY_AFTER)?.trim()
        val retryAfterMs = retryAfterHeader?.toDoubleOrNull()?.let { seconds ->
            (seconds.coerceAtLeast(0.0) * 1_000.0).toLong().coerceAtMost(maxDelayMs)
        }
        if (retryAfterMs != null && retryAfterMs > 0L) {
            return retryAfterMs
        }

        val exponential = initialDelayMs * backoffMultiplier.pow(attempt.toDouble())
        val capped = min(exponential.toLong(), maxDelayMs).coerceAtLeast(0L)
        if (jitterRatio <= 0.0 || capped == 0L) {
            return capped
        }

        val jitterSpan = (capped * jitterRatio).toLong().coerceAtLeast(1L)
        val jitterOffset = random.nextLong(-jitterSpan, jitterSpan + 1)
        return (capped + jitterOffset).coerceIn(0L, maxDelayMs)
    }

    private fun sleepWithCancellationCheck(
        delayMs: Long,
        chain: Interceptor.Chain,
        lastException: IOException?,
    ) {
        if (delayMs <= 0L) return
        try {
            sleepFn(delayMs)
        } catch (ie: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Retry backoff interrupted").apply {
                initCause(lastException ?: ie)
            }
        }
        if (chain.call().isCanceled()) {
            throw IOException("Request canceled during retry backoff")
        }
    }

    internal fun isRetryableStatusCode(code: Int): Boolean =
        code == HTTP_TOO_MANY_REQUESTS || code in 500..599

    companion object {
        private const val TAG = "RetryInterceptor"
        private const val HEADER_RETRY_AFTER = "Retry-After"
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val DEFAULT_JITTER_RATIO = 0.2
    }
}
