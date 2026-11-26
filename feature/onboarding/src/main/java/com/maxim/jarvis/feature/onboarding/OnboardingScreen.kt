package com.maxim.jarvis.feature.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.AiOrbState
import com.maxim.jarvis.core.designsystem.component.AnimatedAiOrb
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.onboarding.component.FeatureShowcase
import com.maxim.jarvis.feature.onboarding.component.OnboardingPage
import com.maxim.jarvis.feature.onboarding.component.PersonaSelector
import com.maxim.jarvis.feature.onboarding.component.WelcomeAnimation
import kotlinx.coroutines.launch

private const val TOTAL_ONBOARDING_STEPS = 9

/**
 * Full 9-step onboarding flow built on [HorizontalPager] with Back/Next navigation,
 * Skip/Resume later support, real AI provider connection testing, TTS voice preview,
 * and optional runtime permission requests.
 */
@Composable
fun OnboardingScreen(
    onOnboardingCompleted: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    OnboardingScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onUserNameChange = viewModel::updateUserName,
        onNicknameChange = viewModel::updateNickname,
        onOccupationChange = viewModel::updateOccupation,
        onSelectPersona = viewModel::selectPersona,
        onSelectVoiceLanguage = viewModel::selectVoiceLanguage,
        onAutoSpeakChange = viewModel::setAutoSpeakResponses,
        onPreviewVoice = viewModel::previewVoice,
        onSelectProvider = viewModel::selectProvider,
        onApiKeyChange = viewModel::updateApiKeyInput,
        onTestConnection = viewModel::testProviderConnection,
        onConfigureProviderLater = viewModel::configureProviderLater,
        onRequestMicrophone = {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        },
        onRequestNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.openNotificationSettingsFallback()
            }
        },
        onMemoryEnabledChange = viewModel::setMemoryEnabled,
        onAutoSaveMemoryChange = viewModel::setAutoSaveMemory,
        onBiometricLockChange = viewModel::setBiometricLockEnabled,
        onTelemetryOptInChange = viewModel::setTelemetryOptIn,
        onComplete = { viewModel.completeOnboarding(onOnboardingCompleted) },
        onSkip = { viewModel.skipOnboarding(onOnboardingCompleted) },
        modifier = modifier,
    )
}

@Composable
fun OnboardingScreenContent(
    uiState: OnboardingUiState,
    onUserNameChange: (String) -> Unit,
    onNicknameChange: (String) -> Unit,
    onOccupationChange: (String) -> Unit,
    onSelectPersona: (String) -> Unit,
    onSelectVoiceLanguage: (VoiceLanguageOption) -> Unit,
    onAutoSpeakChange: (Boolean) -> Unit,
    onPreviewVoice: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onConfigureProviderLater: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onRequestNotifications: () -> Unit,
    onMemoryEnabledChange: (Boolean) -> Unit,
    onAutoSaveMemoryChange: (Boolean) -> Unit,
    onBiometricLockChange: (Boolean) -> Unit,
    onTelemetryOptInChange: (Boolean) -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val backdrop = if (extendedColors.isDark) MaximGradients.DarkBackdrop else MaximGradients.LightBackdrop
    val pagerState = rememberPagerState(pageCount = { TOTAL_ONBOARDING_STEPS })
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop)
            .imePadding(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            OnboardingTopProgressBar(
                currentPage = pagerState.currentPage,
                totalPages = TOTAL_ONBOARDING_STEPS,
                onSkip = onSkip,
            )
        },
        bottomBar = {
            OnboardingBottomNavigation(
                currentPage = pagerState.currentPage,
                totalPages = TOTAL_ONBOARDING_STEPS,
                isCompleting = uiState.isCompleting,
                onBack = {
                    if (pagerState.currentPage > 0) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                    }
                },
                onNext = {
                    if (pagerState.currentPage < TOTAL_ONBOARDING_STEPS - 1) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        onComplete()
                    }
                },
            )
        },
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { page ->
            when (page) {
                0 -> WelcomeAnimation()
                1 -> OnboardingPage(
                    stepLabel = "Step 2 of 9 • Capabilities",
                    title = "What MAXIM Can Do",
                    subtitle = "Built as a full-stack native Android co-pilot.",
                ) {
                    FeatureShowcase()
                }

                2 -> UserProfileStep(
                    userName = uiState.userName,
                    nickname = uiState.nickname,
                    occupation = uiState.occupation,
                    onUserNameChange = onUserNameChange,
                    onNicknameChange = onNicknameChange,
                    onOccupationChange = onOccupationChange,
                )

                3 -> OnboardingPage(
                    stepLabel = "Step 4 of 9 • Default Persona",
                    title = "Choose Your Assistant",
                    subtitle = "Pick your default persona. You can switch anytime from chat or settings.",
                ) {
                    PersonaSelector(
                        selectedPersonaKey = uiState.selectedPersonaKey,
                        onSelectPersona = onSelectPersona,
                    )
                }

                4 -> VoiceLanguageStep(
                    selectedLanguage = uiState.selectedVoiceLanguage,
                    autoSpeakResponses = uiState.autoSpeakResponses,
                    isSpeakingPreview = uiState.isSpeakingPreview,
                    onSelectLanguage = onSelectVoiceLanguage,
                    onAutoSpeakChange = onAutoSpeakChange,
                    onPreviewVoice = onPreviewVoice,
                )

                5 -> ProviderSetupStep(
                    uiState = uiState,
                    onSelectProvider = onSelectProvider,
                    onApiKeyChange = onApiKeyChange,
                    onTestConnection = onTestConnection,
                    onConfigureLater = {
                        onConfigureProviderLater()
                        scope.launch { pagerState.animateScrollToPage(6) }
                    },
                )

                6 -> OptionalPermissionsStep(
                    microphoneGranted = uiState.microphoneGranted,
                    notificationsGranted = uiState.notificationsGranted,
                    onRequestMicrophone = onRequestMicrophone,
                    onRequestNotifications = onRequestNotifications,
                )

                7 -> MemoryPrivacyStep(
                    memoryEnabled = uiState.memoryEnabled,
                    autoSaveMemory = uiState.autoSaveMemory,
                    biometricLockEnabled = uiState.biometricLockEnabled,
                    telemetryOptIn = uiState.telemetryOptIn,
                    onMemoryEnabledChange = onMemoryEnabledChange,
                    onAutoSaveMemoryChange = onAutoSaveMemoryChange,
                    onBiometricLockChange = onBiometricLockChange,
                    onTelemetryOptInChange = onTelemetryOptInChange,
                )

                8 -> CompletionSummaryStep(uiState = uiState)
            }
        }
    }
}

@Composable
private fun OnboardingTopProgressBar(
    currentPage: Int,
    totalPages: Int,
    onSkip: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val progress = ((currentPage + 1).toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "MAXIM SETUP",
                style = MaximTheme.typography.hudLabel,
                color = extendedColors.cyan,
            )
            if (currentPage < totalPages - 1) {
                MaximTextButton(
                    text = "Skip",
                    onClick = onSkip,
                )
            } else {
                Spacer(modifier = Modifier.height(48.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(MaximShapeTokens.Pill)
                .background(extendedColors.surfaceLevel2),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .clip(MaximShapeTokens.Pill)
                    .background(Brush.horizontalGradient(MaximColors.CyanElectricGradientColors)),
            )
        }
    }
}

@Composable
private fun OnboardingBottomNavigation(
    currentPage: Int,
    totalPages: Int,
    isCompleting: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val isFirst = currentPage == 0
    val isLast = currentPage == totalPages - 1

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isFirst) {
            MaximSecondaryButton(
                text = "Back",
                onClick = onBack,
                leadingIcon = MaximIcons.ArrowBack,
                modifier = Modifier.weight(1f),
            )
        }
        MaximPrimaryButton(
            text = when {
                isLast -> "Launch MAXIM"
                isFirst -> "Get Started"
                else -> "Next"
            },
            onClick = onNext,
            isLoading = isCompleting,
            trailingIcon = if (isLast) MaximIcons.Check else MaximIcons.ArrowForward,
            modifier = Modifier.weight(if (isFirst) 1f else 1.4f),
        )
    }
}

@Composable
private fun UserProfileStep(
    userName: String,
    nickname: String,
    occupation: String,
    onUserNameChange: (String) -> Unit,
    onNicknameChange: (String) -> Unit,
    onOccupationChange: (String) -> Unit,
) {
    OnboardingPage(
        stepLabel = "Step 3 of 9 • Your Profile",
        title = "Introduce Yourself",
        subtitle = "MAXIM personalizes greetings, tone, and context using your profile.",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MaximTextField(
                value = userName,
                onValueChange = onUserNameChange,
                label = "Full Name",
                placeholder = "e.g. Shahid Khan",
                leadingIcon = MaximIcons.Person,
                imeAction = ImeAction.Next,
            )
            MaximTextField(
                value = nickname,
                onValueChange = onNicknameChange,
                label = "Preferred Nickname",
                placeholder = "How should MAXIM address you?",
                leadingIcon = MaximIcons.Edit,
                imeAction = ImeAction.Next,
            )
            MaximTextField(
                value = occupation,
                onValueChange = onOccupationChange,
                label = "Role / Occupation (optional)",
                placeholder = "e.g. Android Engineer, Student, Founder",
                leadingIcon = MaximIcons.Code,
                imeAction = ImeAction.Done,
            )
        }
    }
}

@Composable
private fun VoiceLanguageStep(
    selectedLanguage: VoiceLanguageOption,
    autoSpeakResponses: Boolean,
    isSpeakingPreview: Boolean,
    onSelectLanguage: (VoiceLanguageOption) -> Unit,
    onAutoSpeakChange: (Boolean) -> Unit,
    onPreviewVoice: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    OnboardingPage(
        stepLabel = "Step 5 of 9 • Voice & Language",
        title = "Voice & Language",
        subtitle = "Pick your preferred speech language and test the device TTS voice.",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VoiceLanguageOption.entries.forEach { option ->
                val selected = option == selectedLanguage
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (selected) extendedColors.cyan else extendedColors.glassBorder,
                    borderWidth = if (selected) 1.5.dp else 1.dp,
                    contentPadding = PaddingValues(14.dp),
                    onClick = { onSelectLanguage(option) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                style = MaximTheme.typography.titleSmall,
                                color = extendedColors.textPrimary,
                            )
                            Text(
                                text = option.subtitle,
                                style = MaximTheme.typography.bodySmall,
                                color = extendedColors.textSecondary,
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = MaximIcons.Check,
                                contentDescription = "Selected",
                                tint = extendedColors.cyan,
                            )
                        }
                    }
                }
            }

            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Speak Responses",
                            style = MaximTheme.typography.titleSmall,
                            color = extendedColors.textPrimary,
                        )
                        Text(
                            text = "Read assistant replies aloud automatically",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                        )
                    }
                    Switch(
                        checked = autoSpeakResponses,
                        onCheckedChange = onAutoSpeakChange,
                    )
                }
            }

            MaximSecondaryButton(
                text = if (isSpeakingPreview) "Stop Voice Preview" else "Preview Voice",
                onClick = onPreviewVoice,
                leadingIcon = if (isSpeakingPreview) MaximIcons.Stop else MaximIcons.VolumeUp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ProviderSetupStep(
    uiState: OnboardingUiState,
    onSelectProvider: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onConfigureLater: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    var showApiKey by remember { mutableStateOf(false) }

    OnboardingPage(
        stepLabel = "Step 6 of 9 • AI Provider",
        title = "Connect an AI Provider",
        subtitle = "Enter an API key and verify connectivity, or configure it later in Settings.",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (uiState.providers.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    uiState.providers.take(3).forEach { provider ->
                        val selected = provider.id == uiState.selectedProvider?.id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(MaximShapeTokens.Chip)
                                .background(
                                    if (selected) {
                                        extendedColors.cyan.copy(alpha = 0.18f)
                                    } else {
                                        extendedColors.surfaceLevel2.copy(alpha = 0.6f)
                                    },
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) extendedColors.cyan else extendedColors.glassBorder,
                                    shape = MaximShapeTokens.Chip,
                                )
                                .clickable { onSelectProvider(provider.id) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = provider.name,
                                style = MaximTheme.typography.labelMedium,
                                color = if (selected) extendedColors.cyan else extendedColors.textSecondary,
                            )
                        }
                    }
                }
            }

            MaximTextField(
                value = uiState.apiKeyInput,
                onValueChange = onApiKeyChange,
                label = "${uiState.selectedProvider?.name ?: "AI Provider"} API Key",
                placeholder = "Paste API key (stored encrypted on device)",
                leadingIcon = MaximIcons.Lock,
                keyboardType = KeyboardType.Password,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    MaximIconButton(
                        icon = if (showApiKey) MaximIcons.VisibilityOff else MaximIcons.Visibility,
                        contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                        onClick = { showApiKey = !showApiKey },
                        size = 48.dp,
                        iconSize = 18.dp,
                    )
                },
                imeAction = ImeAction.Done,
            )

            MaximPrimaryButton(
                text = "Test Connection",
                onClick = onTestConnection,
                isLoading = uiState.isTestingConnection,
                leadingIcon = MaximIcons.Wifi,
                modifier = Modifier.fillMaxWidth(),
            )

            val result = uiState.connectionResult
            if (result != null) {
                val statusColor = if (result.isConnected) extendedColors.success else MaximTheme.colorScheme.error
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = statusColor.copy(alpha = 0.6f),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (result.isConnected) MaximIcons.Check else MaximIcons.Error,
                            contentDescription = null,
                            tint = statusColor,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (result.isConnected) {
                                    "Connection Verified (${result.latencyMs} ms)"
                                } else {
                                    "Connection Failed"
                                },
                                style = MaximTheme.typography.titleSmall,
                                color = statusColor,
                            )
                            val detail = if (result.isConnected) {
                                "${result.availableModelsCount} models available"
                            } else {
                                result.errorMessage ?: "Check your API key and network."
                            }
                            Text(
                                text = detail,
                                style = MaximTheme.typography.bodySmall,
                                color = extendedColors.textSecondary,
                            )
                        }
                    }
                }
            }

            MaximTextButton(
                text = "Configure later",
                onClick = onConfigureLater,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun OptionalPermissionsStep(
    microphoneGranted: Boolean,
    notificationsGranted: Boolean,
    onRequestMicrophone: () -> Unit,
    onRequestNotifications: () -> Unit,
) {
    OnboardingPage(
        stepLabel = "Step 7 of 9 • Optional Permissions",
        title = "Permissions (Optional)",
        subtitle = "Only requested when you tap Enable. You can continue without granting any permission.",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PermissionOptionCard(
                title = "Microphone",
                description = "Enables hands-free voice commands and speech transcription.",
                icon = MaximIcons.Mic,
                isGranted = microphoneGranted,
                onEnable = onRequestMicrophone,
            )
            PermissionOptionCard(
                title = "Notifications",
                description = "Shows download progress, reminders, and app update alerts.",
                icon = MaximIcons.Notifications,
                isGranted = notificationsGranted,
                onEnable = onRequestNotifications,
            )
        }
    }
}

@Composable
private fun PermissionOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    onEnable: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val accent = if (isGranted) extendedColors.success else extendedColors.cyan

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.45f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isGranted) MaximIcons.Check else icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                )
                Text(
                    text = description,
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        MaximSecondaryButton(
            text = if (isGranted) "Enabled" else "Enable $title",
            onClick = onEnable,
            enabled = !isGranted,
            borderColor = accent,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MemoryPrivacyStep(
    memoryEnabled: Boolean,
    autoSaveMemory: Boolean,
    biometricLockEnabled: Boolean,
    telemetryOptIn: Boolean,
    onMemoryEnabledChange: (Boolean) -> Unit,
    onAutoSaveMemoryChange: (Boolean) -> Unit,
    onBiometricLockChange: (Boolean) -> Unit,
    onTelemetryOptInChange: (Boolean) -> Unit,
) {
    OnboardingPage(
        stepLabel = "Step 8 of 9 • Memory & Privacy",
        title = "Memory & Privacy",
        subtitle = "Control how MAXIM remembers facts and protects your local workspace.",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PreferenceToggleCard(
                title = "Long-Term Memory",
                description = "Store facts and preferences locally on your device.",
                checked = memoryEnabled,
                onCheckedChange = onMemoryEnabledChange,
            )
            PreferenceToggleCard(
                title = "Auto-Save Important Context",
                description = "Automatically extract helpful facts from conversations.",
                checked = autoSaveMemory,
                onCheckedChange = onAutoSaveMemoryChange,
            )
            PreferenceToggleCard(
                title = "Biometric App Lock",
                description = "Require fingerprint or device credentials to open MAXIM.",
                checked = biometricLockEnabled,
                onCheckedChange = onBiometricLockChange,
            )
            PreferenceToggleCard(
                title = "Anonymous Diagnostics",
                description = "Disabled by default. Opt in only if you want to share crash metrics.",
                checked = telemetryOptIn,
                onCheckedChange = onTelemetryOptInChange,
            )
        }
    }
}

@Composable
private fun PreferenceToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = title,
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                )
                Text(
                    text = description,
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

@Composable
private fun CompletionSummaryStep(uiState: OnboardingUiState) {
    val extendedColors = MaximTheme.extendedColors
    val displayName = uiState.nickname.ifBlank { uiState.userName }.ifBlank { "User" }

    OnboardingPage(
        stepLabel = "Step 9 of 9 • Ready",
        title = "All Systems Ready, $displayName",
        subtitle = "Your MAXIM workspace is configured. Tap Launch MAXIM to open your Dashboard.",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AnimatedAiOrb(
                state = AiOrbState.Idle,
                size = 132.dp,
            )

            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryRow(label = "Profile", value = displayName)
                    SummaryRow(label = "Default Persona", value = uiState.selectedPersonaKey.uppercase())
                    SummaryRow(label = "Voice Language", value = uiState.selectedVoiceLanguage.label)
                    SummaryRow(
                        label = "AI Provider",
                        value = when {
                            uiState.connectionResult?.isConnected == true ->
                                "${uiState.selectedProvider?.name ?: "Provider"} (Verified)"
                            uiState.providerConfiguredLater -> "Configure later"
                            else -> uiState.selectedProvider?.name ?: "Configure in Settings"
                        },
                    )
                    SummaryRow(
                        label = "Memory",
                        value = if (uiState.memoryEnabled) "Enabled (On-device)" else "Disabled",
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.textTertiary,
        )
        Text(
            text = value,
            style = MaximTheme.typography.labelMedium,
            color = extendedColors.textPrimary,
        )
    }
}
