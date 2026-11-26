package com.maxim.jarvis.feature.providers.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.repository.ProviderConnectionResult

/**
 * Displays the live outcome of `AiProviderRepository.testConnection()`.
 */
@Composable
fun ConnectionTestResultBanner(
    result: ProviderConnectionResult,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val tint = if (result.isConnected) extendedColors.success else MaximTheme.colorScheme.error

    GlassmorphicCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = tint.copy(alpha = 0.55f),
        glowColor = tint.copy(alpha = 0.35f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (result.isConnected) MaximIcons.Check else MaximIcons.Error,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (result.isConnected) {
                        "Connection Verified (${result.latencyMs} ms)"
                    } else {
                        "Connection Failed"
                    },
                    style = MaximTheme.typography.titleSmall,
                    color = tint,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (result.isConnected) {
                        "${result.availableModelsCount} models reachable • ${DateTimeUtil.formatRelativeTime(result.testedAt)}"
                    } else {
                        result.errorMessage ?: "Unable to reach provider endpoint"
                    },
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }
        }
    }
}
