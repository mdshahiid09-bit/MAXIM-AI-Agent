package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.database.entity.UpdateHistoryEntity
import com.maxim.jarvis.core.network.model.GithubRelease
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.model.UpdateStatus

private val SHA256_REGEX = Regex(
    pattern = """(?i)(?:sha[-_]?256\s*[:=]\s*|`)([a-f0-9]{64})(?:`|\b)""",
)

private val VERSION_CODE_REGEX = Regex(
    pattern = """(?i)version[_\s-]*code\s*[:=]\s*(\d+)""",
)

private val MANDATORY_TAG_REGEX = Regex(
    pattern = """(?i)(\[mandatory\]|\[critical\]|mandatory\s*[:=]\s*true|critical\s+update|security\s+update)""",
)

fun UpdateHistoryEntity.toDomain(): UpdateInfo = UpdateInfo(
    id = id,
    version = version,
    releaseNotes = releaseNotes,
    downloadUrl = downloadUrl,
    fileSizeBytes = fileSize,
    sha256 = sha256,
    downloadedAt = downloadedAt,
    installedAt = installedAt,
    status = UpdateStatus.fromStorageKey(status),
)

fun UpdateInfo.toEntity(): UpdateHistoryEntity = UpdateHistoryEntity(
    id = id,
    version = version,
    releaseNotes = releaseNotes,
    downloadUrl = downloadUrl,
    fileSize = fileSizeBytes,
    sha256 = sha256,
    downloadedAt = downloadedAt,
    installedAt = installedAt,
    status = status.storageKey,
)

fun GithubRelease.toUpdateInfo(
    status: UpdateStatus = UpdateStatus.Available,
): UpdateInfo {
    val apkAsset = findApkAsset()
    val notes = body.orEmpty()
    val resolvedVersion = normalizedVersion.ifBlank { tagName }
    val extractedSha256 = apkAsset?.sha256Hex
        ?: SHA256_REGEX.find(notes)?.groupValues?.getOrNull(1)?.lowercase()
    val extractedVersionCode = VERSION_CODE_REGEX.find(notes)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?: parseVersionCode(resolvedVersion)
    val isMandatory = MANDATORY_TAG_REGEX.containsMatchIn(notes) ||
        MANDATORY_TAG_REGEX.containsMatchIn(name.orEmpty()) ||
        tagName.contains("critical", ignoreCase = true) ||
        tagName.contains("security", ignoreCase = true)

    return UpdateInfo(
        id = if (id != 0L) "gh_$id" else "gh_$resolvedVersion",
        version = resolvedVersion,
        versionCode = extractedVersionCode,
        tagName = tagName,
        releaseName = name?.takeIf { it.isNotBlank() } ?: "MAXIM $resolvedVersion",
        releaseNotes = notes,
        downloadUrl = apkAsset?.browserDownloadUrl ?: htmlUrl,
        htmlUrl = htmlUrl,
        assetName = apkAsset?.name.orEmpty(),
        fileSizeBytes = apkAsset?.size ?: 0L,
        sha256 = extractedSha256,
        isPreRelease = prerelease,
        isMandatory = isMandatory,
        publishedAt = publishedAt?.let { DateTimeUtil.parseIso8601OrNull(it)?.toEpochMilliseconds() },
        status = status,
    )
}

private fun parseVersionCode(version: String): Int {
    val parts = version.substringBefore('-')
        .split('.')
        .mapNotNull { it.toIntOrNull() }
    if (parts.isEmpty()) return 0
    val major = parts.getOrElse(0) { 0 }
    val minor = parts.getOrElse(1) { 0 }
    val patch = parts.getOrElse(2) { 0 }
    return (major * 10_000) + (minor * 100) + patch
}
