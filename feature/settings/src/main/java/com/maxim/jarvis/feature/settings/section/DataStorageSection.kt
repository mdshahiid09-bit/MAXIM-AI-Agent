package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.formatByteSize

@Composable
fun DataStorageSection(
    uiState: SettingsUiState,
    onRefreshStats: () -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: (String) -> Unit,
    onClearExportedBackup: () -> Unit,
    onDeleteAllData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val clipboardManager = LocalClipboardManager.current
    val stats = uiState.storageStats

    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Disk Usage Breakdown",
            subtitle = "Real-time storage footprint across cache, files, and Room database",
        )

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = extendedColors.cyan.copy(alpha = 0.4f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = "Total Local Footprint: ${formatByteSize(stats.totalBytes)}",
                style = MaximTheme.typography.titleMedium,
                color = extendedColors.cyan,
            )
            Spacer(modifier = Modifier.height(8.dp))
            StorageLine("App Cache", formatByteSize(stats.cacheBytes))
            StorageLine("App Files & Downloads", formatByteSize(stats.filesBytes))
            StorageLine("SQLite Database (WAL/SHM)", formatByteSize(stats.databaseBytes))
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MaximSecondaryButton(
                    text = "Refresh",
                    leadingIcon = MaximIcons.Refresh,
                    onClick = onRefreshStats,
                    modifier = Modifier.weight(1f),
                )
                MaximPrimaryButton(
                    text = "Clear Cache",
                    leadingIcon = MaximIcons.Delete,
                    onClick = onClearCache,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        SettingsSectionHeader(
            title = "Backup & Restore",
            subtitle = "Export or import profile, settings, and routines as JSON (API keys are never exported)",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MaximPrimaryButton(
                text = "Export JSON",
                leadingIcon = MaximIcons.Share,
                onClick = onExportBackup,
                modifier = Modifier.weight(1f),
            )
            MaximSecondaryButton(
                text = "Import JSON",
                leadingIcon = MaximIcons.Download,
                onClick = { showImportDialog = true },
                modifier = Modifier.weight(1f),
            )
        }

        uiState.exportedBackupJson?.let { json ->
            GlassmorphicCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = extendedColors.success.copy(alpha = 0.45f),
                contentPadding = PaddingValues(14.dp),
            ) {
                Text(
                    text = "Exported Backup JSON (API Keys Excluded)",
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.success,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = json.take(600) + if (json.length > 600) "\n..." else "",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MaximPrimaryButton(
                        text = "Copy JSON",
                        leadingIcon = MaximIcons.Copy,
                        onClick = {
                            clipboardManager.setText(AnnotatedString(json))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    MaximSecondaryButton(
                        text = "Dismiss",
                        onClick = onClearExportedBackup,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        SettingsSectionHeader(
            title = "Danger Zone",
            subtitle = "Reset preferences, routines, update history, and app lock",
        )

        MaximSecondaryButton(
            text = "Delete All Local Data",
            leadingIcon = MaximIcons.Delete,
            borderColor = MaximTheme.colorScheme.error,
            onClick = { showDeleteConfirm = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Backup JSON") },
            text = {
                MaximTextField(
                    value = importJsonInput,
                    onValueChange = { importJsonInput = it },
                    label = "Paste maxim_backup_v1 JSON",
                    singleLine = false,
                    minLines = 5,
                    maxLines = 10,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = importJsonInput.isNotBlank(),
                    onClick = {
                        onImportBackup(importJsonInput)
                        importJsonInput = ""
                        showImportDialog = false
                    },
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete All Local Data?") },
            text = {
                Text(
                    "This resets your settings, automation routines, update history, app lock, and cache. This action cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAllData()
                        showDeleteConfirm = false
                    },
                ) {
                    Text("Delete Everything", color = MaximTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun StorageLine(label: String, value: String) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaximTheme.typography.bodyMedium,
            color = extendedColors.textSecondary,
        )
        Text(
            text = value,
            style = MaximTheme.typography.labelLarge,
            color = extendedColors.textPrimary,
        )
    }
}
