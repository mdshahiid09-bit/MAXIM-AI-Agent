package com.maxim.jarvis.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Operational states visualized by [AnimatedAiOrb].
 */
enum class AiOrbState {
    Idle,
    Listening,
    Thinking,
    Speaking,
}

/**
 * Futuristic JARVIS AI Orb rendered on [Canvas] with animated gradients,
 * pulsating concentric aura rings, rotating telemetry arcs, and smooth transitions
 * across [AiOrbState.Idle], [AiOrbState.Listening], [AiOrbState.Thinking], and [AiOrbState.Speaking].
 */
@Composable
fun AnimatedAiOrb(
    state: AiOrbState,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    audioLevel: Float = 0f,
    onClick: (() -> Unit)? = null,
    contentDescription: String? = "MAXIM AI Orb (${state.name})",
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val clampedAudio = audioLevel.coerceIn(0f, 1f)
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "orbPressScale",
    )

    val smoothedAudio by animateFloatAsState(
        targetValue = clampedAudio,
        animationSpec = tween(durationMillis = 90),
        label = "orbAudioLevel",
    )

    val colorSpec = tween<Color>(durationMillis = 650, easing = FastOutSlowInEasing)
    val floatSpec = tween<Float>(durationMillis = 550, easing = FastOutSlowInEasing)

    val primaryColor by animateColorAsState(
        targetValue = when (state) {
            AiOrbState.Idle -> MaximColors.Cyan
            AiOrbState.Listening -> Color(0xFF18FFFF)
            AiOrbState.Thinking -> MaximColors.Violet
            AiOrbState.Speaking -> MaximColors.CyanLight
        },
        animationSpec = colorSpec,
        label = "orbPrimaryColor",
    )
    val secondaryColor by animateColorAsState(
        targetValue = when (state) {
            AiOrbState.Idle -> MaximColors.ElectricBlue
            AiOrbState.Listening -> MaximColors.Cyan
            AiOrbState.Thinking -> MaximColors.ElectricBlue
            AiOrbState.Speaking -> MaximColors.Violet
        },
        animationSpec = colorSpec,
        label = "orbSecondaryColor",
    )
    val tertiaryColor by animateColorAsState(
        targetValue = when (state) {
            AiOrbState.Idle -> MaximColors.Violet
            AiOrbState.Listening -> MaximColors.ElectricBlue
            AiOrbState.Thinking -> MaximColors.VioletLight
            AiOrbState.Speaking -> MaximColors.ElectricBlue
        },
        animationSpec = colorSpec,
        label = "orbTertiaryColor",
    )

    val targetAngularSpeed by animateFloatAsState(
        targetValue = when (state) {
            AiOrbState.Idle -> 0.55f
            AiOrbState.Listening -> 1.15f + smoothedAudio * 0.7f
            AiOrbState.Thinking -> 2.65f
            AiOrbState.Speaking -> 1.65f + smoothedAudio * 0.85f
        },
        animationSpec = floatSpec,
        label = "orbAngularSpeed",
    )

    val waveIntensity by animateFloatAsState(
        targetValue = when (state) {
            AiOrbState.Idle -> 0.012f
            AiOrbState.Listening -> 0.032f + smoothedAudio * 0.055f
            AiOrbState.Thinking -> 0.024f
            AiOrbState.Speaking -> 0.042f + smoothedAudio * 0.075f
        },
        animationSpec = floatSpec,
        label = "orbWaveIntensity",
    )

    val rippleIntensity by animateFloatAsState(
        targetValue = when (state) {
            AiOrbState.Idle -> 0.22f
            AiOrbState.Listening -> 0.65f + smoothedAudio * 0.35f
            AiOrbState.Thinking -> 0.45f
            AiOrbState.Speaking -> 0.78f + smoothedAudio * 0.22f
        },
        animationSpec = floatSpec,
        label = "orbRippleIntensity",
    )

    val glowStrength by animateFloatAsState(
        targetValue = when (state) {
            AiOrbState.Idle -> 0.42f
            AiOrbState.Listening -> 0.68f + smoothedAudio * 0.25f
            AiOrbState.Thinking -> 0.62f
            AiOrbState.Speaking -> 0.75f + smoothedAudio * 0.25f
        },
        animationSpec = floatSpec,
        label = "orbGlowStrength",
    )

    val currentSpeed by rememberUpdatedState(targetAngularSpeed)
    var continuousPhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    continuousPhase += dt * currentSpeed
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "aiOrbInfinite")
    val breathProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orbBreath",
    )
    val rippleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbRipple",
    )

    val orbModifier = modifier
        .size(size)
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
        .semantics {
            if (contentDescription != null) {
                this.contentDescription = contentDescription
            }
        }
        .then(
            if (onClick != null) {
                Modifier
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClick,
                    )
            } else {
                Modifier
            },
        )

    val orbPath = remember { Path() }

    Box(
        modifier = orbModifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasCenter = center
            val maxRadius = this.size.minDimension / 2f
            val baseCoreRadius = maxRadius * 0.54f
            val breathScale = 1f + (breathProgress - 0.5f) * 0.06f + smoothedAudio * 0.11f
            val coreRadius = baseCoreRadius * breathScale

            // 1. Outer ambient glow halo
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to primaryColor.copy(alpha = glowStrength * 0.55f),
                        0.45f to secondaryColor.copy(alpha = glowStrength * 0.28f),
                        0.75f to tertiaryColor.copy(alpha = glowStrength * 0.10f),
                        1.0f to Color.Transparent,
                    ),
                    center = canvasCenter,
                    radius = maxRadius,
                ),
                radius = maxRadius,
                center = canvasCenter,
            )

            // 2. Staggered expanding aura ripples
            for (waveIndex in 0 until 2) {
                val p = (rippleProgress + waveIndex * 0.5f) % 1f
                val waveRadius = coreRadius + (maxRadius * 0.96f - coreRadius) * p
                val waveAlpha = (1f - p) * rippleIntensity * 0.45f
                if (waveAlpha > 0.01f) {
                    drawCircle(
                        color = if (waveIndex == 0) primaryColor.copy(alpha = waveAlpha) else secondaryColor.copy(alpha = waveAlpha),
                        radius = waveRadius,
                        center = canvasCenter,
                        style = Stroke(width = (1.5f + (1f - p) * 1.5f).dp.toPx()),
                    )
                }
            }

            // 3. Outer rotating telemetry arc ring
            val outerArcRadius = maxRadius * 0.80f
            val outerRotationDeg = (continuousPhase * 42f) % 360f
            rotate(degrees = outerRotationDeg, pivot = canvasCenter) {
                val arcTopLeft = Offset(
                    x = canvasCenter.x - outerArcRadius,
                    y = canvasCenter.y - outerArcRadius,
                )
                val arcSize = Size(outerArcRadius * 2f, outerArcRadius * 2f)
                val sweepBrush = Brush.sweepGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.85f),
                        secondaryColor.copy(alpha = 0.55f),
                        tertiaryColor.copy(alpha = 0.75f),
                        primaryColor.copy(alpha = 0.85f),
                    ),
                    center = canvasCenter,
                )
                for (segment in 0 until 3) {
                    drawArc(
                        brush = sweepBrush,
                        startAngle = segment * 120f + 12f,
                        sweepAngle = 72f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            // 4. Counter-rotating inner orbital ring + energy nodes
            val innerArcRadius = maxRadius * 0.68f
            val innerRotationDeg = (-continuousPhase * 58f) % 360f
            rotate(degrees = innerRotationDeg, pivot = canvasCenter) {
                val innerTopLeft = Offset(
                    x = canvasCenter.x - innerArcRadius,
                    y = canvasCenter.y - innerArcRadius,
                )
                val innerSize = Size(innerArcRadius * 2f, innerArcRadius * 2f)
                for (segment in 0 until 2) {
                    val startDeg = segment * 180f + 20f
                    drawArc(
                        color = tertiaryColor.copy(alpha = 0.65f),
                        startAngle = startDeg,
                        sweepAngle = 115f,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                    val nodeAngleRad = (startDeg - 8f) * (PI / 180.0)
                    val nodeOffset = Offset(
                        x = canvasCenter.x + (innerArcRadius * cos(nodeAngleRad)).toFloat(),
                        y = canvasCenter.y + (innerArcRadius * sin(nodeAngleRad)).toFloat(),
                    )
                    drawCircle(
                        color = primaryColor,
                        radius = 3.dp.toPx(),
                        center = nodeOffset,
                    )
                }
            }

            // 5. Organic harmonic core silhouette
            val segments = 72
            orbPath.reset()
            for (i in 0..segments) {
                val angle = (i.toFloat() / segments) * (2f * PI.toFloat())
                val harmonic1 = sin(angle * 3f + continuousPhase * 2.4f)
                val harmonic2 = cos(angle * 5f - continuousPhase * 1.7f)
                val r = coreRadius * (1f + waveIntensity * (harmonic1 * 0.6f + harmonic2 * 0.4f))
                val x = canvasCenter.x + r * cos(angle)
                val y = canvasCenter.y + r * sin(angle)
                if (i == 0) orbPath.moveTo(x, y) else orbPath.lineTo(x, y)
            }
            orbPath.close()

            // Base volumetric sphere gradient
            val highlightCenter = Offset(
                x = canvasCenter.x - coreRadius * 0.20f,
                y = canvasCenter.y - coreRadius * 0.22f,
            )
            drawPath(
                path = orbPath,
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.92f),
                        0.28f to primaryColor.copy(alpha = 0.95f),
                        0.68f to secondaryColor.copy(alpha = 0.88f),
                        1.0f to tertiaryColor.copy(alpha = 0.82f),
                    ),
                    center = highlightCenter,
                    radius = coreRadius * 1.25f,
                ),
            )

            // Rotating plasma swirl overlay clipped inside core radius
            rotate(degrees = (continuousPhase * 34f) % 360f, pivot = canvasCenter) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.45f),
                            Color.Transparent,
                            tertiaryColor.copy(alpha = 0.50f),
                            Color.Transparent,
                            primaryColor.copy(alpha = 0.45f),
                        ),
                        center = canvasCenter,
                    ),
                    radius = coreRadius * 0.92f,
                    center = canvasCenter,
                )
            }

            // Inner energetic nucleus
            val nucleusRadius = coreRadius * (0.34f + breathProgress * 0.08f + smoothedAudio * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.95f),
                        primaryColor.copy(alpha = 0.70f),
                        Color.Transparent,
                    ),
                    center = canvasCenter,
                    radius = nucleusRadius,
                ),
                radius = nucleusRadius,
                center = canvasCenter,
            )

            // Specular glass rim highlight
            drawPath(
                path = orbPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.65f),
                        primaryColor.copy(alpha = 0.35f),
                        tertiaryColor.copy(alpha = 0.50f),
                    ),
                    start = Offset(canvasCenter.x - coreRadius, canvasCenter.y - coreRadius),
                    end = Offset(canvasCenter.x + coreRadius, canvasCenter.y + coreRadius),
                ),
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }
    }
}
