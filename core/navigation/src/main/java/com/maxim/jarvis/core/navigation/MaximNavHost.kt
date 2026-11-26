package com.maxim.jarvis.core.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute

private const val SLIDE_DURATION_MS = 300
private const val EXIT_SLIDE_DURATION_MS = 260
private const val FADE_IN_DURATION_MS = 240
private const val FADE_OUT_DURATION_MS = 180
private const val TOP_LEVEL_FADE_DURATION_MS = 200

/**
 * Screen slot registry injected by the application module so `:core:navigation` remains decoupled
 * from concrete `:feature:*` modules while defining the complete typed navigation graph.
 */
@Immutable
data class MaximNavScreens(
    val dashboard: @Composable () -> Unit,
    val chat: @Composable () -> Unit,
    val chatDetail: @Composable (conversationId: String) -> Unit,
    val settings: @Composable () -> Unit,
    val settingsSection: @Composable (section: String) -> Unit,
    val providers: @Composable () -> Unit,
    val providerDetail: @Composable (providerId: String) -> Unit,
    val personas: @Composable () -> Unit,
    val personaDetail: @Composable (personaId: String) -> Unit,
    val voiceAssistant: @Composable () -> Unit,
    val deviceControl: @Composable () -> Unit,
    val terminal: @Composable () -> Unit,
    val coding: @Composable () -> Unit,
    val research: @Composable () -> Unit,
    val files: @Composable () -> Unit,
    val downloads: @Composable () -> Unit,
    val updateCenter: @Composable () -> Unit,
    val memory: @Composable () -> Unit,
    val activity: @Composable () -> Unit,
    val privacy: @Composable () -> Unit,
    val onboarding: @Composable () -> Unit,
)

/**
 * Main animated [NavHost] wiring every [MaximRoute] destination with fade and horizontal slide transitions.
 */
@Composable
fun MaximNavHost(
    screens: MaximNavScreens,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    startDestination: MaximRoute = MaximRoute.Dashboard,
    extraRoutes: NavGraphBuilder.() -> Unit = {},
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { forwardSlideEnterTransition() },
        exitTransition = { forwardSlideExitTransition() },
        popEnterTransition = { popSlideEnterTransition() },
        popExitTransition = { popSlideExitTransition() },
    ) {
        topLevelComposable<MaximRoute.Dashboard> {
            screens.dashboard()
        }

        topLevelComposable<MaximRoute.Chat> {
            screens.chat()
        }

        slideComposable<MaximRoute.ChatDetail> { backStackEntry ->
            val args = backStackEntry.toRoute<MaximRoute.ChatDetail>()
            screens.chatDetail(args.conversationId)
        }

        topLevelComposable<MaximRoute.Settings> {
            screens.settings()
        }

        slideComposable<MaximRoute.SettingsSection> { backStackEntry ->
            val args = backStackEntry.toRoute<MaximRoute.SettingsSection>()
            screens.settingsSection(args.section)
        }

        slideComposable<MaximRoute.Providers> {
            screens.providers()
        }

        slideComposable<MaximRoute.ProviderDetail> { backStackEntry ->
            val args = backStackEntry.toRoute<MaximRoute.ProviderDetail>()
            screens.providerDetail(args.providerId)
        }

        slideComposable<MaximRoute.Personas> {
            screens.personas()
        }

        slideComposable<MaximRoute.PersonaDetail> { backStackEntry ->
            val args = backStackEntry.toRoute<MaximRoute.PersonaDetail>()
            screens.personaDetail(args.personaId)
        }

        topLevelComposable<MaximRoute.VoiceAssistant> {
            screens.voiceAssistant()
        }

        slideComposable<MaximRoute.DeviceControl> {
            screens.deviceControl()
        }

        slideComposable<MaximRoute.Terminal> {
            screens.terminal()
        }

        slideComposable<MaximRoute.Coding> {
            screens.coding()
        }

        slideComposable<MaximRoute.Research> {
            screens.research()
        }

        slideComposable<MaximRoute.Files> {
            screens.files()
        }

        slideComposable<MaximRoute.Downloads> {
            screens.downloads()
        }

        slideComposable<MaximRoute.UpdateCenter> {
            screens.updateCenter()
        }

        slideComposable<MaximRoute.Memory> {
            screens.memory()
        }

        slideComposable<MaximRoute.Activity> {
            screens.activity()
        }

        slideComposable<MaximRoute.Privacy> {
            screens.privacy()
        }

        composable<MaximRoute.Onboarding>(
            enterTransition = {
                fadeIn(animationSpec = tween(durationMillis = FADE_IN_DURATION_MS))
            },
            exitTransition = {
                fadeOut(animationSpec = tween(durationMillis = FADE_OUT_DURATION_MS))
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(durationMillis = FADE_IN_DURATION_MS))
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(durationMillis = FADE_OUT_DURATION_MS))
            },
        ) {
            screens.onboarding()
        }

        extraRoutes()
    }
}

private inline fun <reified T : MaximRoute> NavGraphBuilder.topLevelComposable(
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T>(
        enterTransition = { topLevelEnterTransition() },
        exitTransition = { topLevelExitTransition() },
        popEnterTransition = { topLevelPopEnterTransition() },
        popExitTransition = { topLevelPopExitTransition() },
    ) { backStackEntry ->
        content(backStackEntry)
    }
}

private inline fun <reified T : MaximRoute> NavGraphBuilder.slideComposable(
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T>(
        enterTransition = { forwardSlideEnterTransition() },
        exitTransition = { forwardSlideExitTransition() },
        popEnterTransition = { popSlideEnterTransition() },
        popExitTransition = { popSlideExitTransition() },
    ) { backStackEntry ->
        content(backStackEntry)
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTopLevelTransition(): Boolean =
    TopLevelDestination.isTopLevel(initialState.destination) &&
        TopLevelDestination.isTopLevel(targetState.destination)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.topLevelEnterTransition(): EnterTransition =
    if (isTopLevelTransition()) {
        fadeIn(animationSpec = tween(durationMillis = TOP_LEVEL_FADE_DURATION_MS))
    } else {
        forwardSlideEnterTransition()
    }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.topLevelExitTransition(): ExitTransition =
    if (isTopLevelTransition()) {
        fadeOut(animationSpec = tween(durationMillis = TOP_LEVEL_FADE_DURATION_MS))
    } else {
        forwardSlideExitTransition()
    }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.topLevelPopEnterTransition(): EnterTransition =
    if (isTopLevelTransition()) {
        fadeIn(animationSpec = tween(durationMillis = TOP_LEVEL_FADE_DURATION_MS))
    } else {
        popSlideEnterTransition()
    }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.topLevelPopExitTransition(): ExitTransition =
    if (isTopLevelTransition()) {
        fadeOut(animationSpec = tween(durationMillis = TOP_LEVEL_FADE_DURATION_MS))
    } else {
        popSlideExitTransition()
    }

private fun forwardSlideEnterTransition(): EnterTransition =
    slideInHorizontally(
        animationSpec = tween(durationMillis = SLIDE_DURATION_MS, easing = FastOutSlowInEasing),
        initialOffsetX = { fullWidth -> (fullWidth * 0.2f).toInt() },
    ) + fadeIn(animationSpec = tween(durationMillis = FADE_IN_DURATION_MS))

private fun forwardSlideExitTransition(): ExitTransition =
    slideOutHorizontally(
        animationSpec = tween(durationMillis = EXIT_SLIDE_DURATION_MS, easing = FastOutSlowInEasing),
        targetOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
    ) + fadeOut(animationSpec = tween(durationMillis = FADE_OUT_DURATION_MS))

private fun popSlideEnterTransition(): EnterTransition =
    slideInHorizontally(
        animationSpec = tween(durationMillis = EXIT_SLIDE_DURATION_MS, easing = FastOutSlowInEasing),
        initialOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
    ) + fadeIn(animationSpec = tween(durationMillis = FADE_IN_DURATION_MS))

private fun popSlideExitTransition(): ExitTransition =
    slideOutHorizontally(
        animationSpec = tween(durationMillis = SLIDE_DURATION_MS, easing = FastOutSlowInEasing),
        targetOffsetX = { fullWidth -> (fullWidth * 0.2f).toInt() },
    ) + fadeOut(animationSpec = tween(durationMillis = FADE_OUT_DURATION_MS))
