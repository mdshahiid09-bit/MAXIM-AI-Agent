package com.maxim.jarvis.feature.downloads.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.formatFileSize
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus

/**
 * Glassmorphic download item card displaying animated cyan progress, speed, byte counts,
 * status badge, and lifecycle action controls.
 */
@Composable
fun DownloadCard(
    download: Download,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val animatedProgress by animateFloatAsState(
        targetValue = download.progress,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "downloadProgress",
    )

    val statusColor = when (download.status) {
        DownloadStatus.Downloading -> extendedColors.cyan
        DownloadStatus.Pending -> extendedColors.electricBlue
        DownloadStatus.Paused -> extendedColors.warning
        DownloadStatus.Completed -> extendedColors.success
        DownloadStatus.Failed, DownloadStatus.Cancelled -> MaximTheme.colorScheme.error
    }

    val statusLabel = when (download.status) {
        DownloadStatus.Pending -> "Queued"
        DownloadStatus.Downloading -> "Downloading"
        DownloadStatus.Paused -> "Paused"
        DownloadStatus.Completed -> "Completed"
        DownloadStatus.Failed -> "Failed"
        DownloadStatus.Cancelled -> "Cancelled"
    }

    GlassmorphicCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = statusColor.copy(alpha = 0.42f),
        glowColor = statusColor.copy(alpha = 0.28f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.16f))
                    .border(1.dp, statusColor.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when (download.status) {
                        DownloadStatus.Completed -> MaximIcons.Check
                        DownloadStatus.Failed, DownloadStatus.Cancelled -> MaximIcons.Error
                        DownloadStatus.Paused -> MaximIcons.Pause
                        else -> MaximIcons.Download
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = download.fileName,
                    style = MaximTheme.typography.titleMedium,
                    color = extendedColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBadge(text = statusLabel, color = statusColor)
                    val timestamp = download.completedAt ?: download.startedAt
                    Text(
                        text = DateTimeUtil.formatRelativeTime(timestamp),
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textTertiary,
                    )
                }
            }

            MaximIconButton(
                icon = MaximIcons.Outlined.Delete,
                contentDescription = "Delete download",
                onClick = onDelete,
                size = 48.dp,
                iconSize = 20.dp,
                contentColor = extendedColors.textSecondary,
                borderColor = extendedColors.glassBorder.copy(alpha = 0.4f),
            )
        }

        if (download.status.isActive) {
            Spacer(modifier = Modifier.height(14.dp))

            // Animated cyan progress track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(MaximShapeTokens.Pill)
                    .background(extendedColors.surfaceLevel2),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(MaximShapeTokens.Pill)
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = if (download.status == DownloadStatus.Paused) {
                                    listOf(extendedColors.warning, extendedColors.warning.copy(alpha = 0.7f))
                                } else {
                                    MaximColors.CyanElectricGradientColors
                                },
                            ),
                        ),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val downloadedText = download.downloadedBytes.formatFileSize()
                val totalText = if (download.totalBytes > 0L) {
                    download.totalBytes.formatFileSize()
                } else {
                    "Unknown"
                }
                Text(
                    text = "$downloadedText / $totalText",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (download.status == DownloadStatus.Downloading && download.speed > 0L) {
                        Text(
                            text = "${download.speed.formatFileSize()}/s",
                            style = MaximTheme.typography.hudLabel,
                            color = extendedColors.cyan,
                        )
                    }
                    Text(
                        text = "${download.progressPercent}%",
                        style = MaximTheme.typography.labelMedium,
                        color = extendedColors.textPrimary,
                    )
                }
            }
        } else if (download.status == DownloadStatus.Completed) {
            Spacer(modifier = Modifier.height(10.dp))
            val finalSize = if (download.totalBytes > 0L) {
                download.totalBytes.formatFileSize()
            } else {
                download.downloadedBytes.formatFileSize()
            }
            Text(
                text = "Size: $finalSize",
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
        }

        if (!download.errorMessage.isNullOrBlank() &&
            (download.status == DownloadStatus.Failed || download.status == DownloadStatus.Cancelled)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = download.errorMessage.orEmpty(),
                style = MaximTheme.typography.bodySmall,
                color = MaximTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (download.status) {
                DownloadStatus.Pending, DownloadStatus.Downloading -> {
                    MaximSecondaryButton(
                        text = "Pause",
                        onClick = onPause,
                        leadingIcon = MaximIcons.Pause,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MaximSecondaryButton(
                        text = "Cancel",
                        onClick = onCancel,
                        leadingIcon = MaximIcons.Close,
                        borderColor = MaximTheme.colorScheme.error,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    )
                }

                DownloadStatus.Paused -> {
                    MaximSecondaryButton(
                        text = "Resume",
                        onClick = onResume,
                        leadingIcon = MaximIcons.Play,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MaximSecondaryButton(
                        text = "Cancel",
                        onClick = onCancel,
                        leadingIcon = MaximIcons.Close,
                        borderColor = MaximTheme.colorScheme.error,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    )
                }

                DownloadStatus.Completed -> {
                    MaximSecondaryButton(
                        text = "Open File",
                        onClick = onOpen,
                        leadingIcon = MaximIcons.File,
                        borderColor = extendedColors.success,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                DownloadStatus.Failed, DownloadStatus.Cancelled -> {
                    MaximSecondaryButton(
                        text = "Retry",
                        onClick = onRetry,
                        leadingIcon = MaximIcons.Refresh,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(
    text: String,
    color: Color,
) {
    Box(
        modifier = Modifier
            .clip(MaximShapeTokens.Badge)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), MaximShapeTokens.Badge)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaximTheme.typography.labelSmall,
            color = color,
        )
    }
}
