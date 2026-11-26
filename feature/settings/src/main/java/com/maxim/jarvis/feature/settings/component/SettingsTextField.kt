package com.maxim.jarvis.feature.settings.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Glassmorphic settings text field wrapper with optional section description.
 */
@Composable
fun SettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    errorText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    imeAction: ImeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onImeAction: (() -> Unit)? = null,
) {
    GlassmorphicCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MaximTextField(
                value = value,
                onValueChange = onValueChange,
                label = label,
                placeholder = placeholder,
                supportingText = supportingText,
                errorText = errorText,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                imeAction = imeAction,
                keyboardType = keyboardType,
                visualTransformation = visualTransformation,
                onImeAction = onImeAction,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Compact section title header used inside settings sub-screens.
 */
@Composable
fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val extendedColors = MaximTheme.extendedColors
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaximTheme.typography.titleSmall,
            color = extendedColors.cyan,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textTertiary,
            )
        }
    }
}
