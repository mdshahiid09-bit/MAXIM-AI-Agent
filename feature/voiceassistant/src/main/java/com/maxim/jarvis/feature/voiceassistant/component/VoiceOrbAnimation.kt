package com.maxim.jarvis.feature.voiceassistant.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.agent.persona.ExpressiveEmotionState
import com.maxim.jarvis.core.designsystem.component.AiOrbState
import com.maxim.jarvis.core.designsystem.component.AnimatedAiOrb
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.voiceassistant.VoiceAssistantPhase

/**
 * Centerpiece futuristic Voice HUD orb combining [AnimatedAiOrb], a pulsing phase telemetry
 * pill, and a clearly labeled simulated AI expression badge.
 */
@Composable
fun VoiceOrbAnimation(
    phase: VoiceAssistantPhase,
    amplitude: Float,
    detectedEmotion: ExpressiveEmotionState?,
    onOrbClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 216.dp,
) {
    val extendedColors = MaximTheme.extendedColors
    val orbState = when (phase) {
        VoiceAssistantPhase.Idle -> AiOrbState.Idle
        VoiceAssistantPhase.Listening -> AiOrbState.Listening
        VoiceAssistantPhase.Thinking -> AiOrbState.Thinking
        VoiceAssistantPhase.Speaking -> AiOrbState.Speaking
    }

    val infiniteTransition = rememberInfiniteTransition(label = "voiceOrbHalo")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "voiceOrbHaloScale",
    )

    val phaseAccent = when (phase) {
        VoiceAssistantPhase.Idle -> extendedColors.cyan
        VoiceAssistantPhase.Listening -> extendedColors.cyanLight
        VoiceAssistantPhase.Thinking -> extendedColors.violet
        VoiceAssistantPhase.Speaking -> extendedColors.electricBlue
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(orbSize + 28.dp),
        ) {
            // Outer HUD reticle ring
            Box(
                modifier = Modifier
                    .size(orbSize + 18.dp)
                    .graphicsLayer {
                        val boost = 1f + amplitude.coerceIn(0f, 1f) * 0.08f
                        scaleX = haloScale * boost
                        scaleY = haloScale * boost
                    }
                    .clip(CircleShape)
                    .border(
                        width = 1.dp,
                        color = phaseAccent.copy(alpha = 0.28f),
                        shape = CircleShape,
                    ),
            )

            AnimatedAiOrb(
                state = orbState,
                size = orbSize,
                audioLevel = amplitude,
                onClick = onOrbClick,
                contentDescription = "Voice Assistant Orb (${phase.hudLabel})",
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Phase telemetry pill
        Row(
            modifier = Modifier
                .clip(MaximShapeTokens.Pill)
                .background(phaseAccent.copy(alpha = 0.14f))
                .border(1.dp, phaseAccent.copy(alpha = 0.45f), MaximShapeTokens.Pill)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(phaseAccent),
            )
            AnimatedContent(
                targetState = phase.hudLabel,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "phaseHudLabel",
            ) { label ->
                Text(
                    text = label,
                    style = MaximTheme.typography.hudLabel,
                    color = phaseAccent,
                )
            }
        }

        if (detectedEmotion != null) {
            Spacer(modifier = Modifier.height(8.dp))
            SimulatedEmotionBadge(emotionState = detectedEmotion)
        }
    }
}

/**
 * Transparently labeled badge displaying MAXIM's simulated expressive tone.
 */
@Composable
fun SimulatedEmotionBadge(
    emotionState: ExpressiveEmotionState,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        modifier = modifier
            .clip(MaximShapeTokens.Pill)
            .background(extendedColors.violet.copy(alpha = 0.14f))
            .border(1.dp, extendedColors.violet.copy(alpha = 0.4f), MaximShapeTokens.Pill)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = MaximIcons.Brain,
            contentDescription = null,
            tint = extendedColors.violetLight,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = "Simulated Expression: ${emotionState.emotion.name}",
            style = MaximTheme.typography.labelSmall,
            color = extendedColors.textSecondary,
        )
    }
}
