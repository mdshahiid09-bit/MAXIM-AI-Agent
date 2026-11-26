package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock

/**
 * Application color theme preference.
 */
enum class ThemeMode(
    val storageKey: String,
    val displayName: String,
) {
    System("system", "System Default"),
    Light("light", "Light"),
    Dark("dark", "Dark");

    companion object {
        fun fromStorageKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: System
    }
}

/**
 * Comprehensive domain model holding all MAXIM user preferences and behavioral settings.
 */
data class AppSettings(
    val id: String = DEFAULT_ID,
    val userName: String = "User",
    val activePersonaId: String? = null,
    val defaultProviderId: String? = null,
    val defaultModelId: String? = null,
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColorEnabled: Boolean = false,
    val voiceEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakeWord: String = VoiceConfig.DEFAULT_WAKE_WORD,
    val autoSpeakResponses: Boolean = false,
    val memoryEnabled: Boolean = true,
    val autoSaveMemory: Boolean = true,
    val streamingEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val telemetryOptIn: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val allowPreReleaseUpdates: Boolean = false,
    val wifiOnlyDownloads: Boolean = false,
    val maxContextMessages: Int = DEFAULT_MAX_CONTEXT_MESSAGES,
    val speechRate: Float = VoiceConfig.DEFAULT_SPEED,
    val speechPitch: Float = VoiceConfig.DEFAULT_PITCH,
    val voiceVolume: Float = VoiceConfig.DEFAULT_VOLUME,
    val emotionIntensity: Float = VoiceConfig.DEFAULT_EMOTION_INTENSITY,
    val preferredChatMode: ChatMode = ChatMode.General,
    val onboardingCompleted: Boolean = false,
    val extraPreferences: Map<String, String> = emptyMap(),
    val updatedAt: Long = Clock.System.now().toEpochMilliseconds(),
) {
    /**
     * Derives a cohesive [VoiceConfig] from the current voice-related settings.
     */
    fun toVoiceConfig(voiceId: String = VoiceConfig.DEFAULT_VOICE_ID): VoiceConfig = VoiceConfig(
        voiceId = voiceId,
        pitch = speechPitch,
        speed = speechRate,
        volume = voiceVolume,
        emotionIntensity = emotionIntensity,
        wakeWordEnabled = wakeWordEnabled,
        wakeWord = wakeWord,
        autoSpeakResponses = autoSpeakResponses,
    ).normalized()

    companion object {
        const val DEFAULT_ID = "default"
        const val DEFAULT_MAX_CONTEXT_MESSAGES = 20
    }
}
