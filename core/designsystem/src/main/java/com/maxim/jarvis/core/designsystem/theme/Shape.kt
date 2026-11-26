package com.maxim.jarvis.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Material 3 shape scale for the MAXIM design system.
 */
val MaximShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * Component-specific shape tokens for MAXIM surfaces, glass cards, and chat chrome.
 */
object MaximShapeTokens {
    val Card: Shape = RoundedCornerShape(20.dp)
    val GlassCard: Shape = RoundedCornerShape(20.dp)
    val Button: Shape = RoundedCornerShape(14.dp)
    val Pill: Shape = RoundedCornerShape(50)
    val TextField: Shape = RoundedCornerShape(14.dp)
    val Chip: Shape = RoundedCornerShape(12.dp)
    val Badge: Shape = RoundedCornerShape(8.dp)
    val Dialog: Shape = RoundedCornerShape(24.dp)
    val BottomSheet: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val BottomBarFloating: Shape = RoundedCornerShape(26.dp)
    val BottomBarDocked: Shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val CodeBlock: Shape = RoundedCornerShape(12.dp)
    val ChatBubbleUser: Shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 6.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp,
    )
    val ChatBubbleAssistant: Shape = RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 20.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp,
    )
}
