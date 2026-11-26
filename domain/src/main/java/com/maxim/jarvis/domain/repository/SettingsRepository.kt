package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.ThemeMode
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.model.VoiceConfig
import kotlinx.coroutines.flow.Flow

/**
 * Contract for reading and mutating persistent [AppSettings] and [UserProfile] preferences.
 */
interface SettingsRepository {

    fun observeSettings(): Flow<AppSettings>

    suspend fun getSettings(): AppSettings

    suspend fun updateSettings(settings: AppSettings)

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)

    suspend fun setThemeMode(themeMode: ThemeMode)

    suspend fun setActivePersonaId(personaId: String?)

    suspend fun setDefaultProviderAndModel(providerId: String?, modelId: String?)

    suspend fun setVoiceConfig(voiceConfig: VoiceConfig)

    fun observeUserProfile(): Flow<UserProfile>

    suspend fun getUserProfile(): UserProfile

    suspend fun updateUserProfile(profile: UserProfile)

    suspend fun setOnboardingCompleted(completed: Boolean)

    suspend fun resetToDefaults()
}
