package com.maxim.jarvis.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.notifications.NotificationFilterConfig
import com.maxim.jarvis.core.notifications.NotificationListenerBridge
import com.maxim.jarvis.core.permissions.PermissionManager
import com.maxim.jarvis.core.security.AppLockManager
import com.maxim.jarvis.core.security.AppLockState
import com.maxim.jarvis.core.security.BiometricHelper
import com.maxim.jarvis.core.security.BiometricStatus
import com.maxim.jarvis.core.updates.UpdateFlowState
import com.maxim.jarvis.core.updates.UpdateManager
import com.maxim.jarvis.core.voice.TextToSpeechManager
import com.maxim.jarvis.core.voice.VoiceInfo
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.AutomationAction
import com.maxim.jarvis.domain.model.AutomationRoutine
import com.maxim.jarvis.domain.model.ResponseStyle
import com.maxim.jarvis.domain.model.ThemeMode
import com.maxim.jarvis.domain.model.TriggerType
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.model.VoiceConfig
import com.maxim.jarvis.domain.repository.AutomationRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.repository.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import javax.inject.Inject

/**
 * Disk usage breakdown across MAXIM's local storage directories.
 */
data class StorageStats(
    val cacheBytes: Long = 0L,
    val filesBytes: Long = 0L,
    val databaseBytes: Long = 0L,
    val isCalculating: Boolean = false,
) {
    val totalBytes: Long
        get() = cacheBytes + filesBytes + databaseBytes
}

/**
 * Complete UI state for the Settings hub and all Settings sub-sections.
 */
data class SettingsUiState(
    val isLoading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val userProfile: UserProfile = UserProfile(),
    val appLockState: AppLockState = AppLockState(
        isEnabled = false,
        isLocked = false,
        activeMethod = com.maxim.jarvis.core.security.AppLockMethod.NONE,
        isBiometricEnabled = false,
        hasPin = false,
        hasPassword = false,
        lockTimeoutMs = AppLockManager.DEFAULT_LOCK_TIMEOUT_MS,
    ),
    val biometricStatus: BiometricStatus = BiometricStatus.UNKNOWN,
    val updateFlowState: UpdateFlowState = UpdateFlowState.Idle,
    val availableVoices: List<VoiceInfo> = emptyList(),
    val isTtsSpeaking: Boolean = false,
    val ttsCapabilityNotice: String? = null,
    val notificationFilterConfig: NotificationFilterConfig = NotificationFilterConfig(),
    val routines: List<AutomationRoutine> = emptyList(),
    val storageStats: StorageStats = StorageStats(),
    val searchQuery: String = "",
    val pinnedCategories: Set<String> = emptySet(),
    val recentCategories: List<String> = emptyList(),
    val currentAppVersion: String = "1.0.1",
    val currentVersionCode: Int = 2,
    val shizukuInstalled: Boolean = false,
    val exportedBackupJson: String? = null,
    val snackbarMessage: String? = null,
)

/**
 * ViewModel backing `:feature:settings` hub and all 20 settings categories.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val automationRepository: AutomationRepository,
    private val updateRepository: UpdateRepository,
    val appLockManager: AppLockManager,
    val biometricHelper: BiometricHelper,
    val updateManager: UpdateManager,
    val textToSpeechManager: TextToSpeechManager,
    val notificationListenerBridge: NotificationListenerBridge,
    val permissionManager: PermissionManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        observeState()
        loadDiagnostics()
        refreshStorageStats()
    }

    private fun observeState() {
        viewModelScope.launch {
            combine(
                settingsRepository.observeSettings(),
                settingsRepository.observeUserProfile(),
                appLockManager.lockState,
                updateManager.state,
                automationRepository.observeAllRoutines(),
            ) { settings, profile, lockState, updateState, routines ->
                SettingsSnapshot(
                    settings = settings,
                    profile = profile,
                    lockState = lockState,
                    updateState = updateState,
                    routines = routines,
                )
            }.collect { snap ->
                val pinned = parseCsvSet(snap.settings.extraPreferences[KEY_PINNED_CATEGORIES])
                val recent = parseCsvList(snap.settings.extraPreferences[KEY_RECENT_CATEGORIES])
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        settings = snap.settings,
                        userProfile = snap.profile,
                        appLockState = snap.lockState,
                        biometricStatus = biometricHelper.getStatus(allowDeviceCredential = false),
                        updateFlowState = snap.updateState,
                        routines = snap.routines,
                        pinnedCategories = pinned,
                        recentCategories = recent,
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                textToSpeechManager.availableVoices,
                textToSpeechManager.isSpeaking,
                textToSpeechManager.capabilityNotice,
                notificationListenerBridge.filterConfig,
            ) { voices, isSpeaking, notice, notifConfig ->
                VoiceAndNotifSnapshot(voices, isSpeaking, notice, notifConfig)
            }.collect { snap ->
                _uiState.update { current ->
                    current.copy(
                        availableVoices = snap.voices,
                        isTtsSpeaking = snap.isSpeaking,
                        ttsCapabilityNotice = snap.notice,
                        notificationFilterConfig = snap.notifConfig,
                    )
                }
            }
        }
    }

    private fun loadDiagnostics() {
        viewModelScope.launch(ioDispatcher) {
            val version = runCatching { updateRepository.getCurrentAppVersion() }.getOrDefault("1.0.1")
            val versionCode = runCatching { updateRepository.getCurrentVersionCode() }.getOrDefault(2)
            val shizuku = isPackageInstalled("moe.shizuku.privileged.api")
            _uiState.update {
                it.copy(
                    currentAppVersion = version,
                    currentVersionCode = versionCode,
                    shizukuInstalled = shizuku,
                )
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun togglePinCategory(categoryId: String) {
        viewModelScope.launch {
            settingsRepository.updateSettings { current ->
                val pinned = parseCsvSet(current.extraPreferences[KEY_PINNED_CATEGORIES]).toMutableSet()
                if (!pinned.add(categoryId)) {
                    pinned.remove(categoryId)
                }
                val updatedExtra = current.extraPreferences.toMutableMap()
                updatedExtra[KEY_PINNED_CATEGORIES] = pinned.joinToString(",")
                current.copy(
                    extraPreferences = updatedExtra,
                    updatedAt = DateTimeUtil.nowEpochMillis(),
                )
            }
        }
    }

    fun updateSettings(categoryId: String, transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings { current ->
                val transformed = transform(current)
                val updatedExtra = recordRecentCategory(transformed.extraPreferences, categoryId)
                transformed.copy(
                    extraPreferences = updatedExtra,
                    updatedAt = DateTimeUtil.nowEpochMillis(),
                )
            }
        }
    }

    fun updateExtraPreference(categoryId: String, key: String, value: String) {
        updateSettings(categoryId) { current ->
            val updatedExtra = current.extraPreferences.toMutableMap()
            updatedExtra[key] = value
            current.copy(extraPreferences = updatedExtra)
        }
    }

    fun updateUserProfile(transform: (UserProfile) -> UserProfile) {
        viewModelScope.launch {
            val current = settingsRepository.getUserProfile()
            val updated = transform(current).copy(updatedAt = DateTimeUtil.nowEpochMillis())
            settingsRepository.updateUserProfile(updated)
            settingsRepository.updateSettings { settings ->
                settings.copy(
                    userName = updated.preferredName.ifBlank { updated.name },
                    extraPreferences = recordRecentCategory(
                        settings.extraPreferences,
                        SettingsCategoryId.PERSONAL_INFO,
                    ),
                    updatedAt = DateTimeUtil.nowEpochMillis(),
                )
            }
            showSnackbar("Personal profile saved")
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(themeMode)
            markCategoryRecent(SettingsCategoryId.APPEARANCE)
        }
    }

    fun setVoiceConfig(voiceConfig: VoiceConfig) {
        viewModelScope.launch {
            val normalized = voiceConfig.normalized()
            settingsRepository.setVoiceConfig(normalized)
            updateExtraPreference(SettingsCategoryId.VOICE, EXTRA_VOICE_ID, normalized.voiceId)
            updateExtraPreference(SettingsCategoryId.LANGUAGE, EXTRA_TTS_LANGUAGE, normalized.language)
        }
    }

    fun previewVoice(sampleText: String = "Hello, I am MAXIM. Systems are online and ready.") {
        val settings = _uiState.value.settings
        val voiceId = settings.extraPreferences[EXTRA_VOICE_ID] ?: VoiceConfig.DEFAULT_VOICE_ID
        val language = settings.extraPreferences[EXTRA_TTS_LANGUAGE] ?: VoiceConfig.DEFAULT_LANGUAGE
        val config = settings.toVoiceConfig(voiceId).copy(language = language).normalized()
        textToSpeechManager.speak(text = sampleText, voiceConfig = config)
    }

    fun stopVoicePreview() {
        textToSpeechManager.stop()
    }

    // Security & App Lock
    fun setPinLock(pin: String): Boolean {
        return try {
            appLockManager.setPin(pin)
            viewModelScope.launch { markCategoryRecent(SettingsCategoryId.SECURITY) }
            showSnackbar("PIN lock configured")
            true
        } catch (t: IllegalArgumentException) {
            showSnackbar(t.message ?: "Invalid PIN")
            false
        }
    }

    fun setPasswordLock(password: String): Boolean {
        return try {
            appLockManager.setPasswordLock(password)
            viewModelScope.launch { markCategoryRecent(SettingsCategoryId.SECURITY) }
            showSnackbar("Password lock configured")
            true
        } catch (t: IllegalArgumentException) {
            showSnackbar(t.message ?: "Invalid password")
            false
        }
    }

    fun setBiometricLock(enabled: Boolean) {
        appLockManager.setBiometricLock(enabled)
        updateSettings(SettingsCategoryId.SECURITY) { it.copy(biometricLockEnabled = enabled) }
        showSnackbar(if (enabled) "Biometric unlock enabled" else "Biometric unlock disabled")
    }

    fun setLockTimeoutMs(timeoutMs: Long) {
        appLockManager.setLockTimeoutMs(timeoutMs)
        viewModelScope.launch { markCategoryRecent(SettingsCategoryId.SECURITY) }
    }

    fun clearAllLocks() {
        appLockManager.clearAllLocks()
        updateSettings(SettingsCategoryId.SECURITY) { it.copy(biometricLockEnabled = false) }
        showSnackbar("App lock disabled")
    }

    // Notifications & Automation
    fun setNotificationAllowedPackages(packages: Set<String>) {
        notificationListenerBridge.setAllowedPackages(packages)
        updateExtraPreference(
            SettingsCategoryId.NOTIFICATIONS,
            EXTRA_NOTIF_ALLOWED_PACKAGES,
            packages.joinToString(","),
        )
    }

    fun setQuietHours(startHour: Int?, endHour: Int?) {
        notificationListenerBridge.setQuietHours(startHour, endHour)
        updateSettings(SettingsCategoryId.NOTIFICATIONS) { current ->
            val map = current.extraPreferences.toMutableMap()
            if (startHour == null) map.remove(EXTRA_QUIET_START) else map[EXTRA_QUIET_START] = startHour.toString()
            if (endHour == null) map.remove(EXTRA_QUIET_END) else map[EXTRA_QUIET_END] = endHour.toString()
            current.copy(extraPreferences = map)
        }
    }

    fun setSensitiveRedaction(enabled: Boolean) {
        notificationListenerBridge.setSensitiveRedactionEnabled(enabled)
        updateExtraPreference(SettingsCategoryId.NOTIFICATIONS, EXTRA_NOTIF_REDACT, enabled.toString())
    }

    fun setIgnoreOngoingNotifications(ignore: Boolean) {
        notificationListenerBridge.setIgnoreOngoing(ignore)
        updateExtraPreference(SettingsCategoryId.NOTIFICATIONS, EXTRA_NOTIF_IGNORE_ONGOING, ignore.toString())
    }

    fun saveRoutine(routine: AutomationRoutine) {
        viewModelScope.launch {
            val existing = automationRepository.getRoutineById(routine.id)
            if (existing == null) {
                automationRepository.saveRoutine(routine)
                showSnackbar("Routine \"${routine.name}\" created")
            } else {
                automationRepository.updateRoutine(routine)
                showSnackbar("Routine \"${routine.name}\" updated")
            }
            markCategoryRecent(SettingsCategoryId.AUTOMATION)
        }
    }

    fun toggleRoutine(id: String, enabled: Boolean) {
        viewModelScope.launch {
            automationRepository.setRoutineEnabled(id, enabled)
            markCategoryRecent(SettingsCategoryId.AUTOMATION)
        }
    }

    fun deleteRoutine(id: String) {
        viewModelScope.launch {
            automationRepository.deleteRoutineById(id)
            markCategoryRecent(SettingsCategoryId.AUTOMATION)
            showSnackbar("Routine deleted")
        }
    }

    // Updates
    fun checkForUpdates() {
        viewModelScope.launch {
            updateManager.checkForUpdates()
        }
    }

    fun downloadUpdate(updateInfo: UpdateInfo) {
        updateManager.downloadAndPrepareUpdate(updateInfo)
    }

    // Data & Storage
    fun refreshStorageStats() {
        viewModelScope.launch(ioDispatcher) {
            _uiState.update { it.copy(storageStats = it.storageStats.copy(isCalculating = true)) }
            val cacheBytes = calculateDirectorySize(context.cacheDir)
            val filesBytes = calculateDirectorySize(context.filesDir)
            val dbFile = context.getDatabasePath(Constants.DATABASE_NAME)
            val dbWal = File("${dbFile.absolutePath}-wal")
            val dbShm = File("${dbFile.absolutePath}-shm")
            val databaseBytes = (if (dbFile.exists()) dbFile.length() else 0L) +
                (if (dbWal.exists()) dbWal.length() else 0L) +
                (if (dbShm.exists()) dbShm.length() else 0L)

            _uiState.update {
                it.copy(
                    storageStats = StorageStats(
                        cacheBytes = cacheBytes,
                        filesBytes = filesBytes,
                        databaseBytes = databaseBytes,
                        isCalculating = false,
                    ),
                )
            }
        }
    }

    fun clearCache() {
        viewModelScope.launch(ioDispatcher) {
            deleteDirectoryContents(context.cacheDir)
            refreshStorageStats()
            showSnackbar("Application cache cleared")
        }
    }

    /**
     * Serializes settings, user profile, and automation routines into JSON.
     * Security guarantee: API keys stored in SecureStorage are NEVER included.
     */
    fun exportBackupJson() {
        viewModelScope.launch(ioDispatcher) {
            try {
                val settings = settingsRepository.getSettings()
                val profile = settingsRepository.getUserProfile()
                val routines = _uiState.value.routines

                val root = JSONObject().apply {
                    put("format", "maxim_backup_v1")
                    put("exportedAt", DateTimeUtil.nowEpochMillis())
                    put("containsApiKeys", false)
                    put(
                        "userProfile",
                        JSONObject().apply {
                            put("name", profile.name)
                            put("preferredName", profile.preferredName)
                            put("email", profile.email ?: JSONObject.NULL)
                            put("bio", profile.bio)
                            put("occupation", profile.occupation)
                            put("preferredLanguage", profile.preferredLanguage)
                            put("timeZoneId", profile.timeZoneId)
                            put("communicationStyle", profile.communicationStyle.storageKey)
                            put("interests", JSONArray(profile.interests))
                            put("goals", JSONArray(profile.goals))
                        },
                    )
                    put(
                        "appSettings",
                        JSONObject().apply {
                            put("userName", settings.userName)
                            put("themeMode", settings.themeMode.storageKey)
                            put("dynamicColorEnabled", settings.dynamicColorEnabled)
                            put("voiceEnabled", settings.voiceEnabled)
                            put("wakeWordEnabled", settings.wakeWordEnabled)
                            put("wakeWord", settings.wakeWord)
                            put("autoSpeakResponses", settings.autoSpeakResponses)
                            put("memoryEnabled", settings.memoryEnabled)
                            put("autoSaveMemory", settings.autoSaveMemory)
                            put("streamingEnabled", settings.streamingEnabled)
                            put("hapticFeedbackEnabled", settings.hapticFeedbackEnabled)
                            put("autoCheckUpdates", settings.autoCheckUpdates)
                            put("allowPreReleaseUpdates", settings.allowPreReleaseUpdates)
                            put("wifiOnlyDownloads", settings.wifiOnlyDownloads)
                            put("maxContextMessages", settings.maxContextMessages)
                            put("speechRate", settings.speechRate.toDouble())
                            put("speechPitch", settings.speechPitch.toDouble())
                            put("voiceVolume", settings.voiceVolume.toDouble())
                            put("emotionIntensity", settings.emotionIntensity.toDouble())
                            val extraObj = JSONObject()
                            settings.extraPreferences.forEach { (k, v) ->
                                // Extra guard: never serialize anything resembling an api key/secret/token.
                                if (!k.contains("key", ignoreCase = true) &&
                                    !k.contains("secret", ignoreCase = true) &&
                                    !k.contains("token", ignoreCase = true)
                                ) {
                                    extraObj.put(k, v)
                                }
                            }
                            put("extraPreferences", extraObj)
                        },
                    )
                    val routinesArray = JSONArray()
                    routines.forEach { routine ->
                        routinesArray.put(
                            JSONObject().apply {
                                put("id", routine.id)
                                put("name", routine.name)
                                put("description", routine.description)
                                put("isEnabled", routine.isEnabled)
                                put("triggerType", routine.triggerType.storageKey)
                                put("triggerConfig", JSONObject(routine.triggerConfig))
                                val actionsArr = JSONArray()
                                routine.actions.forEach { action ->
                                    actionsArr.put(
                                        JSONObject().apply {
                                            put("id", action.id)
                                            put("type", action.type)
                                            put("parameters", JSONObject(action.parameters))
                                        },
                                    )
                                }
                                put("actions", actionsArr)
                            },
                        )
                    }
                    put("routines", routinesArray)
                }

                _uiState.update {
                    it.copy(
                        exportedBackupJson = root.toString(2),
                        snackbarMessage = "Backup JSON generated (API keys excluded)",
                    )
                }
            } catch (t: Throwable) {
                Timber.e(t, "Failed to export backup JSON")
                showSnackbar("Export failed: ${t.message}")
            }
        }
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch(ioDispatcher) {
            try {
                val root = JSONObject(rawJson.trim())
                if (root.optString("format") != "maxim_backup_v1") {
                    showSnackbar("Unsupported backup format")
                    return@launch
                }

                root.optJSONObject("userProfile")?.let { p ->
                    val currentProfile = settingsRepository.getUserProfile()
                    val interests = p.optJSONArray("interests")?.let { arr ->
                        List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
                    } ?: currentProfile.interests
                    val goals = p.optJSONArray("goals")?.let { arr ->
                        List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
                    } ?: currentProfile.goals

                    settingsRepository.updateUserProfile(
                        currentProfile.copy(
                            name = p.optString("name", currentProfile.name),
                            preferredName = p.optString("preferredName", currentProfile.preferredName),
                            email = p.optString("email").takeIf { it.isNotBlank() && it != "null" },
                            bio = p.optString("bio", currentProfile.bio),
                            occupation = p.optString("occupation", currentProfile.occupation),
                            preferredLanguage = p.optString("preferredLanguage", currentProfile.preferredLanguage),
                            timeZoneId = p.optString("timeZoneId", currentProfile.timeZoneId),
                            communicationStyle = ResponseStyle.fromStorageKey(p.optString("communicationStyle")),
                            interests = interests,
                            goals = goals,
                            updatedAt = DateTimeUtil.nowEpochMillis(),
                        ),
                    )
                }

                root.optJSONObject("appSettings")?.let { s ->
                    settingsRepository.updateSettings { current ->
                        val importedExtra = current.extraPreferences.toMutableMap()
                        s.optJSONObject("extraPreferences")?.let { extraObj ->
                            val keys = extraObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                importedExtra[k] = extraObj.optString(k)
                            }
                        }
                        current.copy(
                            userName = s.optString("userName", current.userName),
                            themeMode = ThemeMode.fromStorageKey(s.optString("themeMode")),
                            dynamicColorEnabled = s.optBoolean("dynamicColorEnabled", current.dynamicColorEnabled),
                            voiceEnabled = s.optBoolean("voiceEnabled", current.voiceEnabled),
                            wakeWordEnabled = s.optBoolean("wakeWordEnabled", current.wakeWordEnabled),
                            wakeWord = s.optString("wakeWord", current.wakeWord),
                            autoSpeakResponses = s.optBoolean("autoSpeakResponses", current.autoSpeakResponses),
                            memoryEnabled = s.optBoolean("memoryEnabled", current.memoryEnabled),
                            autoSaveMemory = s.optBoolean("autoSaveMemory", current.autoSaveMemory),
                            streamingEnabled = s.optBoolean("streamingEnabled", current.streamingEnabled),
                            hapticFeedbackEnabled = s.optBoolean("hapticFeedbackEnabled", current.hapticFeedbackEnabled),
                            autoCheckUpdates = s.optBoolean("autoCheckUpdates", current.autoCheckUpdates),
                            allowPreReleaseUpdates = s.optBoolean("allowPreReleaseUpdates", current.allowPreReleaseUpdates),
                            wifiOnlyDownloads = s.optBoolean("wifiOnlyDownloads", current.wifiOnlyDownloads),
                            maxContextMessages = s.optInt("maxContextMessages", current.maxContextMessages),
                            speechRate = s.optDouble("speechRate", current.speechRate.toDouble()).toFloat(),
                            speechPitch = s.optDouble("speechPitch", current.speechPitch.toDouble()).toFloat(),
                            voiceVolume = s.optDouble("voiceVolume", current.voiceVolume.toDouble()).toFloat(),
                            emotionIntensity = s.optDouble("emotionIntensity", current.emotionIntensity.toDouble()).toFloat(),
                            extraPreferences = importedExtra,
                            updatedAt = DateTimeUtil.nowEpochMillis(),
                        )
                    }
                }

                root.optJSONArray("routines")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val triggerConfig = mutableMapOf<String, String>()
                        item.optJSONObject("triggerConfig")?.let { tc ->
                            tc.keys().forEach { k -> triggerConfig[k] = tc.optString(k) }
                        }
                        val actions = mutableListOf<AutomationAction>()
                        item.optJSONArray("actions")?.let { acts ->
                            for (j in 0 until acts.length()) {
                                val aObj = acts.optJSONObject(j) ?: continue
                                val params = mutableMapOf<String, String>()
                                aObj.optJSONObject("parameters")?.let { pObj ->
                                    pObj.keys().forEach { k -> params[k] = pObj.optString(k) }
                                }
                                actions.add(
                                    AutomationAction(
                                        id = aObj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                                        type = aObj.optString("type", "prompt"),
                                        parameters = params,
                                    ),
                                )
                            }
                        }
                        val routine = AutomationRoutine(
                            id = item.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            name = item.optString("name", "Imported Routine"),
                            description = item.optString("description", ""),
                            isEnabled = item.optBoolean("isEnabled", true),
                            triggerType = TriggerType.fromStorageKey(item.optString("triggerType")),
                            triggerConfig = triggerConfig,
                            actions = actions,
                        )
                        automationRepository.saveRoutine(routine)
                    }
                }

                showSnackbar("Backup imported successfully")
            } catch (t: Throwable) {
                Timber.e(t, "Failed to import backup JSON")
                showSnackbar("Invalid backup JSON: ${t.message}")
            }
        }
    }

    fun deleteAllData() {
        viewModelScope.launch(ioDispatcher) {
            settingsRepository.resetToDefaults()
            automationRepository.deleteAllRoutines()
            automationRepository.clearTaskHistory()
            updateRepository.clearHistory()
            appLockManager.clearAllLocks()
            deleteDirectoryContents(context.cacheDir)
            refreshStorageStats()
            showSnackbar("All local settings, routines, and cache reset")
        }
    }

    fun clearExportedBackup() {
        _uiState.update { it.copy(exportedBackupJson = null) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    private suspend fun markCategoryRecent(categoryId: String) {
        settingsRepository.updateSettings { current ->
            current.copy(
                extraPreferences = recordRecentCategory(current.extraPreferences, categoryId),
                updatedAt = DateTimeUtil.nowEpochMillis(),
            )
        }
    }

    private fun recordRecentCategory(
        extra: Map<String, String>,
        categoryId: String,
    ): Map<String, String> {
        val current = parseCsvList(extra[KEY_RECENT_CATEGORIES])
        val updated = (listOf(categoryId) + current.filterNot { it == categoryId }).take(5)
        return extra.toMutableMap().apply {
            put(KEY_RECENT_CATEGORIES, updated.joinToString(","))
        }
    }

    private fun parseCsvSet(raw: String?): Set<String> =
        raw.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    private fun parseCsvList(raw: String?): List<String> =
        raw.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }

    private fun calculateDirectorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { calculateDirectorySize(it) } ?: 0L
    }

    private fun deleteDirectoryContents(dir: File?) {
        if (dir == null || !dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                deleteDirectoryContents(child)
            }
            child.delete()
        }
    }

    private fun isPackageInstalled(packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: Throwable) {
        false
    }

    private data class SettingsSnapshot(
        val settings: AppSettings,
        val profile: UserProfile,
        val lockState: AppLockState,
        val updateState: UpdateFlowState,
        val routines: List<AutomationRoutine>,
    )

    private data class VoiceAndNotifSnapshot(
        val voices: List<VoiceInfo>,
        val isSpeaking: Boolean,
        val notice: String?,
        val notifConfig: NotificationFilterConfig,
    )

    companion object {
        const val KEY_PINNED_CATEGORIES = "pinned_settings_categories"
        const val KEY_RECENT_CATEGORIES = "recent_settings_categories"

        const val EXTRA_CUSTOM_INSTRUCTIONS = "custom_instructions"
        const val EXTRA_CUSTOM_RESPONSE_STYLE = "custom_response_style"
        const val EXTRA_ACCENT_HUE = "accent_hue"
        const val EXTRA_GLASS_INTENSITY = "glass_intensity"
        const val EXTRA_REDUCED_MOTION = "reduced_motion"
        const val EXTRA_FONT_SCALE = "font_scale"
        const val EXTRA_HIGH_CONTRAST = "high_contrast"
        const val EXTRA_LARGE_TOUCH_TARGETS = "large_touch_targets"
        const val EXTRA_ANIMATION_QUALITY = "animation_quality"
        const val EXTRA_BATTERY_SAVER_AI = "battery_saver_ai"

        const val EXTRA_APP_LANGUAGE = "app_language"
        const val EXTRA_STT_LANGUAGE = "stt_language"
        const val EXTRA_TTS_LANGUAGE = "tts_language"
        const val EXTRA_VOICE_ID = "voice_id"

        const val EXTRA_AI_CREATIVITY = "ai_creativity"
        const val EXTRA_AI_DETAIL = "ai_detail"
        const val EXTRA_AI_REASONING_EFFORT = "ai_reasoning_effort"
        const val EXTRA_AI_PROACTIVE_MODE = "ai_proactive_mode"
        const val EXTRA_AI_COMMAND_ONLY = "ai_command_only"
        const val EXTRA_AI_HUMOUR = "ai_humour"
        const val EXTRA_AI_AUTONOMY = "ai_autonomy_level"

        const val EXTRA_NOTIF_ALLOWED_PACKAGES = "notif_allowed_packages"
        const val EXTRA_QUIET_START = "notif_quiet_start"
        const val EXTRA_QUIET_END = "notif_quiet_end"
        const val EXTRA_NOTIF_REDACT = "notif_redact_sensitive"
        const val EXTRA_NOTIF_IGNORE_ONGOING = "notif_ignore_ongoing"

        const val EXTRA_CONN_GOOGLE = "connector_google"
        const val EXTRA_CONN_CALENDAR = "connector_calendar"
        const val EXTRA_CONN_BROWSER = "connector_browser"
    }
}

/**
 * Canonical identifiers for all 20 settings categories.
 */
object SettingsCategoryId {
    const val PERSONAL_INFO = "personal_info"
    const val CUSTOM_INSTRUCTIONS = "custom_instructions"
    const val VOICE = "voice"
    const val LANGUAGE = "language"
    const val APPEARANCE = "appearance"
    const val PERMISSIONS = "permissions"
    const val MEMORY = "memory"
    const val PROVIDERS = "providers"
    const val PERSONAS = "personas"
    const val NOTIFICATIONS = "notifications"
    const val SECURITY = "security"
    const val INTEGRATIONS = "integrations"
    const val AUTOMATION = "automation"
    const val TERMINAL = "terminal"
    const val AI_BEHAVIOUR = "ai_behaviour"
    const val ACTIVITY = "activity"
    const val PERFORMANCE = "performance"
    const val ACCESSIBILITY = "accessibility"
    const val DATA_STORAGE = "data_storage"
    const val ABOUT = "about"
}
