package com.maxim.jarvis.core.network.provider

import com.maxim.jarvis.core.network.di.AiHttpClient
import com.maxim.jarvis.core.network.model.BidiAudioTranscriptionConfig
import com.maxim.jarvis.core.network.model.BidiBlob
import com.maxim.jarvis.core.network.model.BidiClientContent
import com.maxim.jarvis.core.network.model.BidiContent
import com.maxim.jarvis.core.network.model.BidiFunctionCall
import com.maxim.jarvis.core.network.model.BidiFunctionResponse
import com.maxim.jarvis.core.network.model.BidiGenerateContentClientMessage
import com.maxim.jarvis.core.network.model.BidiGenerateContentServerMessage
import com.maxim.jarvis.core.network.model.BidiGenerationConfig
import com.maxim.jarvis.core.network.model.BidiPart
import com.maxim.jarvis.core.network.model.BidiPrebuiltVoiceConfig
import com.maxim.jarvis.core.network.model.BidiRealtimeInput
import com.maxim.jarvis.core.network.model.BidiSetup
import com.maxim.jarvis.core.network.model.BidiSpeechConfig
import com.maxim.jarvis.core.network.model.BidiThinkingConfig
import com.maxim.jarvis.core.network.model.BidiTool
import com.maxim.jarvis.core.network.model.BidiToolResponse
import com.maxim.jarvis.core.network.model.BidiVoiceConfig
import com.maxim.jarvis.core.network.model.GeminiLiveConstants
import com.maxim.jarvis.core.network.model.NetworkJson
import com.maxim.jarvis.core.network.model.ProviderAuthTag
import com.maxim.jarvis.core.network.model.ProviderType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Configuration for opening a Gemini Live `BidiGenerateContent` WebSocket session.
 */
data class GeminiLiveSessionConfig(
    val apiKey: String,
    val modelId: String = GeminiLiveConstants.MODEL_GEMINI_3_8_LIVE,
    val baseUrl: String = ProviderType.GEMINI.defaultBaseUrl,
    val systemInstruction: String = "",
    val responseModalities: List<String> = listOf("AUDIO"),
    val voiceName: String = GeminiLiveConstants.DEFAULT_VOICE_NAME,
    val temperature: Double? = null,
    val maxOutputTokens: Int? = null,
    val responseMimeType: String? = null,
    val responseSchema: JsonObject? = null,
    val tools: List<BidiTool>? = null,
    val enableInputTranscription: Boolean = true,
    val enableOutputTranscription: Boolean = true,
    val thinkingBudget: Int? = null,
)

enum class GeminiLiveConnectionState {
    Disconnected,
    Connecting,
    SetupPending,
    Ready,
    Error,
}

sealed interface GeminiLiveEvent {
    data object Connected : GeminiLiveEvent
    data object SetupComplete : GeminiLiveEvent
    data class TextDelta(val text: String, val isThought: Boolean = false) : GeminiLiveEvent
    data class AudioDelta(val pcmBytes: ByteArray, val mimeType: String, val sampleRateHz: Int) : GeminiLiveEvent
    data class InputTranscript(val text: String, val finished: Boolean) : GeminiLiveEvent
    data class OutputTranscript(val text: String, val finished: Boolean) : GeminiLiveEvent
    data class ToolCallReceived(val functionCalls: List<BidiFunctionCall>) : GeminiLiveEvent
    data class ToolCallCancelled(val ids: List<String>) : GeminiLiveEvent
    data object TurnComplete : GeminiLiveEvent
    data object Interrupted : GeminiLiveEvent
    data class GoAway(val timeLeft: String?) : GeminiLiveEvent
    data class Error(val message: String, val code: String? = null) : GeminiLiveEvent
    data class Disconnected(val code: Int, val reason: String) : GeminiLiveEvent
}

/**
 * WebSocket client implementing Google Gemini's bidirectional `BidiGenerateContent` Live API
 * for `gemini-3.8-live` and compatible native-audio/multimodal live models.
 */
@Singleton
class GeminiLiveClient @Inject constructor(
    @AiHttpClient private val okHttpClient: OkHttpClient,
    private val json: Json = NetworkJson.default,
) {
    private val _connectionState = MutableStateFlow(GeminiLiveConnectionState.Disconnected)
    val connectionState: StateFlow<GeminiLiveConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<GeminiLiveEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<GeminiLiveEvent> = _events.asSharedFlow()

    @Volatile
    private var activeSocket: WebSocket? = null

    fun connect(config: GeminiLiveSessionConfig) {
        require(config.apiKey.isNotBlank()) { "Gemini API key is required for BidiGenerateContent" }
        disconnect(reason = "Reconnecting")

        _connectionState.value = GeminiLiveConnectionState.Connecting
        val wsUrl = buildWebSocketUrl(baseUrl = config.baseUrl, apiKey = config.apiKey)
        val request = Request.Builder()
            .url(wsUrl)
            .header(GeminiClient.HEADER_API_KEY, config.apiKey.trim())
            .tag(ProviderAuthTag::class.java, ProviderAuthTag(ProviderType.GEMINI, config.apiKey))
            .build()

        activeSocket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    Timber.tag(TAG).i("Gemini Live WebSocket opened for %s", config.modelId)
                    _connectionState.value = GeminiLiveConnectionState.SetupPending
                    _events.tryEmit(GeminiLiveEvent.Connected)
                    val setupJson = buildSetupPayload(config)
                    webSocket.send(setupJson)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingFrame(text)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    handleIncomingFrame(bytes.utf8())
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (activeSocket === webSocket) {
                        activeSocket = null
                    }
                    _connectionState.value = GeminiLiveConnectionState.Disconnected
                    _events.tryEmit(GeminiLiveEvent.Disconnected(code, reason))
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (activeSocket === webSocket) {
                        activeSocket = null
                    }
                    val detail = t.message ?: response?.message ?: "Gemini Live WebSocket failure"
                    Timber.tag(TAG).e(t, "Gemini Live WebSocket failed: %s", detail)
                    _connectionState.value = GeminiLiveConnectionState.Error
                    _events.tryEmit(GeminiLiveEvent.Error(detail, response?.code?.toString()))
                }
            },
        )
    }

    fun sendAudioChunk(
        pcm16Bytes: ByteArray,
        sampleRateHz: Int = GeminiLiveConstants.INPUT_AUDIO_SAMPLE_RATE_HZ,
    ): Boolean {
        if (pcm16Bytes.isEmpty()) return false
        val payload = buildRealtimeAudioPayload(
            base64Audio = java.util.Base64.getEncoder().encodeToString(pcm16Bytes),
            sampleRateHz = sampleRateHz,
        )
        return sendRaw(payload)
    }

    fun sendClientText(text: String, turnComplete: Boolean = true): Boolean {
        if (text.isBlank()) return false
        return sendRaw(buildClientTextPayload(text = text, turnComplete = turnComplete))
    }

    fun sendToolResponse(
        callId: String?,
        name: String,
        response: JsonObject,
    ): Boolean {
        val message = BidiGenerateContentClientMessage(
            toolResponse = BidiToolResponse(
                functionResponses = listOf(
                    BidiFunctionResponse(
                        id = callId,
                        name = name,
                        response = response,
                    ),
                ),
            ),
        )
        return sendRaw(json.encodeToString(BidiGenerateContentClientMessage.serializer(), message))
    }

    fun sendActivityStart(): Boolean {
        val message = BidiGenerateContentClientMessage(
            realtimeInput = BidiRealtimeInput(activityStart = buildJsonObject {}),
        )
        return sendRaw(json.encodeToString(BidiGenerateContentClientMessage.serializer(), message))
    }

    fun sendActivityEnd(): Boolean {
        val message = BidiGenerateContentClientMessage(
            realtimeInput = BidiRealtimeInput(activityEnd = buildJsonObject {}),
        )
        return sendRaw(json.encodeToString(BidiGenerateContentClientMessage.serializer(), message))
    }

    fun sendAudioStreamEnd(): Boolean {
        val message = BidiGenerateContentClientMessage(
            realtimeInput = BidiRealtimeInput(audioStreamEnd = true),
        )
        return sendRaw(json.encodeToString(BidiGenerateContentClientMessage.serializer(), message))
    }

    fun disconnect(code: Int = 1000, reason: String = "Client closed") {
        val socket = activeSocket
        activeSocket = null
        socket?.close(code, reason)
        if (_connectionState.value != GeminiLiveConnectionState.Disconnected) {
            _connectionState.value = GeminiLiveConnectionState.Disconnected
        }
    }

    internal fun buildWebSocketUrl(baseUrl: String, apiKey: String): String {
        val trimmedBase = baseUrl.trim().removeSuffix("/")
        val wsBase = when {
            trimmedBase.startsWith("wss://") || trimmedBase.startsWith("ws://") -> trimmedBase
            trimmedBase.startsWith("https://") -> "wss://${trimmedBase.removePrefix("https://")}"
            trimmedBase.startsWith("http://") -> "ws://${trimmedBase.removePrefix("http://")}"
            else -> "wss://generativelanguage.googleapis.com/v1beta"
        }
        val endpoint = if (wsBase.contains("BidiGenerateContent")) {
            wsBase
        } else {
            val hostRoot = wsBase.substringBefore("/v1beta").substringBefore("/v1alpha")
            val apiVersion = if (wsBase.contains("/v1alpha")) "v1alpha" else "v1beta"
            "$hostRoot/ws/google.ai.generativelanguage.$apiVersion.GenerativeService.BidiGenerateContent"
        }
        val separator = if ('?' in endpoint) '&' else '?'
        return "${endpoint}${separator}key=${apiKey.trim()}"
    }

    internal fun buildSetupPayload(config: GeminiLiveSessionConfig): String {
        val normalizedModel = config.modelId.trim().let { raw ->
            if (raw.startsWith("models/")) raw else "models/$raw"
        }
        val speechConfig = if ("AUDIO" in config.responseModalities.map { it.uppercase() }) {
            BidiSpeechConfig(
                voiceConfig = BidiVoiceConfig(
                    prebuiltVoiceConfig = BidiPrebuiltVoiceConfig(
                        voiceName = config.voiceName.ifBlank { GeminiLiveConstants.DEFAULT_VOICE_NAME },
                    ),
                ),
            )
        } else {
            null
        }
        val thinkingConfig = config.thinkingBudget?.let { budget ->
            BidiThinkingConfig(thinkingBudget = budget, includeThoughts = true)
        }
        val generationConfig = BidiGenerationConfig(
            responseModalities = config.responseModalities,
            speechConfig = speechConfig,
            temperature = config.temperature,
            maxOutputTokens = config.maxOutputTokens,
            responseMimeType = config.responseMimeType,
            responseSchema = config.responseSchema,
            thinkingConfig = thinkingConfig,
        )
        val systemContent = config.systemInstruction
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.let { text -> BidiContent(parts = listOf(BidiPart(text = text))) }

        val setup = BidiSetup(
            model = normalizedModel,
            generationConfig = generationConfig,
            systemInstruction = systemContent,
            tools = config.tools?.takeIf { it.isNotEmpty() },
            inputAudioTranscription = if (config.enableInputTranscription) BidiAudioTranscriptionConfig() else null,
            outputAudioTranscription = if (config.enableOutputTranscription) BidiAudioTranscriptionConfig() else null,
        )
        val envelope = BidiGenerateContentClientMessage(setup = setup)
        return json.encodeToString(BidiGenerateContentClientMessage.serializer(), envelope)
    }

    internal fun buildClientTextPayload(text: String, turnComplete: Boolean = true): String {
        val envelope = BidiGenerateContentClientMessage(
            clientContent = BidiClientContent(
                turns = listOf(
                    BidiContent(
                        role = "user",
                        parts = listOf(BidiPart(text = text)),
                    ),
                ),
                turnComplete = turnComplete,
            ),
        )
        return json.encodeToString(BidiGenerateContentClientMessage.serializer(), envelope)
    }

    internal fun buildRealtimeAudioPayload(
        base64Audio: String,
        sampleRateHz: Int = GeminiLiveConstants.INPUT_AUDIO_SAMPLE_RATE_HZ,
    ): String {
        val envelope = BidiGenerateContentClientMessage(
            realtimeInput = BidiRealtimeInput(
                mediaChunks = listOf(
                    BidiBlob(
                        mimeType = "audio/pcm;rate=$sampleRateHz",
                        data = base64Audio,
                    ),
                ),
            ),
        )
        return json.encodeToString(BidiGenerateContentClientMessage.serializer(), envelope)
    }

    internal fun parseServerMessage(rawJson: String): List<GeminiLiveEvent> {
        val message = runCatching {
            json.decodeFromString(BidiGenerateContentServerMessage.serializer(), rawJson)
        }.onFailure { throwable ->
            Timber.tag(TAG).w(throwable, "Failed to parse BidiGenerateContent server frame")
        }.getOrNull() ?: return emptyList()

        val emitted = mutableListOf<GeminiLiveEvent>()

        message.error?.let { err ->
            emitted += GeminiLiveEvent.Error(
                message = err.message ?: "Gemini Live API error",
                code = err.status ?: err.code,
            )
        }

        if (message.setupComplete != null) {
            emitted += GeminiLiveEvent.SetupComplete
        }

        message.toolCall?.functionCalls?.takeIf { it.isNotEmpty() }?.let { calls ->
            emitted += GeminiLiveEvent.ToolCallReceived(calls)
        }

        message.toolCallCancellation?.ids?.takeIf { it.isNotEmpty() }?.let { ids ->
            emitted += GeminiLiveEvent.ToolCallCancelled(ids)
        }

        message.goAway?.let { goAway ->
            emitted += GeminiLiveEvent.GoAway(goAway.timeLeft)
        }

        val serverContent = message.serverContent
        if (serverContent != null) {
            if (serverContent.interrupted) {
                emitted += GeminiLiveEvent.Interrupted
            }

            serverContent.inputTranscription?.text?.takeIf { it.isNotBlank() }?.let { text ->
                emitted += GeminiLiveEvent.InputTranscript(
                    text = text,
                    finished = serverContent.inputTranscription.finished == true,
                )
            }

            serverContent.outputTranscription?.text?.takeIf { it.isNotBlank() }?.let { text ->
                emitted += GeminiLiveEvent.OutputTranscript(
                    text = text,
                    finished = serverContent.outputTranscription.finished == true,
                )
            }

            serverContent.modelTurn?.parts?.forEach { part ->
                part.text?.takeIf { it.isNotEmpty() }?.let { text ->
                    emitted += GeminiLiveEvent.TextDelta(text = text, isThought = part.thought == true)
                }
                part.inlineData?.let { blob ->
                    if (blob.mimeType.startsWith("audio/", ignoreCase = true) && blob.data.isNotBlank()) {
                        val decoded = runCatching {
                            java.util.Base64.getDecoder().decode(blob.data)
                        }.getOrNull()
                        if (decoded != null && decoded.isNotEmpty()) {
                            emitted += GeminiLiveEvent.AudioDelta(
                                pcmBytes = decoded,
                                mimeType = blob.mimeType,
                                sampleRateHz = parseSampleRateHz(blob.mimeType),
                            )
                        }
                    }
                }
            }

            if (serverContent.turnComplete) {
                emitted += GeminiLiveEvent.TurnComplete
            }
        }

        return emitted
    }

    private fun handleIncomingFrame(rawJson: String) {
        val eventsList = parseServerMessage(rawJson)
        for (event in eventsList) {
            when (event) {
                is GeminiLiveEvent.SetupComplete -> {
                    _connectionState.value = GeminiLiveConnectionState.Ready
                }
                is GeminiLiveEvent.Error -> {
                    _connectionState.value = GeminiLiveConnectionState.Error
                }
                else -> Unit
            }
            _events.tryEmit(event)
        }
    }

    private fun sendRaw(payload: String): Boolean {
        val socket = activeSocket ?: return false
        return socket.send(payload)
    }

    private fun parseSampleRateHz(mimeType: String): Int {
        val match = RATE_REGEX.find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return match ?: GeminiLiveConstants.OUTPUT_AUDIO_SAMPLE_RATE_HZ
    }

    companion object {
        private const val TAG = "GeminiLiveClient"
        private val RATE_REGEX = Regex("""rate=(\d+)""")
    }
}
