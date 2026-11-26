package com.maxim.jarvis.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * GitHub REST API Release model returned by `/repos/{owner}/{repo}/releases`.
 */
@Serializable
data class GithubRelease(
    val id: Long = 0L,
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("tarball_url") val tarballUrl: String? = null,
    @SerialName("zipball_url") val zipballUrl: String? = null,
    val assets: List<GithubAsset> = emptyList(),
    val author: GithubAuthor? = null,
) {
    /**
     * Normalized semantic version string with any leading `v` or `V` prefix removed.
     */
    val normalizedVersion: String
        get() = tagName.trim().removePrefix("v").removePrefix("V")

    /**
     * Finds the first Android APK asset attached to this release, if any.
     */
    fun findApkAsset(): GithubAsset? =
        assets.firstOrNull { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) ||
                asset.contentType.equals("application/vnd.android.package-archive", ignoreCase = true)
        }
}

/**
 * Downloadable binary asset attached to a [GithubRelease].
 */
@Serializable
data class GithubAsset(
    val id: Long = 0L,
    val name: String,
    val label: String? = null,
    @SerialName("content_type") val contentType: String? = null,
    val state: String? = null,
    val size: Long = 0L,
    @SerialName("download_count") val downloadCount: Long = 0L,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val digest: String? = null,
) {
    /**
     * Extracts the SHA-256 hex digest when [digest] uses the `sha256:<hex>` prefix.
     */
    val sha256Hex: String?
        get() = digest?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
}

/**
 * Author metadata embedded in a [GithubRelease].
 */
@Serializable
data class GithubAuthor(
    val id: Long = 0L,
    val login: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
)
