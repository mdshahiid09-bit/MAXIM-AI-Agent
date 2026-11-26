package com.maxim.jarvis.core.permissions

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import kotlinx.coroutines.launch

/**
 * Stateful Compose screen displaying every MAXIM runtime and special permission with live status,
 * rationale description, interactive grant button, and Settings shortcut for permanently denied items.
 */
@Composable
fun PermissionScreen(
    permissionManager: PermissionManager,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    onAllGranted: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var permissionItems by remember(permissionManager, activity) {
        mutableStateOf(permissionManager.getAllPermissionStates(activity))
    }
    var pendingRequestPermission by remember { mutableStateOf<MaximPermission?>(null) }
    var batchQueue by remember { mutableStateOf<List<MaximPermission>>(emptyList()) }

    fun refreshStates() {
        val updated = permissionManager.getAllPermissionStates(activity)
        permissionItems = updated
        if (updated.isNotEmpty() && updated.all { it.status == PermissionStatus.GRANTED }) {
            onAllGranted?.invoke()
        }
    }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        pendingRequestPermission?.let { permissionManager.markRequested(it) }
        pendingRequestPermission = null
        refreshStates()
    }

    // Automatically refresh status when returning from OS permission dialogs or System Settings.
    DisposableEffect(lifecycleOwner, permissionManager, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Trigger sequential batch requests for remaining runtime permissions when requested via header action.
    LaunchedEffect(batchQueue, pendingRequestPermission) {
        if (pendingRequestPermission == null && batchQueue.isNotEmpty()) {
            val next = batchQueue.first()
            batchQueue = batchQueue.drop(1)
            val missing = permissionManager.getRuntimePermissions(next).toTypedArray()
            if (missing.isNotEmpty() && !permissionManager.isGranted(next)) {
                pendingRequestPermission = next
                runtimePermissionLauncher.launch(missing)
            }
        }
    }

    PermissionScreenContent(
        items = permissionItems,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onRequestPermission = { item ->
            if (item.category == PermissionCategory.SPECIAL || item.runtimePermissions.isEmpty()) {
                val opened = permissionManager.openSettings(item.permission, activity)
                if (!opened) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Unable to open system settings for ${item.title}")
                    }
                }
            } else {
                pendingRequestPermission = item.permission
                runtimePermissionLauncher.launch(item.runtimePermissions.toTypedArray())
            }
        },
        onOpenSettings = { item ->
            val opened = permissionManager.openSettings(item.permission, activity)
            if (!opened) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("System settings unavailable for ${item.title}")
                }
            }
        },
        onRequestAllRuntime = {
            val remaining = permissionItems
                .filter {
                    it.category == PermissionCategory.RUNTIME &&
                        (it.status == PermissionStatus.NOT_REQUESTED || it.status == PermissionStatus.DENIED) &&
                        it.runtimePermissions.isNotEmpty()
                }
                .map { it.permission }
            if (remaining.isEmpty()) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("All dialog-requestable permissions are handled")
                }
            } else {
                batchQueue = remaining
            }
        },
        modifier = modifier,
    )
}

/**
 * Stateless presentation content for [PermissionScreen].
 */
@Composable
fun PermissionScreenContent(
    items: List<PermissionItemState>,
    onRequestPermission: (PermissionItemState) -> Unit,
    onOpenSettings: (PermissionItemState) -> Unit,
    onRequestAllRuntime: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNavigateBack: (() -> Unit)? = null,
) {
    val extendedColors = MaximTheme.extendedColors
    val runtimeItems = remember(items) { items.filter { it.category == PermissionCategory.RUNTIME } }
    val specialItems = remember(items) { items.filter { it.category == PermissionCategory.SPECIAL } }
    val grantedCount = remember(items) { items.count { it.status == PermissionStatus.GRANTED } }
    val hasRequestableRuntime = remember(runtimeItems) {
        runtimeItems.any {
            it.status == PermissionStatus.NOT_REQUESTED || it.status == PermissionStatus.DENIED
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaximTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            MaximTopBar(
                title = "Permissions & Access",
                subtitle = "$grantedCount OF ${items.size} GRANTED",
                navigationIcon = if (onNavigateBack != null) MaximIcons.ArrowBack else null,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Navigate back",
                showStatusIndicator = true,
                statusColor = if (grantedCount == items.size && items.isNotEmpty()) {
                    extendedColors.success
                } else {
                    extendedColors.cyan
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary_header") {
                PermissionSummaryCard(
                    grantedCount = grantedCount,
                    totalCount = items.size,
                    hasRequestableRuntime = hasRequestableRuntime,
                    onRequestAllRuntime = onRequestAllRuntime,
                )
            }

            if (runtimeItems.isNotEmpty()) {
                item(key = "runtime_section_header") {
                    PermissionSectionHeader(
                        title = "App Permissions",
                        subtitle = "Standard device permissions requested on demand",
                    )
                }

                items(
                    items = runtimeItems,
                    key = { it.permission.name },
                ) { item ->
                    PermissionItemCard(
                        item = item,
                        onRequestClick = { onRequestPermission(item) },
                        onOpenSettingsClick = { onOpenSettings(item) },
                    )
                }
            }

            if (specialItems.isNotEmpty()) {
                item(key = "special_section_header") {
                    PermissionSectionHeader(
                        title = "Special System Access",
                        subtitle = "Advanced assistant capabilities configured in Android Settings",
                    )
                }

                items(
                    items = specialItems,
                    key = { it.permission.name },
                ) { item ->
                    PermissionItemCard(
                        item = item,
                        onRequestClick = { onRequestPermission(item) },
                        onOpenSettingsClick = { onOpenSettings(item) },
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PermissionSummaryCard(
    grantedCount: Int,
    totalCount: Int,
    hasRequestableRuntime: Boolean,
    onRequestAllRuntime: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val progressTarget = if (totalCount > 0) grantedCount.toFloat() / totalCount.toFloat() else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        label = "permissionProgress",
    )

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = extendedColors.cyan.copy(alpha = 0.45f),
        glowColor = extendedColors.cyanGlow,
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
                    .background(extendedColors.cyan.copy(alpha = 0.14f))
                    .border(1.dp, extendedColors.cyan.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MaximIcons.Security,
                    contentDescription = null,
                    tint = extendedColors.cyan,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Capability Readiness",
                    style = MaximTheme.typography.titleMedium,
                    color = extendedColors.textPrimary,
                )
                Text(
                    text = "$grantedCount of $totalCount permissions enabled",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(MaximShapeTokens.Pill),
            color = if (grantedCount == totalCount && totalCount > 0) {
                extendedColors.success
            } else {
                extendedColors.cyan
            },
            trackColor = extendedColors.surfaceLevel3,
            strokeCap = StrokeCap.Round,
        )

        if (hasRequestableRuntime) {
            Spacer(modifier = Modifier.height(14.dp))
            MaximPrimaryButton(
                text = "Request Missing App Permissions",
                onClick = onRequestAllRuntime,
                leadingIcon = MaximIcons.Check,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PermissionSectionHeader(
    title: String,
    subtitle: String,
) {
    val extendedColors = MaximTheme.extendedColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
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
private fun PermissionItemCard(
    item: PermissionItemState,
    onRequestClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val colorScheme = MaximTheme.colorScheme
    val statusColors = resolveStatusVisuals(item.status)

    GlassmorphicCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        borderColor = statusColors.borderTint,
        glowColor = statusColors.glowTint,
        enableOuterGlow = item.status == PermissionStatus.GRANTED,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(MaximShapeTokens.Chip)
                    .background(statusColors.badgeBackground)
                    .border(1.dp, statusColors.badgeTint.copy(alpha = 0.45f), MaximShapeTokens.Chip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.permission.icon(),
                    contentDescription = item.title,
                    tint = statusColors.badgeTint,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = item.title,
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    PermissionStatusBadge(
                        label = statusColors.label,
                        textColor = statusColors.badgeTint,
                        backgroundColor = statusColors.badgeBackground,
                        icon = statusColors.icon,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = item.description,
                    style = MaximTheme.typography.bodyMedium,
                    color = extendedColors.textSecondary,
                )
            }
        }

        if (item.status == PermissionStatus.PERMANENTLY_DENIED) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaximShapeTokens.Chip)
                    .background(colorScheme.errorContainer.copy(alpha = 0.35f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = MaximIcons.Info,
                    contentDescription = null,
                    tint = colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Permanently denied. Use the Settings shortcut to grant access manually.",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (item.status) {
            PermissionStatus.GRANTED -> {
                if (item.hasSettingsShortcut) {
                    MaximSecondaryButton(
                        text = "Manage in Settings",
                        onClick = onOpenSettingsClick,
                        leadingIcon = MaximIcons.Settings,
                        borderColor = extendedColors.success,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            PermissionStatus.NOT_REQUESTED -> {
                if (item.category == PermissionCategory.SPECIAL || item.runtimePermissions.isEmpty()) {
                    MaximPrimaryButton(
                        text = "Open Settings to Enable",
                        onClick = onOpenSettingsClick,
                        leadingIcon = MaximIcons.Settings,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    MaximPrimaryButton(
                        text = "Grant Permission",
                        onClick = onRequestClick,
                        leadingIcon = MaximIcons.Check,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            PermissionStatus.DENIED -> {
                if (item.category == PermissionCategory.SPECIAL || item.runtimePermissions.isEmpty()) {
                    MaximSecondaryButton(
                        text = "Open System Settings",
                        onClick = onOpenSettingsClick,
                        leadingIcon = MaximIcons.Settings,
                        borderColor = extendedColors.warning,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MaximPrimaryButton(
                            text = "Request Again",
                            onClick = onRequestClick,
                            modifier = Modifier.weight(1f),
                        )
                        if (item.hasSettingsShortcut) {
                            MaximSecondaryButton(
                                text = "Settings",
                                onClick = onOpenSettingsClick,
                                leadingIcon = MaximIcons.Settings,
                                borderColor = extendedColors.warning,
                            )
                        }
                    }
                }
            }

            PermissionStatus.PERMANENTLY_DENIED -> {
                MaximSecondaryButton(
                    text = "Open Settings",
                    onClick = onOpenSettingsClick,
                    leadingIcon = MaximIcons.Settings,
                    borderColor = colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusBadge(
    label: String,
    textColor: Color,
    backgroundColor: Color,
    icon: ImageVector,
) {
    Row(
        modifier = Modifier
            .clip(MaximShapeTokens.Pill)
            .background(backgroundColor)
            .border(1.dp, textColor.copy(alpha = 0.4f), MaximShapeTokens.Pill)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            style = MaximTheme.typography.labelSmall,
            color = textColor,
        )
    }
}

private data class StatusVisuals(
    val label: String,
    val badgeTint: Color,
    val badgeBackground: Color,
    val borderTint: Color,
    val glowTint: Color,
    val icon: ImageVector,
)

@Composable
private fun resolveStatusVisuals(status: PermissionStatus): StatusVisuals {
    val extendedColors = MaximTheme.extendedColors
    val colorScheme = MaximTheme.colorScheme
    return when (status) {
        PermissionStatus.GRANTED -> StatusVisuals(
            label = "Granted",
            badgeTint = extendedColors.success,
            badgeBackground = extendedColors.successContainer.copy(alpha = 0.65f),
            borderTint = extendedColors.success.copy(alpha = 0.55f),
            glowTint = extendedColors.successGlow,
            icon = MaximIcons.Check,
        )

        PermissionStatus.DENIED -> StatusVisuals(
            label = "Denied",
            badgeTint = extendedColors.warning,
            badgeBackground = extendedColors.warningContainer.copy(alpha = 0.65f),
            borderTint = extendedColors.warning.copy(alpha = 0.55f),
            glowTint = extendedColors.warningGlow,
            icon = MaximIcons.Warning,
        )

        PermissionStatus.NOT_REQUESTED -> StatusVisuals(
            label = "Not Requested",
            badgeTint = extendedColors.cyan,
            badgeBackground = extendedColors.infoContainer.copy(alpha = 0.5f),
            borderTint = extendedColors.glassBorder,
            glowTint = extendedColors.cyanGlowSoft,
            icon = MaximIcons.Info,
        )

        PermissionStatus.PERMANENTLY_DENIED -> StatusVisuals(
            label = "Blocked",
            badgeTint = colorScheme.error,
            badgeBackground = colorScheme.errorContainer.copy(alpha = 0.55f),
            borderTint = colorScheme.error.copy(alpha = 0.6f),
            glowTint = extendedColors.errorGlow,
            icon = MaximIcons.Error,
        )
    }
}

private fun MaximPermission.icon(): ImageVector = when (this) {
    MaximPermission.Microphone -> MaximIcons.Mic
    MaximPermission.Camera -> MaximIcons.Camera
    MaximPermission.Notifications -> MaximIcons.Notifications
    MaximPermission.Contacts -> MaximIcons.Person
    MaximPermission.Location -> MaximIcons.Globe
    MaximPermission.Storage -> MaximIcons.Folder
    MaximPermission.Bluetooth -> MaximIcons.Bluetooth
    MaximPermission.Accessibility -> MaximIcons.Robot
    MaximPermission.NotificationListener -> MaximIcons.History
    MaximPermission.InstallPackages -> MaximIcons.Download
    MaximPermission.ExactAlarm -> MaximIcons.Update
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Preview(
    name = "Permission Screen - Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Composable
private fun PermissionScreenDarkPreview() {
    MaximTheme(darkTheme = true, configureSystemBars = false) {
        PermissionScreenContent(
            items = previewPermissionItems(),
            onRequestPermission = {},
            onOpenSettings = {},
            onRequestAllRuntime = {},
            onNavigateBack = {},
        )
    }
}

@Preview(
    name = "Permission Screen - Light",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
    showBackground = true,
)
@Composable
private fun PermissionScreenLightPreview() {
    MaximTheme(darkTheme = false, configureSystemBars = false) {
        PermissionScreenContent(
            items = previewPermissionItems(),
            onRequestPermission = {},
            onOpenSettings = {},
            onRequestAllRuntime = {},
            onNavigateBack = {},
        )
    }
}

private fun previewPermissionItems(): List<PermissionItemState> = listOf(
    PermissionItemState(
        permission = MaximPermission.Microphone,
        title = "Microphone",
        description = "Allows MAXIM to listen to voice commands and transcribe speech.",
        status = PermissionStatus.GRANTED,
        category = PermissionCategory.RUNTIME,
        runtimePermissions = listOf("android.permission.RECORD_AUDIO"),
        hasSettingsShortcut = true,
    ),
    PermissionItemState(
        permission = MaximPermission.Notifications,
        title = "Notifications",
        description = "Enables MAXIM to post reminders, downloads, and release alerts.",
        status = PermissionStatus.NOT_REQUESTED,
        category = PermissionCategory.RUNTIME,
        runtimePermissions = listOf("android.permission.POST_NOTIFICATIONS"),
        hasSettingsShortcut = true,
    ),
    PermissionItemState(
        permission = MaximPermission.Camera,
        title = "Camera",
        description = "Lets MAXIM capture photos for visual Q&A and flashlight control.",
        status = PermissionStatus.DENIED,
        category = PermissionCategory.RUNTIME,
        runtimePermissions = listOf("android.permission.CAMERA"),
        hasSettingsShortcut = true,
    ),
    PermissionItemState(
        permission = MaximPermission.Location,
        title = "Location",
        description = "Provides weather and local context on demand.",
        status = PermissionStatus.PERMANENTLY_DENIED,
        category = PermissionCategory.RUNTIME,
        runtimePermissions = listOf("android.permission.ACCESS_FINE_LOCATION"),
        hasSettingsShortcut = true,
    ),
    PermissionItemState(
        permission = MaximPermission.NotificationListener,
        title = "Notification Listener",
        description = "Allows MAXIM to read and summarize incoming notifications.",
        status = PermissionStatus.NOT_REQUESTED,
        category = PermissionCategory.SPECIAL,
        runtimePermissions = emptyList(),
        hasSettingsShortcut = true,
    ),
)
