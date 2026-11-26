package com.maxim.jarvis.feature.onboarding.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.AiOrbState
import com.maxim.jarvis.core.designsystem.component.AnimatedAiOrb
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import kotlinx.coroutines.delay

/**
 * Step 1 welcome reveal featuring [AnimatedAiOrb] and staggered JARVIS identity typography.
 */
@Composable
fun WelcomeAnimation(
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    var orbVisible by remember { mutableStateOf(false) }
    var textVisible by remember { mutableStateOf(false) }
    var orbState by remember { mutableStateOf(AiOrbState.Thinking) }

    LaunchedEffect(Unit) {
        orbVisible = true
        delay(220L)
        textVisible = true
        delay(550L)
        orbState = AiOrbState.Idle
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedVisibility(
            visible = orbVisible,
            enter = fadeIn(tween(600)) + scaleIn(
                initialScale = 0.72f,
                animationSpec = tween(700, easing = FastOutSlowInEasing),
            ),
        ) {
            AnimatedAiOrb(
                state = orbState,
                size = 200.dp,
                audioLevel = if (orbState == AiOrbState.Thinking) 0.45f else 0.15f,
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        AnimatedVisibility(
            visible = textVisible,
            enter = fadeIn(tween(550)) + slideInVertically(
                initialOffsetY = { it / 4 },
                animationSpec = tween(550, easing = FastOutSlowInEasing),
            ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "WELCOME TO",
                    style = MaximTheme.typography.hudLabel,
                    color = extendedColors.cyan,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "MAXIM",
                    style = MaximTheme.typography.displayHero,
                    color = extendedColors.textPrimary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Your personal Android AI assistant with voice intelligence, agentic device control, long-term memory, and developer tools.",
                    style = MaximTheme.typography.bodyLarge,
                    color = extendedColors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
