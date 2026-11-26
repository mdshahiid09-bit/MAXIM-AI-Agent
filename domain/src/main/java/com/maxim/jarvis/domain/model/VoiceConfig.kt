package com.maxim.jarvis.domain.model

/**
 * Text-to-speech and voice assistant synthesis configuration.
 */
data class VoiceConfig(
    val voiceId: String = DEFAULT_VOICE_ID,
    val pitch: Float = DEFAULT_PITCH,
    val speed: Float = DEFAULT_SPEED,
    val volume: Float = DEFAULT_VOLUME,
    val emotionIntensity: Float = DEFAULT_EMOTION_INTENSITY,
    val language: String = DEFAULT_LANGUAGE,
    val wakeWordEnabled: Boolean = false,
    val wakeWord: String = DEFAULT_WAKE_WORD,
    val autoSpeakResponses: Boolean = false,
) {
    /**
     * Returns a copy with acoustic parameters clamped to safe synthesis ranges.
     */
    fun normalized(): VoiceConfig = copy(
        voiceId = voiceId.ifBlank { DEFAULT_VOICE_ID },
        pitch = pitch.coerceIn(MIN_PITCH, MAX_PITCH),
        speed = speed.coerceIn(MIN_SPEED, MAX_SPEED),
        volume = volume.coerceIn(0f, 1f),
        emotionIntensity = emotionIntensity.coerceIn(0f, 1f),
        language = language.ifBlank { DEFAULT_LANGUAGE },
        wakeWord = wakeWord.ifBlank { DEFAULT_WAKE_WORD },
    )

    companion object {
        const val DEFAULT_VOICE_ID = "maxim_default"
        const val DEFAULT_PITCH = 1.0f
        const val DEFAULT_SPEED = 1.0f
        const val DEFAULT_VOLUME = 1.0f
        const val DEFAULT_EMOTION_INTENSITY = 0.5f
        const val DEFAULT_LANGUAGE = "en-US"
        const val DEFAULT_WAKE_WORD = "Maxim"

        const val MIN_PITCH = 0.5f
        const val MAX_PITCH = 2.0f
        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 2.5f
    }
}
