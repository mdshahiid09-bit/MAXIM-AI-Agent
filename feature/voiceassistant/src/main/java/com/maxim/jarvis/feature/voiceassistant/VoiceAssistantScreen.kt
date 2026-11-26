package com.maxim.jarvis.feature.voiceassistant

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextButton
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.ReactiveVoiceWaveform
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.permissions.PermissionStatus
import com.maxim.jarvis.feature.voiceassistant.component.RecognizedTextDisplay
import com.maxim.jarvis.feature.voiceassistant.component.VoiceOrbAnimation

/**
 * Full-screen futuristic Voice Assistant HUD route.
 */
@Composable
fun VoiceAssistantScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    viewModel: VoiceAssistantViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onMicrophonePermissionResult(granted = granted, activity = activity)
    }

    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionState(activity)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    VoiceAssistantContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onRequestMicPermission = {
            if (uiState.micPermissionStatus == PermissionStatus.PERMANENTLY_DENIED) {
                viewModel.openMicPermissionSettings(activity)
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onOpenMicSettings = { viewModel.openMicPermissionSettings(activity) },
        onMicTap = viewModel::onMicTap,
        onPushToTalkPress = viewModel::onPushToTalkPress,
        onPushToTalkRelease = viewModel::onPushToTalkRelease,
        onStopSpeakingOrSession = viewModel::stopSpeakingOrSession,
        onToggleContinuousMode = viewModel::toggleContinuousMode,
        onToggleGeminiLive = viewModel::toggleGeminiLiveMode,
        onToggleWakeWord = viewModel::toggleWakeWord,
        onSelectLanguage = viewModel::selectLanguage,
        onSwitchPersona = viewModel::switchPersona,
        onDismissNotice = viewModel::dismissNotice,
        onClearTranscript = viewModel::clearTranscript,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantContent(
    uiState: VoiceAssistantUiState,
    onNavigateBack: (() -> Unit)?,
    onRequestMicPermission: () -> Unit,
    onOpenMicSettings: () -> Unit,
    onMicTap: () -> Unit,
    onPushToTalkPress: () -> Unit,
    onPushToTalkRelease: () -> Unit,
    onStopSpeakingOrSession: () -> Unit,
    onToggleContinuousMode: () -> Unit,
    onToggleGeminiLive: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSwitchPersona: (String) -> Unit,
    onDismissNotice: () -> Unit,
    onClearTranscript: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    var showTranscriptSheet by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showPersonaMenu by remember { mutableStateOf(false) }

    val activeNotice = uiState.statusNotice
        ?: uiState.wakeWordNotice
        ?: uiState.ttsCapabilityNotice

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MaximTopBar(
                title = "Voice HUD",
                subtitle = "${uiState.activePersona.displayName.uppercase()} • ${uiState.selectedLanguage.uppercase()}",
                navigationIcon = if (onNavigateBack != null) MaximIcons.ArrowBack else null,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Navigate back",
                showStatusIndicator = true,
                statusColor = when (uiState.phase) {
                    VoiceAssistantPhase.Idle -> extendedColors.cyan
                    VoiceAssistantPhase.Listening -> extendedColors.success
                    VoiceAssistantPhase.Thinking -> extendedColors.violet
                    VoiceAssistantPhase.Speaking -> extendedColors.electricBlue
                },
                actions = {
                    // Language selector
                    Box {
                        MaximIconButton(
                            icon = MaximIcons.Language,
                            contentDescription = "Select voice language",
                            onClick = { showLanguageMenu = true },
                            size = 48.dp,
                        )
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false },
                        ) {
                            uiState.availableLanguages.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.displayName,
                                            color = if (option.tag == uiState.selectedLanguage) {
                                                extendedColors.cyan
                                            } else {
                                                extendedColors.textPrimary
                                            },
                                        )
                                    },
                                    trailingIcon = if (option.tag == uiState.selectedLanguage) {
                                        {
                                            Icon(
                                                imageVector = MaximIcons.Check,
                                                contentDescription = null,
                                                tint = extendedColors.cyan,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        onSelectLanguage(option.tag)
                                        showLanguageMenu = false
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Persona quick switch
                    Box {
                        MaximIconButton(
                            icon = MaximIcons.Person,
                            contentDescription = "Switch persona",
                            onClick = { showPersonaMenu = true },
                            size = 48.dp,
                        )
                        DropdownMenu(
                            expanded = showPersonaMenu,
                            onDismissRequest = { showPersonaMenu = false },
                        ) {
                            uiState.availablePersonas.forEach { persona ->
                                val isSelected = persona.id == uiState.activePersona.id
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = persona.displayName,
                                            color = if (isSelected) extendedColors.cyan else extendedColors.textPrimary,
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = MaximIcons.Check,
                                                contentDescription = null,
                                                tint = extendedColors.cyan,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        onSwitchPersona(persona.id)
                                        showPersonaMenu = false
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Transcript drawer trigger
                    MaximIconButton(
                        icon = MaximIcons.History,
                        contentDescription = "Open voice transcript",
                        onClick = { showTranscriptSheet = true },
                        size = 48.dp,
                    )
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = if (extendedColors.isDark) {
                        MaximGradients.DarkBackdrop
                    } else {
                        MaximGradients.LightBackdrop
                    },
                )
                .padding(innerPadding)
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top notices / permission rationale
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!uiState.hasMicrophonePermission) {
                        MicrophonePermissionRationaleCard(
                            isPermanentlyDenied = uiState.micPermissionStatus == PermissionStatus.PERMANENTLY_DENIED,
                            onGrantClick = onRequestMicPermission,
                            onOpenSettingsClick = onOpenMicSettings,
                        )
                    } else if (!uiState.isRecognitionAvailable) {
                        NoticeBannerCard(
                            icon = MaximIcons.Warning,
                            message = "Android SpeechRecognizer service is unavailable on this device.",
                            accentColor = extendedColors.warning,
                        )
                    }

                    AnimatedVisibility(
                        visible = !activeNotice.isNullOrBlank(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        if (!activeNotice.isNullOrBlank()) {
                            NoticeBannerCard(
                                icon = MaximIcons.Info,
                                message = activeNotice,
                                accentColor = extendedColors.cyan,
                                onDismiss = if (uiState.statusNotice != null) onDismissNotice else null,
                            )
                        }
                    }
                }

                // Centerpiece Orb + Reactive Waveform + Live Transcript
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    VoiceOrbAnimation(
                        phase = uiState.phase,
                        amplitude = uiState.amplitude,
                        detectedEmotion = uiState.detectedEmotion,
                        onOrbClick = onMicTap,
                        orbSize = 200.dp,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    ReactiveVoiceWaveform(
                        currentAmplitude = uiState.amplitude,
                        isActive = uiState.phase == VoiceAssistantPhase.Listening ||
                            uiState.phase == VoiceAssistantPhase.Speaking,
                        barCount = 30,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .height(52.dp),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    RecognizedTextDisplay(
                        phase = uiState.phase,
                        partialText = uiState.partialText,
                        finalText = uiState.finalText,
                        responseText = uiState.responseText,
                        personaName = uiState.activePersona.displayName,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Voice HUD Controls
                VoiceHudControlDock(
                    phase = uiState.phase,
                    isContinuousMode = uiState.isContinuousMode,
                    isGeminiLiveMode = uiState.isGeminiLiveMode,
                    isWakeWordEnabled = uiState.isWakeWordEnabled,
                    wakeWord = uiState.wakeWord,
                    hasMicPermission = uiState.hasMicrophonePermission,
                    onMicTap = onMicTap,
                    onPushToTalkPress = onPushToTalkPress,
                    onPushToTalkRelease = onPushToTalkRelease,
                    onStopClick = onStopSpeakingOrSession,
                    onToggleContinuous = onToggleContinuousMode,
                    onToggleGeminiLive = onToggleGeminiLive,
                    onToggleWakeWord = onToggleWakeWord,
                )
            }
        }
    }

    if (showTranscriptSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTranscriptSheet = false },
            sheetState = sheetState,
            containerColor = extendedColors.surfaceLevel1,
        ) {
            VoiceTranscriptSheetContent(
                entries = uiState.transcriptHistory,
                onClear = onClearTranscript,
                onClose = { showTranscriptSheet = false },
            )
        }
    }
}

@Composable
private fun MicrophonePermissionRationaleCard(
    isPermanentlyDenied: Boolean,
    onGrantClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = extendedColors.warning.copy(alpha = 0.6f),
        glowColor = extendedColors.warningGlow,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(extendedColors.warning.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MaximIcons.MicOff,
                    contentDescription = null,
                    tint = extendedColors.warning,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Microphone Access Required",
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                )
                Text(
                    text = if (isPermanentlyDenied) {
                        "RECORD_AUDIO is blocked. Enable Microphone in Android Settings to use voice commands."
                    } else {
                        "MAXIM needs RECORD_AUDIO permission to hear your voice commands and transcribe speech."
                    },
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (isPermanentlyDenied) {
            MaximSecondaryButton(
                text = "Open App Settings",
                onClick = onOpenSettingsClick,
                leadingIcon = MaximIcons.Settings,
                borderColor = extendedColors.warning,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            MaximPrimaryButton(
                text = "Grant Microphone Permission",
                onClick = onGrantClick,
                leadingIcon = MaximIcons.Mic,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun NoticeBannerCard(
    icon: ImageVector,
    message: String,
    accentColor: Color,
    onDismiss: (() -> Unit)? = null,
) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaximShapeTokens.Chip)
            .background(accentColor.copy(alpha = 0.12f))
            .border(1.dp, accentColor.copy(alpha = 0.35f), MaximShapeTokens.Chip)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = message,
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        if (onDismiss != null) {
            Icon(
                imageVector = MaximIcons.Close,
                contentDescription = "Dismiss notice",
                tint = extendedColors.textTertiary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onDismiss),
            )
        }
    }
}

@Composable
private fun VoiceHudControlDock(
    phase: VoiceAssistantPhase,
    isContinuousMode: Boolean,
    isGeminiLiveMode: Boolean,
    isWakeWordEnabled: Boolean,
    wakeWord: String,
    hasMicPermission: Boolean,
    onMicTap: () -> Unit,
    onPushToTalkPress: () -> Unit,
    onPushToTalkRelease: () -> Unit,
    onStopClick: () -> Unit,
    onToggleContinuous: () -> Unit,
    onToggleGeminiLive: () -> Unit,
    onToggleWakeWord: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val isBusy = phase != VoiceAssistantPhase.Idle

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HudModeChip(
            label = if (isGeminiLiveMode) "Gemini 3.8 Live: ON" else "Gemini 3.8 Live",
            icon = MaximIcons.Mic,
            selected = isGeminiLiveMode,
            enabled = hasMicPermission,
            onClick = onToggleGeminiLive,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudModeChip(
                label = if (isContinuousMode) "Continuous" else "Push-to-Talk",
                icon = if (isContinuousMode) MaximIcons.Refresh else MaximIcons.Mic,
                selected = isContinuousMode,
                enabled = hasMicPermission,
                onClick = onToggleContinuous,
                modifier = Modifier.weight(1f),
            )
            HudModeChip(
                label = if (isWakeWordEnabled) "Wake: $wakeWord" else "Wake Word Off",
                icon = MaximIcons.Notifications,
                selected = isWakeWordEnabled,
                enabled = hasMicPermission,
                onClick = onToggleWakeWord,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Stop / Interrupt button
            MaximIconButton(
                icon = MaximIcons.Stop,
                contentDescription = "Interrupt or stop voice session",
                onClick = onStopClick,
                enabled = isBusy || isContinuousMode || isWakeWordEnabled,
                selected = isBusy,
                size = 54.dp,
                iconSize = 24.dp,
                borderColor = if (isBusy) MaximTheme.colorScheme.error else extendedColors.glassBorder,
                contentColor = if (isBusy) MaximTheme.colorScheme.error else extendedColors.textSecondary,
            )

            // Main Microphone Control (supports both tap and hold in Push-to-Talk)
            val micBrush = if (phase == VoiceAssistantPhase.Listening) {
                Brush.linearGradient(listOf(extendedColors.success, extendedColors.cyan))
            } else {
                MaximGradients.PrimaryAction
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        brush = if (hasMicPermission) {
                            micBrush
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    extendedColors.surfaceLevel3,
                                    extendedColors.surfaceLevel2,
                                ),
                            )
                        },
                    )
                    .border(
                        width = 2.dp,
                        color = if (hasMicPermission) Color.White.copy(alpha = 0.45f) else extendedColors.glassBorder,
                        shape = CircleShape,
                    )
                    .pointerInput(hasMicPermission, isContinuousMode, phase) {
                        detectTapGestures(
                            onTap = { onMicTap() },
                            onPress = {
                                if (!isContinuousMode && phase == VoiceAssistantPhase.Idle && hasMicPermission) {
                                    onPushToTalkPress()
                                    val released = tryAwaitRelease()
                                    if (released) {
                                        onPushToTalkRelease()
                                    }
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when (phase) {
                        VoiceAssistantPhase.Listening -> MaximIcons.Mic
                        VoiceAssistantPhase.Speaking,
                        VoiceAssistantPhase.Thinking -> MaximIcons.Pause
                        VoiceAssistantPhase.Idle -> if (hasMicPermission) MaximIcons.Mic else MaximIcons.MicOff
                    },
                    contentDescription = when (phase) {
                        VoiceAssistantPhase.Listening -> "Stop listening"
                        VoiceAssistantPhase.Speaking,
                        VoiceAssistantPhase.Thinking -> "Interrupt and listen"
                        VoiceAssistantPhase.Idle -> "Start listening"
                    },
                    tint = if (hasMicPermission) Color(0xFF04121C) else extendedColors.textDisabled,
                    modifier = Modifier.size(30.dp),
                )
            }

            // Placeholder symmetry spacer / quick mute-interrupt button
            MaximIconButton(
                icon = MaximIcons.VolumeMute,
                contentDescription = "Stop speaking",
                onClick = onStopClick,
                enabled = phase == VoiceAssistantPhase.Speaking,
                size = 54.dp,
                iconSize = 24.dp,
            )
        }
    }
}

@Composable
private fun HudModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val accent = if (selected) extendedColors.cyan else extendedColors.textSecondary
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(MaximShapeTokens.Pill)
            .background(
                if (selected) extendedColors.cyan.copy(alpha = 0.16f) else extendedColors.glassSurface,
            )
            .border(
                width = 1.dp,
                color = if (selected) extendedColors.cyan.copy(alpha = 0.6f) else extendedColors.glassBorder,
                shape = MaximShapeTokens.Pill,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) accent else extendedColors.textDisabled,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaximTheme.typography.labelMedium,
            color = if (enabled) accent else extendedColors.textDisabled,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VoiceTranscriptSheetContent(
    entries: List<VoiceTranscriptEntry>,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Voice Session Transcript",
                    style = MaximTheme.typography.titleLarge,
                    color = extendedColors.textPrimary,
                )
                Text(
                    text = "${entries.size} turn(s) recorded",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textTertiary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entries.isNotEmpty()) {
                    MaximTextButton(
                        text = "Clear",
                        onClick = onClear,
                    )
                }
                MaximIconButton(
                    icon = MaximIcons.Close,
                    contentDescription = "Close transcript",
                    onClick = onClose,
                    size = 48.dp,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No voice turns yet. Start speaking to populate the transcript.",
                    style = MaximTheme.typography.bodyMedium,
                    color = extendedColors.textSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(entries.asReversed(), key = { it.id }) { entry ->
                    GlassmorphicCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = entry.personaName,
                                style = MaximTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = extendedColors.cyan,
                            )
                            Text(
                                text = entry.timestampLabel,
                                style = MaximTheme.typography.labelSmall,
                                color = extendedColors.textTertiary,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "You: ${entry.userText}",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${entry.personaName}: ${entry.assistantText}",
                            style = MaximTheme.typography.bodyMedium,
                            color = extendedColors.textPrimary,
                        )
                        if (!entry.simulatedEmotionLabel.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Simulated Expression: ${entry.simulatedEmotionLabel}",
                                style = MaximTheme.typography.labelSmall,
                                color = extendedColors.violetLight,
                            )
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
