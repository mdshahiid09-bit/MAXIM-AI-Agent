package com.maxim.jarvis.core.navigation

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteAndDestinationTest {

    private val json = Json

    @Test
    fun `all parameterized routes round-trip through kotlinx serialization`() {
        val routes: List<MaximRoute> = listOf(
            MaximRoute.Dashboard,
            MaximRoute.Chat,
            MaximRoute.ChatDetail(conversationId = "conv-42"),
            MaximRoute.Settings,
            MaximRoute.SettingsSection(section = "privacy"),
            MaximRoute.Providers,
            MaximRoute.ProviderDetail(providerId = "openai"),
            MaximRoute.Personas,
            MaximRoute.PersonaDetail(personaId = "jarvis-default"),
            MaximRoute.VoiceAssistant,
            MaximRoute.DeviceControl,
            MaximRoute.Terminal,
            MaximRoute.Coding,
            MaximRoute.Research,
            MaximRoute.Files,
            MaximRoute.Downloads,
            MaximRoute.UpdateCenter,
            MaximRoute.Memory,
            MaximRoute.Activity,
            MaximRoute.Privacy,
            MaximRoute.Onboarding,
        )

        assertEquals(21, routes.size)
        routes.forEach { route ->
            val encoded = json.encodeToString(route)
            val decoded = json.decodeFromString<MaximRoute>(encoded)
            assertEquals(route, decoded)
        }
    }

    @Test
    fun `top level destinations map correctly to routes and icons`() {
        assertEquals(4, TopLevelDestination.entries.size)
        assertEquals(
            listOf(
                TopLevelDestination.DASHBOARD,
                TopLevelDestination.CHAT,
                TopLevelDestination.VOICE,
                TopLevelDestination.SETTINGS,
            ),
            TopLevelDestination.entries,
        )

        TopLevelDestination.entries.forEach { destination ->
            assertTrue(destination.route.isTopLevel)
            assertEquals(destination, TopLevelDestination.fromRoute(destination.route))
            assertNotEquals(destination.iconFor(selected = true), destination.iconFor(selected = false))
        }

        assertFalse(MaximRoute.ChatDetail("1").isTopLevel)
        assertNull(TopLevelDestination.fromRoute(MaximRoute.Terminal))
    }
}
