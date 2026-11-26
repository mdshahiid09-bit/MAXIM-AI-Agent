package com.maxim.jarvis.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Real-time animated voice waveform visualizer that responds smoothly to normalized
 * audio amplitude values (`0f..1f`) with cyan-to-electric-blue glowing bars.
 */
@Composable
fun VoiceWaveform(
    amplitudes: List<Float>,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    barCount: Int = 28,
    barWidth: Dp = 4.dp,
    barSpacing: Dp = 4.dp,
    minBarFraction: Float = 0.10f,
    primaryColor: Color = MaximColors.Cyan,
    secondaryColor: Color = MaximColors.ElectricBlue,
    glowColor: Color = MaximColors.CyanGlow,
    mirrored: Boolean = true,
) {
    val safeBarCount = barCount.coerceAtLeast(1)
    val safeMinFraction = minBarFraction.coerceIn(0.04f, 0.5f)

    val infiniteTransition = rememberInfiniteTransition(label = "voiceWaveformTransition")
    val shimmerPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waveformShimmer",
    )

    val baseBars = remember(amplitudes, isActive, safeBarCount, safeMinFraction) {
        buildTargetBars(
            amplitudes = amplitudes,
            isActive = isActive,
            barCount = safeBarCount,
            minBarFraction = safeMinFraction,
        )
    }
    val currentBaseBars by rememberUpdatedState(baseBars)
    val currentShimmer by rememberUpdatedState(shimmerPhase)
    val currentIsActive by rememberUpdatedState(isActive)
    val displayedBars = remember(safeBarCount) {
        mutableStateListOf<Float>().apply {
            repeat(safeBarCount) { add(safeMinFraction) }
        }
    }

    LaunchedEffect(safeBarCount) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = frameNanos
                val smoothing = (dt * 16f).coerceIn(0.08f, 0.65f)
                val targets = currentBaseBars
                val phase = currentShimmer
                val active = currentIsActive
                for (i in 0 until safeBarCount) {
                    val base = targets.getOrElse(i) { safeMinFraction }
                    val target = if (active) {
                        val microWave = (sin(phase + i * 0.55f) + 1f) * 0.5f * 0.12f
                        (base + microWave).coerceIn(safeMinFraction, 1f)
                    } else {
                        safeMinFraction
                    }
                    val current = displayedBars[i]
                    displayedBars[i] = current + (target - current) * smoothing
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp),
    ) {
        val barWidthPx = barWidth.toPx()
        val spacingPx = barSpacing.toPx()
        val totalBarsWidth = safeBarCount * barWidthPx + (safeBarCount - 1) * spacingPx
        val effectiveStep = if (totalBarsWidth > size.width && safeBarCount > 1) {
            (size.width - barWidthPx) / (safeBarCount - 1)
        } else {
            barWidthPx + spacingPx
        }
        val actualWidth = if (totalBarsWidth > size.width && safeBarCount > 0) {
            (effectiveStep * 0.62f).coerceAtLeast(2.dp.toPx())
        } else {
            barWidthPx
        }
        val occupiedWidth = actualWidth + (safeBarCount - 1) * effectiveStep
        val startX = ((size.width - occupiedWidth) / 2f).coerceAtLeast(0f)
        val cornerRadius = CornerRadius(actualWidth / 2f, actualWidth / 2f)
        val glowExpand = 2.dp.toPx()

        for (index in 0 until safeBarCount) {
            val fraction = displayedBars[index].coerceIn(safeMinFraction, 1f)
            val barHeight = (size.height * fraction).coerceAtLeast(actualWidth)
            val x = startX + index * effectiveStep
            val top = if (mirrored) {
                (size.height - barHeight) / 2f
            } else {
                size.height - barHeight
            }

            // Soft cyan glow behind active bars
            val glowAlpha = if (isActive) {
                (0.16f + fraction * 0.34f).coerceIn(0f, 0.55f)
            } else {
                0.08f
            }
            drawRoundRect(
                color = glowColor.copy(alpha = glowAlpha),
                topLeft = Offset(x - glowExpand / 2f, (top - glowExpand / 2f).coerceAtLeast(0f)),
                size = Size(actualWidth + glowExpand, (barHeight + glowExpand).coerceAtMost(size.height)),
                cornerRadius = CornerRadius(actualWidth, actualWidth),
            )

            // Main gradient bar
            val barBrush = Brush.verticalGradient(
                colors = if (mirrored) {
                    listOf(
                        primaryColor,
                        secondaryColor,
                        primaryColor,
                    )
                } else {
                    listOf(
                        primaryColor,
                        secondaryColor,
                    )
                },
                startY = top,
                endY = top + barHeight,
            )
            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, top),
                size = Size(actualWidth, barHeight),
                cornerRadius = cornerRadius,
                alpha = if (isActive) 0.95f else 0.45f,
            )

            // Peak energy core highlight
            if (isActive && fraction > 0.55f) {
                val highlightHeight = barHeight * 0.36f
                val highlightTop = top + (barHeight - highlightHeight) / 2f
                drawRoundRect(
                    color = Color.White.copy(alpha = ((fraction - 0.55f) * 1.1f).coerceIn(0f, 0.55f)),
                    topLeft = Offset(x, highlightTop),
                    size = Size(actualWidth, highlightHeight),
                    cornerRadius = cornerRadius,
                )
            }
        }
    }
}

/**
 * Stateful convenience wrapper around [VoiceWaveform] that converts a single live
 * microphone amplitude scalar (`0f..1f`) into a scrolling multi-bar waveform history.
 */
@Composable
fun ReactiveVoiceWaveform(
    currentAmplitude: Float,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    barCount: Int = 28,
    barWidth: Dp = 4.dp,
    barSpacing: Dp = 4.dp,
    primaryColor: Color = MaximColors.Cyan,
    secondaryColor: Color = MaximColors.ElectricBlue,
    glowColor: Color = MaximColors.CyanGlow,
    mirrored: Boolean = true,
) {
    val safeBarCount = barCount.coerceAtLeast(1)
    val history = remember(safeBarCount) {
        mutableStateListOf<Float>().apply {
            repeat(safeBarCount) { add(0f) }
        }
    }

    LaunchedEffect(currentAmplitude, isActive) {
        val clamped = if (isActive) currentAmplitude.coerceIn(0f, 1f) else 0f
        if (history.isNotEmpty()) {
            history.removeAt(0)
            history.add(clamped)
        }
    }

    VoiceWaveform(
        amplitudes = history.toList(),
        modifier = modifier,
        isActive = isActive,
        barCount = safeBarCount,
        barWidth = barWidth,
        barSpacing = barSpacing,
        primaryColor = primaryColor,
        secondaryColor = secondaryColor,
        glowColor = glowColor,
        mirrored = mirrored,
    )
}

private fun buildTargetBars(
    amplitudes: List<Float>,
    isActive: Boolean,
    barCount: Int,
    minBarFraction: Float,
): List<Float> {
    if (!isActive) {
        return List(barCount) { minBarFraction }
    }

    val centerIndex = (barCount - 1) / 2f
    return List(barCount) { index ->
        val baseSample = when {
            amplitudes.isEmpty() -> 0.14f
            amplitudes.size == 1 -> amplitudes[0].coerceIn(0f, 1f)
            else -> {
                val normalizedPos = if (barCount == 1) 0f else index.toFloat() / (barCount - 1)
                val exactPos = normalizedPos * (amplitudes.size - 1)
                val low = exactPos.toInt().coerceIn(0, amplitudes.lastIndex)
                val high = (low + 1).coerceIn(0, amplitudes.lastIndex)
                val t = exactPos - low
                val lowVal = amplitudes[low].coerceIn(0f, 1f)
                val highVal = amplitudes[high].coerceIn(0f, 1f)
                lowVal + (highVal - lowVal) * t
            }
        }

        val distanceFromCenter = if (centerIndex > 0f) abs(index - centerIndex) / centerIndex else 0f
        val envelope = 1f - (distanceFromCenter * 0.38f)

        (minBarFraction + baseSample * envelope * (1f - minBarFraction))
            .coerceIn(minBarFraction, 1f)
    }
}
