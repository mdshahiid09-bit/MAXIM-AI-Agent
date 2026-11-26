package com.maxim.jarvis.feature.providers.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.AiProvider

/**
 * Card summarizing an [AiProvider], its live connection status, API key state,
 * rate-limit telemetry, and model count.
 */
@Composable
fun ProviderCard(
    provider: AiProvider,
    modelCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val errorColor = MaximTheme.colorScheme.error

    val statusColor: Color
    val statusLabel: String
    when {
        provider.isConnected -> {
            statusColor = extendedColors.success
            statusLabel = "Connected"
        }
        !provider.errorMessage.isNullOrBlank() -> {
            statusColor = errorColor
            statusLabel = "Error"
        }
        provider.hasApiKey || !provider.type.requiresApiKey -> {
            statusColor = extendedColors.warning
            statusLabel = "Untested"
        }
        else -> {
            statusColor = extendedColors.textTertiary
            statusLabel = "Key Required"
        }
    }

    GlassmorphicCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (provider.isConnected) {
            extendedColors.success.copy(alpha = 0.5f)
        } else {
            extendedColors.glassBorder
        },
        glowColor = statusColor.copy(alpha = 0.3f),
        enableOuterGlow = provider.isConnected,
        contentPadding = PaddingValues(16.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(MaximShapeTokens.Chip)
                    .background(statusColor.copy(alpha = 0.14f))
                    .border(1.dp, statusColor.copy(alpha = 0.4f), MaximShapeTokens.Chip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MaximIcons.Globe,
                    contentDescription = provider.name,
                    tint = statusColor,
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
                        text = provider.name,
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        modifier = Modifier
                            .clip(MaximShapeTokens.Pill)
                            .background(statusColor.copy(alpha = 0.16f))
                            .border(1.dp, statusColor.copy(alpha = 0.4f), MaximShapeTokens.Pill)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor),
                        )
                        Text(
                            text = statusLabel,
                            style = MaximTheme.typography.labelSmall,
                            color = statusColor,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = provider.baseUrl.ifBlank { "Custom endpoint not set" },
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(6.dp))

                val metaParts = buildList {
                    add("$modelCount model${if (modelCount == 1) "" else "s"}")
                    if (provider.hasApiKey) add("Key stored")
                    provider.lastTestedAt?.let { tested ->
                        add("Tested ${DateTimeUtil.formatRelativeTime(tested)}")
                    }
                    provider.rateLimitRemaining?.let { rem ->
                        add("RL: $rem")
                    }
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaximTheme.typography.labelSmall,
                    color = extendedColors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!provider.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = provider.errorMessage.orEmpty(),
                        style = MaximTheme.typography.bodySmall,
                        color = errorColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Icon(
                imageVector = MaximIcons.ArrowForward,
                contentDescription = "Configure ${provider.name}",
                tint = extendedColors.textTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
