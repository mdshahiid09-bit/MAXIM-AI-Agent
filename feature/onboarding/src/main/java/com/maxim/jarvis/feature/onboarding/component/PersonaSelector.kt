package com.maxim.jarvis.feature.onboarding.component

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

private data class PersonaOptionUi(
    val key: String,
    val title: String,
    val role: String,
    val traits: String,
    val sampleGreeting: String,
    val icon: ImageVector,
    val accentProvider: @Composable () -> Color,
)

/**
 * Step 4 persona selector allowing the user to pick MAXIM or KELLY as their default assistant.
 */
@Composable
fun PersonaSelector(
    selectedPersonaKey: String,
    onSelectPersona: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val options = listOf(
        PersonaOptionUi(
            key = "maxim",
            title = "MAXIM",
            role = "Strategic JARVIS-Class Co-Pilot",
            traits = "Analytical • Decisive • Technical Precision",
            sampleGreeting = "\"All systems nominal. Ready to plan, code, and automate whenever you are.\"",
            icon = MaximIcons.Robot,
            accentProvider = { extendedColors.cyan },
        ),
        PersonaOptionUi(
            key = "kelly",
            title = "KELLY",
            role = "Warm & Expressive Companion",
            traits = "Empathetic • Conversational • Creative",
            sampleGreeting = "\"Hey! Good to have you here. Let's make today smooth and productive together.\"",
            icon = MaximIcons.Brain,
            accentProvider = { extendedColors.violet },
        ),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        options.forEach { option ->
            val selected = selectedPersonaKey.equals(option.key, ignoreCase = true)
            val accent = option.accentProvider()

            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (selected) accent else extendedColors.glassBorder,
                glowColor = if (selected) accent.copy(alpha = 0.45f) else Color.Transparent,
                borderWidth = if (selected) 1.75.dp else 1.dp,
                contentPadding = PaddingValues(16.dp),
                onClick = { onSelectPersona(option.key) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f))
                            .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.title,
                            style = MaximTheme.typography.titleMedium,
                            color = extendedColors.textPrimary,
                        )
                        Text(
                            text = option.role,
                            style = MaximTheme.typography.bodySmall,
                            color = accent,
                        )
                    }

                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.2f))
                                .border(1.dp, accent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MaximIcons.Check,
                                contentDescription = "Selected",
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = option.traits,
                    style = MaximTheme.typography.labelMedium,
                    color = extendedColors.textSecondary,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaximShapeTokens.Card)
                        .background(extendedColors.surfaceLevel2.copy(alpha = 0.65f))
                        .padding(12.dp),
                ) {
                    Text(
                        text = option.sampleGreeting,
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                }
            }
        }
    }
}
