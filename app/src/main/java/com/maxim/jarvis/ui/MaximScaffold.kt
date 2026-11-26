package com.maxim.jarvis.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.maxim.jarvis.core.designsystem.component.MaximBottomBar
import com.maxim.jarvis.core.designsystem.component.MaximNavItem
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.navigation.TopLevelDestination
import com.maxim.jarvis.core.navigation.navigateToDownloads
import com.maxim.jarvis.core.navigation.navigateToTopLevel
import com.maxim.jarvis.core.navigation.navigateToVoiceAssistant
import com.maxim.jarvis.service.DownloadForegroundService
import com.maxim.jarvis.service.VoiceForegroundService

/**
 * Root application shell wrapping [MaximBottomBar] for top-level destinations
 * (`Dashboard`, `Chat`, `VoiceAssistant`, `Settings`), hiding it on detail/onboarding/
 * forced-update screens, and surfacing an active background-task status banner.
 */
@Composable
fun MaximScaffold(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    isForcedUpdate: Boolean = false,
    badgeCounts: Map<TopLevelDestination, Int> = emptyMap(),
    customActiveTaskBanner: String? = null,
    onCustomBannerClick: (() -> Unit)? = null,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val activeTopLevel = TopLevelDestination.fromNavDestination(currentDestination)
    val showBottomBar = activeTopLevel != null && !isForcedUpdate

    val isVoiceRunning by VoiceForegroundService.isRunning.collectAsStateWithLifecycle()
    val isDownloadRunning by DownloadForegroundService.isRunning.collectAsStateWithLifecycle()
    val activeDownloads by DownloadForegroundService.activeDownloadCount.collectAsStateWithLifecycle()

    val bannerState = remember(
        customActiveTaskBanner,
        isVoiceRunning,
        isDownloadRunning,
        activeDownloads,
    ) {
        when {
            !customActiveTaskBanner.isNullOrBlank() -> ActiveBannerInfo(
                message = customActiveTaskBanner,
                isVoice = false,
                onClick = onCustomBannerClick,
            )

            isVoiceRunning && isDownloadRunning -> ActiveBannerInfo(
                message = "Voice assistant active • $activeDownloads download(s) running",
                isVoice = true,
                onClick = { navController.navigateToVoiceAssistant() },
            )

            isVoiceRunning -> ActiveBannerInfo(
                message = "MAXIM Voice pipeline active",
                isVoice = true,
                onClick = { navController.navigateToVoiceAssistant() },
            )

            isDownloadRunning -> ActiveBannerInfo(
                message = if (activeDownloads > 0) {
                    "$activeDownloads active download(s) in progress"
                } else {
                    "Download manager active"
                },
                isVoice = false,
                onClick = { navController.navigateToDownloads() },
            )

            else -> null
        }
    }

    val navItems = remember(badgeCounts) {
        TopLevelDestination.entries.map { destination ->
            MaximNavItem(
                route = destination.name,
                label = destination.label,
                selectedIcon = destination.icon,
                unselectedIcon = destination.unselectedIcon,
                badgeCount = badgeCounts[destination] ?: 0,
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = snackbarHost,
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
            ) {
                MaximBottomBar(
                    items = navItems,
                    selectedRoute = activeTopLevel?.name.orEmpty(),
                    onItemClick = { item ->
                        val destination = TopLevelDestination.entries.firstOrNull { it.name == item.route }
                        if (destination != null && destination != activeTopLevel) {
                            navController.navigateToTopLevel(destination)
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = bannerState != null && !isForcedUpdate,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                if (bannerState != null) {
                    ActiveBackgroundTaskBanner(
                        info = bannerState,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                content(innerPadding)
            }
        }
    }
}

private data class ActiveBannerInfo(
    val message: String,
    val isVoice: Boolean,
    val onClick: (() -> Unit)?,
)

@Composable
private fun ActiveBackgroundTaskBanner(
    info: ActiveBannerInfo,
) {
    val extendedColors = MaximTheme.extendedColors
    val accentColor = if (info.isVoice) extendedColors.cyan else extendedColors.electricBlue

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(MaximShapeTokens.Pill)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.20f),
                        extendedColors.violet.copy(alpha = 0.16f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                color = accentColor.copy(alpha = 0.45f),
                shape = MaximShapeTokens.Pill,
            )
            .then(
                if (info.onClick != null) {
                    Modifier.clickable(onClick = info.onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = if (info.isVoice) MaximIcons.Mic else MaximIcons.Download,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = info.message,
            style = MaximTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = extendedColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
