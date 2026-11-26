package com.maxim.jarvis.feature.updatecenter

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.common.formatFileSize
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.updates.UpdateFlowState
import com.maxim.jarvis.domain.model.UpdateInfo
import com.mikepenz.markdown.m3.Markdown
import java.io.File

/**
 * Non-dismissible full-screen blocking UI presented when a release is marked mandatory/critical.
 * Blocks system back navigation and guides the user through downloading, verifying, granting
 * install permission if needed, and installing the required update with retry recovery.
 */
@Composable
fun ForcedUpdateScreen(
    requiredUpdate: UpdateInfo,
    modifier: Modifier = Modifier,
    viewModel: UpdateViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    BackHandler(enabled = true) {
        // Mandatory update cannot be dismissed.
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshInstallPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ForcedUpdateScreenContent(
        requiredUpdate = requiredUpdate,
        currentVersion = uiState.currentVersion,
        flowState = uiState.flowState,
        canRequestPackageInstalls = uiState.canRequestPackageInstalls,
        onDownloadUpdate = { viewModel.downloadUpdate(requiredUpdate) },
        onInstallUpdate = viewModel::installUpdate,
        onOpenInstallPermission = viewModel::openInstallPermissionSettings,
        onRetry = { viewModel.downloadUpdate(requiredUpdate) },
        modifier = modifier,
    )
}

@Composable
fun ForcedUpdateScreenContent(
    requiredUpdate: UpdateInfo,
    currentVersion: String,
    flowState: UpdateFlowState,
    canRequestPackageInstalls: Boolean,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: (UpdateInfo, File) -> Unit,
    onOpenInstallPermission: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val backdrop = if (extendedColors.isDark) MaximGradients.DarkBackdrop else MaximGradients.LightBackdrop

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(extendedColors.warning.copy(alpha = 0.16f))
                .border(1.5.dp, extendedColors.warning.copy(alpha = 0.65f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MaximIcons.Update,
                contentDescription = null,
                tint = extendedColors.warning,
                modifier = Modifier.size(36.dp),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "CRITICAL UPDATE REQUIRED",
                style = MaximTheme.typography.hudLabel,
                color = extendedColors.warning,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Update to MAXIM v${requiredUpdate.version}",
                style = MaximTheme.typography.headlineMedium,
                color = extendedColors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "This release includes mandatory security, protocol, or compatibility fixes required to continue using MAXIM safely (installed: v$currentVersion).",
                style = MaximTheme.typography.bodyMedium,
                color = extendedColors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = extendedColors.warning.copy(alpha = 0.5f),
            glowColor = extendedColors.warningGlow,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Version ${requiredUpdate.version}",
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.textPrimary,
                )
                if (requiredUpdate.fileSizeBytes > 0L) {
                    Text(
                        text = requiredUpdate.fileSizeBytes.formatFileSize(),
                        style = MaximTheme.typography.labelMedium,
                        color = extendedColors.cyan,
                    )
                }
            }

            if (requiredUpdate.releaseNotes.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Markdown(
                    content = requiredUpdate.releaseNotes,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
        ) {
            when (flowState) {
                is UpdateFlowState.Downloading -> {
                    val progress by animateFloatAsState(
                        targetValue = (flowState.progressPercent / 100f).coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        label = "forcedUpdateProgress",
                    )
                    Text(
                        text = "Downloading Required Update...",
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(MaximShapeTokens.Pill)
                            .background(extendedColors.surfaceLevel2),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(MaximShapeTokens.Pill)
                                .background(Brush.horizontalGradient(MaximColors.CyanElectricGradientColors)),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${flowState.progressPercent}%",
                        style = MaximTheme.typography.hudLabel,
                        color = extendedColors.cyan,
                    )
                }

                is UpdateFlowState.ReadyToInstall -> {
                    Text(
                        text = "APK Verified. Ready to Install.",
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.success,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MaximPrimaryButton(
                        text = "Install Update Now",
                        onClick = { onInstallUpdate(flowState.updateInfo, flowState.apkFile) },
                        leadingIcon = MaximIcons.Download,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is UpdateFlowState.PermissionRequired -> {
                    Text(
                        text = "Allow 'Install unknown apps' in Android settings to finish installing v${flowState.updateInfo.version}.",
                        style = MaximTheme.typography.bodyMedium,
                        color = extendedColors.warning,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    if (!canRequestPackageInstalls) {
                        MaximPrimaryButton(
                            text = "Grant Install Permission",
                            onClick = onOpenInstallPermission,
                            leadingIcon = MaximIcons.Settings,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    MaximSecondaryButton(
                        text = "Install Update",
                        onClick = { onInstallUpdate(flowState.updateInfo, flowState.apkFile) },
                        leadingIcon = MaximIcons.Check,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is UpdateFlowState.Error -> {
                    Text(
                        text = "Update failed: ${flowState.message}",
                        style = MaximTheme.typography.bodyMedium,
                        color = MaximTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    MaximPrimaryButton(
                        text = "Retry Download",
                        onClick = onRetry,
                        leadingIcon = MaximIcons.Refresh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                UpdateFlowState.Checking -> {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        OrbPulseLoading(label = "Preparing update...")
                    }
                }

                else -> {
                    MaximPrimaryButton(
                        text = "Download & Install v${requiredUpdate.version}",
                        onClick = onDownloadUpdate,
                        leadingIcon = MaximIcons.Download,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
