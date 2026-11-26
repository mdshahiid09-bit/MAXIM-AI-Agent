package com.maxim.jarvis.domain.model

import java.util.UUID

/**
 * Installation and download lifecycle status for an application release.
 */
enum class UpdateStatus(val storageKey: String) {
    Available("available"),
    UpToDate("up_to_date"),
    Downloading("downloading"),
    Downloaded("downloaded"),
    Installing("installing"),
    Installed("installed"),
    Failed("failed");

    companion object {
        fun fromStorageKey(key: String?): UpdateStatus =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Available
    }
}

/**
 * Domain model describing a GitHub release and its local update tracking metadata.
 */
data class UpdateInfo(
    val id: String = UUID.randomUUID().toString(),
    val version: String,
    val versionCode: Int = 0,
    val tagName: String = "v$version",
    val releaseName: String = "MAXIM $version",
    val releaseNotes: String = "",
    val downloadUrl: String,
    val htmlUrl: String = "",
    val assetName: String = "",
    val fileSizeBytes: Long = 0L,
    val sha256: String? = null,
    val isPreRelease: Boolean = false,
    val isMandatory: Boolean = false,
    val publishedAt: Long? = null,
    val downloadedAt: Long? = null,
    val installedAt: Long? = null,
    val status: UpdateStatus = UpdateStatus.Available,
)
