package com.maxim.jarvis.core.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import com.maxim.jarvis.core.common.ApplicationScope
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.network.model.GeminiLiveConstants
import com.maxim.jarvis.core.network.provider.GeminiLiveClient
import com.maxim.jarvis.core.network.provider.GeminiLiveConnectionState
import com.maxim.jarvis.core.network.provider.GeminiLiveEvent
import com.maxim.jarvis.core.network.provider.GeminiLiveSessionConfig
import com.maxim.jarvis.domain.model.ProviderType
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/**
 * Full-duplex live audio session backed by Gemini's `BidiGenerateContent` WebSocket protocol
 * (`gemini-3.8-live` / `gemini-3.8-live-extended-thinking`).
 *
 * Captures 16 kHz PCM16 microphone audio via [AudioRecord] and streams it to [GeminiLiveClient],
 * while playing 24 kHz PCM16 model audio chunks via [AudioTrack] and surfacing live transcripts.
 */
@Singleton
class GeminiLiveVoiceSession @Inject constructor(
    private val geminiLiveClient: GeminiLiveClient,
    private val aiProviderRepository: AiProviderRepository,
    private val modelConfigRepository: ModelConfigRepository,
    private val personaRepository: PersonaRepository,
    private val settingsRepository: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _sessionState = MutableStateFlow(VoiceSessionState.Idle)
    val sessionState: StateFlow<VoiceSessionState> = _sessionState.asStateFlow()

    private val _audioAmplitude = MutableStateFlow(0f)
    val audioAmplitude: StateFlow<Float> = _audioAmplitude.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    private val _lastResponse = MutableStateFlow("")
    val lastResponse: StateFlow<String> = _lastResponse.asStateFlow()

    private val _statusNotice = MutableStateFlow<String?>(null)
    val statusNotice: StateFlow<String?> = _statusNotice.asStateFlow()

    private val _activeModelId = MutableStateFlow(GeminiLiveConstants.MODEL_GEMINI_3_8_LIVE)
    val activeModelId: StateFlow<String> = _activeModelId.asStateFlow()

    private var eventCollectorJob: Job? = null
    private var captureJob: Job? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    private val inputTranscriptBuffer = StringBuilder()
    private val outputTranscriptBuffer = StringBuilder()

    /**
     * Connects to Gemini `BidiGenerateContent` and starts full-duplex microphone streaming.
     * Caller must ensure `Manifest.permission.RECORD_AUDIO` has already been granted.
     */
    suspend fun start(
        preferredModelId: String? = null,
        voiceName: String = GeminiLiveConstants.DEFAULT_VOICE_NAME,
    ): Boolean {
        if (_isActive.value) return true

        val providers = aiProviderRepository.getAll()
        val geminiProvider = providers.firstOrNull { it.type == ProviderType.Gemini }
        val apiKey = geminiProvider?.let {
            aiProviderRepository.getApiKey(it.id) ?: aiProviderRepository.getApiKey(it.type.storageKey)
        } ?: aiProviderRepository.getApiKey(ProviderType.Gemini.storageKey)

        if (apiKey.isNullOrBlank()) {
            _statusNotice.value = "Add your Google Gemini API key in Providers to start a Gemini 3.8 Live session."
            return false
        }

        val resolvedModelId = resolveLiveModelId(geminiProvider?.id, preferredModelId)
        _activeModelId.value = resolvedModelId

        val settings = settingsRepository.getSettings()
        val activePersona = settings.activePersonaId?.let { personaRepository.getById(it) }
        val systemPrompt = activePersona?.systemPrompt.orEmpty().ifBlank {
            "You are MAXIM, a helpful, concise, real-time voice AI assistant."
        }

        inputTranscriptBuffer.clear()
        outputTranscriptBuffer.clear()
        _partialTranscript.value = ""
        _lastResponse.value = ""
        _statusNotice.value = "Connecting to $resolvedModelId via BidiGenerateContent..."
        _isActive.value = true
        _sessionState.value = VoiceSessionState.Processing

        observeLiveEvents()

        geminiLiveClient.connect(
            GeminiLiveSessionConfig(
                apiKey = apiKey,
                modelId = resolvedModelId,
                baseUrl = geminiProvider?.baseUrl ?: ProviderType.Gemini.defaultBaseUrl,
                systemInstruction = systemPrompt,
                responseModalities = listOf("AUDIO"),
                voiceName = voiceName,
            ),
        )
        return true
    }

    fun sendTextPrompt(text: String) {
        if (!_isActive.value || text.isBlank()) return
        _lastTranscript.value = text
        _sessionState.value = VoiceSessionState.Processing
        geminiLiveClient.sendClientText(text = text, turnComplete = true)
    }

    fun stop() {
        _isActive.value = false
        captureJob?.cancel()
        captureJob = null
        eventCollectorJob?.cancel()
        eventCollectorJob = null
        geminiLiveClient.sendAudioStreamEnd()
        geminiLiveClient.disconnect()
        releaseAudioTrack()
        _audioAmplitude.value = 0f
        _sessionState.value = VoiceSessionState.Idle
        _statusNotice.value = null
    }

    private suspend fun resolveLiveModelId(providerId: String?, preferredModelId: String?): String {
        if (!preferredModelId.isNullOrBlank()) return preferredModelId.trim()
        if (!providerId.isNullOrBlank()) {
            val models = modelConfigRepository.getActiveByProvider(providerId)
            val configuredLive = models.firstOrNull {
                it.modelId.contains("live", ignoreCase = true)
            }
            if (configuredLive != null) {
                return configuredLive.modelId
            }
        }
        return GeminiLiveConstants.MODEL_GEMINI_3_8_LIVE
    }

    private fun observeLiveEvents() {
        eventCollectorJob?.cancel()
        eventCollectorJob = scope.launch {
            geminiLiveClient.events.collect { event ->
                when (event) {
                    is GeminiLiveEvent.Connected -> {
                        _statusNotice.value = "Connected. Initializing ${_activeModelId.value}..."
                    }
                    is GeminiLiveEvent.SetupComplete -> {
                        _statusNotice.value = "Gemini 3.8 Live ready (${_activeModelId.value}). Speak naturally."
                        _sessionState.value = VoiceSessionState.Listening
                        startMicrophoneCapture()
                    }
                    is GeminiLiveEvent.InputTranscript -> {
                        inputTranscriptBuffer.append(event.text)
                        val combined = inputTranscriptBuffer.toString().trim()
                        if (event.finished) {
                            _lastTranscript.value = combined
                            _partialTranscript.value = ""
                            inputTranscriptBuffer.clear()
                        } else {
                            _partialTranscript.value = combined
                        }
                    }
                    is GeminiLiveEvent.OutputTranscript -> {
                        outputTranscriptBuffer.append(event.text)
                        _lastResponse.value = outputTranscriptBuffer.toString().trim()
                        if (event.finished) {
                            outputTranscriptBuffer.clear()
                        }
                    }
                    is GeminiLiveEvent.TextDelta -> {
                        if (!event.isThought) {
                            outputTranscriptBuffer.append(event.text)
                            _lastResponse.value = outputTranscriptBuffer.toString().trim()
                        }
                    }
                    is GeminiLiveEvent.AudioDelta -> {
                        _sessionState.value = VoiceSessionState.Speaking
                        _audioAmplitude.value = computeNormalizedRms(event.pcmBytes)
                        playPcmChunk(event.pcmBytes, event.sampleRateHz)
                    }
                    is GeminiLiveEvent.Interrupted -> {
                        flushAudioTrack()
                        outputTranscriptBuffer.clear()
                        _sessionState.value = VoiceSessionState.Listening
                        _audioAmplitude.value = 0.1f
                    }
                    is GeminiLiveEvent.TurnComplete -> {
                        if (outputTranscriptBuffer.isNotEmpty()) {
                            _lastResponse.value = outputTranscriptBuffer.toString().trim()
                            outputTranscriptBuffer.clear()
                        }
                        if (_isActive.value) {
                            _sessionState.value = VoiceSessionState.Listening
                        }
                    }
                    is GeminiLiveEvent.GoAway -> {
                        _statusNotice.value = "Gemini Live session ending soon (${event.timeLeft ?: "reconnect required"})."
                    }
                    is GeminiLiveEvent.Error -> {
                        _statusNotice.value = event.message
                        stop()
                    }
                    is GeminiLiveEvent.Disconnected -> {
                        if (_isActive.value) {
                            _statusNotice.value = event.reason.ifBlank { "Gemini Live session closed." }
                            stop()
                        }
                    }
                    is GeminiLiveEvent.ToolCallReceived,
                    is GeminiLiveEvent.ToolCallCancelled -> Unit
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicrophoneCapture() {
        captureJob?.cancel()
        captureJob = scope.launch(ioDispatcher) {
            val sampleRate = GeminiLiveConstants.INPUT_AUDIO_SAMPLE_RATE_HZ
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(3200)

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer * 2,
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                _statusNotice.value = "Unable to initialize microphone audio stream for Gemini Live."
                stop()
                return@launch
            }

            val chunkBuffer = ByteArray(minBuffer)
            try {
                recorder.startRecording()
                while (isActive && _isActive.value) {
                    val bytesRead = recorder.read(chunkBuffer, 0, chunkBuffer.size)
                    if (bytesRead > 0 &&
                        geminiLiveClient.connectionState.value == GeminiLiveConnectionState.Ready
                    ) {
                        val slice = chunkBuffer.copyOf(bytesRead)
                        if (_sessionState.value == VoiceSessionState.Listening) {
                            _audioAmplitude.value = computeNormalizedRms(slice)
                        }
                        geminiLiveClient.sendAudioChunk(slice, sampleRate)
                    }
                }
            } catch (throwable: Throwable) {
                Timber.tag(TAG).e(throwable, "Gemini Live microphone capture failed")
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }
        }
    }

    private fun playPcmChunk(pcmBytes: ByteArray, sampleRateHz: Int) {
        val track = ensureAudioTrack(sampleRateHz) ?: return
        runCatching {
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                track.play()
            }
            track.write(pcmBytes, 0, pcmBytes.size, AudioTrack.WRITE_BLOCKING)
        }.onFailure { throwable ->
            Timber.tag(TAG).w(throwable, "Failed writing PCM audio chunk to AudioTrack")
        }
    }

    private fun ensureAudioTrack(sampleRateHz: Int): AudioTrack? {
        val existing = audioTrack
        if (existing != null && existing.sampleRate == sampleRateHz) {
            return existing
        }
        releaseAudioTrack()
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)

        val created = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRateHz)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
        audioTrack = created
        return created
    }

    private fun flushAudioTrack() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
        }
    }

    private fun releaseAudioTrack() {
        val track = audioTrack
        audioTrack = null
        if (track != null) {
            runCatching {
                track.pause()
                track.flush()
                track.stop()
            }
            track.release()
        }
    }

    private fun computeNormalizedRms(pcm16Bytes: ByteArray): Float {
        if (pcm16Bytes.size < 2) return 0f
        var sumSquares = 0.0
        var sampleCount = 0
        var i = 0
        while (i + 1 < pcm16Bytes.size) {
            val low = pcm16Bytes[i].toInt() and 0xFF
            val high = pcm16Bytes[i + 1].toInt()
            val sample = (high shl 8) or low
            sumSquares += sample.toDouble() * sample.toDouble()
            sampleCount++
            i += 2
        }
        if (sampleCount == 0) return 0f
        val rms = sqrt(sumSquares / sampleCount) / 32768.0
        return (rms * 4.0).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        private const val TAG = "GeminiLiveVoiceSession"
    }
}
