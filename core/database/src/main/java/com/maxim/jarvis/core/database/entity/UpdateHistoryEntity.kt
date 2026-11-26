package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity tracking application update releases, checksums, and installation history.
 */
@Entity(
    tableName = "update_history",
    indices = [
        Index(value = ["version"]),
        Index(value = ["status"]),
        Index(value = ["downloadedAt"]),
    ],
)
data class UpdateHistoryEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val version: String,
    val releaseNotes: String = "",
    val downloadUrl: String,
    val fileSize: Long = 0L,
    val sha256: String? = null,
    val downloadedAt: Long? = null,
    val installedAt: Long? = null,
    val status: String = STATUS_AVAILABLE,
) {
    companion object {
        const val STATUS_AVAILABLE = "available"
        const val STATUS_DOWNLOADING = "downloading"
        const val STATUS_DOWNLOADED = "downloaded"
        const val STATUS_INSTALLING = "installing"
        const val STATUS_INSTALLED = "installed"
        const val STATUS_FAILED = "failed"
    }
}
