package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock

/**
 * Personalization profile describing the primary user for tailored assistant responses.
 */
data class UserProfile(
    val id: String = DEFAULT_ID,
    val name: String = "User",
    val preferredName: String = name,
    val email: String? = null,
    val avatarPath: String? = null,
    val bio: String = "",
    val occupation: String = "",
    val preferredLanguage: String = "en",
    val timeZoneId: String = "UTC",
    val interests: List<String> = emptyList(),
    val goals: List<String> = emptyList(),
    val communicationStyle: ResponseStyle = ResponseStyle.Balanced,
    val onboardingCompleted: Boolean = false,
    val createdAt: Long = Clock.System.now().toEpochMilliseconds(),
    val updatedAt: Long = createdAt,
) {
    companion object {
        const val DEFAULT_ID = "default"
    }
}
