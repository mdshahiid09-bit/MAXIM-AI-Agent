package com.maxim.jarvis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.agent.persona.DefaultPersonas
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.security.AppLockManager
import com.maxim.jarvis.core.security.BiometricHelper
import com.maxim.jarvis.core.updates.UpdateFlowState
import com.maxim.jarvis.core.updates.UpdateManager
import com.maxim.jarvis.domain.model.ThemeMode
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.repository.DownloadRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.service.DownloadForegroundService
import com.maxim.jarvis.service.VoiceForegroundService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Root UI state observed by [MainActivity] for theming, start destination,
 * app-lock gating, mandatory update blocking, and active background task status.
 */
data class MainUiState(
    val isInitialized: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    val onboardingCompleted: Boolean = false,
    val isLocked: Boolean = false,
    val mandatoryUpdate: UpdateInfo? = null,
    val hasActiveTasks: Boolean = false,
    val activeTaskSummary: String? = null,
    val doubleBackToExitEnabled: Boolean = true,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val personaRepository: PersonaRepository,
    downloadRepository: DownloadRepository,
    val appLockManager: AppLockManager,
    val biometricHelper: BiometricHelper,
    private val updateManager: UpdateManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val mandatoryUpdateFlow = MutableStateFlow<UpdateInfo?>(null)

    val uiState: StateFlow<MainUiState> = combine(
        settingsRepository.observeSettings(),
        appLockManager.lockState,
        mandatoryUpdateFlow,
        downloadRepository.observeActive(),
        VoiceForegroundService.isRunning,
        DownloadForegroundService.isRunning,
    ) { values ->
        val settings = values[0] as com.maxim.jarvis.domain.model.AppSettings
        val lockState = values[1] as com.maxim.jarvis.core.security.AppLockState
        val mandatoryUpdate = values[2] as UpdateInfo?
        @Suppress("UNCHECKED_CAST")
        val activeDownloads = values[3] as List<com.maxim.jarvis.domain.model.Download>
        val isVoiceRunning = values[4] as Boolean
        val isDownloadServiceRunning = values[5] as Boolean

        val downloadCount = activeDownloads.size
        val hasActiveTasks = isVoiceRunning || isDownloadServiceRunning || downloadCount > 0
        val summaryParts = buildList {
            if (isVoiceRunning) add("Voice assistant active")
            if (downloadCount > 0) {
                add("$downloadCount active download(s)")
            } else if (isDownloadServiceRunning) {
                add("Download manager active")
            }
        }

        val doubleBackEnabled = settings.extraPreferences[KEY_DOUBLE_BACK_TO_EXIT]
            ?.toBooleanStrictOrNull()
            ?: true

        MainUiState(
            isInitialized = true,
            themeMode = settings.themeMode,
            onboardingCompleted = settings.onboardingCompleted,
            isLocked = lockState.isLocked,
            mandatoryUpdate = mandatoryUpdate,
            hasActiveTasks = hasActiveTasks,
            activeTaskSummary = summaryParts.takeIf { it.isNotEmpty() }?.joinToString(" • "),
            doubleBackToExitEnabled = doubleBackEnabled,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(),
    )

    init {
        seedDefaultPersonasIfEmpty()
        observeMandatoryUpdates()
        checkUpdatesOnLaunchIfEnabled()
    }

    fun onAppBackgrounded() {
        appLockManager.onAppBackgrounded()
    }

    fun onAppForegrounded() {
        appLockManager.shouldLockOnResume()
    }

    private fun seedDefaultPersonasIfEmpty() {
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                val existing = personaRepository.getAll()
                if (existing.isEmpty()) {
                    personaRepository.insertAll(DefaultPersonas.all())
                    Timber.i("Seeded default MAXIM and KELLY personas")
                }
            }.onFailure { error ->
                Timber.w(error, "Failed to seed default personas")
            }
        }
    }

    private fun observeMandatoryUpdates() {
        viewModelScope.launch {
            updateManager.state.collect { flowState ->
                when (flowState) {
                    is UpdateFlowState.Available -> {
                        if (flowState.isMandatory) {
                            mandatoryUpdateFlow.value = flowState.updateInfo
                        }
                    }

                    is UpdateFlowState.UpToDate -> {
                        mandatoryUpdateFlow.value = null
                    }

                    else -> Unit
                }
            }
        }
    }

    private fun checkUpdatesOnLaunchIfEnabled() {
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                val settings = settingsRepository.observeSettings().first()
                if (settings.autoCheckUpdates) {
                    updateManager.checkForUpdates()
                }
            }.onFailure { error ->
                Timber.d(error, "Background startup update check skipped")
            }
        }
    }

    private companion object {
        const val KEY_DOUBLE_BACK_TO_EXIT = "double_back_to_exit"
    }
}
