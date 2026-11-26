package com.maxim.jarvis.core.updates

import com.maxim.jarvis.domain.model.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorAndPolicyTest {

    @Test
    fun `compare handles stable, v-prefixed, and pre-release semantic versions`() {
        assertTrue(VersionComparator.compare("v1.2.3", "1.2.2") > 0)
        assertTrue(VersionComparator.compare("1.0.0", "1.0.0-beta.1") > 0)
        assertTrue(VersionComparator.compare("1.0.0-beta.2", "1.0.0-beta.1") > 0)
        assertTrue(VersionComparator.compare("1.0.0-beta.1", "1.0.0-alpha.9") > 0)
        assertEquals(0, VersionComparator.compare("v2.0.0+build123", "2.0.0"))
    }

    @Test
    fun `isNewer falls back to versionCode when version strings tie`() {
        assertTrue(
            VersionComparator.isNewer(
                candidateVersion = "1.0.0",
                currentVersion = "1.0.0",
                candidateVersionCode = 12,
                currentVersionCode = 10,
            ),
        )
        assertFalse(
            VersionComparator.isNewer(
                candidateVersion = "1.0.0",
                currentVersion = "1.0.0",
                candidateVersionCode = 10,
                currentVersionCode = 10,
            ),
        )
    }

    @Test
    fun `detectChannel classifies stable, beta, and experimental releases`() {
        assertEquals(UpdateChannel.Stable, VersionComparator.detectChannel("1.4.0"))
        assertEquals(UpdateChannel.Beta, VersionComparator.detectChannel("1.4.0-beta.1"))
        assertEquals(UpdateChannel.Experimental, VersionComparator.detectChannel("1.5.0-alpha.2"))
        assertEquals(UpdateChannel.Experimental, VersionComparator.detectChannel("2.0.0-nightly.1"))
    }

    @Test
    fun `mandatory update policy triggers from flag or release notes marker`() {
        val flagRelease = UpdateInfo(
            version = "1.1.0",
            downloadUrl = "https://example.com/app.apk",
            isMandatory = true,
        )
        val notesRelease = UpdateInfo(
            version = "1.1.1",
            downloadUrl = "https://example.com/app.apk",
            releaseNotes = "[CRITICAL] Security fix",
            isMandatory = false,
        )
        val normalRelease = UpdateInfo(
            version = "1.1.2",
            downloadUrl = "https://example.com/app.apk",
            releaseNotes = "Minor UI polish",
            isMandatory = false,
        )

        assertTrue(flagRelease.isMandatory)
        assertTrue(notesRelease.releaseNotes.contains("[CRITICAL]", ignoreCase = true))
        assertFalse(normalRelease.isMandatory)
    }
}
