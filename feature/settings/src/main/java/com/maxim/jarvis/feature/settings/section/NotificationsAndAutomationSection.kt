package com.maxim.jarvis.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.permissions.MaximPermission
import com.maxim.jarvis.core.permissions.PermissionManager
import com.maxim.jarvis.domain.model.AutomationAction
import com.maxim.jarvis.domain.model.AutomationRoutine
import com.maxim.jarvis.domain.model.TriggerType
import com.maxim.jarvis.feature.settings.SettingsUiState
import com.maxim.jarvis.feature.settings.component.SettingsOption
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsSelector
import com.maxim.jarvis.feature.settings.component.SettingsTextField
import com.maxim.jarvis.feature.settings.component.SettingsToggle
import java.util.UUID

@Composable
fun NotificationsAndAutomationSection(
    uiState: SettingsUiState,
    permissionManager: PermissionManager,
    onSetAllowedPackages: (Set<String>) -> Unit,
    onSetQuietHours: (Int?, Int?) -> Unit,
    onSetSensitiveRedaction: (Boolean) -> Unit,
    onSetIgnoreOngoing: (Boolean) -> Unit,
    onSaveRoutine: (AutomationRoutine) -> Unit,
    onToggleRoutine: (String, Boolean) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val listenerGranted = remember(uiState) {
        permissionManager.isGranted(MaximPermission.NotificationListener)
    }
    val filterConfig = uiState.notificationFilterConfig
    var packagesText by remember(filterConfig.allowedPackages) {
        mutableStateOf(filterConfig.allowedPackages.joinToString(", "))
    }
    var quietHoursEnabled by remember(filterConfig.quietStartHour, filterConfig.quietEndHour) {
        mutableStateOf(filterConfig.quietStartHour != null && filterConfig.quietEndHour != null)
    }
    var quietStart by remember(filterConfig.quietStartHour) {
        mutableStateOf(filterConfig.quietStartHour ?: 22)
    }
    var quietEnd by remember(filterConfig.quietEndHour) {
        mutableStateOf(filterConfig.quietEndHour ?: 7)
    }

    var editingRoutine by remember { mutableStateOf<AutomationRoutine?>(null) }
    var showRoutineDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSectionHeader(
            title = "Notification Listener & Filtering",
            subtitle = "Let MAXIM triage incoming alerts while keeping OTPs and quiet hours private",
        )

        GlassmorphicCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (listenerGranted) {
                extendedColors.success.copy(alpha = 0.5f)
            } else {
                extendedColors.warning.copy(alpha = 0.5f)
            },
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = if (listenerGranted) {
                    "Notification Listener Connected"
                } else {
                    "Notification Listener Disabled"
                },
                style = MaximTheme.typography.titleSmall,
                color = if (listenerGranted) extendedColors.success else extendedColors.warning,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (listenerGranted) {
                    "MAXIM can read and summarize incoming notifications according to your filter rules."
                } else {
                    "Enable Notification Access in Android Settings to allow smart triage and routines."
                },
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            MaximSecondaryButton(
                text = if (listenerGranted) "Manage Notification Access" else "Enable Notification Access",
                leadingIcon = MaximIcons.Notifications,
                onClick = { permissionManager.openSettings(MaximPermission.NotificationListener) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SettingsTextField(
            value = packagesText,
            onValueChange = { packagesText = it },
            label = "Allowed App Packages (blank = all)",
            placeholder = "com.whatsapp, com.slack, com.google.android.gm",
            singleLine = false,
            minLines = 2,
            leadingIcon = MaximIcons.Folder,
        )

        MaximSecondaryButton(
            text = "Apply App Filter",
            leadingIcon = MaximIcons.Check,
            onClick = {
                val parsed = packagesText.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()
                onSetAllowedPackages(parsed)
            },
            modifier = Modifier.fillMaxWidth(),
        )

        SettingsToggle(
            title = "Quiet Hours",
            subtitle = if (quietHoursEnabled) {
                "Suppressing capture from %02d:00 to %02d:00".format(quietStart, quietEnd)
            } else {
                "Capture notifications at all hours"
            },
            checked = quietHoursEnabled,
            onCheckedChange = { enabled ->
                quietHoursEnabled = enabled
                if (enabled) onSetQuietHours(quietStart, quietEnd) else onSetQuietHours(null, null)
            },
            icon = MaximIcons.DarkMode,
        )

        if (quietHoursEnabled) {
            SettingsSelector(
                title = "Quiet Start Hour",
                options = listOf(20, 21, 22, 23, 0).map { SettingsOption(it, "%02d:00".format(it)) },
                selectedValue = quietStart,
                onSelect = {
                    quietStart = it
                    onSetQuietHours(quietStart, quietEnd)
                },
            )
            SettingsSelector(
                title = "Quiet End Hour",
                options = listOf(6, 7, 8, 9, 10).map { SettingsOption(it, "%02d:00".format(it)) },
                selectedValue = quietEnd,
                onSelect = {
                    quietEnd = it
                    onSetQuietHours(quietStart, quietEnd)
                },
            )
        }

        SettingsToggle(
            title = "Redact Sensitive OTP & Codes",
            subtitle = "Mask verification codes, PINs, and passwords before caching",
            checked = filterConfig.redactSensitiveContent,
            onCheckedChange = onSetSensitiveRedaction,
            icon = MaximIcons.Security,
        )

        SettingsToggle(
            title = "Ignore Ongoing Notifications",
            subtitle = "Skip persistent media players and foreground service banners",
            checked = filterConfig.ignoreOngoing,
            onCheckedChange = onSetIgnoreOngoing,
            icon = MaximIcons.Notifications,
        )

        Spacer(modifier = Modifier.height(6.dp))

        SettingsSectionHeader(
            title = "Automation & Routines",
            subtitle = "Build multi-step triggers and scheduled assistant workflows",
        )

        MaximPrimaryButton(
            text = "Create New Routine",
            leadingIcon = MaximIcons.Add,
            onClick = {
                editingRoutine = null
                showRoutineDialog = true
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (uiState.routines.isEmpty()) {
            EmptyState(
                title = "No Routines Yet",
                description = "Create a scheduled morning briefing, voice macro, or event-driven routine.",
                icon = MaximIcons.Play,
            )
        } else {
            uiState.routines.forEach { routine ->
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (routine.isEnabled) {
                        extendedColors.cyan.copy(alpha = 0.45f)
                    } else {
                        extendedColors.glassBorder
                    },
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = routine.name,
                                style = MaximTheme.typography.titleSmall,
                                color = extendedColors.textPrimary,
                            )
                            Text(
                                text = "${routine.triggerType.displayName} • ${routine.actions.size} action(s)",
                                style = MaximTheme.typography.labelSmall,
                                color = extendedColors.cyan,
                            )
                            if (routine.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = routine.description,
                                    style = MaximTheme.typography.bodySmall,
                                    color = extendedColors.textSecondary,
                                )
                            }
                        }

                        Switch(
                            checked = routine.isEnabled,
                            onCheckedChange = { onToggleRoutine(routine.id, it) },
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(
                            onClick = {
                                editingRoutine = routine
                                showRoutineDialog = true
                            },
                        ) {
                            Icon(
                                imageVector = MaximIcons.Edit,
                                contentDescription = "Edit ${routine.name}",
                                tint = extendedColors.cyan,
                            )
                        }
                        IconButton(onClick = { onDeleteRoutine(routine.id) }) {
                            Icon(
                                imageVector = MaximIcons.Delete,
                                contentDescription = "Delete ${routine.name}",
                                tint = MaximTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRoutineDialog) {
        RoutineEditorDialog(
            initial = editingRoutine,
            onDismiss = { showRoutineDialog = false },
            onSave = { routine ->
                onSaveRoutine(routine)
                showRoutineDialog = false
            },
        )
    }
}

@Composable
private fun RoutineEditorDialog(
    initial: AutomationRoutine?,
    onDismiss: () -> Unit,
    onSave: (AutomationRoutine) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var triggerType by remember(initial) { mutableStateOf(initial?.triggerType ?: TriggerType.Command) }
    var triggerValue by remember(initial) {
        mutableStateOf(
            initial?.triggerConfig?.values?.firstOrNull().orEmpty(),
        )
    }
    var actionPrompt by remember(initial) {
        mutableStateOf(
            initial?.actions?.firstOrNull()?.parameters?.get("prompt").orEmpty(),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial == null) "New Automation Routine" else "Edit Routine",
                style = MaximTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MaximTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Routine Name",
                    placeholder = "Morning Briefing",
                )
                MaximTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Description",
                    placeholder = "Summarize weather and unread alerts",
                )
                SettingsSelector(
                    title = "Trigger Type",
                    options = TriggerType.entries.map { SettingsOption(it, it.displayName) },
                    selectedValue = triggerType,
                    onSelect = { triggerType = it },
                )
                MaximTextField(
                    value = triggerValue,
                    onValueChange = { triggerValue = it },
                    label = when (triggerType) {
                        TriggerType.Time -> "Schedule (HH:mm)"
                        TriggerType.Command -> "Phrase / Command"
                        TriggerType.Event -> "System Event"
                    },
                    placeholder = when (triggerType) {
                        TriggerType.Time -> "08:00"
                        TriggerType.Command -> "start my day"
                        TriggerType.Event -> "charging_connected"
                    },
                )
                MaximTextField(
                    value = actionPrompt,
                    onValueChange = { actionPrompt = it },
                    label = "Assistant Action Prompt",
                    placeholder = "Summarize my schedule and top reminders",
                    singleLine = false,
                    minLines = 2,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val key = when (triggerType) {
                        TriggerType.Time -> "time"
                        TriggerType.Command -> "phrase"
                        TriggerType.Event -> "event"
                    }
                    val routine = (initial ?: AutomationRoutine(name = name.trim(), triggerType = triggerType)).copy(
                        name = name.trim(),
                        description = description.trim(),
                        triggerType = triggerType,
                        triggerConfig = if (triggerValue.isBlank()) emptyMap() else mapOf(key to triggerValue.trim()),
                        actions = listOf(
                            AutomationAction(
                                id = initial?.actions?.firstOrNull()?.id ?: UUID.randomUUID().toString(),
                                type = "assistant_prompt",
                                parameters = mapOf("prompt" to actionPrompt.trim().ifBlank { name.trim() }),
                            ),
                        ),
                    )
                    onSave(routine)
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
