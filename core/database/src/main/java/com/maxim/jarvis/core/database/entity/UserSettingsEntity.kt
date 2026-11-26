package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity persisting structured user settings and assistant defaults.
 */
@Entity(tableName = "user_settings")
data class UserSettingsEntity(
    @PrimaryKey
    val id: String = DEFAULT_ID,
    val userName: String = "User",
    val activePersonaId: String? = null,
    val defaultProviderId: String? = null,
    val defaultModelId: String? = null,
    val themeMode: String = THEME_SYSTEM,
    val voiceEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val memoryEnabled: Boolean = true,
    val autoSaveMemory: Boolean = true,
    val streamingEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val telemetryOptIn: Boolean = false,
    val maxContextMessages: Int = 20,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val extraPreferencesJson: String = "{}",
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val DEFAULT_ID = "default"
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
    }
}
