package com.maxim.jarvis.feature.dashboard.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Bottom quick-command bar on the Dashboard for launching an instant prompt or voice session.
 */
@Composable
fun CommandInput(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onVoiceClick: () -> Unit,
    isSubmitting: Boolean,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val canSubmit = value.isNotBlank() && !isSubmitting

    GlassmorphicCard(
        modifier = modifier
            .fillMaxWidth()
            .imePadding(),
        shape = MaximShapeTokens.GlassCard,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MaximTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = "Ask MAXIM anything or issue a command...",
                singleLine = true,
                imeAction = ImeAction.Send,
                onImeAction = {
                    if (canSubmit) onSubmit()
                },
                modifier = Modifier.weight(1f),
            )

            MaximIconButton(
                icon = MaximIcons.Filled.Mic,
                contentDescription = "Voice Assistant",
                onClick = onVoiceClick,
                size = 48.dp,
            )

            MaximIconButton(
                icon = MaximIcons.Filled.Send,
                contentDescription = "Send command",
                onClick = onSubmit,
                enabled = canSubmit,
                selected = canSubmit,
                hasGlow = canSubmit,
                size = 48.dp,
                containerColor = if (canSubmit) {
                    extendedColors.cyan.copy(alpha = 0.24f)
                } else {
                    extendedColors.surfaceLevel1.copy(alpha = 0.5f)
                },
            )
        }
    }
}
