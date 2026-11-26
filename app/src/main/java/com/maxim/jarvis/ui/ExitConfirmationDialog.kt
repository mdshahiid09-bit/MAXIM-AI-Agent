package com.maxim.jarvis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Futuristic exit confirmation dialog that warns about active background tasks,
 * offers Minimize (`moveTaskToBack`) alongside Exit/Cancel, and displays the
 * double-back-to-exit shortcut hint.
 */
@Composable
fun ExitConfirmationDialog(
    onConfirmExit: () -> Unit,
    onMinimize: () -> Unit,
    onDismiss: () -> Unit,
    hasActiveTasks: Boolean = false,
    activeTaskSummary: String? = null,
) {
    val extendedColors = MaximTheme.extendedColors

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
        GlassmorphicCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = MaximShapeTokens.Dialog,
            glowColor = if (hasActiveTasks) extendedColors.warningGlow else extendedColors.cyanGlow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                            color = if (hasActiveTasks) {
                                extendedColors.warning.copy(alpha = 0.16f)
                            } else {
                                extendedColors.cyan.copy(alpha = 0.14f)
                            },
                        )
                        .border(
                            width = 1.dp,
                            color = if (hasActiveTasks) {
                                extendedColors.warning.copy(alpha = 0.45f)
                            } else {
                                extendedColors.cyan.copy(alpha = 0.40f)
                            },
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (hasActiveTasks) MaximIcons.Warning else MaximIcons.Security,
                        contentDescription = null,
                        tint = if (hasActiveTasks) extendedColors.warning else extendedColors.cyan,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Exit MAXIM?",
                    style = MaximTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = extendedColors.textPrimary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (hasActiveTasks) {
                        "Active background tasks are still running. Minimizing keeps MAXIM alive in the background without interrupting them."
                    } else {
                        "Choose whether to close MAXIM completely or minimize it to keep your session ready."
                    },
                    style = MaximTheme.typography.bodyMedium,
                    color = extendedColors.textSecondary,
                    textAlign = TextAlign.Center,
                )

                if (hasActiveTasks && !activeTaskSummary.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaximShapeTokens.Chip)
                            .background(extendedColors.warningContainer.copy(alpha = 0.55f))
                            .border(
                                width = 1.dp,
                                color = extendedColors.warning.copy(alpha = 0.40f),
                                shape = MaximShapeTokens.Chip,
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = MaximIcons.Speed,
                            contentDescription = null,
                            tint = extendedColors.warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = activeTaskSummary,
                            style = MaximTheme.typography.labelMedium,
                            color = extendedColors.textPrimary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaximShapeTokens.Chip)
                        .background(extendedColors.surfaceLevel1.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MaximIcons.Info,
                        contentDescription = null,
                        tint = extendedColors.cyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tip: Press Back twice quickly to exit immediately.",
                        style = MaximTheme.typography.labelSmall,
                        color = extendedColors.textTertiary,
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                MaximPrimaryButton(
                    text = "Minimize to Background",
                    onClick = onMinimize,
                    leadingIcon = MaximIcons.Pause,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MaximSecondaryButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    MaximTextButton(
                        text = "Exit",
                        onClick = onConfirmExit,
                        leadingIcon = MaximIcons.Close,
                        color = MaximColors.Error,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
