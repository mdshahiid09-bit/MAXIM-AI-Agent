package com.maxim.jarvis.core.designsystem.component

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Shared glassmorphic background layer that applies hardware-accelerated blur
 * on Android 12+ (API 31+) and falls back to a multi-layer frosted sheen on API 28-30.
 * Kept separate from foreground content so text and icons remain razor-sharp.
 */
@Composable
fun GlassBackgroundLayer(
    shape: Shape,
    modifier: Modifier = Modifier,
    tintColor: Color = MaximTheme.extendedColors.glassSurface,
    glowColor: Color = MaximTheme.extendedColors.cyanGlow,
    blurRadius: Dp = 16.dp,
) {
    val extendedColors = MaximTheme.extendedColors
    val useNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurRadius > 0.dp
    val resolvedTint = if (useNativeBlur) {
        tintColor
    } else {
        tintColor.copy(alpha = (tintColor.alpha + 0.14f).coerceAtMost(0.95f))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (useNativeBlur) {
                    Modifier.blur(
                        radius = blurRadius,
                        edgeTreatment = BlurredEdgeTreatment(shape),
                    )
                } else {
                    Modifier
                },
            )
            .background(resolvedTint)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = if (extendedColors.isDark) 0.14f else 0.08f),
                        Color.Transparent,
                    ),
                ),
            )
            .background(
                brush = if (extendedColors.isDark) {
                    MaximGradients.GlassSheenDark
                } else {
                    MaximGradients.GlassSheenLight
                },
            ),
    )
}

/**
 * Reusable JARVIS glassmorphic card container featuring a frosted translucent fill,
 * API 31+ render-effect blur on the background layer, subtle glowing border,
 * and optional press-responsive click interaction.
 */
@Composable
fun GlassmorphicCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaximShapeTokens.GlassCard,
    tintColor: Color = MaximTheme.extendedColors.glassSurface,
    borderColor: Color = MaximTheme.extendedColors.glassBorder,
    glowColor: Color = MaximTheme.extendedColors.cyanGlow,
    blurRadius: Dp = 16.dp,
    borderWidth: Dp = 1.dp,
    enableOuterGlow: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable ColumnScope.() -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed && enabled) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glassCardScale",
    )

    val borderBrush = MaximGradients.glassBorder(
        primaryBorder = borderColor,
        secondaryBorder = glowColor.copy(alpha = (borderColor.alpha * 0.7f).coerceIn(0.1f, 0.8f)),
        highlightColor = extendedColors.glassHighlight,
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(
                if (enableOuterGlow) {
                    Modifier.drawBehind {
                        drawOutline(
                            outline = shape.createOutline(size, layoutDirection, this),
                            color = glowColor.copy(alpha = if (extendedColors.isDark) 0.14f else 0.08f),
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        GlassBackgroundLayer(
            shape = shape,
            tintColor = tintColor,
            glowColor = glowColor,
            blurRadius = blurRadius,
            modifier = Modifier.matchParentSize(),
        )

        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    width = borderWidth,
                    brush = borderBrush,
                    shape = shape,
                ),
        )

        CompositionLocalProvider(LocalContentColor provides extendedColors.textPrimary) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}
