package com.maxim.jarvis.core.voice

import com.maxim.jarvis.core.common.ApplicationScope
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Emotion
import com.maxim.jarvis.domain.model.VoiceConfig
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.usecase.SendMessageEvent
import com.maxim.jarvis.domain.usecase.SendMessageUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lifecycle state of an interactive voice conversation turn.
 */
enum class VoiceSessionState {
    Idle,
    Listening,
    Processing,
    Speaking,
}

/**
 * Orchestrates end-to-end voice conversations:
 * `Idle -> Listening -> Processing -> Speaking`, connecting [SpeechRecognizerManager],
 * [SendMessageUseCase], and [TextToSpeechManager].
 *
 * Supports push-to-talk, bounded continuous mode (with honest platform restriction notices),
 * and immediate speech interruption.
 */
@Singleton
class VoiceConversationManager @Inject constructor(
    private val speechRecognizerManager: SpeechRecognizerManager,
    private val textToSpeechManager: TextToSpeechManager,
    private val sendMessageUseCase: SendMessageUseCase,
    private val settingsRepository: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _sessionState = MutableStateFlow(VoiceSessionState.Idle)
    val sessionState: StateFlow<VoiceSessionState> = _sessionState.asStateFlow()

    private val _audioAmplitude = MutableStateFlow(0f)
    val audioAmplitude: StateFlow<Float> = _audioAmplitude.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _lastResponse = MutableStateFlow("")
    val lastResponse: StateFlow<String> = _lastResponse.asStateFlow()

    private val _isContinuousMode = MutableStateFlow(false)
    val isContinuousMode: StateFlow<Boolean> = _isContinuousMode.asStateFlow()

    private val _statusNotice = MutableStateFlow<String?>(null)
    val statusNotice: StateFlow<String?> = _statusNotice.asStateFlow()

    private var activeConversationId: String = UUID.randomUUID().toString()
    private var activeTurnJob: Job? = null

    init {
        observeSpeechStreams()
    }

    private fun observeSpeechStreams() {
        scope.launch {
            speechRecognizerManager.rmsLevel.collectLatest { rms ->
                if (_sessionState.value == VoiceSessionState.Listening) {
                    _audioAmplitude.value = rms
                } else if (_sessionState.value == VoiceSessionState.Idle) {
                    _audioAmplitude.value = 0f
                }
            }
        }

        scope.launch {
            speechRecognizerManager.partialResults.collect { partial ->
                if (_sessionState.value == VoiceSessionState.Listening) {
                    _partialTranscript.value = partial
                }
            }
        }

        scope.launch {
            speechRecognizerManager.recognizedText.collect { transcript ->
                if (_sessionState.value == VoiceSessionState.Listening) {
                    _lastTranscript.value = transcript
                    _partialTranscript.value = ""
                    processUserTranscript(transcript)
                }
            }
        }

        scope.launch {
            speechRecognizerManager.error.collect { errorMsg ->
                if (_sessionState.value == VoiceSessionState.Listening) {
                    _statusNotice.value = errorMsg
                    _audioAmplitude.value = 0f
                    _sessionState.value = VoiceSessionState.Idle
                    if (_isContinuousMode.value && !errorMsg.contains("permission", ignoreCase = true)) {
                        scheduleContinuousRestart(delayMs = 1_200L)
                    }
                }
            }
        }
    }

    /**
     * Binds voice turns to an existing [conversationId] thread.
     */
    fun setConversationId(conversationId: String) {
        if (conversationId.isNotBlank()) {
            activeConversationId = conversationId
        }
    }

    /**
     * Starts a push-to-talk listening session. Interrupts active TTS playback if speaking.
     */
    fun startPushToTalk(continuous: Boolean = false) {
        _isContinuousMode.value = continuous
        _statusNotice.value = if (continuous) {
            "Continuous voice mode active while app is in foreground. Android restricts background microphone capture without an active foreground service."
        } else {
            null
        }
        interruptSpeaking()
        startListeningInternal()
    }

    /**
     * Stops listening manually (for push-to-talk release) and waits for final recognition.
     */
    fun stopPushToTalk() {
        if (_sessionState.value == VoiceSessionState.Listening) {
            speechRecognizerManager.stopListening()
        }
    }

    /**
     * Enables or disables continuous conversation mode.
     */
    fun setContinuousMode(enabled: Boolean) {
        _isContinuousMode.value = enabled
        if (enabled) {
            _statusNotice.value =
                "Continuous mode enabled for foreground sessions. Platform policy pauses listening when backgrounded without a microphone foreground service."
            if (_sessionState.value == VoiceSessionState.Idle) {
                startListeningInternal()
            }
        } else {
            _statusNotice.value = null
        }
    }

    /**
     * Interrupts active TTS output or in-flight processing and returns to [VoiceSessionState.Idle].
     */
    fun interruptSpeaking() {
        activeTurnJob?.cancel()
        activeTurnJob = null
        textToSpeechManager.stop()
        _audioAmplitude.value = 0f
        if (_sessionState.value == VoiceSessionState.Speaking ||
            _sessionState.value == VoiceSessionState.Processing
        ) {
            _sessionState.value = VoiceSessionState.Idle
        }
    }

    /**
     * Stops all listening, processing, and speaking and disables continuous mode.
     */
    fun stopSession() {
        _isContinuousMode.value = false
        activeTurnJob?.cancel()
        activeTurnJob = null
        speechRecognizerManager.cancel()
        textToSpeechManager.stop()
        _audioAmplitude.value = 0f
        _partialTranscript.value = ""
        _sessionState.value = VoiceSessionState.Idle
    }

    private fun startListeningInternal() {
        scope.launch {
            val settings = settingsRepository.getSettings()
            val language = settings.toVoiceConfig().language
            _partialTranscript.value = ""
            _sessionState.value = VoiceSessionState.Listening
            speechRecognizerManager.startListening(languageTag = language)
        }
    }

    private fun processUserTranscript(transcript: String) {
        activeTurnJob?.cancel()
        _sessionState.value = VoiceSessionState.Processing
        _audioAmplitude.value = 0.2f

        activeTurnJob = scope.launch {
            val settings = settingsRepository.getSettings()
            val voiceConfig = settings.toVoiceConfig()

            sendMessageUseCase(
                conversationId = activeConversationId,
                content = transcript,
                chatMode = ChatMode.Voice,
            ).collect { event ->
                when (event) {
                    is SendMessageEvent.UserMessageSaved -> Unit
                    is SendMessageEvent.AssistantMessageStreaming -> {
                        _lastResponse.value = event.assistantMessage.content
                    }
                    is SendMessageEvent.Completed -> {
                        val reply = event.assistantMessage.content.trim()
                        _lastResponse.value = reply
                        val modifiers = modifiersForEmotion(
                            emotion = event.assistantMessage.emotion,
                            intensity = settings.emotionIntensity,
                        )
                        speakReply(reply, voiceConfig, modifiers)
                    }
                    is SendMessageEvent.Failed -> {
                        Timber.w("Voice turn failed: %s", event.errorMessage)
                        _statusNotice.value = event.errorMessage
                        _audioAmplitude.value = 0f
                        _sessionState.value = VoiceSessionState.Idle
                    }
                }
            }
        }
    }

    private fun speakReply(
        reply: String,
        voiceConfig: VoiceConfig,
        modifiers: EmotionVoiceModifiers,
    ) {
        if (reply.isBlank()) {
            _audioAmplitude.value = 0f
            _sessionState.value = VoiceSessionState.Idle
            if (_isContinuousMode.value) {
                scheduleContinuousRestart(delayMs = 500L)
            }
            return
        }

        _sessionState.value = VoiceSessionState.Speaking
        _audioAmplitude.value = 0.55f
        textToSpeechManager.speak(
            text = reply,
            voiceConfig = voiceConfig,
            emotionModifiers = modifiers,
            onDone = {
                _audioAmplitude.value = 0f
                _sessionState.value = VoiceSessionState.Idle
                if (_isContinuousMode.value) {
                    scheduleContinuousRestart(delayMs = 500L)
                }
            },
        )
    }

    private fun scheduleContinuousRestart(delayMs: Long) {
        scope.launch {
            delay(delayMs)
            if (_isContinuousMode.value && _sessionState.value == VoiceSessionState.Idle) {
                startListeningInternal()
            }
        }
    }

    internal fun modifiersForEmotion(emotion: Emotion?, intensity: Float): EmotionVoiceModifiers {
        val scale = intensity.coerceIn(0f, 1f)
        return when (emotion) {
            Emotion.Happy, Emotion.Excited, Emotion.Playful -> EmotionVoiceModifiers(
                pitchMultiplier = 1f + 0.12f * scale,
                speedMultiplier = 1f + 0.08f * scale,
            )
            Emotion.Calm, Emotion.Empathetic, Emotion.Apologetic -> EmotionVoiceModifiers(
                pitchMultiplier = 1f - 0.08f * scale,
                speedMultiplier = 1f - 0.08f * scale,
                pauseBetweenSentencesMs = if (scale >= 0.4f) 350L else 0L,
            )
            Emotion.Concerned, Emotion.Serious -> EmotionVoiceModifiers(
                pitchMultiplier = 1f - 0.10f * scale,
                speedMultiplier = 1f - 0.05f * scale,
            )
            Emotion.Urgent -> EmotionVoiceModifiers(
                pitchMultiplier = 1f + 0.08f * scale,
                speedMultiplier = 1f + 0.15f * scale,
            )
            else -> EmotionVoiceModifiers()
        }
    }
}
