package com.maxim.jarvis.core.updates

import android.content.Context
import com.maxim.jarvis.core.common.ApplicationScope
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.downloads.DownloadManager
import com.maxim.jarvis.core.notifications.NotificationHelper
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.model.UpdateStatus
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.repository.UpdateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * UI-ready state of the application update lifecycle.
 */
sealed interface UpdateFlowState {
    data object Idle : UpdateFlowState
    data object Checking : UpdateFlowState
    data class UpToDate(val currentVersion: String) : UpdateFlowState
    data class Available(
        val updateInfo: UpdateInfo,
        val channel: UpdateChannel,
        val isMandatory: Boolean,
    ) : UpdateFlowState

    data class Downloading(
        val updateInfo: UpdateInfo,
        val progressPercent: Int,
    ) : UpdateFlowState

    data class ReadyToInstall(
        val updateInfo: UpdateInfo,
        val apkFile: File,
    ) : UpdateFlowState

    data class PermissionRequired(
        val updateInfo: UpdateInfo,
        val apkFile: File,
    ) : UpdateFlowState

    data class Error(val message: String) : UpdateFlowState
}

/**
 * Coordinates GitHub release checks, channel/mandatory policy evaluation, APK download via
 * [DownloadManager], cryptographic/package verification via [ApkValidator], and installer
 * launch via [UpdateInstaller].
 */
@Singleton
class UpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val updateRepository: UpdateRepository,
    private val settingsRepository: SettingsRepository,
    private val downloadManager: DownloadManager,
    private val apkValidator: ApkValidator,
    private val updateInstaller: UpdateInstaller,
    private val notificationHelper: NotificationHelper,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<UpdateFlowState>(UpdateFlowState.Idle)
    val state: StateFlow<UpdateFlowState> = _state.asStateFlow()

    suspend fun checkForUpdates(includePreReleasesOverride: Boolean? = null): UpdateFlowState {
        _state.value = UpdateFlowState.Checking
        return try {
            val settings = settingsRepository.getSettings()
            val includePre = includePreReleasesOverride ?: settings.allowPreReleaseUpdates
            val currentVersion = updateRepository.getCurrentAppVersion()
            val currentCode = updateRepository.getCurrentVersionCode()

            val candidate = updateRepository.checkLatestRelease(includePreReleases = includePre)
            if (candidate == null || !VersionComparator.isNewer(
                    candidateVersion = candidate.version,
                    currentVersion = currentVersion,
                    candidateVersionCode = candidate.versionCode,
                    currentVersionCode = currentCode,
                )
            ) {
                val upToDate = UpdateFlowState.UpToDate(currentVersion)
                _state.value = upToDate
                return upToDate
            }

            val channel = VersionComparator.detectChannel(candidate.version, candidate.isPreRelease)
            val mandatory = isMandatoryUpdate(candidate)
            val enriched = candidate.copy(
                isMandatory = mandatory,
                status = UpdateStatus.Available,
            )
            updateRepository.saveUpdateInfo(enriched)
            notificationHelper.showUpdateNotification(
                versionName = enriched.version,
                releaseNotes = enriched.releaseNotes,
            )

            val available = UpdateFlowState.Available(
                updateInfo = enriched,
                channel = channel,
                isMandatory = mandatory,
            )
            _state.value = available
            available
        } catch (t: Throwable) {
            val error = UpdateFlowState.Error(t.message ?: "Failed to check for updates.")
            _state.value = error
            error
        }
    }

    fun downloadAndPrepareUpdate(updateInfo: UpdateInfo) {
        scope.launch {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val fileName = updateInfo.assetName.ifBlank { "maxim-${updateInfo.version}.apk" }
            val destination = File(updatesDir, fileName)

            updateRepository.updateStatus(updateInfo.id, UpdateStatus.Downloading)
            _state.value = UpdateFlowState.Downloading(updateInfo, 0)

            val download = downloadManager.startDownload(
                url = updateInfo.downloadUrl,
                fileName = fileName,
                destinationPath = destination.absolutePath,
                mimeType = "application/vnd.android.package-archive",
            )

            downloadManager.observeDownload(download.id).collectLatest { progress ->
                when (progress?.status) {
                    DownloadStatus.Pending, DownloadStatus.Downloading -> {
                        _state.value = UpdateFlowState.Downloading(updateInfo, progress.progressPercent)
                    }

                    DownloadStatus.Completed -> {
                        updateRepository.updateStatus(
                            id = updateInfo.id,
                            status = UpdateStatus.Downloaded,
                            downloadedAt = DateTimeUtil.nowEpochMillis(),
                        )
                        validateAndInstall(updateInfo, destination)
                    }

                    DownloadStatus.Failed, DownloadStatus.Cancelled -> {
                        updateRepository.updateStatus(updateInfo.id, UpdateStatus.Failed)
                        _state.value = UpdateFlowState.Error(
                            progress.errorMessage ?: "Update download failed.",
                        )
                    }

                    else -> Unit
                }
            }
        }
    }

    suspend fun validateAndInstall(updateInfo: UpdateInfo, apkFile: File): InstallLaunchResult {
        when (val validation = apkValidator.validate(apkFile, updateInfo.sha256)) {
            is ApkValidationResult.Invalid -> {
                apkFile.delete()
                updateRepository.updateStatus(updateInfo.id, UpdateStatus.Failed)
                _state.value = UpdateFlowState.Error(validation.reason)
                return InstallLaunchResult.Failed(validation.reason)
            }

            is ApkValidationResult.Valid -> {
                _state.value = UpdateFlowState.ReadyToInstall(updateInfo, apkFile)
                val launchResult = updateInstaller.launchInstaller(apkFile)
                when (launchResult) {
                    InstallLaunchResult.LaunchedInstaller -> {
                        updateRepository.updateStatus(updateInfo.id, UpdateStatus.Installing)
                    }
                    InstallLaunchResult.PermissionRequired -> {
                        _state.value = UpdateFlowState.PermissionRequired(updateInfo, apkFile)
                    }
                    is InstallLaunchResult.Failed -> {
                        _state.value = UpdateFlowState.Error(launchResult.reason)
                    }
                }
                return launchResult
            }
        }
    }

    internal fun isMandatoryUpdate(updateInfo: UpdateInfo): Boolean {
        if (updateInfo.isMandatory) return true
        val notes = updateInfo.releaseNotes
        return notes.contains("[MANDATORY]", ignoreCase = true) ||
            notes.contains("[CRITICAL]", ignoreCase = true)
    }
}
