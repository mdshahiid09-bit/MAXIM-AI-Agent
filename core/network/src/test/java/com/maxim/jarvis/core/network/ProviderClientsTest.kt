package com.maxim.jarvis.core.network

import com.maxim.jarvis.core.network.model.AiProviderConfig
import com.maxim.jarvis.core.network.model.AiRequestConfig
import com.maxim.jarvis.core.network.model.ChatMessage
import com.maxim.jarvis.core.network.model.FunctionCall
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.model.ToolCall
import com.maxim.jarvis.core.network.model.ToolDefinition
import com.maxim.jarvis.core.network.provider.AnthropicClient
import com.maxim.jarvis.core.network.provider.CerebrasClient
import com.maxim.jarvis.core.network.provider.CustomProviderClient
import com.maxim.jarvis.core.network.provider.DeepSeekClient
import com.maxim.jarvis.core.network.provider.GeminiClient
import com.maxim.jarvis.core.network.provider.GroqClient
import com.maxim.jarvis.core.network.provider.MistralClient
import com.maxim.jarvis.core.network.provider.OpenAiClient
import com.maxim.jarvis.core.network.provider.OpenRouterClient
import com.maxim.jarvis.core.network.provider.ProviderFactory
import com.maxim.jarvis.core.network.provider.TogetherAiClient
import com.maxim.jarvis.core.network.streaming.SseReader
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderClientsTest {

    private val okHttpClient = OkHttpClient()
    private val json = NetworkJson.default
    private val sseReader = SseReader(okHttpClient, json)
    private val factory = ProviderFactory(okHttpClient, sseReader, json)

    @Test
    fun `provider factory creates expected client implementation for every provider type`() {
        assertTrue(factory.create(ProviderType.OPENROUTER) is OpenRouterClient)
        assertTrue(factory.create(ProviderType.GROQ) is GroqClient)
        assertTrue(factory.create(ProviderType.GEMINI) is GeminiClient)
        assertTrue(factory.create(ProviderType.OPENAI) is OpenAiClient)
        assertTrue(factory.create(ProviderType.ANTHROPIC) is AnthropicClient)
        assertTrue(factory.create(ProviderType.MISTRAL) is MistralClient)
        assertTrue(factory.create(ProviderType.DEEPSEEK) is DeepSeekClient)
        assertTrue(factory.create(ProviderType.TOGETHER_AI) is TogetherAiClient)
        assertTrue(factory.create(ProviderType.CEREBRAS) is CerebrasClient)
        assertTrue(factory.create(ProviderType.CUSTOM) is CustomProviderClient)

        assertEquals(
            "https://custom.llm.local/v1",
            factory.create(
                AiProviderConfig(
                    type = ProviderType.CUSTOM,
                    baseUrl = "https://custom.llm.local/v1/",
                ),
            ).baseUrl,
        )
    }

    @Test
    fun `openrouter client sets referer title bearer headers and models endpoint`() {
        val client = OpenRouterClient(okHttpClient, sseReader, json)
        val request = client.buildRequest(
            messages = listOf(ChatMessage.user("Hi")),
            model = "openai/gpt-4o-mini",
            config = AiRequestConfig(apiKey = "or-test-key"),
        )

        assertEquals("https://openrouter.ai/api/v1/chat/completions", request.url.toString())
        assertEquals("https://openrouter.ai/api/v1/models", client.getModelsEndpoint())
        assertEquals("Bearer or-test-key", request.header("Authorization"))
        assertEquals(OpenRouterClient.DEFAULT_HTTP_REFERER, request.header("HTTP-Referer"))
        assertEquals("MAXIM", request.header("X-Title"))
    }

    @Test
    fun `anthropic client sets headers extracts system prompt and parses sse events`() {
        val client = AnthropicClient(okHttpClient, sseReader, json)
        val request = client.buildRequest(
            messages = listOf(
                ChatMessage.system("System rule 1"),
                ChatMessage.user("Weather in Paris?"),
                ChatMessage.assistant(
                    content = null,
                    toolCalls = listOf(
                        ToolCall(
                            id = "toolu_1",
                            function = FunctionCall(name = "weather", arguments = "{\"city\":\"Paris\"}"),
                        ),
                    ),
                ),
                ChatMessage.tool(toolCallId = "toolu_1", content = "18C sunny"),
            ),
            model = "claude-sonnet-4-20250514",
            config = AiRequestConfig(
                apiKey = "ant-key",
                maxTokens = 1024,
                tools = listOf(ToolDefinition.function("weather", "Get weather")),
            ),
        )

        assertEquals("https://api.anthropic.com/v1/messages", request.url.toString())
        assertEquals("ant-key", request.header("x-api-key"))
        assertEquals("2023-06-01", request.header("anthropic-version"))
        assertNull(request.header("Authorization"))

        val textChunk = client.parseStreamChunk(
            """data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Sunny"}}""",
        )
        assertEquals("Sunny", textChunk?.contentDelta)

        val endChunk = client.parseStreamChunk(
            """data: {"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":42}}""",
        )
        assertEquals("stop", endChunk?.finishReason)
        assertEquals(42, endChunk?.usage?.completionTokens)

        assertNull(client.parseStreamChunk("""data: {"type":"ping"}"""))
    }

    @Test
    fun `gemini client formats v1beta request and parses sse and models`() {
        val client = GeminiClient(okHttpClient, sseReader, json)
        val request = client.buildRequest(
            messages = listOf(
                ChatMessage.system("You are MAXIM"),
                ChatMessage.user("Summarize"),
            ),
            model = "models/gemini-2.5-flash",
            config = AiRequestConfig(apiKey = "gem-key", stream = true, temperature = 0.2),
        )

        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse",
            request.url.toString(),
        )
        assertEquals("gem-key", request.header("x-goog-api-key"))
        assertNull(request.header("Authorization"))

        val chunk = client.parseStreamChunk(
            """data: {"responseId":"resp_1","modelVersion":"gemini-2.5-flash","candidates":[{"index":0,"content":{"role":"model","parts":[{"text":"Hello!"}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":10,"candidatesTokenCount":5,"totalTokenCount":15}}""",
        )
        assertNotNull(chunk)
        assertEquals("Hello!", chunk?.contentDelta)
        assertEquals("stop", chunk?.finishReason)
        assertEquals(15, chunk?.usage?.totalTokens)

        val models = client.parseModelsResponse(
            """{"models":[{"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","inputTokenLimit":1000000,"outputTokenLimit":65536,"supportedGenerationMethods":["generateContent","streamGenerateContent"]},{"name":"models/text-embedding-004","supportedGenerationMethods":["embedContent"]}]}""",
        )
        assertEquals(1, models.size)
        assertEquals("gemini-2.5-flash", models.first().id)
        assertEquals(1000000, models.first().contextLength)
    }

    @Test
    fun `together ai client parses top level array models response`() {
        val client = TogetherAiClient(okHttpClient, sseReader, json)
        val models = client.parseModelsResponse(
            """[{"id":"meta-llama/Llama-3.3-70B-Instruct-Turbo","display_name":"Llama 3.3 70B","context_length":131072}]""",
        )

        assertEquals(1, models.size)
        assertEquals("Llama 3.3 70B", models.first().name)
        assertEquals(131072, models.first().contextLength)
        assertEquals(ProviderType.TOGETHER_AI, models.first().providerType)
    }

    @Test
    fun `gemini merges consecutive tool responses and clients ignore sse control lines`() {
        val gemini = GeminiClient(okHttpClient, sseReader, json)
        val payload = gemini.toGeminiRequest(
            messages = listOf(
                ChatMessage.assistant(
                    toolCalls = listOf(
                        ToolCall(id = "c1", function = FunctionCall(name = "time", arguments = "{}")),
                        ToolCall(id = "c2", function = FunctionCall(name = "weather", arguments = "{\"city\":\"NYC\"}")),
                    ),
                ),
                ChatMessage.tool(toolCallId = "c1", content = "{\"time\":\"10:00\"}"),
                ChatMessage.tool(toolCallId = "c2", content = "{\"temp\":\"20C\"}"),
            ),
            config = AiRequestConfig(apiKey = "gem-key"),
        )

        assertEquals(2, payload.contents.size)
        assertEquals("model", payload.contents[0].role)
        assertEquals("user", payload.contents[1].role)
        assertEquals(2, payload.contents[1].parts.size)
        assertEquals("time", payload.contents[1].parts[0].functionResponse?.name)
        assertEquals("weather", payload.contents[1].parts[1].functionResponse?.name)

        val openAi = OpenAiClient(okHttpClient, sseReader, json)
        assertNull(openAi.parseStreamChunk("event: ping"))
        assertNull(openAi.parseStreamChunk("data: [DONE]"))
        assertNull(gemini.parseStreamChunk(": keepalive"))
    }
}
