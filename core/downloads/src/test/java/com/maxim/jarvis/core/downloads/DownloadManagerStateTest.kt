package com.maxim.jarvis.core.downloads

import android.content.Context
import com.maxim.jarvis.core.notifications.NotificationHelper
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.repository.DownloadRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadManagerStateTest {

    @Test
    fun `computeSpeedBytesPerSec calculates accurate rate and guards zero elapsed`() {
        assertEquals(0L, DownloadManager.computeSpeedBytesPerSec(1024L, 0L))
        assertEquals(0L, DownloadManager.computeSpeedBytesPerSec(0L, 1000L))
        assertEquals(2048L, DownloadManager.computeSpeedBytesPerSec(1024L, 500L))
    }

    @Test
    fun `Download progress and terminal state properties behave consistently`() {
        val downloading = Download(
            id = "dl-1",
            url = "https://example.com/model.gguf",
            fileName = "model.gguf",
            filePath = "/tmp/model.gguf",
            totalBytes = 1_000L,
            downloadedBytes = 250L,
            status = DownloadStatus.Downloading,
        )
        assertEquals(0.25f, downloading.progress, 0.001f)
        assertEquals(25, downloading.progressPercent)
        assertEquals(false, downloading.isFinished)

        val completed = downloading.copy(
            downloadedBytes = 1_000L,
            status = DownloadStatus.Completed,
        )
        assertEquals(1.0f, completed.progress, 0.001f)
        assertEquals(100, completed.progressPercent)
        assertTrue(completed.isFinished)
    }

    @Test
    fun `executeDownload returns false when download record is missing`() = runTest {
        val repo = mockk<DownloadRepository>(relaxed = true) {
            coEvery { getById("missing") } returns null
        }
        val manager = DownloadManager(
            context = mockk<Context>(relaxed = true),
            okHttpClient = OkHttpClient(),
            downloadRepository = repo,
            settingsRepository = mockk<SettingsRepository>(relaxed = true),
            notificationHelper = mockk<NotificationHelper>(relaxed = true),
            ioDispatcher = Dispatchers.Unconfined,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )

        val result = manager.executeDownload("missing")
        assertEquals(false, result)
        coVerify { repo.getById("missing") }
    }
}
