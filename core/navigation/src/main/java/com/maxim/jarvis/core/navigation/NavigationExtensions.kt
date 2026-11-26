package com.maxim.jarvis.core.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavOptions
import androidx.navigation.navOptions

/**
 * Whether there is a previous destination on the back stack to pop back to.
 */
val NavController.canGoBack: Boolean
    get() = previousBackStackEntry != null

/**
 * Pops the back stack only if a previous entry exists, preventing accidental blank-screen pops.
 */
fun NavController.safePopBackStack(): Boolean =
    if (canGoBack) popBackStack() else false

/**
 * Pops back to [route] only when the controller can navigate back safely.
 */
fun NavController.safePopBackStackTo(
    route: MaximRoute,
    inclusive: Boolean = false,
    saveState: Boolean = false,
): Boolean = popBackStack(
    route = route,
    inclusive = inclusive,
    saveState = saveState,
)

/**
 * Navigates to a [TopLevelDestination] using single-top semantics and restoring tab state.
 */
fun NavController.navigateToTopLevel(destination: TopLevelDestination) {
    navigateTopLevel(destination.route, navOptions = null)
}

fun NavController.navigateToDashboard(navOptions: NavOptions? = null) {
    navigateTopLevel(MaximRoute.Dashboard, navOptions)
}

fun NavController.navigateToChat(navOptions: NavOptions? = null) {
    navigateTopLevel(MaximRoute.Chat, navOptions)
}

fun NavController.navigateToChatDetail(
    conversationId: String,
    navOptions: NavOptions? = null,
) {
    navigateFeature(MaximRoute.ChatDetail(conversationId = conversationId), navOptions)
}

fun NavController.navigateToVoiceAssistant(navOptions: NavOptions? = null) {
    navigateTopLevel(MaximRoute.VoiceAssistant, navOptions)
}

fun NavController.navigateToSettings(navOptions: NavOptions? = null) {
    navigateTopLevel(MaximRoute.Settings, navOptions)
}

fun NavController.navigateToSettingsSection(
    section: String,
    navOptions: NavOptions? = null,
) {
    navigateFeature(MaximRoute.SettingsSection(section = section), navOptions)
}

fun NavController.navigateToProviders(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Providers, navOptions)
}

fun NavController.navigateToProvider(
    providerId: String,
    navOptions: NavOptions? = null,
) {
    navigateFeature(MaximRoute.ProviderDetail(providerId = providerId), navOptions)
}

fun NavController.navigateToPersonas(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Personas, navOptions)
}

fun NavController.navigateToPersona(
    personaId: String,
    navOptions: NavOptions? = null,
) {
    navigateFeature(MaximRoute.PersonaDetail(personaId = personaId), navOptions)
}

fun NavController.navigateToDeviceControl(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.DeviceControl, navOptions)
}

fun NavController.navigateToTerminal(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Terminal, navOptions)
}

fun NavController.navigateToCoding(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Coding, navOptions)
}

fun NavController.navigateToResearch(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Research, navOptions)
}

fun NavController.navigateToFiles(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Files, navOptions)
}

fun NavController.navigateToDownloads(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Downloads, navOptions)
}

fun NavController.navigateToUpdateCenter(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.UpdateCenter, navOptions)
}

fun NavController.navigateToMemory(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Memory, navOptions)
}

fun NavController.navigateToActivity(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Activity, navOptions)
}

fun NavController.navigateToPrivacy(navOptions: NavOptions? = null) {
    navigateFeature(MaximRoute.Privacy, navOptions)
}

fun NavController.navigateToOnboarding(clearBackStack: Boolean = false) {
    if (clearBackStack) {
        navigate(MaximRoute.Onboarding) {
            popUpTo(graph.id) {
                inclusive = true
            }
            launchSingleTop = true
        }
    } else {
        navigateFeature(MaximRoute.Onboarding, navOptions = null)
    }
}

/**
 * Transitions from onboarding to the main dashboard while removing onboarding from the back stack.
 */
fun NavController.completeOnboardingToDashboard() {
    navigate(MaximRoute.Dashboard) {
        popUpTo<MaximRoute.Onboarding> {
            inclusive = true
        }
        launchSingleTop = true
    }
}

private fun NavController.navigateTopLevel(
    route: MaximRoute,
    navOptions: NavOptions?,
) {
    navigate(route, navOptions ?: topLevelNavOptions())
}

private fun NavController.navigateFeature(
    route: MaximRoute,
    navOptions: NavOptions?,
) {
    navigate(route, navOptions ?: singleTopNavOptions())
}

private fun NavController.topLevelNavOptions(): NavOptions = navOptions {
    popUpTo(graph.findStartDestination().id) {
        saveState = true
    }
    launchSingleTop = true
    restoreState = true
}

private fun singleTopNavOptions(): NavOptions = navOptions {
    launchSingleTop = true
}
