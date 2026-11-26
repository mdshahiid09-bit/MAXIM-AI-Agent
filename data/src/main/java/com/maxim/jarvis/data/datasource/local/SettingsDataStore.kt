package com.maxim.jarvis.data.datasource.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.database.converter.Converters
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.ResponseStyle
import com.maxim.jarvis.domain.model.ThemeMode
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.model.VoiceConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    private val preferencesFlow: Flow<Preferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    fun observeSettings(): Flow<AppSettings> = preferencesFlow.map(::mapToAppSettings)

    suspend fun getSettings(): AppSettings = observeSettings().first()

    suspend fun updateSettings(settings: AppSettings) {
        val updatedAt = DateTimeUtil.nowEpochMillis()
        dataStore.edit { prefs ->
            writeAppSettings(prefs, settings.copy(updatedAt = updatedAt))
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val current = mapToAppSettings(prefs)
            val updated = transform(current).copy(updatedAt = DateTimeUtil.nowEpochMillis())
            writeAppSettings(prefs, updated)
        }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        updateSettings { it.copy(themeMode = themeMode) }
    }

    suspend fun setActivePersonaId(personaId: String?) {
        updateSettings { it.copy(activePersonaId = personaId) }
    }

    suspend fun setDefaultProviderAndModel(providerId: String?, modelId: String?) {
        updateSettings {
            it.copy(
                defaultProviderId = providerId,
                defaultModelId = modelId,
            )
        }
    }

    suspend fun setVoiceConfig(voiceConfig: VoiceConfig) {
        val normalized = voiceConfig.normalized()
        updateSettings {
            it.copy(
                speechRate = normalized.speed,
                speechPitch = normalized.pitch,
                voiceVolume = normalized.volume,
                emotionIntensity = normalized.emotionIntensity,
                wakeWordEnabled = normalized.wakeWordEnabled,
                wakeWord = normalized.wakeWord,
                autoSpeakResponses = normalized.autoSpeakResponses,
            )
        }
    }

    fun observeUserProfile(): Flow<UserProfile> = preferencesFlow.map(::mapToUserProfile)

    suspend fun getUserProfile(): UserProfile = observeUserProfile().first()

    suspend fun updateUserProfile(profile: UserProfile) {
        val now = DateTimeUtil.nowEpochMillis()
        dataStore.edit { prefs ->
            prefs[Keys.USER_PROFILE_ID] = profile.id
            prefs[Keys.USER_NAME] = profile.name
            prefs[Keys.PROFILE_PREFERRED_NAME] = profile.preferredName
            val email = profile.email
            if (email != null) {
                prefs[Keys.PROFILE_EMAIL] = email
            } else {
                prefs.remove(Keys.PROFILE_EMAIL)
            }
            val avatarPath = profile.avatarPath
            if (avatarPath != null) {
                prefs[Keys.PROFILE_AVATAR_PATH] = avatarPath
            } else {
                prefs.remove(Keys.PROFILE_AVATAR_PATH)
            }
            prefs[Keys.PROFILE_BIO] = profile.bio
            prefs[Keys.PROFILE_OCCUPATION] = profile.occupation
            prefs[Keys.PROFILE_LANGUAGE] = profile.preferredLanguage
            prefs[Keys.PROFILE_TIMEZONE_ID] = profile.timeZoneId
            prefs[Keys.PROFILE_INTERESTS_JSON] = Converters.encodeStringList(profile.interests)
            prefs[Keys.PROFILE_GOALS_JSON] = Converters.encodeStringList(profile.goals)
            prefs[Keys.PROFILE_COMMUNICATION_STYLE] = profile.communicationStyle.storageKey
            prefs[Keys.ONBOARDING_COMPLETED] = profile.onboardingCompleted
            prefs[Keys.PROFILE_CREATED_AT] = profile.createdAt
            prefs[Keys.PROFILE_UPDATED_AT] = now
            prefs[Keys.SETTINGS_UPDATED_AT] = now
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        val now = DateTimeUtil.nowEpochMillis()
        dataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
            prefs[Keys.SETTINGS_UPDATED_AT] = now
            prefs[Keys.PROFILE_UPDATED_AT] = now
        }
    }

    fun observeGithubRepoConfig(): Flow<Pair<String, String>> = preferencesFlow.map { prefs ->
        val owner = prefs[Keys.GITHUB_OWNER]?.takeIf { it.isNotBlank() }
            ?: Constants.DEFAULT_GITHUB_OWNER
        val repo = prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() }
            ?: Constants.DEFAULT_GITHUB_REPO
        owner to repo
    }

    suspend fun getGithubRepoConfig(): Pair<String, String> = observeGithubRepoConfig().first()

    suspend fun setGithubRepoConfig(owner: String, repo: String) {
        dataStore.edit { prefs ->
            prefs[Keys.GITHUB_OWNER] = owner.ifBlank { Constants.DEFAULT_GITHUB_OWNER }
            prefs[Keys.GITHUB_REPO] = repo.ifBlank { Constants.DEFAULT_GITHUB_REPO }
        }
    }

    fun observeUpdateChannel(): Flow<String> = preferencesFlow.map { prefs ->
        prefs[Keys.UPDATE_CHANNEL]?.takeIf { it.isNotBlank() } ?: DEFAULT_UPDATE_CHANNEL
    }

    suspend fun setUpdateChannel(channel: String) {
        dataStore.edit { prefs ->
            prefs[Keys.UPDATE_CHANNEL] = channel.ifBlank { DEFAULT_UPDATE_CHANNEL }
            prefs[Keys.ALLOW_PRE_RELEASE_UPDATES] = channel.equals("beta", ignoreCase = true) ||
                channel.equals("prerelease", ignoreCase = true)
        }
    }

    suspend fun resetToDefaults() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private fun mapToAppSettings(prefs: Preferences): AppSettings {
        val extraPrefs = Converters.decodeStringMap(prefs[Keys.EXTRA_PREFERENCES_JSON]).toMutableMap()
        extraPrefs.putIfAbsent(
            PREF_KEY_GITHUB_OWNER,
            prefs[Keys.GITHUB_OWNER]?.takeIf { it.isNotBlank() } ?: Constants.DEFAULT_GITHUB_OWNER,
        )
        extraPrefs.putIfAbsent(
            PREF_KEY_GITHUB_REPO,
            prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() } ?: Constants.DEFAULT_GITHUB_REPO,
        )
        extraPrefs.putIfAbsent(
            PREF_KEY_UPDATE_CHANNEL,
            prefs[Keys.UPDATE_CHANNEL]?.takeIf { it.isNotBlank() } ?: DEFAULT_UPDATE_CHANNEL,
        )

        return AppSettings(
            id = prefs[Keys.SETTINGS_ID] ?: AppSettings.DEFAULT_ID,
            userName = prefs[Keys.USER_NAME] ?: "User",
            activePersonaId = prefs[Keys.ACTIVE_PERSONA_ID],
            defaultProviderId = prefs[Keys.DEFAULT_PROVIDER_ID],
            defaultModelId = prefs[Keys.DEFAULT_MODEL_ID],
            themeMode = ThemeMode.fromStorageKey(prefs[Keys.THEME_MODE]),
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: false,
            voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeWord = prefs[Keys.WAKE_WORD] ?: VoiceConfig.DEFAULT_WAKE_WORD,
            autoSpeakResponses = prefs[Keys.AUTO_SPEAK_RESPONSES] ?: false,
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            autoSaveMemory = prefs[Keys.AUTO_SAVE_MEMORY] ?: true,
            streamingEnabled = prefs[Keys.STREAMING_ENABLED] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK_ENABLED] ?: true,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
            telemetryOptIn = prefs[Keys.TELEMETRY_OPT_IN] ?: false,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            allowPreReleaseUpdates = prefs[Keys.ALLOW_PRE_RELEASE_UPDATES] ?: false,
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: false,
            maxContextMessages = prefs[Keys.MAX_CONTEXT_MESSAGES]
                ?: AppSettings.DEFAULT_MAX_CONTEXT_MESSAGES,
            speechRate = prefs[Keys.SPEECH_RATE] ?: VoiceConfig.DEFAULT_SPEED,
            speechPitch = prefs[Keys.SPEECH_PITCH] ?: VoiceConfig.DEFAULT_PITCH,
            voiceVolume = prefs[Keys.VOICE_VOLUME] ?: VoiceConfig.DEFAULT_VOLUME,
            emotionIntensity = prefs[Keys.EMOTION_INTENSITY] ?: VoiceConfig.DEFAULT_EMOTION_INTENSITY,
            preferredChatMode = ChatMode.fromStorageKey(prefs[Keys.PREFERRED_CHAT_MODE]),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            extraPreferences = extraPrefs,
            updatedAt = prefs[Keys.SETTINGS_UPDATED_AT] ?: 0L,
        )
    }

    private fun writeAppSettings(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        settings: AppSettings,
    ) {
        prefs[Keys.SETTINGS_ID] = settings.id
        prefs[Keys.USER_NAME] = settings.userName
        val activePersonaId = settings.activePersonaId
        if (activePersonaId != null) {
            prefs[Keys.ACTIVE_PERSONA_ID] = activePersonaId
        } else {
            prefs.remove(Keys.ACTIVE_PERSONA_ID)
        }
        val defaultProviderId = settings.defaultProviderId
        if (defaultProviderId != null) {
            prefs[Keys.DEFAULT_PROVIDER_ID] = defaultProviderId
        } else {
            prefs.remove(Keys.DEFAULT_PROVIDER_ID)
        }
        val defaultModelId = settings.defaultModelId
        if (defaultModelId != null) {
            prefs[Keys.DEFAULT_MODEL_ID] = defaultModelId
        } else {
            prefs.remove(Keys.DEFAULT_MODEL_ID)
        }
        prefs[Keys.THEME_MODE] = settings.themeMode.storageKey
        prefs[Keys.DYNAMIC_COLOR_ENABLED] = settings.dynamicColorEnabled
        prefs[Keys.VOICE_ENABLED] = settings.voiceEnabled
        prefs[Keys.WAKE_WORD_ENABLED] = settings.wakeWordEnabled
        prefs[Keys.WAKE_WORD] = settings.wakeWord
        prefs[Keys.AUTO_SPEAK_RESPONSES] = settings.autoSpeakResponses
        prefs[Keys.MEMORY_ENABLED] = settings.memoryEnabled
        prefs[Keys.AUTO_SAVE_MEMORY] = settings.autoSaveMemory
        prefs[Keys.STREAMING_ENABLED] = settings.streamingEnabled
        prefs[Keys.HAPTIC_FEEDBACK_ENABLED] = settings.hapticFeedbackEnabled
        prefs[Keys.BIOMETRIC_LOCK_ENABLED] = settings.biometricLockEnabled
        prefs[Keys.TELEMETRY_OPT_IN] = settings.telemetryOptIn
        prefs[Keys.AUTO_CHECK_UPDATES] = settings.autoCheckUpdates
        prefs[Keys.ALLOW_PRE_RELEASE_UPDATES] = settings.allowPreReleaseUpdates
        prefs[Keys.WIFI_ONLY_DOWNLOADS] = settings.wifiOnlyDownloads
        prefs[Keys.MAX_CONTEXT_MESSAGES] = settings.maxContextMessages
        prefs[Keys.SPEECH_RATE] = settings.speechRate
        prefs[Keys.SPEECH_PITCH] = settings.speechPitch
        prefs[Keys.VOICE_VOLUME] = settings.voiceVolume
        prefs[Keys.EMOTION_INTENSITY] = settings.emotionIntensity
        prefs[Keys.PREFERRED_CHAT_MODE] = settings.preferredChatMode.storageKey
        prefs[Keys.ONBOARDING_COMPLETED] = settings.onboardingCompleted
        prefs[Keys.EXTRA_PREFERENCES_JSON] = Converters.encodeStringMap(settings.extraPreferences)
        prefs[Keys.SETTINGS_UPDATED_AT] = settings.updatedAt

        settings.extraPreferences[PREF_KEY_GITHUB_OWNER]?.takeIf { it.isNotBlank() }?.let {
            prefs[Keys.GITHUB_OWNER] = it
        }
        settings.extraPreferences[PREF_KEY_GITHUB_REPO]?.takeIf { it.isNotBlank() }?.let {
            prefs[Keys.GITHUB_REPO] = it
        }
        settings.extraPreferences[PREF_KEY_UPDATE_CHANNEL]?.takeIf { it.isNotBlank() }?.let {
            prefs[Keys.UPDATE_CHANNEL] = it
        }
    }

    private fun mapToUserProfile(prefs: Preferences): UserProfile {
        val userName = prefs[Keys.USER_NAME] ?: "User"
        val createdAt = prefs[Keys.PROFILE_CREATED_AT] ?: 0L
        val updatedAt = prefs[Keys.PROFILE_UPDATED_AT] ?: createdAt
        return UserProfile(
            id = prefs[Keys.USER_PROFILE_ID] ?: UserProfile.DEFAULT_ID,
            name = userName,
            preferredName = prefs[Keys.PROFILE_PREFERRED_NAME] ?: userName,
            email = prefs[Keys.PROFILE_EMAIL],
            avatarPath = prefs[Keys.PROFILE_AVATAR_PATH],
            bio = prefs[Keys.PROFILE_BIO] ?: "",
            occupation = prefs[Keys.PROFILE_OCCUPATION] ?: "",
            preferredLanguage = prefs[Keys.PROFILE_LANGUAGE] ?: "en",
            timeZoneId = prefs[Keys.PROFILE_TIMEZONE_ID] ?: "UTC",
            interests = Converters.decodeStringList(prefs[Keys.PROFILE_INTERESTS_JSON]),
            goals = Converters.decodeStringList(prefs[Keys.PROFILE_GOALS_JSON]),
            communicationStyle = ResponseStyle.fromStorageKey(prefs[Keys.PROFILE_COMMUNICATION_STYLE]),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private object Keys {
        val SETTINGS_ID = stringPreferencesKey("settings_id")
        val USER_NAME = stringPreferencesKey("user_name")
        val ACTIVE_PERSONA_ID = stringPreferencesKey("active_persona_id")
        val DEFAULT_PROVIDER_ID = stringPreferencesKey("default_provider_id")
        val DEFAULT_MODEL_ID = stringPreferencesKey("default_model_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val AUTO_SPEAK_RESPONSES = booleanPreferencesKey("auto_speak_responses")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val AUTO_SAVE_MEMORY = booleanPreferencesKey("auto_save_memory")
        val STREAMING_ENABLED = booleanPreferencesKey("streaming_enabled")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val TELEMETRY_OPT_IN = booleanPreferencesKey("telemetry_opt_in")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val ALLOW_PRE_RELEASE_UPDATES = booleanPreferencesKey("allow_pre_release_updates")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val MAX_CONTEXT_MESSAGES = intPreferencesKey("max_context_messages")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val EMOTION_INTENSITY = floatPreferencesKey("emotion_intensity")
        val PREFERRED_CHAT_MODE = stringPreferencesKey("preferred_chat_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val EXTRA_PREFERENCES_JSON = stringPreferencesKey("extra_preferences_json")
        val SETTINGS_UPDATED_AT = longPreferencesKey("settings_updated_at")

        val GITHUB_OWNER = stringPreferencesKey("github_owner")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val UPDATE_CHANNEL = stringPreferencesKey("update_channel")

        val USER_PROFILE_ID = stringPreferencesKey("user_profile_id")
        val PROFILE_PREFERRED_NAME = stringPreferencesKey("profile_preferred_name")
        val PROFILE_EMAIL = stringPreferencesKey("profile_email")
        val PROFILE_AVATAR_PATH = stringPreferencesKey("profile_avatar_path")
        val PROFILE_BIO = stringPreferencesKey("profile_bio")
        val PROFILE_OCCUPATION = stringPreferencesKey("profile_occupation")
        val PROFILE_LANGUAGE = stringPreferencesKey("profile_language")
        val PROFILE_TIMEZONE_ID = stringPreferencesKey("profile_timezone_id")
        val PROFILE_INTERESTS_JSON = stringPreferencesKey("profile_interests_json")
        val PROFILE_GOALS_JSON = stringPreferencesKey("profile_goals_json")
        val PROFILE_COMMUNICATION_STYLE = stringPreferencesKey("profile_communication_style")
        val PROFILE_CREATED_AT = longPreferencesKey("profile_created_at")
        val PROFILE_UPDATED_AT = longPreferencesKey("profile_updated_at")
    }

    companion object {
        const val PREF_KEY_GITHUB_OWNER = "github_owner"
        const val PREF_KEY_GITHUB_REPO = "github_repo"
        const val PREF_KEY_UPDATE_CHANNEL = "update_channel"
        const val DEFAULT_UPDATE_CHANNEL = "stable"
    }
}
