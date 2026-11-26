package com.maxim.jarvis.core.network.streaming

import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.network.di.AiHttpClient
import com.maxim.jarvis.core.network.model.AiApiException
import com.maxim.jarvis.core.network.model.ApiErrorEnvelope
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderAuthTag
import com.maxim.jarvis.core.network.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import okio.BufferedSource
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Server-Sent Events (SSE) stream reader powered by OkHttp SSE and line-level framing.
 *
 * Parses `data:` events, handles `[DONE]` termination sentinels, extracts structured API
 * errors on HTTP or event-level failures, and emits raw event payloads as a [Flow].
 */
@Singleton
class SseReader @Inject constructor(
    @AiHttpClient private val okHttpClient: OkHttpClient,
    private val json: Json = NetworkJson.default,
) {

    private val sseClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .readTimeout(Constants.SSE_STREAM_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Executes [request] as an OkHttp SSE stream and emits each event's `data` payload.
     * Terminates cleanly on `[DONE]` or stream close, and fails with [AiApiException] on errors.
     */
    fun stream(request: Request): Flow<String> = callbackFlow {
        val providerType = request.tag(ProviderAuthTag::class.java)?.providerType
        val completedNormally = AtomicBoolean(false)
        val factory = EventSources.createFactory(sseClient)

        val listener = object : EventSourceListener() {
            override fun onOpen(eventSource: EventSource, response: Response) {
                Timber.tag(TAG).d("SSE stream opened for %s (code=%d)", request.url.host, response.code)
            }

            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String,
            ) {
                if (completedNormally.get()) return

                val trimmed = data.trim()
                if (trimmed == DONE_SENTINEL) {
                    completedNormally.set(true)
                    eventSource.cancel()
                    close()
                    return
                }

                if (type.equals(EVENT_ERROR, ignoreCase = true)) {
                    val errorMsg = extractErrorMessage(trimmed, null)
                    completedNormally.set(true)
                    eventSource.cancel()
                    close(
                        AiApiException(
                            statusCode = 500,
                            message = errorMsg,
                            providerType = providerType,
                            rawBody = trimmed,
                        ),
                    )
                    return
                }

                if (trimmed.isNotEmpty()) {
                    trySend(data)
                }
            }

            override fun onClosed(eventSource: EventSource) {
                if (completedNormally.compareAndSet(false, true)) {
                    close()
                }
            }

            override fun onFailure(
                eventSource: EventSource,
                t: Throwable?,
                response: Response?,
            ) {
                if (completedNormally.get() || isClosedForSend) {
                    close()
                    return
                }

                val statusCode = response?.code ?: 0
                val rawBody = response?.body?.let { body ->
                    runCatching { body.string() }.getOrNull()
                }
                val errorMessage = extractErrorMessage(rawBody, t)
                val exception = AiApiException(
                    statusCode = statusCode,
                    message = errorMessage,
                    providerType = providerType,
                    rawBody = rawBody,
                    cause = t,
                )
                Timber.tag(TAG).w(t, "SSE stream failed (status=%d): %s", statusCode, errorMessage)
                close(exception)
            }
        }

        val eventSource = factory.newEventSource(request, listener)
        awaitClose {
            completedNormally.set(true)
            eventSource.cancel()
        }
    }.buffer(Channel.UNLIMITED)

    /**
     * Parses a raw SSE [BufferedSource] line-by-line according to the W3C EventSource spec.
     *
     * Handles `data: ` lines (including multi-line events), keepalive comments (`: ...`),
     * `event: error` payloads, and `[DONE]` termination.
     */
    fun readSource(
        source: BufferedSource,
        providerType: ProviderType? = null,
    ): Flow<String> = flow {
        val dataBuilder = StringBuilder()
        var currentEventType: String? = null

        while (true) {
            val line = source.readUtf8Line() ?: break

            when {
                line.isEmpty() -> {
                    val shouldStop = dispatchBufferedEvent(
                        dataBuilder = dataBuilder,
                        eventType = currentEventType,
                        providerType = providerType,
                        emitFn = { emit(it) },
                    )
                    currentEventType = null
                    if (shouldStop) return@flow
                }

                line.startsWith(":") -> {
                    // SSE comment / keepalive (e.g., ": OPENROUTER PROCESSING")
                    continue
                }

                line.startsWith(EVENT_PREFIX) -> {
                    currentEventType = line.removePrefix(EVENT_PREFIX).trim()
                }

                line.startsWith(DATA_PREFIX) -> {
                    val value = line.removePrefix(DATA_PREFIX).let {
                        if (it.startsWith(" ")) it.substring(1) else it
                    }
                    if (dataBuilder.isNotEmpty()) {
                        dataBuilder.append('\n')
                    }
                    dataBuilder.append(value)
                }
            }
        }

        // Flush trailing buffered event if the stream closed without a final blank line.
        dispatchBufferedEvent(
            dataBuilder = dataBuilder,
            eventType = currentEventType,
            providerType = providerType,
            emitFn = { emit(it) },
        )
    }.flowOn(Dispatchers.IO)

    private suspend inline fun dispatchBufferedEvent(
        dataBuilder: StringBuilder,
        eventType: String?,
        providerType: ProviderType?,
        emitFn: (String) -> Unit,
    ): Boolean {
        if (dataBuilder.isEmpty()) return false

        val payload = dataBuilder.toString()
        dataBuilder.setLength(0)

        val trimmed = payload.trim()
        if (trimmed == DONE_SENTINEL) {
            return true
        }

        if (eventType.equals(EVENT_ERROR, ignoreCase = true)) {
            throw AiApiException(
                statusCode = 500,
                message = extractErrorMessage(trimmed, null),
                providerType = providerType,
                rawBody = trimmed,
            )
        }

        if (trimmed.isNotEmpty()) {
            emitFn(payload)
        }
        return false
    }

    internal fun extractErrorMessage(rawBody: String?, throwable: Throwable?): String {
        if (!rawBody.isNullOrBlank()) {
            val parsed = runCatching {
                json.decodeFromString(ApiErrorEnvelope.serializer(), rawBody)
            }.getOrNull()
            val message = parsed?.error?.message ?: parsed?.message
            if (!message.isNullOrBlank()) {
                return message
            }
            return rawBody.take(MAX_RAW_ERROR_LENGTH)
        }
        return when (throwable) {
            is IOException -> throwable.message ?: "Network error while reading SSE stream"
            else -> throwable?.message ?: "SSE streaming error"
        }
    }

    companion object {
        private const val TAG = "SseReader"
        private const val DATA_PREFIX = "data:"
        private const val EVENT_PREFIX = "event:"
        private const val EVENT_ERROR = "error"
        private const val MAX_RAW_ERROR_LENGTH = 512
        const val DONE_SENTINEL = "[DONE]"
    }
}
