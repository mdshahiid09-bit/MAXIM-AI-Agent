package com.maxim.jarvis.domain.usecase

import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.model.UpdateStatus
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.repository.UpdateRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * Result of querying remote GitHub releases against the installed application version.
 */
sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val updateInfo: UpdateInfo,
        val currentVersion: String,
    ) : UpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val latestCheckedVersion: String?,
    ) : UpdateCheckResult

    data class Error(
        val message: String,
        val throwable: Throwable? = null,
    ) : UpdateCheckResult
}

/**
 * Checks GitHub releases for newer MAXIM builds using semantic version comparison,
 * honoring pre-release preferences and recording newly discovered releases.
 */
class CheckForUpdateUseCase @Inject constructor(
    private val updateRepository: UpdateRepository,
    private val settingsRepository: SettingsRepository,
) {

    /**
     * Queries the latest GitHub release and evaluates whether it is newer than the current app version.
     */
    suspend operator fun invoke(forceIncludePreReleases: Boolean? = null): UpdateCheckResult = try {
        val settings = settingsRepository.getSettings()
        val includePreReleases = forceIncludePreReleases ?: settings.allowPreReleaseUpdates
        val currentVersion = updateRepository.getCurrentAppVersion()
        val currentVersionCode = updateRepository.getCurrentVersionCode()

        val latestRelease = updateRepository.checkLatestRelease(includePreReleases = includePreReleases)
        if (latestRelease == null) {
            UpdateCheckResult.UpToDate(
                currentVersion = currentVersion,
                latestCheckedVersion = null,
            )
        } else if (
            isNewerVersion(
                candidateVersion = latestRelease.version,
                currentVersion = currentVersion,
                candidateVersionCode = latestRelease.versionCode,
                currentVersionCode = currentVersionCode,
            )
        ) {
            val stored = latestRelease.copy(status = UpdateStatus.Available)
            updateRepository.saveUpdateInfo(stored)
            UpdateCheckResult.UpdateAvailable(
                updateInfo = stored,
                currentVersion = currentVersion,
            )
        } else {
            UpdateCheckResult.UpToDate(
                currentVersion = currentVersion,
                latestCheckedVersion = latestRelease.version,
            )
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        UpdateCheckResult.Error(
            message = throwable.message ?: "Failed to check for updates",
            throwable = throwable,
        )
    }

    /**
     * Emits the update check result as a cold [Flow].
     */
    fun observeCheck(forceIncludePreReleases: Boolean? = null): Flow<UpdateCheckResult> = flow {
        emit(invoke(forceIncludePreReleases))
    }

    /**
     * Observes locally persisted release and update history entries.
     */
    fun observeUpdateHistory(): Flow<List<UpdateInfo>> = updateRepository.observeUpdateHistory()

    /**
     * Compares semantic versions (with optional `v` prefix and `-prerelease` suffix),
     * falling back to positive version codes when version strings match or tie.
     */
    fun isNewerVersion(
        candidateVersion: String,
        currentVersion: String,
        candidateVersionCode: Int = 0,
        currentVersionCode: Int = 0,
    ): Boolean {
        val comparison = compareSemanticVersions(candidateVersion, currentVersion)
        if (comparison != 0) return comparison > 0
        return candidateVersionCode > 0 && currentVersionCode > 0 && candidateVersionCode > currentVersionCode
    }

    internal fun compareSemanticVersions(remote: String, local: String): Int {
        val parsedRemote = parseSemVer(remote)
        val parsedLocal = parseSemVer(local)

        val maxParts = maxOf(parsedRemote.numericParts.size, parsedLocal.numericParts.size)
        for (index in 0 until maxParts) {
            val remotePart = parsedRemote.numericParts.getOrElse(index) { 0 }
            val localPart = parsedLocal.numericParts.getOrElse(index) { 0 }
            if (remotePart != localPart) {
                return remotePart.compareTo(localPart)
            }
        }

        // Stable release (no pre-release suffix) is newer than a pre-release of the same version.
        val remotePre = parsedRemote.preRelease
        val localPre = parsedLocal.preRelease
        return when {
            remotePre == null && localPre == null -> 0
            remotePre == null && localPre != null -> 1
            remotePre != null && localPre == null -> -1
            else -> comparePreRelease(remotePre!!, localPre!!)
        }
    }

    private fun parseSemVer(raw: String): ParsedSemVer {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V")
        val withoutBuildMeta = trimmed.substringBefore("+")
        val core = withoutBuildMeta.substringBefore("-")
        val preRelease = withoutBuildMeta.substringAfter("-", "").ifBlank { null }
        val numericParts = core
            .split(".")
            .map { segment -> segment.filter(Char::isDigit).toIntOrNull() ?: 0 }
        return ParsedSemVer(numericParts = numericParts, preRelease = preRelease)
    }

    private fun comparePreRelease(a: String, b: String): Int {
        val aParts = a.split(".")
        val bParts = b.split(".")
        val max = maxOf(aParts.size, bParts.size)
        for (i in 0 until max) {
            val partA = aParts.getOrNull(i) ?: return -1
            val partB = bParts.getOrNull(i) ?: return 1
            val intA = partA.toIntOrNull()
            val intB = partB.toIntOrNull()
            val cmp = when {
                intA != null && intB != null -> intA.compareTo(intB)
                intA != null -> -1
                intB != null -> 1
                else -> partA.compareTo(partB, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    private data class ParsedSemVer(
        val numericParts: List<Int>,
        val preRelease: String?,
    )
}
