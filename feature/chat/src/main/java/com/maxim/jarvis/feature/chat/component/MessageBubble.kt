package com.maxim.jarvis.feature.chat.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.Role

/**
 * Renders a single user or assistant chat message bubble with markdown/code support,
 * streaming indicator, attachments, error retry, and message actions.
 */
@Composable
fun MessageBubble(
    message: Message,
    streamingReasoningText: String?,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onSpeak: (String) -> Unit,
    onRegenerate: (Message) -> Unit,
    onRetry: (Message) -> Unit,
    onEdit: (Message) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val isUser = message.role == Role.User

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        GlassmorphicCard(
            modifier = Modifier.widthIn(max = 340.dp),
            shape = if (isUser) {
                MaximShapeTokens.ChatBubbleUser
            } else {
                MaximShapeTokens.ChatBubbleAssistant
            },
            tintColor = when {
                message.isError -> MaximTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                isUser -> extendedColors.cyan.copy(alpha = 0.16f)
                else -> extendedColors.glassSurface
            },
            borderColor = when {
                message.isError -> MaximTheme.colorScheme.error.copy(alpha = 0.7f)
                isUser -> extendedColors.cyan.copy(alpha = 0.45f)
                else -> extendedColors.glassBorder
            },
            glowColor = when {
                message.isError -> extendedColors.errorGlow
                isUser -> extendedColors.cyanGlow
                else -> extendedColors.electricBlueGlow
            },
            enableOuterGlow = isUser || message.isStreaming || message.isError,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isUser) MaximIcons.Filled.Person else MaximIcons.Filled.Robot,
                        contentDescription = null,
                        tint = if (isUser) extendedColors.cyan else extendedColors.electricBlueLight,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isUser) "You" else "MAXIM",
                        style = MaximTheme.typography.labelSmall,
                        color = if (isUser) extendedColors.cyan else extendedColors.electricBlueLight,
                    )
                    if (!isUser && !message.modelUsed.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "• ${message.modelUsed}",
                            style = MaximTheme.typography.labelSmall,
                            color = extendedColors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = DateTimeUtil.formatTime(message.timestamp),
                    style = MaximTheme.typography.labelSmall,
                    color = extendedColors.textTertiary,
                )
            }

            if (message.attachmentPaths.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    message.attachmentPaths.forEach { path ->
                        val fileName = path.substringAfterLast('/').substringAfterLast('\\')
                        Row(
                            modifier = Modifier
                                .clip(MaximShapeTokens.Badge)
                                .background(extendedColors.surfaceLevel2.copy(alpha = 0.85f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = MaximIcons.Filled.Attachment,
                                contentDescription = null,
                                tint = extendedColors.cyan,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = fileName.ifBlank { "Attachment" },
                                style = MaximTheme.typography.labelSmall,
                                color = extendedColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (message.isStreaming && message.content.isBlank()) {
                StreamingIndicator(reasoningText = streamingReasoningText)
            } else {
                if (isUser) {
                    Text(
                        text = message.content,
                        style = MaximTheme.typography.bodyMedium,
                        color = extendedColors.textPrimary,
                    )
                } else {
                    MarkdownRenderer(
                        markdown = message.content,
                        textColor = if (message.isError) {
                            MaximTheme.colorScheme.onErrorContainer
                        } else {
                            extendedColors.textPrimary
                        },
                    )
                }

                if (message.isStreaming) {
                    Spacer(modifier = Modifier.height(6.dp))
                    StreamingIndicator(reasoningText = streamingReasoningText)
                }
            }

            if (message.isError) {
                Spacer(modifier = Modifier.height(8.dp))
                MaximPrimaryButton(
                    text = "Retry",
                    onClick = { onRetry(message) },
                    leadingIcon = MaximIcons.Filled.Refresh,
                )
            } else if (!message.isStreaming && message.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BubbleActionChip(
                        icon = MaximIcons.Outlined.Copy,
                        label = "Copy",
                        onClick = { onCopy(message.content) },
                    )
                    if (isUser) {
                        BubbleActionChip(
                            icon = MaximIcons.Outlined.Edit,
                            label = "Edit",
                            onClick = { onEdit(message) },
                        )
                    } else {
                        BubbleActionChip(
                            icon = MaximIcons.Outlined.VolumeUp,
                            label = "Speak",
                            onClick = { onSpeak(message.content) },
                        )
                        BubbleActionChip(
                            icon = MaximIcons.Outlined.Refresh,
                            label = "Regenerate",
                            onClick = { onRegenerate(message) },
                        )
                        BubbleActionChip(
                            icon = MaximIcons.Outlined.Share,
                            label = "Share",
                            onClick = { onShare(message.content) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors

    Row(
        modifier = Modifier
            .clip(MaximShapeTokens.Badge)
            .background(extendedColors.surfaceLevel1.copy(alpha = 0.55f))
            .border(
                width = 0.5.dp,
                color = extendedColors.glassBorder.copy(alpha = 0.5f),
                shape = MaximShapeTokens.Badge,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = extendedColors.textSecondary,
            modifier = Modifier.size(12.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaximTheme.typography.labelSmall,
            color = extendedColors.textSecondary,
        )
    }
}
