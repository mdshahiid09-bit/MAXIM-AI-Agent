package com.maxim.jarvis.feature.onboarding.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

/**
 * Shared scrollable page container for onboarding steps with consistent HUD step badge,
 * title, subtitle, and vertical rhythm.
 */
@Composable
fun OnboardingPage(
    stepLabel: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val scrollModifier = if (scrollable) {
        Modifier.verticalScroll(rememberScrollState())
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(scrollModifier)
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Text(
            text = stepLabel.uppercase(),
            style = MaximTheme.typography.hudLabel,
            color = extendedColors.cyan,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaximTheme.typography.headlineMedium,
            color = extendedColors.textPrimary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaximTheme.typography.bodyMedium,
            color = extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(20.dp))
        content()
        Spacer(modifier = Modifier.height(16.dp))
    }
}
