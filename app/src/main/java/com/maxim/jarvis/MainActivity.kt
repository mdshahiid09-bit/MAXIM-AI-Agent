package com.maxim.jarvis

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.navigation.MaximNavHost
import com.maxim.jarvis.core.navigation.MaximNavScreens
import com.maxim.jarvis.core.navigation.MaximRoute
import com.maxim.jarvis.core.navigation.completeOnboardingToDashboard
import com.maxim.jarvis.core.navigation.navigateToActivity
import com.maxim.jarvis.core.navigation.navigateToChatDetail
import com.maxim.jarvis.core.navigation.navigateToCoding
import com.maxim.jarvis.core.navigation.navigateToDeviceControl
import com.maxim.jarvis.core.navigation.navigateToDownloads
import com.maxim.jarvis.core.navigation.navigateToFiles
import com.maxim.jarvis.core.navigation.navigateToMemory
import com.maxim.jarvis.core.navigation.navigateToPersona
import com.maxim.jarvis.core.navigation.navigateToPersonas
import com.maxim.jarvis.core.navigation.navigateToProvider
import com.maxim.jarvis.core.navigation.navigateToProviders
import com.maxim.jarvis.core.navigation.navigateToResearch
import com.maxim.jarvis.core.navigation.navigateToSettings
import com.maxim.jarvis.core.navigation.navigateToSettingsSection
import com.maxim.jarvis.core.navigation.navigateToTerminal
import com.maxim.jarvis.core.navigation.navigateToUpdateCenter
import com.maxim.jarvis.core.navigation.navigateToVoiceAssistant
import com.maxim.jarvis.core.navigation.safePopBackStack
import com.maxim.jarvis.core.notifications.NotificationHelper
import com.maxim.jarvis.domain.model.ThemeMode
import com.maxim.jarvis.feature.activity.ActivityScreen
import com.maxim.jarvis.feature.chat.ChatDetailScreen
import com.maxim.jarvis.feature.chat.ChatListScreen
import com.maxim.jarvis.feature.coding.CodingScreen
import com.maxim.jarvis.feature.dashboard.DashboardScreen
import com.maxim.jarvis.feature.devicecontrol.DeviceControlScreen
import com.maxim.jarvis.feature.downloads.DownloadsScreen
import com.maxim.jarvis.feature.files.FilesScreen
import com.maxim.jarvis.feature.memory.MemoryRoute
import com.maxim.jarvis.feature.onboarding.OnboardingScreen
import com.maxim.jarvis.feature.personas.PersonaDetailRoute
import com.maxim.jarvis.feature.personas.PersonasRoute
import com.maxim.jarvis.feature.privacy.PrivacyRoute
import com.maxim.jarvis.feature.providers.ProviderDetailScreen
import com.maxim.jarvis.feature.providers.ProvidersScreen
import com.maxim.jarvis.feature.research.ResearchScreen
import com.maxim.jarvis.feature.settings.SettingsScreen
import com.maxim.jarvis.feature.settings.SettingsSectionScreen
import com.maxim.jarvis.feature.terminal.TerminalScreen
import com.maxim.jarvis.feature.updatecenter.ForcedUpdateScreen
import com.maxim.jarvis.feature.updatecenter.UpdateCenterScreen
import com.maxim.jarvis.feature.voiceassistant.VoiceAssistantScreen
import com.maxim.jarvis.ui.AppLockGateScreen
import com.maxim.jarvis.ui.ExitConfirmationDialog
import com.maxim.jarvis.ui.MaximScaffold
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber

/**
 * Single-activity host for MAXIM.
 *
 * Configures edge-to-edge rendering, Compose window insets, root theming,
 * app-lock gating, mandatory update blocking, full typed navigation via [MaximNavHost],
 * double-back / confirmation exit handling, and cold/warm deep link dispatch.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var navController: NavHostController? = null
    private var pendingDeepLinkIntent by mutableStateOf<Intent?>(null)
    private var showExitDialog by mutableStateOf(false)
    private var lastBackPressAtMs: Long = 0L

    private val backPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            val state = viewModel.uiState.value
            if (state.mandatoryUpdate != null) {
                return
            }
            if (state.isLocked) {
                moveTaskToBack(true)
                return
            }
            if (showExitDialog) {
                showExitDialog = false
                return
            }

            val controller = navController
            if (controller != null && controller.previousBackStackEntry != null) {
                controller.safePopBackStack()
                return
            }

            val now = SystemClock.elapsedRealtime()
            if (state.doubleBackToExitEnabled && now - lastBackPressAtMs <= DOUBLE_BACK_WINDOW_MS) {
                showExitDialog = false
                finish()
            } else {
                lastBackPressAtMs = now
                showExitDialog = true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, backPressedCallback)
        logDeepLinkIfPresent(intent, source = "onCreate")
        pendingDeepLinkIntent = intent

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val controller = rememberNavController()
            navController = controller

            val darkTheme = when (uiState.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }

            LaunchedEffect(controller, pendingDeepLinkIntent, uiState.isInitialized, uiState.isLocked) {
                if (!uiState.isInitialized || uiState.isLocked || uiState.mandatoryUpdate != null) {
                    return@LaunchedEffect
                }
                val deepLinkIntent = pendingDeepLinkIntent ?: return@LaunchedEffect
                val routeExtra = deepLinkIntent.getStringExtra(NotificationHelper.EXTRA_DEEP_LINK_ROUTE)
                val handled = when (routeExtra) {
                    "voice" -> {
                        controller.navigateToVoiceAssistant()
                        true
                    }
                    "downloads" -> {
                        controller.navigateToDownloads()
                        true
                    }
                    "update_center" -> {
                        controller.navigateToUpdateCenter()
                        true
                    }
                    "automation" -> {
                        controller.navigateToSettingsSection("automation")
                        true
                    }
                    else -> controller.handleDeepLink(deepLinkIntent)
                }
                Timber.d("Deep link dispatched (route=%s, handled=%s)", routeExtra, handled)
                pendingDeepLinkIntent = null
            }

            MaximTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                        )
                        .imePadding(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    when {
                        uiState.isLocked -> {
                            AppLockGateScreen(
                                appLockManager = viewModel.appLockManager,
                                biometricHelper = viewModel.biometricHelper,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        uiState.mandatoryUpdate != null -> {
                            ForcedUpdateScreen(
                                requiredUpdate = uiState.mandatoryUpdate!!,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        uiState.isInitialized -> {
                            val startDestination = remember(uiState.onboardingCompleted) {
                                if (uiState.onboardingCompleted) {
                                    MaximRoute.Dashboard
                                } else {
                                    MaximRoute.Onboarding
                                }
                            }

                            val screens = remember(controller) {
                                buildMaximNavScreens(controller)
                            }

                            MaximScaffold(
                                navController = controller,
                                isForcedUpdate = false,
                            ) { innerPadding ->
                                MaximNavHost(
                                    screens = screens,
                                    navController = controller,
                                    startDestination = startDestination,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding),
                                )
                            }

                            if (showExitDialog) {
                                ExitConfirmationDialog(
                                    onConfirmExit = {
                                        showExitDialog = false
                                        finish()
                                    },
                                    onMinimize = {
                                        showExitDialog = false
                                        moveTaskToBack(true)
                                    },
                                    onDismiss = {
                                        showExitDialog = false
                                    },
                                    hasActiveTasks = uiState.hasActiveTasks,
                                    activeTaskSummary = uiState.activeTaskSummary,
                                )
                            }
                        }

                        else -> {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        viewModel.onAppBackgrounded()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        logDeepLinkIfPresent(intent, source = "onNewIntent")
        pendingDeepLinkIntent = intent
    }

    override fun onDestroy() {
        navController = null
        super.onDestroy()
    }

    private fun buildMaximNavScreens(controller: NavHostController): MaximNavScreens = MaximNavScreens(
        dashboard = {
            DashboardScreen(
                onNavigateToChatDetail = { controller.navigateToChatDetail(it) },
                onNavigateToVoiceAssistant = { controller.navigateToVoiceAssistant() },
                onNavigateToCoding = { controller.navigateToCoding() },
                onNavigateToResearch = { controller.navigateToResearch() },
                onNavigateToTerminal = { controller.navigateToTerminal() },
                onNavigateToFiles = { controller.navigateToFiles() },
                onNavigateToDownloads = { controller.navigateToDownloads() },
                onNavigateToDeviceControl = { controller.navigateToDeviceControl() },
                onNavigateToPersonas = { controller.navigateToPersonas() },
                onNavigateToMemory = { controller.navigateToMemory() },
                onNavigateToUpdates = { controller.navigateToUpdateCenter() },
                onNavigateToActivity = { controller.navigateToActivity() },
                onNavigateToProviders = { controller.navigateToProviders() },
                onNavigateToSettings = { controller.navigateToSettings() },
            )
        },
        chat = {
            ChatListScreen(
                onNavigateToChatDetail = { controller.navigateToChatDetail(it) },
            )
        },
        chatDetail = { conversationId ->
            ChatDetailScreen(
                conversationId = conversationId,
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        settings = {
            SettingsScreen(
                onNavigateToSection = { controller.navigateToSettingsSection(it) },
                onNavigateBack = null,
                onNavigateToProviders = { controller.navigateToProviders() },
                onNavigateToPersonas = { controller.navigateToPersonas() },
                onNavigateToMemory = { controller.navigateToMemory() },
                onNavigateToTerminal = { controller.navigateToTerminal() },
                onNavigateToActivity = { controller.navigateToActivity() },
            )
        },
        settingsSection = { section ->
            SettingsSectionScreen(
                section = section,
                onNavigateBack = { controller.safePopBackStack() },
                onNavigateToProviders = { controller.navigateToProviders() },
                onNavigateToPersonas = { controller.navigateToPersonas() },
                onNavigateToMemory = { controller.navigateToMemory() },
                onNavigateToTerminal = { controller.navigateToTerminal() },
                onNavigateToActivity = { controller.navigateToActivity() },
            )
        },
        providers = {
            ProvidersScreen(
                onNavigateToProviderDetail = { controller.navigateToProvider(it) },
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        providerDetail = { providerId ->
            ProviderDetailScreen(
                providerId = providerId,
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        personas = {
            PersonasRoute(
                onNavigateBack = { controller.safePopBackStack() },
                onNavigateToPersonaDetail = { controller.navigateToPersona(it) },
            )
        },
        personaDetail = { personaId ->
            PersonaDetailRoute(
                personaId = personaId,
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        voiceAssistant = {
            VoiceAssistantScreen(
                onNavigateBack = null,
            )
        },
        deviceControl = {
            DeviceControlScreen(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        terminal = {
            TerminalScreen(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        coding = {
            CodingScreen(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        research = {
            ResearchScreen(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        files = {
            FilesScreen(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        downloads = {
            DownloadsScreen(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        updateCenter = {
            UpdateCenterScreen(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        memory = {
            MemoryRoute(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        activity = {
            ActivityScreen(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        privacy = {
            PrivacyRoute(
                onNavigateBack = { controller.safePopBackStack() },
            )
        },
        onboarding = {
            OnboardingScreen(
                onOnboardingCompleted = { controller.completeOnboardingToDashboard() },
            )
        },
    )

    private fun logDeepLinkIfPresent(intent: Intent?, source: String) {
        val data = intent?.data ?: return
        Timber.d(
            "Received deep link in %s: scheme=%s host=%s",
            source,
            data.scheme.orEmpty(),
            data.host.orEmpty(),
        )
    }

    private companion object {
        const val DOUBLE_BACK_WINDOW_MS = 2_000L
    }
}
