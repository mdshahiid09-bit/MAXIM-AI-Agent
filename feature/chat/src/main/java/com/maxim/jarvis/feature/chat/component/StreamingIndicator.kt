package com.maxim.jarvis.feature.chat.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.DotsLoading
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Live streaming indicator displayed while an assistant response is generating.
 */
@Composable
fun StreamingIndicator(
    reasoningText: String? = null,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            DotsLoading(
                dotSize = 7.dp,
                spacing = 5.dp,
                travelDistance = 4.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (reasoningText.isNullOrBlank()) "Thinking..." else "Reasoning...",
                style = MaximTheme.typography.labelSmall,
                color = extendedColors.cyan,
            )
        }

        if (!reasoningText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = reasoningText,
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textTertiary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
