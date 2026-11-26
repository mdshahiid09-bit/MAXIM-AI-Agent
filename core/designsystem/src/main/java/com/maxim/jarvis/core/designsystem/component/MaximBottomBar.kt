package com.maxim.jarvis.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Navigation destination item descriptor for [MaximBottomBar].
 */
@Immutable
data class MaximNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector = selectedIcon,
    val badgeCount: Int = 0,
    val hasBadgeDot: Boolean = false,
)

/**
 * Glassmorphic bottom navigation bar with glowing active indicator pill,
 * spring scale transitions, optional badges, and navigation-bar inset support.
 */
@Composable
fun MaximBottomBar(
    items: List<MaximNavItem>,
    selectedRoute: String,
    onItemClick: (MaximNavItem) -> Unit,
    modifier: Modifier = Modifier,
    floating: Boolean = true,
    windowInsets: WindowInsets = WindowInsets.navigationBars,
    tintColor: Color = MaximTheme.extendedColors.glassSurface,
    blurRadius: Dp = 18.dp,
) {
    val extendedColors = MaximTheme.extendedColors
    val barShape = if (floating) {
        MaximShapeTokens.BottomBarFloating
    } else {
        MaximShapeTokens.BottomBarDocked
    }
    val borderBrush = MaximGradients.glassBorder(
        primaryBorder = extendedColors.glassBorder,
        secondaryBorder = extendedColors.violetGlow.copy(alpha = 0.30f),
        highlightColor = extendedColors.glassHighlight,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(windowInsets)
            .then(
                if (floating) {
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(barShape),
        ) {
            GlassBackgroundLayer(
                shape = barShape,
                tintColor = tintColor,
                glowColor = extendedColors.cyanGlowSoft,
                blurRadius = blurRadius,
                modifier = Modifier.matchParentSize(),
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = 1.dp,
                        brush = borderBrush,
                        shape = barShape,
                    ),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { item ->
                    val isSelected = item.route == selectedRoute
                    MaximBottomNavItem(
                        item = item,
                        selected = isSelected,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MaximBottomNavItem(
    item: MaximNavItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val iconColor by animateColorAsState(
        targetValue = if (selected) extendedColors.cyan else extendedColors.textTertiary,
        label = "bottomBarIconColor",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) extendedColors.textPrimary else extendedColors.textTertiary,
        label = "bottomBarLabelColor",
    )
    val pillBackground by animateColorAsState(
        targetValue = if (selected) {
            extendedColors.cyan.copy(alpha = 0.18f)
        } else {
            Color.Transparent
        },
        label = "bottomBarPillColor",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "bottomBarIconScale",
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(MaximShapeTokens.Chip)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(MaximShapeTokens.Pill)
                .background(pillBackground)
                .then(
                    if (selected) {
                        Modifier.border(
                            width = 0.8.dp,
                            color = extendedColors.cyan.copy(alpha = 0.45f),
                            shape = MaximShapeTokens.Pill,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 16.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                    tint = iconColor,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )

                if (item.badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .offset(x = 8.dp, y = (-4).dp)
                            .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                            .clip(CircleShape)
                            .background(extendedColors.cyan)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString(),
                            color = MaximColors.TextOnCyan,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 10.sp,
                        )
                    }
                } else if (item.hasBadgeDot) {
                    Box(
                        modifier = Modifier
                            .offset(x = 3.dp, y = (-2).dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(extendedColors.cyan),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(3.dp))

        Text(
            text = item.label,
            style = MaximTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
