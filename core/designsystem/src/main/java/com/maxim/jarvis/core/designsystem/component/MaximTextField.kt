package com.maxim.jarvis.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Glassmorphic text input field with animated cyan focus border, soft focus glow,
 * error/supporting state messaging, and clean IME keyboard handling.
 */
@Composable
fun MaximTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    errorText: String? = null,
    isError: Boolean = errorText != null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: TextStyle = MaximTheme.typography.bodyLarge,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    imeAction: ImeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        capitalization = capitalization,
        keyboardType = keyboardType,
        imeAction = imeAction,
    ),
    keyboardActions: KeyboardActions? = null,
    onImeAction: (() -> Unit)? = null,
    shape: Shape = MaximShapeTokens.TextField,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val extendedColors = MaximTheme.extendedColors
    val errorColor = MaximTheme.colorScheme.error
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val resolvedKeyboardActions = keyboardActions ?: remember(imeAction, onImeAction, focusManager, keyboardController) {
        KeyboardActions(
            onDone = {
                onImeAction?.invoke()
                keyboardController?.hide()
                focusManager.clearFocus()
            },
            onNext = {
                onImeAction?.invoke()
                focusManager.moveFocus(FocusDirection.Next)
            },
            onSend = {
                onImeAction?.invoke()
            },
            onSearch = {
                onImeAction?.invoke()
                keyboardController?.hide()
            },
            onGo = {
                onImeAction?.invoke()
                keyboardController?.hide()
            },
        )
    }

    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> errorColor
            isFocused -> extendedColors.cyan
            !enabled -> extendedColors.glassBorder.copy(alpha = 0.25f)
            else -> extendedColors.glassBorder
        },
        label = "textFieldBorderColor",
    )

    val borderWidth by animateDpAsState(
        targetValue = if (isFocused || isError) 1.5.dp else 1.dp,
        label = "textFieldBorderWidth",
    )

    val iconTint by animateColorAsState(
        targetValue = when {
            isError -> errorColor
            isFocused -> extendedColors.cyan
            !enabled -> extendedColors.textDisabled
            else -> extendedColors.textTertiary
        },
        label = "textFieldIconTint",
    )

    val resolvedTextColor = if (enabled) extendedColors.textPrimary else extendedColors.textDisabled
    val resolvedTextStyle = textStyle.copy(color = resolvedTextColor)

    Column(modifier = modifier) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaximTheme.typography.labelMedium,
                color = when {
                    isError -> errorColor
                    isFocused -> extendedColors.cyan
                    else -> extendedColors.textSecondary
                },
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
        }

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            readOnly = readOnly,
            textStyle = resolvedTextStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = resolvedKeyboardActions,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(if (isError) errorColor else extendedColors.cyan),
            decorationBox = { innerTextField ->
                val glowAlpha = when {
                    isError -> 0.22f
                    isFocused -> 0.24f
                    else -> 0f
                }
                val glowAccent = if (isError) errorColor else extendedColors.cyan

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .then(
                            if (glowAlpha > 0f) {
                                Modifier.drawBehind {
                                    drawOutline(
                                        outline = shape.createOutline(size, layoutDirection, this),
                                        color = glowAccent.copy(alpha = glowAlpha),
                                        style = Stroke(width = 3.5.dp.toPx()),
                                    )
                                }
                            } else {
                                Modifier
                            },
                        )
                        .clip(shape),
                ) {
                    GlassBackgroundLayer(
                        shape = shape,
                        tintColor = if (enabled) {
                            extendedColors.glassSurface
                        } else {
                            extendedColors.surfaceLevel1.copy(alpha = 0.45f)
                        },
                        glowColor = if (isFocused) extendedColors.cyanGlow else Color.Transparent,
                        blurRadius = 12.dp,
                        modifier = Modifier.matchParentSize(),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(width = borderWidth, color = borderColor, shape = shape)
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        if (leadingIcon != null) {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier
                                    .padding(top = if (singleLine) 0.dp else 2.dp)
                                    .size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (value.isEmpty() && !placeholder.isNullOrBlank()) {
                                Text(
                                    text = placeholder,
                                    style = textStyle,
                                    color = extendedColors.textTertiary,
                                )
                            }
                            innerTextField()
                        }

                        if (trailingIcon != null) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                trailingIcon()
                            }
                        }
                    }
                }
            },
        )

        val helperMessage = if (isError && !errorText.isNullOrBlank()) errorText else supportingText
        AnimatedVisibility(visible = !helperMessage.isNullOrBlank()) {
            Column {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = helperMessage.orEmpty(),
                    style = MaximTheme.typography.bodySmall,
                    color = if (isError) errorColor else extendedColors.textTertiary,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}
