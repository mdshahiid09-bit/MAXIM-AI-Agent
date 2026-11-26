package com.maxim.jarvis.core.network

import app.cash.turbine.test
import com.maxim.jarvis.core.network.interceptor.ApiKeyResolver
import com.maxim.jarvis.core.network.interceptor.AuthInterceptor
import com.maxim.jarvis.core.network.interceptor.LoggingInterceptor
import com.maxim.jarvis.core.network.interceptor.RetryInterceptor
import com.maxim.jarvis.core.network.model.AiApiException
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderAuthTag
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.streaming.SseReader
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SseReaderAndInterceptorsTest {

    private val json = NetworkJson.default

    @Test
    fun `sse reader parses data lines skips comments and stops on DONE`() = runTest {
        val rawSse = """
            : OPENROUTER PROCESSING

            data: {"id":"1","choices":[{"delta":{"content":"Hello"}}]}

            data: {"id":"2","choices":[{"delta":{"content":" world"}}]}

            data: [DONE]

            data: {"id":"3","choices":[{"delta":{"content":"ignored"}}]}
        """.trimIndent()

        val buffer = Buffer().writeUtf8(rawSse)
        val reader = SseReader(OkHttpClient(), json)

        reader.readSource(buffer, ProviderType.OPENROUTER).test {
            assertEquals("""{"id":"1","choices":[{"delta":{"content":"Hello"}}]}""", awaitItem())
            assertEquals("""{"id":"2","choices":[{"delta":{"content":" world"}}]}""", awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `sse reader emits AiApiException on error event`() = runTest {
        val rawSse = """
            event: error
            data: {"error":{"message":"Rate limit exceeded"}}

        """.trimIndent()

        val buffer = Buffer().writeUtf8(rawSse)
        val reader = SseReader(OkHttpClient(), json)

        reader.readSource(buffer, ProviderType.ANTHROPIC).test {
            val error = awaitError()
            assertTrue(error is AiApiException)
            assertEquals("Rate limit exceeded", error.message)
        }
    }

    @Test
    fun `auth interceptor injects provider specific headers when missing`() {
        val resolver = ApiKeyResolver { type, _ ->
            when (type) {
                ProviderType.ANTHROPIC -> "secret-ant"
                ProviderType.GEMINI -> "secret-gem"
                else -> "secret-oai"
            }
        }
        val interceptor = AuthInterceptor(resolver)

        var capturedAnthropic: Request? = null
        val chainAnthropic = fakeChain(
            request = Request.Builder()
                .url("https://api.anthropic.com/v1/messages")
                .tag(ProviderAuthTag::class.java, ProviderAuthTag(ProviderType.ANTHROPIC))
                .build(),
            onProceed = { req -> capturedAnthropic = req },
        )
        interceptor.intercept(chainAnthropic)
        assertEquals("secret-ant", capturedAnthropic?.header("x-api-key"))
        assertEquals("2023-06-01", capturedAnthropic?.header("anthropic-version"))

        var capturedGemini: Request? = null
        val chainGemini = fakeChain(
            request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models")
                .tag(ProviderAuthTag::class.java, ProviderAuthTag(ProviderType.GEMINI))
                .build(),
            onProceed = { req -> capturedGemini = req },
        )
        interceptor.intercept(chainGemini)
        assertEquals("secret-gem", capturedGemini?.header("x-goog-api-key"))

        var capturedOpenAi: Request? = null
        val chainOpenAi = fakeChain(
            request = Request.Builder()
                .url("https://api.openai.com/v1/chat/completions")
                .tag(ProviderAuthTag::class.java, ProviderAuthTag(ProviderType.OPENAI))
                .build(),
            onProceed = { req -> capturedOpenAi = req },
        )
        interceptor.intercept(chainOpenAi)
        assertEquals("Bearer secret-oai", capturedOpenAi?.header("Authorization"))
    }

    @Test
    fun `logging interceptor never logs api keys or secret query parameters`() {
        val logs = mutableListOf<String>()
        val interceptor = LoggingInterceptor(isDebug = true) { logs.add(it) }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?key=super-secret-key")
            .header("Authorization", "Bearer sk-verysecret123456")
            .header("x-api-key", "ant-secret-999")
            .header("x-goog-api-key", "goog-secret-888")
            .header("X-Title", "MAXIM")
            .build()

        interceptor.intercept(fakeChain(request))

        val combined = logs.joinToString("\n")
        assertFalse(combined.contains("super-secret-key"))
        assertFalse(combined.contains("sk-verysecret123456"))
        assertFalse(combined.contains("ant-secret-999"))
        assertFalse(combined.contains("goog-secret-888"))
        assertTrue(combined.contains(LoggingInterceptor.REDACTED_PLACEHOLDER))
        assertTrue(combined.contains("X-Title: MAXIM"))
    }

    @Test
    fun `retry interceptor retries 429 and 500 responses with backoff and does not retry 401`() {
        val sleepDurations = mutableListOf<Long>()
        val interceptor = RetryInterceptor(
            maxRetries = 2,
            initialDelayMs = 100L,
            maxDelayMs = 1000L,
            backoffMultiplier = 2.0,
            jitterRatio = 0.0,
            sleepFn = { sleepDurations.add(it) },
        )

        var attempts = 0
        val retryChain = fakeChain(
            Request.Builder().url("https://api.openai.com/v1/models").build(),
            responseProvider = { req ->
                attempts++
                val code = when (attempts) {
                    1 -> 429
                    2 -> 500
                    else -> 200
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("status-$code")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            },
        )

        val finalResponse = interceptor.intercept(retryChain)
        assertEquals(200, finalResponse.code)
        assertEquals(3, attempts)
        assertEquals(listOf(100L, 200L), sleepDurations)

        var unauthorizedAttempts = 0
        val authFailChain = fakeChain(
            Request.Builder().url("https://api.openai.com/v1/models").build(),
            responseProvider = { req ->
                unauthorizedAttempts++
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            },
        )
        val authFailResponse = interceptor.intercept(authFailChain)
        assertEquals(401, authFailResponse.code)
        assertEquals(1, unauthorizedAttempts)
    }

    private fun fakeChain(
        request: Request,
        onProceed: (Request) -> Unit = {},
        responseProvider: (Request) -> Response = { req ->
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
        },
    ): Interceptor.Chain {
        val call = mockk<Call> {
            every { isCanceled() } returns false
        }
        return mockk {
            every { request() } returns request
            every { call() } returns call
            every { proceed(any()) } answers {
                val req = firstArg<Request>()
                onProceed(req)
                responseProvider(req)
            }
        }
    }
}
