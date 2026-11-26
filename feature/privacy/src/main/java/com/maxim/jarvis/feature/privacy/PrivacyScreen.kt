package com.maxim.jarvis.feature.privacy

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.CircularLoading
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun PrivacyRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PrivacyViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val json = pendingExportJson
        pendingExportJson = null
        if (uri != null && json != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Privacy export saved") }
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Unable to write export file") }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is PrivacyEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    PrivacyScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onAiProviderConsentChange = viewModel::setAiProviderConsent,
        onMemoryAutoSaveChange = viewModel::setMemoryAutoSave,
        onSensitiveRedactionChange = viewModel::setSensitiveNotificationRedaction,
        onTelemetryOptInChange = viewModel::setTelemetryOptIn,
        onToggleDeleteCategory = viewModel::toggleDeleteCategory,
        onRequestDeleteSelected = viewModel::requestDeleteSelected,
        onConfirmDeleteSelected = viewModel::confirmDeleteSelected,
        onDismissDeleteSelected = viewModel::dismissDeleteSelectedDialog,
        onRequestWipeAll = viewModel::requestWipeAllData,
        onConfirmWipeAll = viewModel::confirmWipeAllData,
        onDismissWipeAll = viewModel::dismissWipeAllDialog,
        onExportMyData = viewModel::exportMyData,
        onSaveExportToFile = { json ->
            pendingExportJson = json
            createDocumentLauncher.launch("maxim_user_data_export.json")
        },
        onCopyExport = { json ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("MAXIM User Data Export", json))
            scope.launch { snackbarHostState.showSnackbar("Data export copied to clipboard") }
        },
        onDismissExportPreview = viewModel::dismissExportPreview,
        modifier = modifier,
    )
}

@Composable
fun PrivacyScreen(
    uiState: PrivacyUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onAiProviderConsentChange: (Boolean) -> Unit,
    onMemoryAutoSaveChange: (Boolean) -> Unit,
    onSensitiveRedactionChange: (Boolean) -> Unit,
    onTelemetryOptInChange: (Boolean) -> Unit,
    onToggleDeleteCategory: (PrivacyDataCategory) -> Unit,
    onRequestDeleteSelected: () -> Unit,
    onConfirmDeleteSelected: () -> Unit,
    onDismissDeleteSelected: () -> Unit,
    onRequestWipeAll: () -> Unit,
    onConfirmWipeAll: () -> Unit,
    onDismissWipeAll: () -> Unit,
    onExportMyData: () -> Unit,
    onSaveExportToFile: (String) -> Unit,
    onCopyExport: (String) -> Unit,
    onDismissExportPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val backdrop = if (extendedColors.isDark) MaximGradients.DarkBackdrop else MaximGradients.LightBackdrop

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MaximTopBar(
                title = "Privacy & Security",
                subtitle = "TRANSPARENT DATA CONTROLS",
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = true,
                statusColor = extendedColors.cyan,
            )
        },
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backdrop)
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularLoading(label = "Loading privacy controls")
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(backdrop)
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Local vs Cloud Transparency Card
            item(key = "data_transparency") {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = extendedColors.cyan.copy(alpha = 0.6f),
                ) {
                    Text(
                        text = "Where Your Data Lives",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    PrivacyDisclosureBlock(
                        icon = MaximIcons.Lock,
                        accent = extendedColors.success,
                        title = "Stored Locally On-Device",
                        body = "Conversations, messages, long-term memories, custom personas, automation routines, and encrypted API keys stay on your device in Room, DataStore, and Android Keystore-backed storage.",
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    PrivacyDisclosureBlock(
                        icon = MaximIcons.Globe,
                        accent = extendedColors.electricBlueLight,
                        title = "Sent to Configured AI Providers",
                        body = "When you send a prompt, MAXIM transmits only your active prompt, conversation context window, enabled memory snippets, and persona system prompt directly to the AI provider you configured. Nothing is sent to third-party ad networks.",
                    )
                }
            }

            // Consent Toggles Card
            item(key = "consent_toggles") {
                GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Consent & Redaction Controls",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    PrivacySwitchRow(
                        title = "AI Provider Transmission Consent",
                        description = "Allow sending prompts and selected context to your configured AI provider.",
                        checked = uiState.aiProviderConsent,
                        onCheckedChange = onAiProviderConsentChange,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    PrivacySwitchRow(
                        title = "Automatic Memory Saving",
                        description = "Allow MAXIM to extract and store helpful facts from conversations.",
                        checked = uiState.memoryAutoSave,
                        onCheckedChange = onMemoryAutoSaveChange,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    PrivacySwitchRow(
                        title = "Sensitive Notification Redaction",
                        description = "Hide message previews and personal memory content on lock-screen notifications.",
                        checked = uiState.sensitiveNotificationRedaction,
                        onCheckedChange = onSensitiveRedactionChange,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    PrivacySwitchRow(
                        title = "Diagnostics Telemetry Opt-In",
                        description = "Share anonymous crash diagnostics (disabled by default; never includes prompts or keys).",
                        checked = uiState.telemetryOptIn,
                        onCheckedChange = onTelemetryOptInChange,
                    )
                }
            }

            // API Key Storage Security Overview
            item(key = "keystore_security") {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = extendedColors.violet.copy(alpha = 0.6f),
                    glowColor = extendedColors.violetGlow,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = MaximIcons.Security,
                            contentDescription = null,
                            tint = extendedColors.violetLight,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "API Key Storage Security",
                            style = MaximTheme.typography.titleMedium,
                            color = extendedColors.textPrimary,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Stored provider keys: ${uiState.storedProviderKeyCount} • App Lock: ${
                            if (uiState.appLockState?.isEnabled == true) {
                                uiState.appLockState.activeMethod.name
                            } else {
                                "Disabled"
                            }
                        }",
                        style = MaximTheme.typography.hudLabel,
                        color = extendedColors.cyan,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Keys are encrypted using Android Keystore MasterKey (AES256-GCM) with EncryptedSharedPreferences (AES256-SIV keys + AES256-GCM values) and are never written to logs.",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaximShapeTokens.Chip)
                            .background(extendedColors.warningContainer.copy(alpha = 0.45f))
                            .border(
                                1.dp,
                                extendedColors.warning.copy(alpha = 0.45f),
                                MaximShapeTokens.Chip,
                            )
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "Client-Side Limitations Notice: Because API requests originate directly from your device, the app process must decrypt keys in memory when calling providers. On rooted/compromised devices or without App Lock, local extraction risk increases. Use provider spend limits and scoped keys whenever possible.",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textSecondary,
                        )
                    }
                }
            }

            // Export My Data
            item(key = "export_data") {
                GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Portability & Data Export",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Generate a portable JSON archive of your profile, settings, personas, conversation summaries, and memories. API keys are never included.",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MaximPrimaryButton(
                        text = "Export My Data",
                        onClick = onExportMyData,
                        isLoading = uiState.isProcessingAction,
                        leadingIcon = MaximIcons.Download,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Selective Delete & Wipe All
            item(key = "delete_data") {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = MaximTheme.colorScheme.error.copy(alpha = 0.45f),
                ) {
                    Text(
                        text = "Data Deletion & Reset",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Select specific local categories to erase, or perform a complete local wipe.",
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PrivacyDataCategory.entries.forEach { category ->
                            val selected = category in uiState.selectedDeleteCategories
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaximShapeTokens.Chip)
                                    .clickable { onToggleDeleteCategory(category) }
                                    .background(
                                        if (selected) {
                                            MaximTheme.colorScheme.error.copy(alpha = 0.12f)
                                        } else {
                                            extendedColors.surfaceLevel2.copy(alpha = 0.55f)
                                        },
                                    )
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = { onToggleDeleteCategory(category) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaximTheme.colorScheme.error,
                                    ),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = category.title,
                                        style = MaximTheme.typography.titleSmall,
                                        color = extendedColors.textPrimary,
                                    )
                                    Text(
                                        text = category.description,
                                        style = MaximTheme.typography.bodySmall,
                                        color = extendedColors.textSecondary,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MaximSecondaryButton(
                            text = "Delete Selected",
                            onClick = onRequestDeleteSelected,
                            enabled = uiState.selectedDeleteCategories.isNotEmpty() && !uiState.isProcessingAction,
                            borderColor = MaximTheme.colorScheme.error,
                            leadingIcon = MaximIcons.Delete,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        )
                        MaximSecondaryButton(
                            text = "Wipe All Data",
                            onClick = onRequestWipeAll,
                            enabled = !uiState.isProcessingAction,
                            borderColor = MaximTheme.colorScheme.error,
                            leadingIcon = MaximIcons.Warning,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }

    if (uiState.pendingDeleteSelectedConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissDeleteSelected,
            title = { Text("Delete Selected Data") },
            text = {
                Text(
                    "Permanently delete ${uiState.selectedDeleteCategories.joinToString { it.title }}? This action cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmDeleteSelected) {
                    Text("Delete", color = MaximTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteSelected) {
                    Text("Cancel")
                }
            },
        )
    }

    if (uiState.pendingWipeAllConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissWipeAll,
            title = { Text("Wipe All Local Data") },
            text = {
                Text(
                    "This will permanently erase all conversations, memories, personas, automation routines, downloads, encrypted API keys, app lock credentials, and settings. This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmWipeAll) {
                    Text("Wipe Everything", color = MaximTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissWipeAll) {
                    Text("Cancel")
                }
            },
        )
    }

    uiState.exportedDataJson?.let { json ->
        AlertDialog(
            onDismissRequest = onDismissExportPreview,
            title = { Text("User Data Export") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(MaximShapeTokens.CodeBlock)
                        .background(extendedColors.surfaceLevel1)
                        .padding(10.dp),
                ) {
                    Text(
                        text = json,
                        style = MaximTheme.typography.codeInline,
                        color = extendedColors.textSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onSaveExportToFile(json) }) {
                    Text("Save File", color = extendedColors.cyan)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { onCopyExport(json) }) {
                        Text("Copy")
                    }
                    TextButton(onClick = onDismissExportPreview) {
                        Text("Close")
                    }
                }
            },
        )
    }
}

@Composable
private fun PrivacyDisclosureBlock(
    icon: ImageVector,
    accent: Color,
    title: String,
    body: String,
) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaximShapeTokens.Chip)
            .background(extendedColors.surfaceLevel2.copy(alpha = 0.65f))
            .border(1.dp, accent.copy(alpha = 0.35f), MaximShapeTokens.Chip)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaximTheme.typography.titleSmall,
                color = extendedColors.textPrimary,
            )
            Text(
                text = body,
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
        }
    }
}

@Composable
private fun PrivacySwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                style = MaximTheme.typography.titleSmall,
                color = extendedColors.textPrimary,
            )
            Text(
                text = description,
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = extendedColors.cyan,
            ),
        )
    }
}
