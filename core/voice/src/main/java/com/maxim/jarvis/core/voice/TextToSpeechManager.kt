package com.maxim.jarvis.core.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.maxim.jarvis.domain.model.VoiceConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Metadata describing an installed Android TTS voice.
 */
data class VoiceInfo(
    val id: String,
    val name: String,
    val locale: String,
    val isNetworkConnectionRequired: Boolean,
    val quality: Int,
)

/**
 * Acoustic and prosody modifiers derived from the assistant's emotional state.
 *
 * Standard Android [TextToSpeech] supports pitch, speech rate, and text-level pause/prosody
 * cues, whereas advanced acoustic effects such as [whisperRequested] or [trembleRequested]
 * depend on engine-specific synthesis and are reported when unsupported.
 */
data class EmotionVoiceModifiers(
    val pitchMultiplier: Float = 1.0f,
    val speedMultiplier: Float = 1.0f,
    val volumeScale: Float = 1.0f,
    val pauseBetweenSentencesMs: Long = 0L,
    val whisperRequested: Boolean = false,
    val trembleRequested: Boolean = false,
)

/**
 * Manages Android [TextToSpeech] initialization, voice selection, emotional prosody modulation,
 * and utterance lifecycle callbacks.
 */
@Singleton
class TextToSpeechManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : TextToSpeech.OnInitListener {

    private var textToSpeech: TextToSpeech? = null
    private val lock = Any()

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<VoiceInfo>> = _availableVoices.asStateFlow()

    private val _capabilityNotice = MutableStateFlow<String?>(null)
    val capabilityNotice: StateFlow<String?> = _capabilityNotice.asStateFlow()

    private var pendingUtterance: PendingUtterance? = null
    private var onUtteranceCompleted: (() -> Unit)? = null

    private data class PendingUtterance(
        val text: String,
        val voiceConfig: VoiceConfig,
        val emotionModifiers: EmotionVoiceModifiers,
        val onDone: (() -> Unit)?,
    )

    init {
        initializeEngine()
    }

    private fun initializeEngine() {
        synchronized(lock) {
            if (textToSpeech == null) {
                textToSpeech = TextToSpeech(context.applicationContext, this)
            }
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Timber.e("TextToSpeech initialization failed with status=%d", status)
            _isInitialized.value = false
            _capabilityNotice.value = "Device Text-to-Speech engine failed to initialize (status $status)."
            return
        }

        val tts = textToSpeech ?: return
        tts.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    onUtteranceCompleted?.invoke()
                    onUtteranceCompleted = null
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    onUtteranceCompleted?.invoke()
                    onUtteranceCompleted = null
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    Timber.w("TTS utterance error (%d) for %s", errorCode, utteranceId)
                    _isSpeaking.value = false
                    onUtteranceCompleted?.invoke()
                    onUtteranceCompleted = null
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    _isSpeaking.value = false
                    onUtteranceCompleted = null
                }
            },
        )

        refreshAvailableVoices(tts)
        _isInitialized.value = true

        pendingUtterance?.let { pending ->
            pendingUtterance = null
            speak(
                text = pending.text,
                voiceConfig = pending.voiceConfig,
                emotionModifiers = pending.emotionModifiers,
                onDone = pending.onDone,
            )
        }
    }

    /**
     * Speaks [text] using [voiceConfig] and [emotionModifiers].
     *
     * Applies pitch, speech rate, voice selection, and prosody pause formatting. If
     * [EmotionVoiceModifiers.whisperRequested] or [EmotionVoiceModifiers.trembleRequested]
     * is set, updates [capabilityNotice] to clarify that Android's standard TTS engine does not
     * natively synthesize whisper or vocal tremble effects.
     */
    fun speak(
        text: String,
        voiceConfig: VoiceConfig = VoiceConfig(),
        emotionModifiers: EmotionVoiceModifiers = EmotionVoiceModifiers(),
        onDone: (() -> Unit)? = null,
    ) {
        val cleanedText = text.trim()
        if (cleanedText.isEmpty()) {
            onDone?.invoke()
            return
        }

        if (!_isInitialized.value) {
            pendingUtterance = PendingUtterance(cleanedText, voiceConfig, emotionModifiers, onDone)
            initializeEngine()
            return
        }

        val tts = textToSpeech ?: return
        val normalized = voiceConfig.normalized()

        val unsupportedEffects = buildList {
            if (emotionModifiers.whisperRequested) add("whisper")
            if (emotionModifiers.trembleRequested) add("tremble")
        }
        _capabilityNotice.value = if (unsupportedEffects.isNotEmpty()) {
            "Device TTS engine does not natively support ${unsupportedEffects.joinToString(" or ")} acoustic effects; applying pitch and pacing modulation instead."
        } else {
            null
        }

        val effectivePitch = (normalized.pitch * emotionModifiers.pitchMultiplier)
            .coerceIn(VoiceConfig.MIN_PITCH, VoiceConfig.MAX_PITCH)
        val effectiveSpeed = (normalized.speed * emotionModifiers.speedMultiplier)
            .coerceIn(VoiceConfig.MIN_SPEED, VoiceConfig.MAX_SPEED)
        val effectiveVolume = (normalized.volume * emotionModifiers.volumeScale).coerceIn(0f, 1f)

        tts.setPitch(effectivePitch)
        tts.setSpeechRate(effectiveSpeed)
        applyVoiceAndLocale(tts, normalized)

        val formattedText = applyProsodyFormatting(cleanedText, emotionModifiers.pauseBetweenSentencesMs)
        val utteranceId = UUID.randomUUID().toString()
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, effectiveVolume)
        }

        onUtteranceCompleted = onDone
        _isSpeaking.value = true
        val result = tts.speak(formattedText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (result == TextToSpeech.ERROR) {
            Timber.e("TextToSpeech.speak failed")
            _isSpeaking.value = false
            onUtteranceCompleted = null
            onDone?.invoke()
        }
    }

    /**
     * Immediately halts any active or queued TTS playback.
     */
    fun stop() {
        pendingUtterance = null
        onUtteranceCompleted = null
        try {
            textToSpeech?.stop()
        } catch (t: Throwable) {
            Timber.w(t, "Error stopping TextToSpeech")
        } finally {
            _isSpeaking.value = false
        }
    }

    /**
     * Shuts down the [TextToSpeech] engine and releases native resources.
     */
    fun shutdown() {
        stop()
        synchronized(lock) {
            try {
                textToSpeech?.shutdown()
            } catch (t: Throwable) {
                Timber.w(t, "Error shutting down TextToSpeech")
            } finally {
                textToSpeech = null
                _isInitialized.value = false
            }
        }
    }

    private fun refreshAvailableVoices(tts: TextToSpeech) {
        val voices = try {
            tts.voices.orEmpty().map { voice ->
                VoiceInfo(
                    id = voice.name,
                    name = voice.name,
                    locale = voice.locale?.toLanguageTag().orEmpty(),
                    isNetworkConnectionRequired = voice.isNetworkConnectionRequired,
                    quality = voice.quality,
                )
            }.sortedBy { it.name }
        } catch (t: Throwable) {
            Timber.w(t, "Unable to enumerate TTS voices")
            emptyList()
        }
        _availableVoices.value = voices
    }

    private fun applyVoiceAndLocale(tts: TextToSpeech, config: VoiceConfig) {
        val requestedLocale = Locale.forLanguageTag(config.language)
        if (requestedLocale.language.isNotBlank()) {
            val langResult = tts.setLanguage(requestedLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                Timber.w("Requested TTS locale %s is not supported on this device", config.language)
            }
        }

        if (config.voiceId != VoiceConfig.DEFAULT_VOICE_ID) {
            val matchingVoice: Voice? = try {
                tts.voices?.firstOrNull { it.name.equals(config.voiceId, ignoreCase = true) }
            } catch (_: Throwable) {
                null
            }
            if (matchingVoice != null) {
                tts.voice = matchingVoice
            }
        }
    }

    internal fun applyProsodyFormatting(text: String, pauseBetweenSentencesMs: Long): String {
        if (pauseBetweenSentencesMs <= 0L) return text
        val pauseMarker = if (pauseBetweenSentencesMs >= 450L) "... " else ", "
        return text
            .replace(Regex("([.!?])\\s+"), "$1$pauseMarker")
            .trim()
    }
}
