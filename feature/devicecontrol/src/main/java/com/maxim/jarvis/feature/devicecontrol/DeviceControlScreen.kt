package com.maxim.jarvis.feature.devicecontrol

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.devicecontrol.component.DeviceInfoCard
import com.maxim.jarvis.feature.devicecontrol.component.ToggleCard
import kotlin.math.roundToInt

/**
 * Hardware, system telemetry, Accessibility, Shizuku, and installed app launcher screen.
 */
@Composable
fun DeviceControlScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    viewModel: DeviceControlViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshLiveTelemetry()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.actionFeedback) {
        val message = uiState.actionFeedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearFeedback()
    }

    DeviceControlContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onRefresh = viewModel::refreshAll,
        onToggleFlashlight = viewModel::toggleFlashlight,
        onOpenWifiSettings = {
            viewModel.openSystemSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi")
        },
        onOpenBluetoothSettings = {
            viewModel.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth")
        },
        onOpenDisplaySettings = {
            viewModel.openSystemSettings(Settings.ACTION_DISPLAY_SETTINGS, "Display")
        },
        onOpenSoundSettings = {
            viewModel.openSystemSettings(Settings.ACTION_SOUND_SETTINGS, "Sound")
        },
        onVolumeChange = viewModel::setVolumePercent,
        onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
        onOpenShizukuApp = viewModel::openShizukuApp,
        onSearchQueryChange = viewModel::onAppSearchQueryChanged,
        onLaunchApp = viewModel::launchApp,
        onOpenAppInfo = viewModel::openAppInfo,
        modifier = modifier,
    )
}

@Composable
fun DeviceControlContent(
    uiState: DeviceControlUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: (() -> Unit)?,
    onRefresh: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenDisplaySettings: () -> Unit,
    onOpenSoundSettings: () -> Unit,
    onVolumeChange: (streamType: Int, percent: Int) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onLaunchApp: (InstalledAppItem) -> Unit,
    onOpenAppInfo: (InstalledAppItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            MaximTopBar(
                title = "Device Control",
                subtitle = "HARDWARE & SYSTEM HUD",
                navigationIcon = if (onNavigateBack != null) MaximIcons.ArrowBack else null,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Navigate back",
                showStatusIndicator = true,
                statusColor = if (uiState.network.isConnected) {
                    extendedColors.success
                } else {
                    extendedColors.warning
                },
                actions = {
                    MaximIconButton(
                        icon = MaximIcons.Refresh,
                        contentDescription = "Refresh device telemetry",
                        onClick = onRefresh,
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
                .padding(innerPadding),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "quick_controls_header") {
                    SectionHeader(
                        title = "Quick Controls",
                        subtitle = "Real hardware toggles and Android settings panels",
                    )
                }

                item(key = "quick_controls_row_1") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ToggleCard(
                            title = "Flashlight",
                            statusText = when {
                                !uiState.isFlashlightAvailable -> "No Flash Unit"
                                uiState.isFlashlightOn -> "ON"
                                else -> "OFF"
                            },
                            icon = MaximIcons.Flashlight,
                            isActive = uiState.isFlashlightOn,
                            enabled = uiState.isFlashlightAvailable,
                            onClick = onToggleFlashlight,
                            accentColor = extendedColors.warning,
                            modifier = Modifier.weight(1f),
                        )

                        ToggleCard(
                            title = "Wi-Fi Panel",
                            statusText = if (uiState.network.transportSummary.contains("Wi-Fi")) {
                                "Connected • Tap Settings"
                            } else {
                                "Open Wi-Fi Settings"
                            },
                            icon = MaximIcons.Wifi,
                            isActive = uiState.network.transportSummary.contains("Wi-Fi"),
                            onClick = onOpenWifiSettings,
                            accentColor = extendedColors.cyan,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                item(key = "quick_controls_row_2") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ToggleCard(
                            title = "Bluetooth",
                            statusText = "${uiState.bluetoothStatus.label} • Tap Settings",
                            icon = MaximIcons.Bluetooth,
                            isActive = uiState.bluetoothStatus == BluetoothStatus.On,
                            onClick = onOpenBluetoothSettings,
                            accentColor = extendedColors.electricBlue,
                            modifier = Modifier.weight(1f),
                        )

                        ToggleCard(
                            title = "Display",
                            statusText = "Open Display Settings",
                            icon = MaximIcons.LightMode,
                            isActive = false,
                            onClick = onOpenDisplaySettings,
                            accentColor = extendedColors.violet,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                item(key = "volume_controls_card") {
                    VolumeControlsCard(
                        streams = uiState.volumeStreams,
                        ringerModeLabel = uiState.ringerModeLabel,
                        onVolumeChange = onVolumeChange,
                        onOpenSoundSettings = onOpenSoundSettings,
                    )
                }

                item(key = "telemetry_header") {
                    SectionHeader(
                        title = "Live Device Telemetry",
                        subtitle = "Battery, connectivity, storage, and hardware specs",
                    )
                }

                item(key = "battery_card") {
                    val tempText = uiState.battery.temperatureCelsius?.let {
                        String.format("%.1f°C", it)
                    } ?: "--"
                    DeviceInfoCard(
                        title = "BATTERY",
                        primaryMetric = "${uiState.battery.levelPercent}% • ${uiState.battery.statusLabel}",
                        subtitle = if (uiState.battery.isCharging) {
                            "Device is actively receiving power"
                        } else {
                            "Running on internal battery"
                        },
                        icon = MaximIcons.Battery,
                        accentColor = if (uiState.battery.levelPercent <= 20 && !uiState.battery.isCharging) {
                            extendedColors.warning
                        } else {
                            extendedColors.success
                        },
                        badgeText = if (uiState.battery.isCharging) "CHARGING" else "DISCHARGING",
                        details = listOf(
                            "Temperature" to tempText,
                            "Status" to uiState.battery.statusLabel,
                        ),
                    )
                }

                item(key = "network_card") {
                    DeviceInfoCard(
                        title = "NETWORK",
                        primaryMetric = uiState.network.transportSummary,
                        subtitle = if (uiState.network.isConnected) {
                            if (uiState.network.isValidatedInternet) {
                                "Internet reachability validated"
                            } else {
                                "Connected without validated internet access"
                            }
                        } else {
                            "No active network transport"
                        },
                        icon = MaximIcons.Globe,
                        accentColor = if (uiState.network.isConnected) {
                            extendedColors.cyan
                        } else {
                            extendedColors.warning
                        },
                        badgeText = if (uiState.network.isConnected) "ONLINE" else "OFFLINE",
                    )
                }

                item(key = "storage_ram_card") {
                    DeviceInfoCard(
                        title = "MEMORY & STORAGE",
                        primaryMetric = "${uiState.system.freeStorage} free",
                        subtitle = "Total internal storage: ${uiState.system.totalStorage}",
                        icon = MaximIcons.Memory,
                        accentColor = extendedColors.electricBlue,
                        details = listOf(
                            "Available RAM" to "${uiState.system.availableRam} / ${uiState.system.totalRam}",
                            "Free Storage" to "${uiState.system.freeStorage} / ${uiState.system.totalStorage}",
                        ),
                    )
                }

                item(key = "device_hardware_card") {
                    DeviceInfoCard(
                        title = "DEVICE HARDWARE",
                        primaryMetric = uiState.system.deviceName,
                        subtitle = uiState.system.androidVersion,
                        icon = MaximIcons.Phone,
                        accentColor = extendedColors.violetLight,
                        details = listOf(
                            "Board / Hardware" to uiState.system.hardwareBoard,
                        ),
                    )
                }

                item(key = "automation_header") {
                    SectionHeader(
                        title = "Automation & System Bridges",
                        subtitle = "Optional OS integrations for hands-free control",
                    )
                }

                item(key = "accessibility_card") {
                    AccessibilityIntegrationCard(
                        isBridgeConnected = uiState.isAccessibilityBridgeConnected,
                        isSystemEnabled = uiState.isAccessibilitySystemEnabled,
                        onOpenSettings = onOpenAccessibilitySettings,
                    )
                }

                item(key = "shizuku_card") {
                    ShizukuIntegrationCard(
                        status = uiState.shizukuStatus,
                        onOpenShizuku = onOpenShizukuApp,
                    )
                }

                item(key = "apps_header") {
                    SectionHeader(
                        title = "Installed Apps Launcher",
                        subtitle = "${uiState.installedApps.size} launchable app(s) detected",
                    )
                }

                item(key = "apps_search") {
                    MaximTextField(
                        value = uiState.appSearchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = "Search apps by name or package...",
                        leadingIcon = MaximIcons.Search,
                        trailingIcon = if (uiState.appSearchQuery.isNotEmpty()) {
                            {
                                MaximIconButton(
                                    icon = MaximIcons.Close,
                                    contentDescription = "Clear search",
                                    onClick = { onSearchQueryChange("") },
                                    size = 48.dp,
                                )
                            }
                        } else {
                            null
                        },
                    )
                }

                if (uiState.isLoadingApps) {
                    item(key = "apps_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = extendedColors.cyan)
                        }
                    }
                } else if (uiState.filteredApps.isEmpty()) {
                    item(key = "apps_empty") {
                        GlassmorphicCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Text(
                                text = "No installed apps match \"${uiState.appSearchQuery}\".",
                                style = MaximTheme.typography.bodyMedium,
                                color = extendedColors.textSecondary,
                            )
                        }
                    }
                } else {
                    items(
                        items = uiState.filteredApps,
                        key = { it.packageName },
                    ) { app ->
                        InstalledAppRow(
                            app = app,
                            onLaunch = { onLaunchApp(app) },
                            onOpenInfo = { onOpenAppInfo(app) },
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
) {
    val extendedColors = MaximTheme.extendedColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    ) {
        Text(
            text = title,
            style = MaximTheme.typography.titleSmall,
            color = extendedColors.cyan,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = subtitle,
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.textTertiary,
        )
    }
}

@Composable
private fun VolumeControlsCard(
    streams: List<VolumeStreamState>,
    ringerModeLabel: String,
    onVolumeChange: (streamType: Int, percent: Int) -> Unit,
    onOpenSoundSettings: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = MaximIcons.VolumeUp,
                    contentDescription = null,
                    tint = extendedColors.cyan,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Audio & Volume",
                    style = MaximTheme.typography.titleMedium,
                    color = extendedColors.textPrimary,
                )
            }
            Text(
                text = "Ringer: $ringerModeLabel",
                style = MaximTheme.typography.labelSmall,
                color = extendedColors.textSecondary,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        streams.forEach { stream ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stream.label,
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                    Text(
                        text = "${stream.percent}% (${stream.current}/${stream.max})",
                        style = MaximTheme.typography.labelSmall,
                        color = extendedColors.cyan,
                    )
                }
                Slider(
                    value = stream.percent.toFloat(),
                    onValueChange = { value ->
                        onVolumeChange(stream.streamType, value.roundToInt())
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = extendedColors.cyan,
                        activeTrackColor = extendedColors.cyan,
                        inactiveTrackColor = extendedColors.surfaceLevel3,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        MaximSecondaryButton(
            text = "Open Sound Settings",
            onClick = onOpenSoundSettings,
            leadingIcon = MaximIcons.Settings,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AccessibilityIntegrationCard(
    isBridgeConnected: Boolean,
    isSystemEnabled: Boolean,
    onOpenSettings: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val isReady = isBridgeConnected || isSystemEnabled
    val accent = if (isReady) extendedColors.success else extendedColors.warning

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.55f),
        glowColor = if (isReady) extendedColors.successGlow else extendedColors.warningGlow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MaximIcons.Robot,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = "Accessibility Automation",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Text(
                        text = when {
                            isBridgeConnected -> "Service Connected & Ready"
                            isSystemEnabled -> "Enabled in Settings (Awaiting Bind)"
                            else -> "Disabled"
                        },
                        style = MaximTheme.typography.bodySmall,
                        color = accent,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Allows MAXIM to inspect visible UI nodes and perform tap, scroll, and typing gestures on your behalf when requested.",
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (isReady) {
            MaximSecondaryButton(
                text = "Manage Accessibility Service",
                onClick = onOpenSettings,
                leadingIcon = MaximIcons.Settings,
                borderColor = extendedColors.success,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            MaximPrimaryButton(
                text = "Enable Accessibility Service",
                onClick = onOpenSettings,
                leadingIcon = MaximIcons.Security,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ShizukuIntegrationCard(
    status: ShizukuStatus,
    onOpenShizuku: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val accent = if (status.isInstalled) extendedColors.electricBlue else extendedColors.textTertiary

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MaximIcons.Terminal,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = "Shizuku Integration",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Text(
                        text = status.statusLabel,
                        style = MaximTheme.typography.bodySmall,
                        color = accent,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = status.detail,
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.textSecondary,
        )

        if (status.isInstalled) {
            Spacer(modifier = Modifier.height(12.dp))
            MaximSecondaryButton(
                text = "Open Shizuku App",
                onClick = onOpenShizuku,
                leadingIcon = MaximIcons.ArrowForward,
                borderColor = extendedColors.electricBlue,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun InstalledAppRow(
    app: InstalledAppItem,
    onLaunch: () -> Unit,
    onOpenInfo: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        onClick = onLaunch,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(MaximShapeTokens.Chip)
                    .background(extendedColors.cyan.copy(alpha = 0.12f))
                    .border(1.dp, extendedColors.cyan.copy(alpha = 0.35f), MaximShapeTokens.Chip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MaximIcons.Dashboard,
                    contentDescription = null,
                    tint = extendedColors.cyan,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.packageName,
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            MaximIconButton(
                icon = MaximIcons.Info,
                contentDescription = "App info for ${app.label}",
                onClick = onOpenInfo,
                size = 48.dp,
            )

            MaximIconButton(
                icon = MaximIcons.Play,
                contentDescription = "Launch ${app.label}",
                onClick = onLaunch,
                selected = true,
                size = 48.dp,
            )
        }
    }
}
