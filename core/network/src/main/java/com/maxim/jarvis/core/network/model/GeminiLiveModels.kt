package com.maxim.jarvis.core.network.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * Built-in Gemini Multimodal Live API (`BidiGenerateContent`) constants and model identifiers.
 */
object GeminiLiveConstants {
    const val MODEL_GEMINI_3_8_LIVE = "gemini-3.8-live"
    const val MODEL_GEMINI_3_8_LIVE_THINKING = "gemini-3.8-live-extended-thinking"
    const val DEFAULT_WS_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    const val DEFAULT_VOICE_NAME = "Puck"
    const val INPUT_AUDIO_MIME_TYPE = "audio/pcm;rate=16000"
    const val OUTPUT_AUDIO_SAMPLE_RATE_HZ = 24_000
    const val INPUT_AUDIO_SAMPLE_RATE_HZ = 16_000
}

/**
 * Top-level client->server envelope for Gemini Live `BidiGenerateContent`.
 * Exactly one primary field should be populated per WebSocket frame.
 */
@Serializable
data class BidiGenerateContentClientMessage(
    val setup: BidiSetup? = null,
    val clientContent: BidiClientContent? = null,
    val realtimeInput: BidiRealtimeInput? = null,
    val toolResponse: BidiToolResponse? = null,
)

@Serializable
data class BidiSetup(
    val model: String,
    val generationConfig: BidiGenerationConfig? = null,
    val systemInstruction: BidiContent? = null,
    val tools: List<BidiTool>? = null,
    val realtimeInputConfig: BidiRealtimeInputConfig? = null,
    val inputAudioTranscription: BidiAudioTranscriptionConfig? = null,
    val outputAudioTranscription: BidiAudioTranscriptionConfig? = null,
)

@Serializable
data class BidiGenerationConfig(
    val responseModalities: List<String>? = null,
    val speechConfig: BidiSpeechConfig? = null,
    val temperature: Double? = null,
    val maxOutputTokens: Int? = null,
    val topP: Double? = null,
    val responseMimeType: String? = null,
    val responseSchema: JsonObject? = null,
    val responseJsonSchema: JsonObject? = null,
    val thinkingConfig: BidiThinkingConfig? = null,
)

@Serializable
data class BidiThinkingConfig(
    val thinkingBudget: Int? = null,
    val includeThoughts: Boolean? = null,
)

@Serializable
data class BidiSpeechConfig(
    val voiceConfig: BidiVoiceConfig? = null,
)

@Serializable
data class BidiVoiceConfig(
    val prebuiltVoiceConfig: BidiPrebuiltVoiceConfig? = null,
)

@Serializable
data class BidiPrebuiltVoiceConfig(
    val voiceName: String = GeminiLiveConstants.DEFAULT_VOICE_NAME,
)

@Serializable
data class BidiRealtimeInputConfig(
    val automaticActivityDetection: BidiAutomaticActivityDetection? = null,
)

@Serializable
data class BidiAutomaticActivityDetection(
    val disabled: Boolean? = null,
)

@Serializable
class BidiAudioTranscriptionConfig

@Serializable
data class BidiContent(
    val role: String? = null,
    val parts: List<BidiPart> = emptyList(),
)

@Serializable
data class BidiPart(
    val text: String? = null,
    val thought: Boolean? = null,
    val inlineData: BidiBlob? = null,
    val functionCall: BidiFunctionCall? = null,
    val functionResponse: BidiFunctionResponse? = null,
)

@Serializable
data class BidiBlob(
    val mimeType: String,
    val data: String,
)

@Serializable
data class BidiClientContent(
    val turns: List<BidiContent> = emptyList(),
    val turnComplete: Boolean = true,
)

@Serializable
data class BidiRealtimeInput(
    val mediaChunks: List<BidiBlob>? = null,
    val audio: BidiBlob? = null,
    val text: String? = null,
    val activityStart: JsonObject? = null,
    val activityEnd: JsonObject? = null,
    val audioStreamEnd: Boolean? = null,
)

@Serializable
data class BidiToolResponse(
    val functionResponses: List<BidiFunctionResponse>,
)

@Serializable
data class BidiFunctionCall(
    val id: String? = null,
    val name: String,
    val args: JsonObject? = null,
)

@Serializable
data class BidiFunctionResponse(
    val id: String? = null,
    val name: String,
    val response: JsonObject,
)

@Serializable
data class BidiTool(
    val functionDeclarations: List<BidiFunctionDeclaration>,
)

@Serializable
data class BidiFunctionDeclaration(
    val name: String,
    val description: String? = null,
    val parameters: JsonObject? = null,
)

/**
 * Top-level server->client envelope emitted by Gemini Live `BidiGenerateContent`.
 */
@Serializable
data class BidiGenerateContentServerMessage(
    val setupComplete: JsonObject? = null,
    val serverContent: BidiServerContent? = null,
    val toolCall: BidiToolCall? = null,
    val toolCallCancellation: BidiToolCallCancellation? = null,
    val goAway: BidiGoAway? = null,
    val usageMetadata: BidiUsageMetadata? = null,
    val error: ApiErrorDetail? = null,
)

@Serializable
data class BidiServerContent(
    val modelTurn: BidiContent? = null,
    val turnComplete: Boolean = false,
    val generationComplete: Boolean = false,
    val interrupted: Boolean = false,
    val inputTranscription: BidiTranscription? = null,
    val outputTranscription: BidiTranscription? = null,
)

@Serializable
data class BidiTranscription(
    val text: String? = null,
    val finished: Boolean? = null,
)

@Serializable
data class BidiToolCall(
    val functionCalls: List<BidiFunctionCall> = emptyList(),
)

@Serializable
data class BidiToolCallCancellation(
    val ids: List<String> = emptyList(),
)

@Serializable
data class BidiGoAway(
    val timeLeft: String? = null,
)

@Serializable
data class BidiUsageMetadata(
    val promptTokenCount: Int? = null,
    val responseTokenCount: Int? = null,
    val totalTokenCount: Int? = null,
)
