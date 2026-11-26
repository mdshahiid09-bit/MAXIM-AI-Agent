package com.maxim.jarvis.feature.providers.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.feature.providers.ProviderRoutingPolicy
import com.maxim.jarvis.feature.providers.RoutingCompatibility

/**
 * Displays a single [TaskType] routing slot, its assigned [ModelConfig],
 * capability compatibility indicator, and a button to assign/change the model.
 */
@Composable
fun TaskRoutingCard(
    taskType: TaskType,
    assignedModel: ModelConfig?,
    assignedProvider: AiProvider?,
    onAssignClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val compatibility = assignedModel?.let {
        ProviderRoutingPolicy.validateAssignment(taskType, it, assignedProvider)
    }

    val accentColor = when (compatibility) {
        is RoutingCompatibility.Incompatible -> MaximTheme.colorScheme.error
        is RoutingCompatibility.Warning -> extendedColors.warning
        RoutingCompatibility.Compatible -> extendedColors.success
        null -> extendedColors.textTertiary
    }

    GlassmorphicCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = accentColor.copy(alpha = 0.45f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = taskType.displayName,
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (assignedModel != null) {
                        "${assignedModel.displayName} (${assignedProvider?.name ?: "Provider"})"
                    } else {
                        "No model assigned (uses General default)"
                    },
                    style = MaximTheme.typography.bodySmall,
                    color = if (assignedModel != null) extendedColors.cyan else extendedColors.textSecondary,
                )
            }

            MaximSecondaryButton(
                text = if (assignedModel == null) "Assign" else "Change",
                leadingIcon = MaximIcons.Edit,
                onClick = onAssignClick,
            )
        }

        when (compatibility) {
            is RoutingCompatibility.Incompatible -> {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = compatibility.reason,
                    style = MaximTheme.typography.bodySmall,
                    color = MaximTheme.colorScheme.error,
                )
            }
            is RoutingCompatibility.Warning -> {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = compatibility.reason,
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.warning,
                )
            }
            else -> Unit
        }
    }
}
