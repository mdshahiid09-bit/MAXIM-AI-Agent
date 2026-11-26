package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock

/**
 * Discrete emotional states expressed by MAXIM's persona, voice modulation, and visual orb.
 */
enum class Emotion(
    val displayName: String,
    val valence: Float,
    val arousal: Float,
    val ttsToneTag: String,
) {
    Neutral(displayName = "Neutral", valence = 0.0f, arousal = 0.25f, ttsToneTag = "neutral"),
    Happy(displayName = "Happy", valence = 0.8f, arousal = 0.65f, ttsToneTag = "cheerful"),
    Excited(displayName = "Excited", valence = 0.9f, arousal = 0.9f, ttsToneTag = "excited"),
    Empathetic(displayName = "Empathetic", valence = 0.35f, arousal = 0.35f, ttsToneTag = "empathetic"),
    Calm(displayName = "Calm", valence = 0.4f, arousal = 0.15f, ttsToneTag = "calm"),
    Curious(displayName = "Curious", valence = 0.45f, arousal = 0.55f, ttsToneTag = "curious"),
    Focused(displayName = "Focused", valence = 0.2f, arousal = 0.5f, ttsToneTag = "focused"),
    Confident(displayName = "Confident", valence = 0.65f, arousal = 0.6f, ttsToneTag = "confident"),
    Concerned(displayName = "Concerned", valence = -0.35f, arousal = 0.45f, ttsToneTag = "concerned"),
    Surprised(displayName = "Surprised", valence = 0.25f, arousal = 0.8f, ttsToneTag = "surprised"),
    Playful(displayName = "Playful", valence = 0.75f, arousal = 0.7f, ttsToneTag = "playful"),
    Serious(displayName = "Serious", valence = -0.1f, arousal = 0.4f, ttsToneTag = "serious"),
    Encouraging(displayName = "Encouraging", valence = 0.7f, arousal = 0.55f, ttsToneTag = "encouraging"),
    Apologetic(displayName = "Apologetic", valence = -0.4f, arousal = 0.3f, ttsToneTag = "apologetic"),
    Urgent(displayName = "Urgent", valence = -0.25f, arousal = 0.95f, ttsToneTag = "urgent"),
    Analytical(displayName = "Analytical", valence = 0.1f, arousal = 0.45f, ttsToneTag = "analytical");

    companion object {
        fun fromName(name: String?): Emotion =
            entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: Neutral
    }
}

/**
 * Snapshot of MAXIM's current emotional expression, intensity, and dimensional affect values.
 */
data class EmotionState(
    val primaryEmotion: Emotion = Emotion.Neutral,
    val secondaryEmotion: Emotion? = null,
    val intensity: Float = 0.5f,
    val confidence: Float = 1.0f,
    val valence: Float = primaryEmotion.valence,
    val arousal: Float = primaryEmotion.arousal,
    val updatedAt: Long = Clock.System.now().toEpochMilliseconds(),
) {
    init {
        require(intensity in 0f..1f) { "intensity must be in 0f..1f" }
        require(confidence in 0f..1f) { "confidence must be in 0f..1f" }
        require(valence in -1f..1f) { "valence must be in -1f..1f" }
        require(arousal in 0f..1f) { "arousal must be in 0f..1f" }
    }
}
