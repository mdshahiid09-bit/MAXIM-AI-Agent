package com.maxim.jarvis.core.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy

/**
 * Top-level destinations rendered in MAXIM's primary bottom navigation bar.
 */
enum class TopLevelDestination(
    val route: MaximRoute,
    val icon: ImageVector,
    val unselectedIcon: ImageVector,
    val label: String,
    val contentDescription: String = label,
) {
    DASHBOARD(
        route = MaximRoute.Dashboard,
        icon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        label = "Dashboard",
    ),
    CHAT(
        route = MaximRoute.Chat,
        icon = Icons.AutoMirrored.Rounded.Chat,
        unselectedIcon = Icons.AutoMirrored.Outlined.Chat,
        label = "Chat",
    ),
    VOICE(
        route = MaximRoute.VoiceAssistant,
        icon = Icons.Rounded.Mic,
        unselectedIcon = Icons.Outlined.Mic,
        label = "Voice",
    ),
    SETTINGS(
        route = MaximRoute.Settings,
        icon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        label = "Settings",
    );

    fun iconFor(selected: Boolean): ImageVector = if (selected) icon else unselectedIcon

    fun matches(destination: NavDestination?): Boolean {
        if (destination == null) return false
        return destination.hierarchy.any { navDestination ->
            when (this) {
                DASHBOARD -> navDestination.hasRoute<MaximRoute.Dashboard>()
                CHAT -> navDestination.hasRoute<MaximRoute.Chat>()
                VOICE -> navDestination.hasRoute<MaximRoute.VoiceAssistant>()
                SETTINGS -> navDestination.hasRoute<MaximRoute.Settings>()
            }
        }
    }

    companion object {
        fun fromNavDestination(destination: NavDestination?): TopLevelDestination? {
            if (destination == null) return null
            return entries.firstOrNull { it.matches(destination) }
        }

        fun isTopLevel(destination: NavDestination?): Boolean =
            fromNavDestination(destination) != null

        fun fromRoute(route: MaximRoute): TopLevelDestination? =
            entries.firstOrNull { it.route == route }
    }
}
