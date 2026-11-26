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
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

private data class CapabilityItem(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accentProvider: @Composable () -> Color,
)

/**
 * Step 2 capabilities overview showcasing MAXIM's core assistant pillars.
 */
@Composable
fun FeatureShowcase(
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val capabilities = listOf(
        CapabilityItem(
            title = "Conversational AI & Personas",
            description = "Switch between MAXIM and KELLY with streaming responses, markdown, and code formatting.",
            icon = MaximIcons.Chat,
            accentProvider = { extendedColors.cyan },
        ),
        CapabilityItem(
            title = "Hands-Free Voice & Wake Word",
            description = "Speak naturally in Hinglish, Hindi, or English with expressive TTS and optional wake word.",
            icon = MaximIcons.Mic,
            accentProvider = { extendedColors.electricBlue },
        ),
        CapabilityItem(
            title = "Long-Term Personal Memory",
            description = "Remembers your preferences, projects, and facts locally so every conversation feels personal.",
            icon = MaximIcons.Memory,
            accentProvider = { extendedColors.violet },
        ),
        CapabilityItem(
            title = "Device Control & Automation",
            description = "Manage reminders, system toggles, downloads, terminal workflows, and coding assistance.",
            icon = MaximIcons.Terminal,
            accentProvider = { extendedColors.success },
        ),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        capabilities.forEach { item ->
            val accent = item.accentProvider()
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = accent.copy(alpha = 0.45f),
                glowColor = accent.copy(alpha = 0.25f),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f))
                            .border(1.dp, accent.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaximTheme.typography.titleSmall,
                            color = extendedColors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.description,
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}
