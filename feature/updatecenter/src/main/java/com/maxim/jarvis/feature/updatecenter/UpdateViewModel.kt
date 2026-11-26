package com.maxim.jarvis.feature.updatecenter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.updates.InstallLaunchResult
import com.maxim.jarvis.core.updates.UpdateChannel
import com.maxim.jarvis.core.updates.UpdateFlowState
import com.maxim.jarvis.core.updates.UpdateInstaller
import com.maxim.jarvis.core.updates.UpdateManager
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.repository.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import javax.inject.Inject

/**
 * Immutable UI state for [UpdateCenterScreen] and [ForcedUpdateScreen].
 */
data class UpdateCenterUiState(
    val currentVersion: String = "1.0.0",
    val currentVersionCode: Int = 1,
    val selectedChannel: UpdateChannel = UpdateChannel.Stable,
    val githubOwner: String = Constants.DEFAULT_GITHUB_OWNER,
    val githubRepo: String = Constants.DEFAULT_GITHUB_REPO,
    val flowState: UpdateFlowState = UpdateFlowState.Idle,
    val updateHistory: List<UpdateInfo> = emptyList(),
    val isRepoDialogVisible: Boolean = false,
    val dismissedOptionalVersion: String? = null,
    val canRequestPackageInstalls: Boolean = false,
    val snackbarMessage: String? = null,
)

/**
 * Manages app update checks, channel selection (Stable/Beta/Experimental), GitHub repository
 * configuration, APK download progress, SHA-256 validation, and Android package installer launch.
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updateManager: UpdateManager,
    private val updateRepository: UpdateRepository,
    private val updateInstaller: UpdateInstaller,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val currentVersion = MutableStateFlow("1.0.0")
    private val currentVersionCode = MutableStateFlow(1)
    private val isRepoDialogVisible = MutableStateFlow(false)
    private val dismissedOptionalVersion = MutableStateFlow<String?>(null)
    private val snackbarMessage = MutableStateFlow<String?>(null)
    private val canInstallPackages = MutableStateFlow(updateInstaller.canRequestPackageInstalls())

    val uiState: StateFlow<UpdateCenterUiState> = combine(
        updateManager.state,
        settingsRepository.observeSettings(),
        updateRepository.observeUpdateHistory(),
        currentVersion,
        currentVersionCode,
        isRepoDialogVisible,
        dismissedOptionalVersion,
        canInstallPackages,
        snackbarMessage,
    ) { values ->
        val flowState = values[0] as UpdateFlowState
        val settings = values[1] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val history = values[2] as List<UpdateInfo>
        val version = values[3] as String
        val versionCode = values[4] as Int
        val repoDialog = values[5] as Boolean
        val dismissedVersion = values[6] as String?
        val canInstall = values[7] as Boolean
        val snackbar = values[8] as String?

        val channel = resolveChannelFromSettings(settings)
        val owner = settings.extraPreferences[KEY_GITHUB_OWNER]
            ?.takeIf { it.isNotBlank() }
            ?: Constants.DEFAULT_GITHUB_OWNER
        val repo = settings.extraPreferences[KEY_GITHUB_REPO]
            ?.takeIf { it.isNotBlank() }
            ?: Constants.DEFAULT_GITHUB_REPO

        UpdateCenterUiState(
            currentVersion = version,
            currentVersionCode = versionCode,
            selectedChannel = channel,
            githubOwner = owner,
            githubRepo = repo,
            flowState = flowState,
            updateHistory = history,
            isRepoDialogVisible = repoDialog,
            dismissedOptionalVersion = dismissedVersion,
            canRequestPackageInstalls = canInstall,
            snackbarMessage = snackbar,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UpdateCenterUiState(),
    )

    init {
        loadVersionInfo()
    }

    private fun loadVersionInfo() {
        viewModelScope.launch {
            runCatching {
                currentVersion.value = updateRepository.getCurrentAppVersion()
                currentVersionCode.value = updateRepository.getCurrentVersionCode()
                canInstallPackages.value = updateInstaller.canRequestPackageInstalls()
            }.onFailure { error ->
                Timber.e(error, "Failed to read installed app version")
            }
        }
    }

    fun refreshInstallPermission() {
        canInstallPackages.value = updateInstaller.canRequestPackageInstalls()
    }

    fun selectChannel(channel: UpdateChannel) {
        viewModelScope.launch {
            runCatching {
                val allowPreRelease = channel != UpdateChannel.Stable
                settingsRepository.updateSettings { current ->
                    val updatedPrefs = current.extraPreferences.toMutableMap().apply {
                        put(KEY_UPDATE_CHANNEL, channel.name)
                    }
                    current.copy(
                        allowPreReleaseUpdates = allowPreRelease,
                        extraPreferences = updatedPrefs,
                    )
                }
            }.onSuccess {
                checkForUpdates()
            }.onFailure { error ->
                Timber.e(error, "Failed to save update channel")
                snackbarMessage.value = error.message ?: "Failed to save channel preference."
            }
        }
    }

    fun showRepoDialog() {
        isRepoDialogVisible.value = true
    }

    fun hideRepoDialog() {
        isRepoDialogVisible.value = false
    }

    fun saveGithubRepository(owner: String, repo: String) {
        val cleanOwner = owner.trim()
        val cleanRepo = repo.trim()
        if (cleanOwner.isBlank() || cleanRepo.isBlank()) {
            snackbarMessage.value = "GitHub owner and repository cannot be empty."
            return
        }

        viewModelScope.launch {
            runCatching {
                settingsRepository.updateSettings { current ->
                    val updatedPrefs = current.extraPreferences.toMutableMap().apply {
                        put(KEY_GITHUB_OWNER, cleanOwner)
                        put(KEY_GITHUB_REPO, cleanRepo)
                    }
                    current.copy(extraPreferences = updatedPrefs)
                }
                isRepoDialogVisible.value = false
                snackbarMessage.value = "Updated source to $cleanOwner/$cleanRepo"
            }.onSuccess {
                checkForUpdates()
            }.onFailure { error ->
                Timber.e(error, "Failed to save GitHub repo config")
                snackbarMessage.value = error.message ?: "Failed to save repository settings."
            }
        }
    }

    fun resetGithubRepositoryToDefault() {
        saveGithubRepository(
            owner = Constants.DEFAULT_GITHUB_OWNER,
            repo = Constants.DEFAULT_GITHUB_REPO,
        )
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            dismissedOptionalVersion.value = null
            canInstallPackages.value = updateInstaller.canRequestPackageInstalls()
            val includePre = uiState.value.selectedChannel != UpdateChannel.Stable
            updateManager.checkForUpdates(includePreReleasesOverride = includePre)
        }
    }

    fun downloadUpdate(updateInfo: UpdateInfo) {
        dismissedOptionalVersion.value = null
        updateManager.downloadAndPrepareUpdate(updateInfo)
    }

    fun installUpdate(updateInfo: UpdateInfo, apkFile: File) {
        viewModelScope.launch {
            canInstallPackages.value = updateInstaller.canRequestPackageInstalls()
            when (val result = updateManager.validateAndInstall(updateInfo, apkFile)) {
                InstallLaunchResult.LaunchedInstaller -> {
                    snackbarMessage.value = "Launching Android package installer..."
                }
                InstallLaunchResult.PermissionRequired -> {
                    snackbarMessage.value = "Allow 'Install unknown apps' to install this update."
                }
                is InstallLaunchResult.Failed -> {
                    snackbarMessage.value = result.reason
                }
            }
        }
    }

    fun openInstallPermissionSettings() {
        val opened = updateInstaller.openInstallPermissionSettings()
        if (!opened) {
            snackbarMessage.value = "Unable to open Install Unknown Apps settings."
        }
    }

    fun dismissOptionalUpdate(version: String) {
        dismissedOptionalVersion.value = version
    }

    fun clearSnackbar() {
        snackbarMessage.value = null
    }

    private fun resolveChannelFromSettings(settings: AppSettings): UpdateChannel {
        val saved = settings.extraPreferences[KEY_UPDATE_CHANNEL]
        val parsed = UpdateChannel.entries.firstOrNull { it.name.equals(saved, ignoreCase = true) }
        if (parsed != null) return parsed
        return if (settings.allowPreReleaseUpdates) UpdateChannel.Beta else UpdateChannel.Stable
    }

    companion object {
        const val KEY_UPDATE_CHANNEL = "update_channel"
        const val KEY_GITHUB_OWNER = "github_owner"
        const val KEY_GITHUB_REPO = "github_repo"
    }
}
