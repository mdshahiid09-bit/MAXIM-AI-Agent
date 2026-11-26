package com.maxim.jarvis.core.designsystem.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Pulsating miniature AI orb loading indicator with expanding concentric aura rings.
 */
@Composable
fun OrbPulseLoading(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    primaryColor: Color = MaximColors.Cyan,
    secondaryColor: Color = MaximColors.Violet,
    label: String? = null,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbPulseLoading")
    val rippleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbPulseRipple",
    )
    val coreScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orbPulseCore",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val maxRadius = this.size.minDimension / 2f
            val baseCoreRadius = maxRadius * 0.34f * coreScale

            // Expanding rings
            for (ring in 0 until 2) {
                val progress = (rippleProgress + ring * 0.5f) % 1f
                val radius = baseCoreRadius + (maxRadius - baseCoreRadius) * progress
                val alpha = (1f - progress) * 0.65f
                drawCircle(
                    color = if (ring == 0) primaryColor.copy(alpha = alpha) else secondaryColor.copy(alpha = alpha),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            // Ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.45f),
                        secondaryColor.copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxRadius * 0.85f,
                ),
                radius = maxRadius * 0.85f,
                center = center,
            )

            // Glowing inner orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White,
                        primaryColor,
                        secondaryColor,
                    ),
                    center = center,
                    radius = baseCoreRadius,
                ),
                radius = baseCoreRadius,
                center = center,
            )
        }

        if (!label.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = label,
                style = MaximTheme.typography.labelMedium,
                color = MaximTheme.extendedColors.textSecondary,
            )
        }
    }
}

/**
 * Staggered bouncing dots loading indicator with soft glowing halos.
 */
@Composable
fun DotsLoading(
    modifier: Modifier = Modifier,
    dotCount: Int = 3,
    dotSize: Dp = 10.dp,
    spacing: Dp = 8.dp,
    travelDistance: Dp = 8.dp,
    colors: List<Color> = MaximColors.JarvisSpectrumColors,
) {
    val safeDotCount = dotCount.coerceAtLeast(1)
    val palette = if (colors.isEmpty()) listOf(MaximColors.Cyan) else colors

    val infiniteTransition = rememberInfiniteTransition(label = "dotsLoading")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "dotsPhase",
    )

    val canvasWidth = dotSize * safeDotCount + spacing * (safeDotCount - 1) + 8.dp
    val canvasHeight = dotSize + travelDistance * 2 + 8.dp

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(width = canvasWidth, height = canvasHeight)) {
            val dotRadius = dotSize.toPx() / 2f
            val spacingPx = spacing.toPx()
            val travelPx = travelDistance.toPx()
            val totalContentWidth = safeDotCount * (dotRadius * 2f) + (safeDotCount - 1) * spacingPx
            val startX = (size.width - totalContentWidth) / 2f + dotRadius
            val baseY = size.height / 2f + travelPx * 0.25f

            for (index in 0 until safeDotCount) {
                val staggered = (phase - index * (0.16f)).let { if (it < 0f) it + 1f else it }
                val wave = max(0f, sin(staggered * 2f * PI.toFloat()))
                val yOffset = -wave * travelPx
                val scale = 0.85f + wave * 0.28f
                val alpha = 0.45f + wave * 0.55f
                val color = palette[index % palette.size]
                val dotCenter = Offset(
                    x = startX + index * (dotRadius * 2f + spacingPx),
                    y = baseY + yOffset,
                )

                // Glow halo
                drawCircle(
                    color = color.copy(alpha = alpha * 0.35f),
                    radius = dotRadius * scale * 1.65f,
                    center = dotCenter,
                )

                // Core dot
                drawCircle(
                    color = color.copy(alpha = alpha),
                    radius = dotRadius * scale,
                    center = dotCenter,
                )
            }
        }
    }
}

/**
 * Custom dual-arc orbital circular spinner with cyan-to-electric-blue gradient sweep
 * and counter-rotating violet core arc.
 */
@Composable
fun CircularLoading(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    strokeWidth: Dp = 3.5.dp,
    primaryColor: Color = MaximColors.Cyan,
    secondaryColor: Color = MaximColors.ElectricBlue,
    tertiaryColor: Color = MaximColors.Violet,
    trackColor: Color = MaximTheme.extendedColors.glassBorder.copy(alpha = 0.35f),
    label: String? = null,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "circularLoading")
    val outerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "circularOuterAngle",
    )
    val innerAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "circularInnerAngle",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val arcDiameter = (this.size.minDimension - inset * 2f).coerceAtLeast(1f)
            val arcSize = Size(arcDiameter, arcDiameter)
            val arcTopLeft = Offset(inset, inset)

            // Faint outer track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokePx),
            )

            // Outer rotating cyan-blue arc with soft glow
            rotate(degrees = outerAngle, pivot = center) {
                drawArc(
                    color = primaryColor.copy(alpha = 0.24f),
                    startAngle = 0f,
                    sweepAngle = 225f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx * 2.1f, cap = StrokeCap.Round),
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            secondaryColor,
                            primaryColor,
                        ),
                        center = center,
                    ),
                    startAngle = 0f,
                    sweepAngle = 225f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }

            // Inner counter-rotating violet accent arc
            val innerInset = inset + strokePx * 1.9f
            val innerDiameter = (this.size.minDimension - innerInset * 2f).coerceAtLeast(1f)
            if (innerDiameter > strokePx * 2f) {
                val innerSize = Size(innerDiameter, innerDiameter)
                val innerTopLeft = Offset(innerInset, innerInset)
                rotate(degrees = innerAngle, pivot = center) {
                    drawArc(
                        color = tertiaryColor.copy(alpha = 0.85f),
                        startAngle = 0f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        style = Stroke(width = (strokePx * 0.72f).coerceAtLeast(1.5.dp.toPx()), cap = StrokeCap.Round),
                    )
                }
            }
        }

        if (!label.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = label,
                style = MaximTheme.typography.labelMedium,
                color = MaximTheme.extendedColors.textSecondary,
            )
        }
    }
}
