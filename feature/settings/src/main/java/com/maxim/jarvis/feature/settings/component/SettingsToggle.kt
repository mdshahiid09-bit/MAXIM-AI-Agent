package com.maxim.jarvis.feature.settings.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Reusable settings toggle row inside a [GlassmorphicCard] with minimum 48.dp touch target.
 */
@Composable
fun SettingsToggle(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    accentColor: Color = MaximTheme.extendedColors.cyan,
) {
    val extendedColors = MaximTheme.extendedColors

    GlassmorphicCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (checked && enabled) {
            accentColor.copy(alpha = 0.45f)
        } else {
            extendedColors.glassBorder
        },
        enableOuterGlow = checked && enabled,
        glowColor = accentColor.copy(alpha = 0.3f),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(
                    enabled = enabled,
                    role = Role.Switch,
                    onClick = { onCheckedChange(!checked) },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked && enabled) accentColor else extendedColors.textSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaximTheme.typography.titleSmall,
                    color = if (enabled) extendedColors.textPrimary else extendedColors.textDisabled,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaximTheme.typography.bodySmall,
                        color = if (enabled) extendedColors.textSecondary else extendedColors.textDisabled,
                    )
                }
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaximTheme.colorScheme.onPrimary,
                    checkedTrackColor = accentColor,
                    uncheckedThumbColor = extendedColors.textSecondary,
                    uncheckedTrackColor = extendedColors.surfaceLevel3,
                    uncheckedBorderColor = extendedColors.glassBorder,
                ),
            )
        }
    }
}
