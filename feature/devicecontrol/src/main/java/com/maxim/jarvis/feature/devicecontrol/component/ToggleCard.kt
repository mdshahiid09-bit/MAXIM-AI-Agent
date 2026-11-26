package com.maxim.jarvis.feature.devicecontrol.component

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Interactive quick-control card for real hardware toggles (e.g. Flashlight)
 * and system settings panel shortcuts (Wi-Fi, Bluetooth, Display).
 */
@Composable
fun ToggleCard(
    title: String,
    statusText: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaximTheme.extendedColors.cyan,
) {
    val extendedColors = MaximTheme.extendedColors
    val resolvedAccent = if (isActive) accentColor else extendedColors.textSecondary

    GlassmorphicCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (isActive) accentColor.copy(alpha = 0.65f) else extendedColors.glassBorder,
        glowColor = if (isActive) accentColor.copy(alpha = 0.35f) else extendedColors.cyanGlowSoft,
        enableOuterGlow = isActive,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
        enabled = enabled,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive) accentColor.copy(alpha = 0.18f) else extendedColors.surfaceLevel2,
                    )
                    .border(
                        width = 1.dp,
                        color = if (isActive) accentColor.copy(alpha = 0.55f) else extendedColors.glassBorder,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (enabled) resolvedAccent else extendedColors.textDisabled,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isActive) accentColor else extendedColors.textDisabled.copy(alpha = 0.5f)),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = title,
            style = MaximTheme.typography.titleSmall,
            color = if (enabled) extendedColors.textPrimary else extendedColors.textDisabled,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = statusText,
            style = MaximTheme.typography.bodySmall,
            color = if (isActive) accentColor else extendedColors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
