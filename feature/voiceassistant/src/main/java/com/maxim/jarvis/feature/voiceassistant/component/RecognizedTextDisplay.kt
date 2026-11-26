package com.maxim.jarvis.feature.voiceassistant.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.voiceassistant.VoiceAssistantPhase

/**
 * Displays live partial speech recognition, finalized user transcript, and MAXIM's spoken response
 * inside a glassmorphic HUD card.
 */
@Composable
fun RecognizedTextDisplay(
    phase: VoiceAssistantPhase,
    partialText: String,
    finalText: String,
    responseText: String,
    personaName: String,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val scrollState = rememberScrollState()

    GlassmorphicCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        borderColor = when (phase) {
            VoiceAssistantPhase.Listening -> extendedColors.cyan.copy(alpha = 0.6f)
            VoiceAssistantPhase.Thinking -> extendedColors.violet.copy(alpha = 0.6f)
            VoiceAssistantPhase.Speaking -> extendedColors.electricBlue.copy(alpha = 0.6f)
            VoiceAssistantPhase.Idle -> extendedColors.glassBorder
        },
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                phase == VoiceAssistantPhase.Listening && partialText.isNotBlank() -> {
                    HudSectionLabel(
                        icon = MaximIcons.Mic,
                        label = "LIVE TRANSCRIPTION",
                        tint = extendedColors.cyan,
                    )
                    Text(
                        text = partialText,
                        style = MaximTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                        color = extendedColors.cyanLight,
                    )
                }

                phase == VoiceAssistantPhase.Listening -> {
                    HudSectionLabel(
                        icon = MaximIcons.Mic,
                        label = "LISTENING",
                        tint = extendedColors.cyan,
                    )
                    Text(
                        text = "Speak now — MAXIM is listening...",
                        style = MaximTheme.typography.bodyMedium,
                        color = extendedColors.textSecondary,
                    )
                }

                else -> {
                    if (finalText.isNotBlank()) {
                        HudSectionLabel(
                            icon = MaximIcons.Person,
                            label = "YOU SAID",
                            tint = extendedColors.textTertiary,
                        )
                        Text(
                            text = finalText,
                            style = MaximTheme.typography.bodyMedium,
                            color = extendedColors.textPrimary,
                        )
                    }

                    if (phase == VoiceAssistantPhase.Thinking && responseText.isBlank()) {
                        HudSectionLabel(
                            icon = MaximIcons.Robot,
                            label = personaName.uppercase(),
                            tint = extendedColors.violetLight,
                        )
                        Text(
                            text = "Processing your request...",
                            style = MaximTheme.typography.bodyMedium,
                            color = extendedColors.textSecondary,
                        )
                    } else if (responseText.isNotBlank()) {
                        if (finalText.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        HudSectionLabel(
                            icon = MaximIcons.Robot,
                            label = personaName.uppercase(),
                            tint = extendedColors.electricBlueLight,
                        )
                        AnimatedContent(
                            targetState = responseText,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "voiceResponseText",
                        ) { reply ->
                            Text(
                                text = reply,
                                style = MaximTheme.typography.bodyLarge,
                                color = extendedColors.textPrimary,
                            )
                        }
                    } else {
                        Text(
                            text = "Tap the orb or microphone to start a voice turn, or hold the mic for push-to-talk.",
                            style = MaximTheme.typography.bodyMedium,
                            color = extendedColors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudSectionLabel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaximTheme.typography.hudLabel,
            color = tint,
        )
    }
}
