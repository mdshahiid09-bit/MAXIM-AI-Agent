package com.maxim.jarvis.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Primary JARVIS action button rendered with a cyan-to-electric-blue gradient,
 * soft halo glow, optional loading spinner, and spring scale-down press feedback.
 */
@Composable
fun MaximPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    shape: Shape = MaximShapeTokens.Button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    gradientColors: List<Color> = MaximColors.CyanElectricGradientColors,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val extendedColors = MaximTheme.extendedColors
    val isInteractive = enabled && !isLoading
    val pressScale by rememberPressScale(interactionSource = interactionSource, enabled = isInteractive)

    val resolvedColors = if (enabled) {
        gradientColors
    } else {
        gradientColors.map { it.copy(alpha = 0.30f) }
    }
    val contentColor = if (enabled) {
        MaximColors.TextOnCyan
    } else {
        extendedColors.textDisabled
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(
                if (enabled) {
                    Modifier.drawBehind {
                        drawOutline(
                            outline = shape.createOutline(size, layoutDirection, this),
                            color = extendedColors.cyanGlow.copy(alpha = 0.28f),
                            style = Stroke(width = 4.dp.toPx()),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(Brush.linearGradient(colors = resolvedColors))
            .border(
                width = 1.dp,
                color = if (enabled) Color.White.copy(alpha = 0.28f) else extendedColors.glassBorder.copy(alpha = 0.2f),
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = isInteractive,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        MaximButtonContent(
            text = text,
            contentColor = contentColor,
            isLoading = isLoading,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    }
}

/**
 * Secondary outlined button with translucent glassmorphic backdrop,
 * glowing accent border, and spring scale-down press animation.
 */
@Composable
fun MaximSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    shape: Shape = MaximShapeTokens.Button,
    borderColor: Color = MaximTheme.extendedColors.cyan,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val extendedColors = MaximTheme.extendedColors
    val isInteractive = enabled && !isLoading
    val pressScale by rememberPressScale(interactionSource = interactionSource, enabled = isInteractive)

    val resolvedContentColor by animateColorAsState(
        targetValue = if (enabled) borderColor else extendedColors.textDisabled,
        label = "secondaryButtonContentColor",
    )
    val borderStroke = BorderStroke(
        width = 1.25.dp,
        brush = Brush.linearGradient(
            colors = if (enabled) {
                listOf(
                    borderColor.copy(alpha = 0.85f),
                    extendedColors.electricBlue.copy(alpha = 0.65f),
                )
            } else {
                listOf(
                    extendedColors.textDisabled.copy(alpha = 0.35f),
                    extendedColors.textDisabled.copy(alpha = 0.25f),
                )
            },
        ),
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(
                color = if (enabled) {
                    extendedColors.glassSurface.copy(alpha = 0.65f)
                } else {
                    extendedColors.surfaceLevel1.copy(alpha = 0.4f)
                },
            )
            .border(border = borderStroke, shape = shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = isInteractive,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        MaximButtonContent(
            text = text,
            contentColor = resolvedContentColor,
            isLoading = isLoading,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    }
}

/**
 * Low-emphasis text button with cyan accent styling and press scale animation.
 */
@Composable
fun MaximTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    color: Color = MaximTheme.extendedColors.cyan,
    shape: Shape = MaximShapeTokens.Button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val extendedColors = MaximTheme.extendedColors
    val pressScale by rememberPressScale(interactionSource = interactionSource, enabled = enabled)
    val resolvedColor = if (enabled) color else extendedColors.textDisabled

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        MaximButtonContent(
            text = text,
            contentColor = resolvedColor,
            isLoading = false,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    }
}

/**
 * Circular or pill icon button with 48.dp minimum touch target, glassmorphic surface,
 * optional active glow, and spring press scale feedback.
 */
@Composable
fun MaximIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    hasGlow: Boolean = selected,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    shape: Shape = CircleShape,
    containerColor: Color = if (selected) {
        MaximTheme.extendedColors.cyan.copy(alpha = 0.18f)
    } else {
        MaximTheme.extendedColors.glassSurface.copy(alpha = 0.72f)
    },
    contentColor: Color = if (selected) {
        MaximTheme.extendedColors.cyan
    } else {
        MaximTheme.extendedColors.textPrimary
    },
    borderColor: Color = if (selected) {
        MaximTheme.extendedColors.cyan.copy(alpha = 0.7f)
    } else {
        MaximTheme.extendedColors.glassBorder
    },
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val extendedColors = MaximTheme.extendedColors
    val effectiveSize = if (size < 48.dp) 48.dp else size
    val pressScale by rememberPressScale(
        interactionSource = interactionSource,
        enabled = enabled,
        pressedScale = 0.92f,
    )

    val resolvedContentColor by animateColorAsState(
        targetValue = if (enabled) contentColor else extendedColors.textDisabled,
        label = "iconButtonContentColor",
    )
    val resolvedContainerColor by animateColorAsState(
        targetValue = if (enabled) containerColor else containerColor.copy(alpha = 0.35f),
        label = "iconButtonContainerColor",
    )

    Box(
        modifier = modifier
            .size(effectiveSize)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(
                if (hasGlow && enabled) {
                    Modifier.drawBehind {
                        drawCircle(
                            color = extendedColors.cyanGlow.copy(alpha = 0.25f),
                            radius = (this.size.minDimension / 2f) + 3.dp.toPx(),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(resolvedContainerColor)
            .border(
                width = 1.dp,
                color = if (enabled) borderColor else extendedColors.glassBorder.copy(alpha = 0.25f),
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = resolvedContentColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun rememberPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
    pressedScale: Float = 0.96f,
) = animateFloatAsState(
    targetValue = if (interactionSource.collectIsPressedAsState().value && enabled) pressedScale else 1f,
    animationSpec = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
    ),
    label = "maximButtonPressScale",
)

@Composable
private fun MaximButtonContent(
    text: String,
    contentColor: Color,
    isLoading: Boolean,
    leadingIcon: ImageVector?,
    trailingIcon: ImageVector?,
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = contentColor,
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Text(
                text = text,
                style = MaximTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!isLoading && trailingIcon != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
