package com.maxim.jarvis.core.network

import com.maxim.jarvis.core.network.model.GeminiLiveConstants
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.provider.GeminiClient
import com.maxim.jarvis.core.network.provider.GeminiLiveClient
import com.maxim.jarvis.core.network.provider.GeminiLiveEvent
import com.maxim.jarvis.core.network.provider.GeminiLiveSessionConfig
import com.maxim.jarvis.core.network.streaming.SseReader
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class GeminiLiveClientTest {

    private val json = NetworkJson.default
    private val okHttpClient = OkHttpClient()
    private val liveClient = GeminiLiveClient(okHttpClient = okHttpClient, json = json)

    @Test
    fun `buildWebSocketUrl targets v1beta BidiGenerateContent endpoint`() {
        val url = liveClient.buildWebSocketUrl(
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            apiKey = "test-gem-key",
        )
        assertEquals(
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=test-gem-key",
            url,
        )
    }

    @Test
    fun `buildSetupPayload serializes gemini-3-8-live audio and schema config`() {
        val schema = json.parseToJsonElement(
            """{"type":"OBJECT","properties":{"intent":{"type":"STRING"}}}""",
        ).jsonObject

        val setupJson = liveClient.buildSetupPayload(
            GeminiLiveSessionConfig(
                apiKey = "test-gem-key",
                modelId = GeminiLiveConstants.MODEL_GEMINI_3_8_LIVE,
                systemInstruction = "Be concise.",
                responseModalities = listOf("AUDIO"),
                voiceName = "Puck",
                responseMimeType = "application/json",
                responseSchema = schema,
            ),
        )

        val root = json.parseToJsonElement(setupJson).jsonObject
        val setup = root["setup"]!!.jsonObject
        assertEquals("models/gemini-3.8-live", setup["model"]!!.jsonPrimitive.content)
        val genConfig = setup["generationConfig"]!!.jsonObject
        assertEquals("AUDIO", genConfig["responseModalities"]!!.jsonArray.first().jsonPrimitive.content)
        assertEquals("application/json", genConfig["responseMimeType"]!!.jsonPrimitive.content)
        assertTrue(genConfig["responseSchema"] is JsonObject)
        val voiceName = genConfig["speechConfig"]!!
            .jsonObject["voiceConfig"]!!
            .jsonObject["prebuiltVoiceConfig"]!!
            .jsonObject["voiceName"]!!
            .jsonPrimitive.content
        assertEquals("Puck", voiceName)
    }

    @Test
    fun `buildRealtimeAudioPayload and buildClientTextPayload serialize BidiGenerateContent envelopes`() {
        val pcmBytes = byteArrayOf(1, 2, 3, 4)
        val b64 = Base64.getEncoder().encodeToString(pcmBytes)
        val audioPayload = liveClient.buildRealtimeAudioPayload(b64, sampleRateHz = 16_000)
        val audioRoot = json.parseToJsonElement(audioPayload).jsonObject
        val chunk = audioRoot["realtimeInput"]!!
            .jsonObject["mediaChunks"]!!
            .jsonArray[0].jsonObject
        assertEquals("audio/pcm;rate=16000", chunk["mimeType"]!!.jsonPrimitive.content)
        assertEquals(b64, chunk["data"]!!.jsonPrimitive.content)

        val textPayload = liveClient.buildClientTextPayload("Hello MAXIM", turnComplete = true)
        val textRoot = json.parseToJsonElement(textPayload).jsonObject
        val clientContent = textRoot["clientContent"]!!.jsonObject
        assertEquals(true, clientContent["turnComplete"]!!.jsonPrimitive.content.toBoolean())
        assertEquals(
            "Hello MAXIM",
            clientContent["turns"]!!.jsonArray[0]
                .jsonObject["parts"]!!.jsonArray[0]
                .jsonObject["text"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun `parseServerMessage emits setupComplete audio transcript and turnComplete events`() {
        val rawPcm = byteArrayOf(10, 20, 30, 40)
        val encoded = Base64.getEncoder().encodeToString(rawPcm)
        val frame = """
            {
              "serverContent": {
                "inputTranscription": { "text": "Hey Maxim", "finished": true },
                "outputTranscription": { "text": "Systems online.", "finished": true },
                "modelTurn": {
                  "parts": [
                    { "inlineData": { "mimeType": "audio/pcm;rate=24000", "data": "$encoded" } }
                  ]
                },
                "turnComplete": true
              }
            }
        """.trimIndent()

        val events = liveClient.parseServerMessage(frame)
        assertEquals(4, events.size)
        assertTrue(events[0] is GeminiLiveEvent.InputTranscript)
        assertEquals("Hey Maxim", (events[0] as GeminiLiveEvent.InputTranscript).text)
        assertTrue(events[1] is GeminiLiveEvent.OutputTranscript)
        assertEquals("Systems online.", (events[1] as GeminiLiveEvent.OutputTranscript).text)
        val audioEvent = events[2] as GeminiLiveEvent.AudioDelta
        assertEquals(24_000, audioEvent.sampleRateHz)
        assertArrayEquals(rawPcm, audioEvent.pcmBytes)
        assertTrue(events[3] is GeminiLiveEvent.TurnComplete)
    }

    @Test
    fun `gemini client model discovery retains bidiGenerateContent live models`() {
        val client = GeminiClient(okHttpClient, SseReader(okHttpClient, json), json)
        val models = client.parseModelsResponse(
            """
            {
              "models": [
                {
                  "name": "models/gemini-3.8-live",
                  "displayName": "Gemini 3.8 Live",
                  "inputTokenLimit": 1048576,
                  "outputTokenLimit": 8192,
                  "supportedGenerationMethods": ["bidiGenerateContent"]
                }
              ]
            }
            """.trimIndent(),
        )
        assertEquals(1, models.size)
        assertEquals("gemini-3.8-live", models.first().id)
        assertTrue(models.first().supportsBidiLive)
        assertTrue(models.first().supportsStreaming)
        assertTrue(models.first().supportsToolCalls)
    }
}
