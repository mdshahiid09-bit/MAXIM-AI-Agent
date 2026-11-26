package com.maxim.jarvis.feature.chat.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Bottom composer bar for [ChatDetailScreen] supporting multiline text, attachments,
 * voice dictation, and streaming stop/send controls.
 */
@Composable
fun ChatInput(
    text: String,
    attachments: List<String>,
    isGenerating: Boolean,
    isListening: Boolean,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onStopGeneration: () -> Unit,
    onPickAttachment: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onToggleVoiceInput: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val canSend = (text.isNotBlank() || attachments.isNotEmpty()) && !isGenerating

    GlassmorphicCard(
        modifier = modifier
            .fillMaxWidth()
            .imePadding(),
        shape = MaximShapeTokens.GlassCard,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
    ) {
        if (attachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                attachments.forEach { path ->
                    val name = path.substringAfterLast('/').substringAfterLast('\\')
                    Row(
                        modifier = Modifier
                            .clip(MaximShapeTokens.Chip)
                            .background(extendedColors.surfaceLevel2)
                            .border(
                                width = 1.dp,
                                color = extendedColors.cyan.copy(alpha = 0.4f),
                                shape = MaximShapeTokens.Chip,
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = MaximIcons.Filled.File,
                            contentDescription = null,
                            tint = extendedColors.cyan,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = name.ifBlank { "File" },
                            style = MaximTheme.typography.labelSmall,
                            color = extendedColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = MaximIcons.Filled.Close,
                            contentDescription = "Remove attachment",
                            tint = extendedColors.textSecondary,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onRemoveAttachment(path) },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MaximIconButton(
                icon = MaximIcons.Filled.Attachment,
                contentDescription = "Attach file or image",
                onClick = onPickAttachment,
                enabled = !isGenerating,
                size = 48.dp,
            )

            MaximTextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = if (isListening) "Listening..." else "Message MAXIM...",
                singleLine = false,
                minLines = 1,
                maxLines = 5,
                imeAction = ImeAction.Default,
                modifier = Modifier.weight(1f),
            )

            MaximIconButton(
                icon = if (isListening) MaximIcons.Filled.MicOff else MaximIcons.Filled.Mic,
                contentDescription = if (isListening) "Stop voice input" else "Voice input",
                onClick = onToggleVoiceInput,
                selected = isListening,
                hasGlow = isListening,
                size = 48.dp,
            )

            if (isGenerating) {
                MaximIconButton(
                    icon = MaximIcons.Filled.Stop,
                    contentDescription = "Stop generation",
                    onClick = onStopGeneration,
                    selected = true,
                    hasGlow = true,
                    size = 48.dp,
                    containerColor = MaximTheme.colorScheme.errorContainer,
                    contentColor = MaximTheme.colorScheme.error,
                    borderColor = MaximTheme.colorScheme.error.copy(alpha = 0.7f),
                )
            } else {
                MaximIconButton(
                    icon = MaximIcons.Filled.Send,
                    contentDescription = "Send message",
                    onClick = onSend,
                    enabled = canSend,
                    selected = canSend,
                    hasGlow = canSend,
                    size = 48.dp,
                )
            }
        }
    }
}
