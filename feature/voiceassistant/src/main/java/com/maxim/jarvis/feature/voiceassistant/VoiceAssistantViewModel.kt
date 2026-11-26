package com.maxim.jarvis.feature.voiceassistant

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.agent.persona.DefaultPersonas
import com.maxim.jarvis.core.agent.persona.EmotionEngine
import com.maxim.jarvis.core.agent.persona.ExpressiveEmotionState
import com.maxim.jarvis.core.agent.persona.PersonaManager
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.permissions.MaximPermission
import com.maxim.jarvis.core.permissions.PermissionManager
import com.maxim.jarvis.core.permissions.PermissionStatus
import com.maxim.jarvis.core.voice.GeminiLiveVoiceSession
import com.maxim.jarvis.core.voice.SpeechRecognizerManager
import com.maxim.jarvis.core.voice.TextToSpeechManager
import com.maxim.jarvis.core.voice.VoiceConversationManager
import com.maxim.jarvis.core.voice.VoiceSessionState
import com.maxim.jarvis.core.voice.WakeWordDetector
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/**
 * Operational phase displayed by the Voice Assistant HUD.
 */
enum class VoiceAssistantPhase(val hudLabel: String) {
    Idle("STANDBY"),
    Listening("LISTENING"),
    Thinking("THINKING"),
    Speaking("SPEAKING"),
}

/**
 * Single voice conversation turn recorded for the in-session transcript drawer.
 */
data class VoiceTranscriptEntry(
    val id: String = UUID.randomUUID().toString(),
    val userText: String,
    val assistantText: String,
    val simulatedEmotionLabel: String? = null,
    val personaName: String,
    val timestampLabel: String,
)

/**
 * Supported speech recognition & TTS language options in the Voice HUD selector.
 */
data class VoiceLanguageOption(
    val tag: String,
    val displayName: String,
)

/**
 * Immutable UI state for [VoiceAssistantScreen].
 */
data class VoiceAssistantUiState(
    val phase: VoiceAssistantPhase = VoiceAssistantPhase.Idle,
    val partialText: String = "",
    val finalText: String = "",
    val responseText: String = "",
    val detectedEmotion: ExpressiveEmotionState? = null,
    val amplitude: Float = 0f,
    val isContinuousMode: Boolean = false,
    val isGeminiLiveMode: Boolean = false,
    val isWakeWordEnabled: Boolean = false,
    val wakeWord: String = Constants.DEFAULT_WAKE_WORD,
    val wakeWordNotice: String? = null,
    val selectedLanguage: String = "en-US",
    val availableLanguages: List<VoiceLanguageOption> = DEFAULT_LANGUAGES,
    val activePersona: Persona = DefaultPersonas.MAXIM,
    val availablePersonas: List<Persona> = DefaultPersonas.all(),
    val hasMicrophonePermission: Boolean = false,
    val micPermissionStatus: PermissionStatus = PermissionStatus.NOT_REQUESTED,
    val isRecognitionAvailable: Boolean = true,
    val isTtsInitialized: Boolean = false,
    val ttsCapabilityNotice: String? = null,
    val statusNotice: String? = null,
    val transcriptHistory: List<VoiceTranscriptEntry> = emptyList(),
) {
    companion object {
        val DEFAULT_LANGUAGES = listOf(
            VoiceLanguageOption(tag = "en-US", displayName = "English (US)"),
            VoiceLanguageOption(tag = "en-IN", displayName = "English (India / Hinglish)"),
            VoiceLanguageOption(tag = "hi-IN", displayName = "Hindi (India)"),
            VoiceLanguageOption(tag = "en-GB", displayName = "English (UK)"),
            VoiceLanguageOption(tag = "es-ES", displayName = "Spanish"),
            VoiceLanguageOption(tag = "fr-FR", displayName = "French"),
            VoiceLanguageOption(tag = "de-DE", displayName = "German"),
            VoiceLanguageOption(tag = "ja-JP", displayName = "Japanese"),
        )
    }
}

/**
 * Coordinates the live voice HUD across [VoiceConversationManager], [SpeechRecognizerManager],
 * [TextToSpeechManager], [PersonaManager], [EmotionEngine], [WakeWordDetector], and [PermissionManager].
 */
@HiltViewModel
class VoiceAssistantViewModel @Inject constructor(
    private val voiceConversationManager: VoiceConversationManager,
    private val geminiLiveVoiceSession: GeminiLiveVoiceSession,
    private val speechRecognizerManager: SpeechRecognizerManager,
    private val textToSpeechManager: TextToSpeechManager,
    private val personaManager: PersonaManager,
    private val emotionEngine: EmotionEngine,
    private val wakeWordDetector: WakeWordDetector,
    private val permissionManager: PermissionManager,
    private val settingsRepository: SettingsRepository,
    private val personaRepository: PersonaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VoiceAssistantUiState(
            hasMicrophonePermission = permissionManager.isGranted(MaximPermission.Microphone),
            micPermissionStatus = permissionManager.getStatus(MaximPermission.Microphone),
            isRecognitionAvailable = speechRecognizerManager.isRecognitionAvailable(),
        ),
    )
    val uiState: StateFlow<VoiceAssistantUiState> = _uiState.asStateFlow()

    private var lastRecordedTurnSignature: String = ""

    init {
        observeVoicePipeline()
        observePersonaAndSettings()
        observeWakeWordEvents()
    }

    private fun observeVoicePipeline() {
        viewModelScope.launch {
            combine(
                voiceConversationManager.sessionState,
                geminiLiveVoiceSession.isActive,
                geminiLiveVoiceSession.sessionState,
            ) { stdState, liveActive, liveState ->
                val effective = if (liveActive) liveState else stdState
                val phase = when (effective) {
                    VoiceSessionState.Idle -> VoiceAssistantPhase.Idle
                    VoiceSessionState.Listening -> VoiceAssistantPhase.Listening
                    VoiceSessionState.Processing -> VoiceAssistantPhase.Thinking
                    VoiceSessionState.Speaking -> VoiceAssistantPhase.Speaking
                }
                liveActive to phase
            }.collect { (liveActive, phase) ->
                _uiState.update { it.copy(isGeminiLiveMode = liveActive, phase = phase) }
            }
        }

        viewModelScope.launch {
            voiceConversationManager.audioAmplitude.collect { amp ->
                if (!geminiLiveVoiceSession.isActive.value) {
                    _uiState.update { it.copy(amplitude = amp) }
                }
            }
        }

        viewModelScope.launch {
            geminiLiveVoiceSession.audioAmplitude.collect { amp ->
                if (geminiLiveVoiceSession.isActive.value) {
                    _uiState.update { it.copy(amplitude = amp) }
                }
            }
        }

        viewModelScope.launch {
            voiceConversationManager.partialTranscript.collect { partial ->
                if (!geminiLiveVoiceSession.isActive.value) {
                    _uiState.update { it.copy(partialText = partial) }
                }
            }
        }

        viewModelScope.launch {
            geminiLiveVoiceSession.partialTranscript.collect { partial ->
                if (geminiLiveVoiceSession.isActive.value) {
                    _uiState.update { it.copy(partialText = partial) }
                }
            }
        }

        viewModelScope.launch {
            voiceConversationManager.lastTranscript.collect { finalText ->
                if (!geminiLiveVoiceSession.isActive.value) {
                    _uiState.update { it.copy(finalText = finalText) }
                }
            }
        }

        viewModelScope.launch {
            geminiLiveVoiceSession.lastTranscript.collect { finalText ->
                if (geminiLiveVoiceSession.isActive.value) {
                    _uiState.update { it.copy(finalText = finalText) }
                }
            }
        }

        viewModelScope.launch {
            voiceConversationManager.lastResponse.collect { response ->
                if (!geminiLiveVoiceSession.isActive.value) {
                    updateResponseAndHistory(response)
                }
            }
        }

        viewModelScope.launch {
            geminiLiveVoiceSession.lastResponse.collect { response ->
                if (geminiLiveVoiceSession.isActive.value) {
                    updateResponseAndHistory(response)
                }
            }
        }

        viewModelScope.launch {
            voiceConversationManager.isContinuousMode.collect { continuous ->
                _uiState.update { it.copy(isContinuousMode = continuous) }
            }
        }

        viewModelScope.launch {
            voiceConversationManager.statusNotice.collect { notice ->
                if (!geminiLiveVoiceSession.isActive.value) {
                    _uiState.update { it.copy(statusNotice = notice) }
                }
            }
        }

        viewModelScope.launch {
            geminiLiveVoiceSession.statusNotice.collect { notice ->
                if (notice != null || geminiLiveVoiceSession.isActive.value) {
                    _uiState.update { it.copy(statusNotice = notice) }
                }
            }
        }

        viewModelScope.launch {
            textToSpeechManager.isInitialized.collect { initialized ->
                _uiState.update { it.copy(isTtsInitialized = initialized) }
            }
        }

        viewModelScope.launch {
            textToSpeechManager.capabilityNotice.collect { notice ->
                _uiState.update { it.copy(ttsCapabilityNotice = notice) }
            }
        }
    }

    private fun updateResponseAndHistory(response: String) {
        val emotionState = if (response.isNotBlank()) {
            emotionEngine.analyzeContext(response)
        } else {
            null
        }
        _uiState.update { state ->
            val updatedHistory = appendTranscriptIfComplete(
                current = state.transcriptHistory,
                userText = state.finalText,
                assistantText = response,
                emotionState = emotionState,
                personaName = state.activePersona.displayName,
                phase = state.phase,
            )
            state.copy(
                responseText = response,
                detectedEmotion = emotionState,
                transcriptHistory = updatedHistory,
            )
        }
    }

    private fun observePersonaAndSettings() {
        viewModelScope.launch {
            personaManager.activePersona.collect { persona ->
                _uiState.update { state ->
                    state.copy(
                        activePersona = persona,
                        selectedLanguage = persona.voiceConfig.language.ifBlank { state.selectedLanguage },
                    )
                }
            }
        }

        viewModelScope.launch {
            personaRepository.observeAll().collectLatest { stored ->
                val merged = if (stored.isNotEmpty()) stored else DefaultPersonas.all()
                _uiState.update { it.copy(availablePersonas = merged) }
            }
        }

        viewModelScope.launch {
            settingsRepository.observeSettings().collectLatest { settings ->
                _uiState.update { state ->
                    state.copy(
                        wakeWord = settings.wakeWord.ifBlank { Constants.DEFAULT_WAKE_WORD },
                    )
                }
            }
        }
    }

    private fun observeWakeWordEvents() {
        viewModelScope.launch {
            wakeWordDetector.isActive.collect { active ->
                _uiState.update { it.copy(isWakeWordEnabled = active) }
            }
        }

        viewModelScope.launch {
            wakeWordDetector.restrictionNotice.collect { notice ->
                _uiState.update { it.copy(wakeWordNotice = notice) }
            }
        }

        viewModelScope.launch {
            wakeWordDetector.wakeWordDetected.collect { detectedWord ->
                _uiState.update {
                    it.copy(statusNotice = "Wake word '$detectedWord' detected. Listening...")
                }
                voiceConversationManager.startPushToTalk(continuous = _uiState.value.isContinuousMode)
            }
        }
    }

    /**
     * Refreshes microphone permission and speech recognition availability state.
     */
    fun refreshPermissionState(activity: Activity? = null) {
        val granted = permissionManager.isGranted(MaximPermission.Microphone)
        val status = permissionManager.getStatus(MaximPermission.Microphone, activity)
        _uiState.update {
            it.copy(
                hasMicrophonePermission = granted,
                micPermissionStatus = status,
                isRecognitionAvailable = speechRecognizerManager.isRecognitionAvailable(),
            )
        }
    }

    /**
     * Marks microphone permission as requested after the runtime permission dialog returns.
     */
    fun onMicrophonePermissionResult(granted: Boolean, activity: Activity? = null) {
        permissionManager.markRequested(MaximPermission.Microphone)
        refreshPermissionState(activity)
        if (granted) {
            _uiState.update { it.copy(statusNotice = null) }
        }
    }

    /**
     * Opens Android's App Details settings screen for microphone permission.
     */
    fun openMicPermissionSettings(activity: Activity? = null) {
        permissionManager.openSettings(MaximPermission.Microphone, activity)
    }

    /**
     * Starts listening on tap or interrupts active speaking/thinking.
     */
    fun onMicTap() {
        if (!permissionManager.isGranted(MaximPermission.Microphone)) {
            refreshPermissionState()
            return
        }

        if (geminiLiveVoiceSession.isActive.value) {
            geminiLiveVoiceSession.stop()
            return
        }

        when (_uiState.value.phase) {
            VoiceAssistantPhase.Idle -> {
                if (wakeWordDetector.isActive.value) {
                    wakeWordDetector.stop()
                }
                voiceConversationManager.startPushToTalk(continuous = _uiState.value.isContinuousMode)
            }
            VoiceAssistantPhase.Listening -> {
                voiceConversationManager.stopPushToTalk()
            }
            VoiceAssistantPhase.Thinking,
            VoiceAssistantPhase.Speaking -> {
                // Voice interruption: immediately halt TTS/processing and start listening.
                voiceConversationManager.interruptSpeaking()
                voiceConversationManager.startPushToTalk(continuous = _uiState.value.isContinuousMode)
            }
        }
    }

    /**
     * Starts push-to-talk capture when the user presses and holds the mic control.
     */
    fun onPushToTalkPress() {
        if (!permissionManager.isGranted(MaximPermission.Microphone)) {
            refreshPermissionState()
            return
        }
        if (_uiState.value.isContinuousMode) return
        if (wakeWordDetector.isActive.value) {
            wakeWordDetector.stop()
        }
        voiceConversationManager.startPushToTalk(continuous = false)
    }

    /**
     * Finishes push-to-talk capture when the user releases the mic control.
     */
    fun onPushToTalkRelease() {
        if (_uiState.value.isContinuousMode) return
        voiceConversationManager.stopPushToTalk()
    }

    /**
     * Immediately interrupts active speech output or cancels an in-flight voice turn.
     */
    fun stopSpeakingOrSession() {
        geminiLiveVoiceSession.stop()
        voiceConversationManager.stopSession()
    }

    /**
     * Toggles full-duplex Gemini 3.8 Live (`BidiGenerateContent`) voice streaming.
     */
    fun toggleGeminiLiveMode() {
        if (!permissionManager.isGranted(MaximPermission.Microphone)) {
            refreshPermissionState()
            return
        }
        if (geminiLiveVoiceSession.isActive.value) {
            geminiLiveVoiceSession.stop()
            return
        }
        if (wakeWordDetector.isActive.value) {
            wakeWordDetector.stop()
        }
        voiceConversationManager.stopSession()
        viewModelScope.launch {
            geminiLiveVoiceSession.start()
        }
    }

    /**
     * Interrupts TTS playback while keeping continuous mode preference intact.
     */
    fun interruptVoice() {
        voiceConversationManager.interruptSpeaking()
    }

    /**
     * Toggles between Push-to-Talk and Continuous foreground listening modes.
     */
    fun toggleContinuousMode() {
        if (!permissionManager.isGranted(MaximPermission.Microphone)) {
            refreshPermissionState()
            return
        }
        val next = !_uiState.value.isContinuousMode
        voiceConversationManager.setContinuousMode(next)
    }

    /**
     * Toggles foreground wake-word detection and surfaces Android background restrictions honestly.
     */
    fun toggleWakeWord() {
        if (!permissionManager.isGranted(MaximPermission.Microphone)) {
            refreshPermissionState()
            return
        }
        if (wakeWordDetector.isActive.value) {
            wakeWordDetector.stop()
        } else {
            if (_uiState.value.phase != VoiceAssistantPhase.Idle) {
                voiceConversationManager.stopSession()
            }
            wakeWordDetector.start(_uiState.value.wakeWord)
        }
    }

    /**
     * Updates the speech recognition and TTS language preference.
     */
    fun selectLanguage(languageTag: String) {
        _uiState.update { it.copy(selectedLanguage = languageTag) }
        viewModelScope.launch {
            val currentSettings = settingsRepository.getSettings()
            settingsRepository.setVoiceConfig(
                currentSettings.toVoiceConfig().copy(language = languageTag),
            )
        }
    }

    /**
     * Switches the active AI persona from the Voice HUD quick switcher.
     */
    fun switchPersona(personaId: String) {
        viewModelScope.launch {
            personaManager.switchPersona(personaId)
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    fun clearTranscript() {
        lastRecordedTurnSignature = ""
        _uiState.update { it.copy(transcriptHistory = emptyList()) }
    }

    private fun appendTranscriptIfComplete(
        current: List<VoiceTranscriptEntry>,
        userText: String,
        assistantText: String,
        emotionState: ExpressiveEmotionState?,
        personaName: String,
        phase: VoiceAssistantPhase,
    ): List<VoiceTranscriptEntry> {
        if (userText.isBlank() || assistantText.isBlank()) return current
        if (phase == VoiceAssistantPhase.Thinking) return current

        val signature = "$userText::$assistantText"
        if (signature == lastRecordedTurnSignature) return current
        lastRecordedTurnSignature = signature

        val entry = VoiceTranscriptEntry(
            userText = userText,
            assistantText = assistantText,
            simulatedEmotionLabel = emotionState?.emotion?.name,
            personaName = personaName,
            timestampLabel = DateTimeUtil.formatTime(DateTimeUtil.nowEpochMillis()),
        )
        return (current + entry).takeLast(50)
    }
}
