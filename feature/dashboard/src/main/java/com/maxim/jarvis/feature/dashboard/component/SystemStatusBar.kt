package com.maxim.jarvis.feature.dashboard.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.feature.dashboard.ProviderStatusSummary

/**
 * Horizontal telemetry strip displaying AI provider connectivity, memory, voice,
 * active downloads, and available app updates.
 */
@Composable
fun SystemStatusBar(
    providerSummary: ProviderStatusSummary,
    settings: AppSettings,
    activeDownloadsCount: Int,
    availableUpdate: UpdateInfo?,
    onProvidersClick: () -> Unit,
    onMemoryClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onUpdateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val providersConnected = providerSummary.connectedProviders > 0

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusPill(
            label = if (providersConnected) {
                "${providerSummary.connectedProviders}/${providerSummary.activeProviders.coerceAtLeast(1)} AI Online"
            } else {
                "No AI Provider"
            },
            icon = MaximIcons.Filled.Robot,
            accentColor = if (providersConnected) extendedColors.success else extendedColors.warning,
            onClick = onProvidersClick,
        )

        StatusPill(
            label = if (settings.memoryEnabled) "Memory On" else "Memory Off",
            icon = MaximIcons.Filled.Memory,
            accentColor = if (settings.memoryEnabled) extendedColors.cyan else extendedColors.textTertiary,
            onClick = onMemoryClick,
        )

        StatusPill(
            label = if (settings.voiceEnabled) "Voice Ready" else "Voice Muted",
            icon = if (settings.voiceEnabled) MaximIcons.Filled.Mic else MaximIcons.Filled.MicOff,
            accentColor = if (settings.voiceEnabled) extendedColors.electricBlueLight else extendedColors.textTertiary,
            onClick = onVoiceClick,
        )

        if (activeDownloadsCount > 0) {
            StatusPill(
                label = "$activeDownloadsCount Downloading",
                icon = MaximIcons.Filled.Download,
                accentColor = extendedColors.info,
                onClick = onDownloadsClick,
            )
        }

        if (availableUpdate != null) {
            StatusPill(
                label = "Update ${availableUpdate.version}",
                icon = MaximIcons.Filled.Update,
                accentColor = extendedColors.warning,
                onClick = onUpdateClick,
            )
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors

    Row(
        modifier = Modifier
            .clip(MaximShapeTokens.Pill)
            .background(extendedColors.glassSurface.copy(alpha = 0.72f))
            .border(
                width = 1.dp,
                color = accentColor.copy(alpha = 0.45f),
                shape = MaximShapeTokens.Pill,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaximTheme.typography.labelSmall,
            color = extendedColors.textPrimary,
        )
    }
}
