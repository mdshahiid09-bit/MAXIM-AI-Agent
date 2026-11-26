package com.maxim.jarvis.core.network

import com.maxim.jarvis.core.network.model.ChatCompletionChunk
import com.maxim.jarvis.core.network.model.ChatCompletionRequest
import com.maxim.jarvis.core.network.model.ChatCompletionResponse
import com.maxim.jarvis.core.network.model.ChatMessage
import com.maxim.jarvis.core.network.model.GithubRelease
import com.maxim.jarvis.core.network.model.ModelListResponse
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.PropertySchema
import com.maxim.jarvis.core.network.model.ProviderType
import com.maxim.jarvis.core.network.model.ToolDefinition
import com.maxim.jarvis.core.network.model.ToolParameters
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSerializationTest {

    private val json = NetworkJson.default

    @Test
    fun `chat completion request serializes snake_case fields and omits nulls`() {
        val request = ChatCompletionRequest(
            model = "gpt-4o",
            messages = listOf(
                ChatMessage.system("Be concise."),
                ChatMessage.user("Hello"),
            ),
            temperature = 0.3,
            maxTokens = 2048,
            stream = true,
            topP = 0.9,
            frequencyPenalty = 0.1,
            presencePenalty = 0.2,
            stop = listOf("END"),
        )

        val serialized = json.encodeToString(ChatCompletionRequest.serializer(), request)
        val obj = json.parseToJsonElement(serialized).jsonObject

        assertEquals("gpt-4o", obj["model"]?.jsonPrimitive?.content)
        assertEquals("2048", obj["max_tokens"]?.jsonPrimitive?.content)
        assertEquals("0.9", obj["top_p"]?.jsonPrimitive?.content)
        assertEquals("0.1", obj["frequency_penalty"]?.jsonPrimitive?.content)
        assertEquals("0.2", obj["presence_penalty"]?.jsonPrimitive?.content)
        assertFalse(obj.containsKey("maxTokens"))
        assertFalse(obj.containsKey("tools"))
    }

    @Test
    fun `chat completion response and chunk deserialize tool calls and usage`() {
        val responseJson = """
            {
              "id": "chatcmpl-1",
              "object": "chat.completion",
              "created": 1700000000,
              "model": "gpt-4o",
              "choices": [
                {
                  "index": 0,
                  "message": {
                    "role": "assistant",
                    "content": null,
                    "tool_calls": [
                      {
                        "id": "call_123",
                        "type": "function",
                        "function": {
                          "name": "get_weather",
                          "arguments": "{\"city\":\"Tokyo\"}"
                        }
                      }
                    ]
                  },
                  "finish_reason": "tool_calls"
                }
              ],
              "usage": {
                "prompt_tokens": 12,
                "completion_tokens": 18,
                "total_tokens": 30
              }
            }
        """.trimIndent()

        val response = json.decodeFromString(ChatCompletionResponse.serializer(), responseJson)
        assertEquals("tool_calls", response.finishReason)
        assertEquals(1, response.toolCalls.size)
        assertEquals("get_weather", response.toolCalls.first().function.name)
        assertEquals("Tokyo", response.toolCalls.first().function.parseArgumentsOrNull(json)?.get("city")?.jsonPrimitive?.content)
        assertEquals(30, response.usage?.totalTokens)

        val chunkJson = """
            {
              "id": "chatcmpl-1",
              "model": "deepseek-reasoner",
              "choices": [
                {
                  "index": 0,
                  "delta": {
                    "reasoning_content": "Thinking...",
                    "content": "Answer"
                  },
                  "finish_reason": "stop"
                }
              ]
            }
        """.trimIndent()

        val chunk = json.decodeFromString(ChatCompletionChunk.serializer(), chunkJson)
        assertEquals("Thinking...", chunk.reasoningDelta)
        assertEquals("Answer", chunk.contentDelta)
        assertTrue(chunk.isFinished)
    }

    @Test
    fun `tool definition builds valid JSON schema`() {
        val tool = ToolDefinition.function(
            name = "search_web",
            description = "Searches the web",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to PropertySchema(type = "string", description = "Search query"),
                ),
                required = listOf("query"),
            ),
        )

        val encoded = json.encodeToString(ToolDefinition.serializer(), tool)
        assertTrue(encoded.contains("\"type\":\"function\""))
        assertTrue(encoded.contains("\"required\":[\"query\"]"))
    }

    @Test
    fun `model list response parses OpenRouter capabilities and pricing`() {
        val modelsJson = """
            {
              "data": [
                {
                  "id": "anthropic/claude-sonnet-4",
                  "name": "Anthropic: Claude Sonnet 4",
                  "context_length": 200000,
                  "pricing": { "prompt": "0.000003", "completion": "0.000015" },
                  "top_provider": { "max_completion_tokens": 16384 },
                  "architecture": { "input_modalities": ["text", "image"] },
                  "supported_parameters": ["tools", "temperature"]
                }
              ]
            }
        """.trimIndent()

        val parsed = json.decodeFromString(ModelListResponse.serializer(), modelsJson)
        val model = parsed.data.first().toModelInfo(ProviderType.OPENROUTER)
        assertEquals("anthropic/claude-sonnet-4", model.id)
        assertEquals(200000, model.contextLength)
        assertEquals(16384, model.maxOutputTokens)
        assertTrue(model.supportsToolCalls)
        assertTrue(model.supportsVision)
        assertEquals(ProviderType.OPENROUTER, model.providerType)
    }

    @Test
    fun `github release extracts normalized version and apk asset`() {
        val releaseJson = """
            {
              "id": 10,
              "tag_name": "v2.4.1",
              "name": "MAXIM v2.4.1",
              "body": "Bug fixes",
              "html_url": "https://github.com/org/maxim/releases/tag/v2.4.1",
              "assets": [
                {
                  "id": 1,
                  "name": "checksums.txt",
                  "size": 128,
                  "browser_download_url": "https://example.com/checksums.txt"
                },
                {
                  "id": 2,
                  "name": "maxim-v2.4.1.apk",
                  "content_type": "application/vnd.android.package-archive",
                  "size": 10485760,
                  "browser_download_url": "https://example.com/maxim-v2.4.1.apk",
                  "digest": "sha256:abcdef123456"
                }
              ]
            }
        """.trimIndent()

        val release = json.decodeFromString(GithubRelease.serializer(), releaseJson)
        assertEquals("2.4.1", release.normalizedVersion)
        val apk = release.findApkAsset()
        assertNotNull(apk)
        assertEquals("maxim-v2.4.1.apk", apk?.name)
        assertEquals("abcdef123456", apk?.sha256Hex)
        assertNull(release.assets.first().sha256Hex)
    }
}
