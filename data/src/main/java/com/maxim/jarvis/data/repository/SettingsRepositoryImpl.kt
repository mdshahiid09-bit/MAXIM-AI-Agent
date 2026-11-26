package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.data.datasource.local.SettingsDataStore
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.ThemeMode
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.model.VoiceConfig
import com.maxim.jarvis.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SettingsRepository {

    override fun observeSettings(): Flow<AppSettings> =
        settingsDataStore.observeSettings().flowOn(ioDispatcher)

    override suspend fun getSettings(): AppSettings = withContext(ioDispatcher) {
        settingsDataStore.getSettings()
    }

    override suspend fun updateSettings(settings: AppSettings) = withContext(ioDispatcher) {
        settingsDataStore.updateSettings(settings)
    }

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) =
        withContext(ioDispatcher) {
            settingsDataStore.updateSettings(transform)
        }

    override suspend fun setThemeMode(themeMode: ThemeMode) = withContext(ioDispatcher) {
        settingsDataStore.setThemeMode(themeMode)
    }

    override suspend fun setActivePersonaId(personaId: String?) = withContext(ioDispatcher) {
        settingsDataStore.setActivePersonaId(personaId)
    }

    override suspend fun setDefaultProviderAndModel(providerId: String?, modelId: String?) =
        withContext(ioDispatcher) {
            settingsDataStore.setDefaultProviderAndModel(providerId, modelId)
        }

    override suspend fun setVoiceConfig(voiceConfig: VoiceConfig) = withContext(ioDispatcher) {
        settingsDataStore.setVoiceConfig(voiceConfig)
    }

    override fun observeUserProfile(): Flow<UserProfile> =
        settingsDataStore.observeUserProfile().flowOn(ioDispatcher)

    override suspend fun getUserProfile(): UserProfile = withContext(ioDispatcher) {
        settingsDataStore.getUserProfile()
    }

    override suspend fun updateUserProfile(profile: UserProfile) = withContext(ioDispatcher) {
        settingsDataStore.updateUserProfile(profile)
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) = withContext(ioDispatcher) {
        settingsDataStore.setOnboardingCompleted(completed)
    }

    override suspend fun resetToDefaults() = withContext(ioDispatcher) {
        settingsDataStore.resetToDefaults()
    }
}
