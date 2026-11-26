package com.maxim.jarvis.core.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe navigation route definitions for MAXIM.
 */
@Serializable
sealed interface MaximRoute {
    @Serializable
    data object Dashboard : MaximRoute

    @Serializable
    data object Chat : MaximRoute

    @Serializable
    data class ChatDetail(val conversationId: String) : MaximRoute

    @Serializable
    data object Settings : MaximRoute

    @Serializable
    data class SettingsSection(val section: String) : MaximRoute

    @Serializable
    data object Providers : MaximRoute

    @Serializable
    data class ProviderDetail(val providerId: String) : MaximRoute

    @Serializable
    data object Personas : MaximRoute

    @Serializable
    data class PersonaDetail(val personaId: String) : MaximRoute

    @Serializable
    data object VoiceAssistant : MaximRoute

    @Serializable
    data object DeviceControl : MaximRoute

    @Serializable
    data object Terminal : MaximRoute

    @Serializable
    data object Coding : MaximRoute

    @Serializable
    data object Research : MaximRoute

    @Serializable
    data object Files : MaximRoute

    @Serializable
    data object Downloads : MaximRoute

    @Serializable
    data object UpdateCenter : MaximRoute

    @Serializable
    data object Memory : MaximRoute

    @Serializable
    data object Activity : MaximRoute

    @Serializable
    data object Privacy : MaximRoute

    @Serializable
    data object Onboarding : MaximRoute
}

val MaximRoute.isTopLevel: Boolean
    get() = this === MaximRoute.Dashboard ||
        this === MaximRoute.Chat ||
        this === MaximRoute.VoiceAssistant ||
        this === MaximRoute.Settings
