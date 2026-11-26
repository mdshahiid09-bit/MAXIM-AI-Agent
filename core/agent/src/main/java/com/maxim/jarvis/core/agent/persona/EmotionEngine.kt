package com.maxim.jarvis.core.agent.persona

import com.maxim.jarvis.domain.model.Emotion
import com.maxim.jarvis.domain.model.EmotionState
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fine-grained expressive emotions across positive, negative, and situational dimensions.
 */
enum class ExpressiveEmotion(
    val category: EmotionCategory,
    val vocalCue: String?,
    val domainEmotion: Emotion,
    val pitchOffset: Float,
    val speedOffset: Float,
    val volumeOffset: Float,
) {
    // Positive
    Happiness(EmotionCategory.Positive, "Haha!", Emotion.Happy, 0.08f, 0.05f, 0.0f),
    Joy(EmotionCategory.Positive, "Yay!", Emotion.Happy, 0.12f, 0.08f, 0.05f),
    Excitement(EmotionCategory.Positive, "Oh!", Emotion.Excited, 0.16f, 0.14f, 0.08f),
    Laughter(EmotionCategory.Positive, "Haha!", Emotion.Playful, 0.14f, 0.10f, 0.05f),
    Affection(EmotionCategory.Positive, null, Emotion.Empathetic, 0.04f, -0.05f, -0.05f),
    Amazement(EmotionCategory.Positive, "Whoa!", Emotion.Surprised, 0.14f, 0.04f, 0.05f),
    Confidence(EmotionCategory.Positive, null, Emotion.Confident, -0.04f, 0.04f, 0.05f),
    Peace(EmotionCategory.Positive, null, Emotion.Calm, -0.05f, -0.10f, -0.05f),
    Celebration(EmotionCategory.Positive, "Woohoo!", Emotion.Excited, 0.18f, 0.12f, 0.08f),
    Relief(EmotionCategory.Positive, "Phew...", Emotion.Calm, -0.04f, -0.06f, -0.05f),
    Curiosity(EmotionCategory.Positive, "Hmm...", Emotion.Curious, 0.08f, 0.02f, 0.0f),
    Warmth(EmotionCategory.Positive, null, Emotion.Encouraging, 0.05f, -0.04f, 0.0f),

    // Negative
    Sadness(EmotionCategory.Negative, "Sigh...", Emotion.Empathetic, -0.12f, -0.14f, -0.10f),
    Disappointment(EmotionCategory.Negative, "Oh no...", Emotion.Apologetic, -0.10f, -0.10f, -0.08f),
    Loneliness(EmotionCategory.Negative, null, Emotion.Empathetic, -0.10f, -0.12f, -0.10f),
    Worry(EmotionCategory.Negative, "Umm...", Emotion.Concerned, 0.04f, -0.04f, -0.04f),
    Heartbreak(EmotionCategory.Negative, "Sigh...", Emotion.Empathetic, -0.14f, -0.16f, -0.12f),
    Anger(EmotionCategory.Negative, null, Emotion.Urgent, -0.08f, 0.12f, 0.10f),
    Annoyance(EmotionCategory.Negative, "Ugh...", Emotion.Serious, -0.06f, 0.06f, 0.04f),
    Irritation(EmotionCategory.Negative, null, Emotion.Serious, -0.05f, 0.08f, 0.05f),
    Frustration(EmotionCategory.Negative, "Ugh...", Emotion.Concerned, -0.04f, 0.08f, 0.05f),
    Concern(EmotionCategory.Negative, "Hmm...", Emotion.Concerned, -0.06f, -0.06f, -0.02f),

    // Additional
    Surprise(EmotionCategory.Additional, "Oh!", Emotion.Surprised, 0.16f, 0.08f, 0.05f),
    Shock(EmotionCategory.Additional, "Whoa!", Emotion.Surprised, 0.20f, 0.10f, 0.08f),
    Confusion(EmotionCategory.Additional, "Umm...", Emotion.Curious, 0.06f, -0.06f, -0.02f),
    Thinking(EmotionCategory.Additional, "Hmm...", Emotion.Analytical, -0.02f, -0.08f, 0.0f),
    Sleepiness(EmotionCategory.Additional, "Yawn...", Emotion.Calm, -0.12f, -0.18f, -0.15f),
    Boredom(EmotionCategory.Additional, "Sigh...", Emotion.Neutral, -0.08f, -0.12f, -0.08f),
    Shyness(EmotionCategory.Additional, "Umm...", Emotion.Apologetic, 0.06f, -0.08f, -0.10f),
    Awkwardness(EmotionCategory.Additional, "Uh...", Emotion.Apologetic, 0.04f, -0.04f, -0.06f),
    Determination(EmotionCategory.Additional, null, Emotion.Confident, -0.05f, 0.08f, 0.06f),
    Sarcasm(EmotionCategory.Additional, "Heh...", Emotion.Playful, -0.03f, -0.04f, 0.0f),
    Playfulness(EmotionCategory.Additional, "Haha!", Emotion.Playful, 0.10f, 0.06f, 0.02f),
    Empathy(EmotionCategory.Additional, null, Emotion.Empathetic, 0.02f, -0.08f, -0.04f),
}

enum class EmotionCategory {
    Positive,
    Negative,
    Additional,
}

/**
 * Vocal energy tier for expressive TTS modulation.
 */
enum class VocalEnergyLevel(val scale: Float) {
    LOW(0.4f),
    CALM(0.6f),
    NORMAL(1.0f),
    ENERGETIC(1.25f),
    EXTREME(1.5f),
}

/**
 * Rich expressive state produced by [EmotionEngine].
 */
data class ExpressiveEmotionState(
    val emotion: ExpressiveEmotion,
    val energyLevel: VocalEnergyLevel,
    val intensity: Float,
    val vocalCue: String?,
) {
    fun toDomainEmotionState(): EmotionState = EmotionState(
        primaryEmotion = emotion.domainEmotion,
        intensity = intensity.coerceIn(0f, 1f),
    )
}

/**
 * Acoustic adjustments derived from [ExpressiveEmotionState] for TTS synthesis.
 */
data class VoiceModulation(
    val pitchMultiplier: Float,
    val speedMultiplier: Float,
    val volumeScale: Float,
    val vocalCue: String?,
)

/**
 * Analyzes conversational text to infer expressive emotion, energy level, vocal cues,
 * and TTS modulation parameters.
 */
@Singleton
class EmotionEngine @Inject constructor() {

    fun analyzeContext(text: String): ExpressiveEmotionState {
        val normalized = text.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) {
            return ExpressiveEmotionState(
                emotion = ExpressiveEmotion.Thinking,
                energyLevel = VocalEnergyLevel.NORMAL,
                intensity = 0.4f,
                vocalCue = null,
            )
        }

        val matched = matchEmotion(normalized)
        val energy = inferEnergyLevel(normalized, matched)
        val intensity = when (energy) {
            VocalEnergyLevel.LOW -> 0.35f
            VocalEnergyLevel.CALM -> 0.45f
            VocalEnergyLevel.NORMAL -> 0.65f
            VocalEnergyLevel.ENERGETIC -> 0.85f
            VocalEnergyLevel.EXTREME -> 1.0f
        }

        return ExpressiveEmotionState(
            emotion = matched,
            energyLevel = energy,
            intensity = intensity,
            vocalCue = matched.vocalCue,
        )
    }

    fun getVoiceModifiers(emotionState: ExpressiveEmotionState): VoiceModulation {
        val scale = (emotionState.intensity * emotionState.energyLevel.scale).coerceIn(0.2f, 1.5f)
        return VoiceModulation(
            pitchMultiplier = (1.0f + emotionState.emotion.pitchOffset * scale).coerceIn(0.6f, 1.6f),
            speedMultiplier = (1.0f + emotionState.emotion.speedOffset * scale).coerceIn(0.65f, 1.6f),
            volumeScale = (1.0f + emotionState.emotion.volumeOffset * scale).coerceIn(0.6f, 1.0f),
            vocalCue = emotionState.vocalCue,
        )
    }

    private fun matchEmotion(normalized: String): ExpressiveEmotion = when {
        containsAny(normalized, "congrats", "celebrate", "party", "won!", "victory") -> ExpressiveEmotion.Celebration
        containsAny(normalized, "haha", "lol", "funny", "hilarious", "joke") -> ExpressiveEmotion.Laughter
        containsAny(normalized, "love you", "miss you", "sweetheart", "affection", "care about you") -> ExpressiveEmotion.Affection
        containsAny(normalized, "heartbroken", "devastated", "crushed") -> ExpressiveEmotion.Heartbreak
        containsAny(normalized, "lonely", "alone", "nobody") -> ExpressiveEmotion.Loneliness
        containsAny(normalized, "sad", "cry", "upset", "depressed") -> ExpressiveEmotion.Sadness
        containsAny(normalized, "disappointed", "let down", "expected better") -> ExpressiveEmotion.Disappointment
        containsAny(normalized, "worried", "anxious", "nervous", "scared") -> ExpressiveEmotion.Worry
        containsAny(normalized, "furious", "angry", "mad at", "rage") -> ExpressiveEmotion.Anger
        containsAny(normalized, "frustrated", "stuck", "broken again") -> ExpressiveEmotion.Frustration
        containsAny(normalized, "irritated", "annoying", "annoyed") -> ExpressiveEmotion.Irritation
        containsAny(normalized, "ugh", "bothered") -> ExpressiveEmotion.Annoyance
        containsAny(normalized, "concern", "careful", "warning", "risk") -> ExpressiveEmotion.Concern
        containsAny(normalized, "shocked", "unbelievable", "no way!") -> ExpressiveEmotion.Shock
        containsAny(normalized, "wow", "amazing", "incredible", "awesome") -> ExpressiveEmotion.Amazement
        containsAny(normalized, "surprised", "unexpected", "whoa") -> ExpressiveEmotion.Surprise
        containsAny(normalized, "excited", "thrilled", "can't wait", "pumped") -> ExpressiveEmotion.Excitement
        containsAny(normalized, "joy", "delighted", "ecstatic") -> ExpressiveEmotion.Joy
        containsAny(normalized, "happy", "glad", "great", "good news") -> ExpressiveEmotion.Happiness
        containsAny(normalized, "phew", "relieved", "thankfully") -> ExpressiveEmotion.Relief
        containsAny(normalized, "peaceful", "calm", "relaxed", "serene") -> ExpressiveEmotion.Peace
        containsAny(normalized, "confused", "don't understand", "what do you mean", "unclear") -> ExpressiveEmotion.Confusion
        containsAny(normalized, "sleepy", "tired", "exhausted", "yawn") -> ExpressiveEmotion.Sleepiness
        containsAny(normalized, "bored", "boring", "nothing to do") -> ExpressiveEmotion.Boredom
        containsAny(normalized, "shy", "embarrassed", "blush") -> ExpressiveEmotion.Shyness
        containsAny(normalized, "awkward", "weird", "uhh") -> ExpressiveEmotion.Awkwardness
        containsAny(normalized, "sarcastic", "yeah right", "sure...") -> ExpressiveEmotion.Sarcasm
        containsAny(normalized, "tease", "playful", "wink") -> ExpressiveEmotion.Playfulness
        containsAny(normalized, "determined", "let's do this", "focus", "lock in") -> ExpressiveEmotion.Determination
        containsAny(normalized, "confident", "got this", "ready") -> ExpressiveEmotion.Confidence
        containsAny(normalized, "thank you", "appreciate", "kind") -> ExpressiveEmotion.Warmth
        containsAny(normalized, "sorry for you", "understand how you feel", "empathy") -> ExpressiveEmotion.Empathy
        containsAny(normalized, "why", "how does", "curious", "wonder") -> ExpressiveEmotion.Curiosity
        containsAny(normalized, "think", "analyze", "plan", "calculate") -> ExpressiveEmotion.Thinking
        else -> ExpressiveEmotion.Confidence
    }

    private fun inferEnergyLevel(normalized: String, emotion: ExpressiveEmotion): VocalEnergyLevel {
        val exclamations = normalized.count { it == '!' }
        if (exclamations >= 2 || emotion in setOf(ExpressiveEmotion.Celebration, ExpressiveEmotion.Shock, ExpressiveEmotion.Anger)) {
            return VocalEnergyLevel.EXTREME
        }
        if (exclamations == 1 || emotion in setOf(ExpressiveEmotion.Excitement, ExpressiveEmotion.Joy, ExpressiveEmotion.Laughter)) {
            return VocalEnergyLevel.ENERGETIC
        }
        if (emotion in setOf(ExpressiveEmotion.Sleepiness, ExpressiveEmotion.Sadness, ExpressiveEmotion.Heartbreak)) {
            return VocalEnergyLevel.LOW
        }
        if (emotion in setOf(ExpressiveEmotion.Peace, ExpressiveEmotion.Affection, ExpressiveEmotion.Relief)) {
            return VocalEnergyLevel.CALM
        }
        return VocalEnergyLevel.NORMAL
    }

    private fun containsAny(text: String, vararg needles: String): Boolean =
        needles.any { text.contains(it) }
}
