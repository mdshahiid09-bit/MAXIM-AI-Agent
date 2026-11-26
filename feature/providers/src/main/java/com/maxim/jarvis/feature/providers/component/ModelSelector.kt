package com.maxim.jarvis.feature.providers.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.ModelConfig

/**
 * Interactive list of [ModelConfig] items for a provider, showing capability badges
 * (Streaming, Tools, Vision) and selection state.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelSelector(
    models: List<ModelConfig>,
    selectedModelId: String?,
    onSelectModel: (ModelConfig) -> Unit,
    onDeleteModel: ((ModelConfig) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        models.forEach { model ->
            val isSelected = model.id == selectedModelId || model.isDefault
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (isSelected) {
                    extendedColors.cyan.copy(alpha = 0.65f)
                } else {
                    extendedColors.glassBorder
                },
                enableOuterGlow = isSelected,
                contentPadding = PaddingValues(14.dp),
                onClick = { onSelectModel(model) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = model.displayName,
                            style = MaximTheme.typography.titleSmall,
                            color = if (isSelected) extendedColors.cyan else extendedColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${model.modelId} • ${model.taskType.displayName}",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = MaximIcons.Check,
                            contentDescription = "Selected",
                            tint = extendedColors.cyan,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    if (onDeleteModel != null) {
                        IconButton(onClick = { onDeleteModel(model) }) {
                            Icon(
                                imageVector = MaximIcons.Delete,
                                contentDescription = "Delete ${model.displayName}",
                                tint = extendedColors.textTertiary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CapabilityChip(label = "Ctx ${model.contextLength / 1024}k", active = true)
                    CapabilityChip(label = "Stream", active = model.supportsStreaming)
                    CapabilityChip(label = "Tools", active = model.supportsToolCalls)
                    CapabilityChip(label = "Vision", active = model.supportsVision)
                }
            }
        }
    }
}

@Composable
private fun CapabilityChip(
    label: String,
    active: Boolean,
) {
    val extendedColors = MaximTheme.extendedColors
    val tint = if (active) extendedColors.cyan else extendedColors.textDisabled
    Box(
        modifier = Modifier
            .clip(MaximShapeTokens.Pill)
            .background(tint.copy(alpha = if (active) 0.14f else 0.06f))
            .border(1.dp, tint.copy(alpha = if (active) 0.35f else 0.15f), MaximShapeTokens.Pill)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaximTheme.typography.labelSmall,
            color = tint,
        )
    }
}
