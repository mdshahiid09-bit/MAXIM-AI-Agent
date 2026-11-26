package com.maxim.jarvis.feature.providers

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.ProviderType
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.feature.providers.component.ConnectionTestResultBanner
import com.maxim.jarvis.feature.providers.component.ModelSelector

/**
 * Provider configuration detail screen: secure API key management, endpoint & timeout settings,
 * real `testConnection()`, real `fetchAvailableModels()`, manual model entry, and parameter editor.
 */
@Composable
fun ProviderDetailScreen(
    providerId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProviderDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(providerId) {
        viewModel.bind(providerId)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.deleted) {
        if (uiState.deleted) {
            onNavigateBack()
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    ProviderDetailScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onSaveApiKey = viewModel::saveApiKey,
        onRemoveApiKey = viewModel::removeApiKey,
        onSaveEndpoint = viewModel::updateEndpointConfig,
        onTestConnection = viewModel::testConnection,
        onDiscoverModels = viewModel::discoverModels,
        onAddManualModel = viewModel::addManualModel,
        onSelectModel = viewModel::selectModel,
        onUpdateModel = viewModel::updateModelParameters,
        onDeleteModel = viewModel::deleteModel,
        onDeleteCustomProvider = viewModel::deleteCustomProvider,
        modifier = modifier,
    )
}

@Composable
fun ProviderDetailScreenContent(
    uiState: ProviderDetailUiState,
    onNavigateBack: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onRemoveApiKey: () -> Unit,
    onSaveEndpoint: (String, Int) -> Unit,
    onTestConnection: () -> Unit,
    onDiscoverModels: () -> Unit,
    onAddManualModel: (String, String, TaskType) -> Unit,
    onSelectModel: (ModelConfig) -> Unit,
    onUpdateModel: (ModelConfig) -> Unit,
    onDeleteModel: (ModelConfig) -> Unit,
    onDeleteCustomProvider: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val extendedColors = MaximTheme.extendedColors
    val provider = uiState.provider

    var apiKeyInput by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var baseUrlInput by remember(provider?.baseUrl) { mutableStateOf(provider?.baseUrl.orEmpty()) }
    var timeoutInput by remember(uiState.timeoutSeconds) { mutableStateOf(uiState.timeoutSeconds.toString()) }
    var manualModelId by remember { mutableStateOf("") }
    var manualDisplayName by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val selectedModel = remember(uiState.models, uiState.selectedModelId) {
        uiState.models.firstOrNull { it.id == uiState.selectedModelId }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaximTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            MaximTopBar(
                title = provider?.name ?: "Provider",
                subtitle = provider?.type?.displayName?.uppercase() ?: "CONFIGURATION",
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = provider != null,
                statusColor = if (provider?.isConnected == true) {
                    extendedColors.success
                } else {
                    extendedColors.warning
                },
            )
        },
    ) { innerPadding ->
        if (uiState.isLoading || provider == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OrbPulseLoading(label = "Loading provider details...")
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "api_key_card") {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (uiState.hasStoredApiKey) {
                        extendedColors.success.copy(alpha = 0.45f)
                    } else {
                        extendedColors.glassBorder
                    },
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "API Key (Encrypted Storage)",
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.cyan,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (uiState.hasStoredApiKey) {
                            "An API key is stored in Android Keystore-encrypted preferences."
                        } else {
                            "No API key stored yet."
                        },
                        style = MaximTheme.typography.bodySmall,
                        color = extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MaximTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = if (uiState.hasStoredApiKey) "Replace API Key" else "Enter API Key",
                        placeholder = "sk-...",
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) MaximIcons.VisibilityOff else MaximIcons.Visibility,
                                    contentDescription = "Toggle key visibility",
                                    tint = extendedColors.textSecondary,
                                )
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MaximPrimaryButton(
                            text = if (uiState.hasStoredApiKey) "Replace Key" else "Save Key",
                            leadingIcon = MaximIcons.Lock,
                            onClick = {
                                onSaveApiKey(apiKeyInput)
                                apiKeyInput = ""
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (uiState.hasStoredApiKey) {
                            MaximSecondaryButton(
                                text = "Remove",
                                leadingIcon = MaximIcons.Delete,
                                borderColor = MaximTheme.colorScheme.error,
                                onClick = onRemoveApiKey,
                            )
                        }
                    }
                }
            }

            item(key = "endpoint_card") {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "Endpoint & Timeout",
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.cyan,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MaximTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        label = "Base URL",
                        placeholder = provider.type.defaultBaseUrl,
                        keyboardType = KeyboardType.Uri,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MaximTextField(
                        value = timeoutInput,
                        onValueChange = { timeoutInput = it.filter(Char::isDigit) },
                        label = "Request Timeout (seconds)",
                        placeholder = "60",
                        keyboardType = KeyboardType.Number,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MaximSecondaryButton(
                        text = "Save Endpoint Settings",
                        leadingIcon = MaximIcons.Check,
                        onClick = {
                            onSaveEndpoint(baseUrlInput, timeoutInput.toIntOrNull() ?: 60)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "diagnostics_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MaximPrimaryButton(
                            text = "Test Connection",
                            leadingIcon = MaximIcons.Wifi,
                            isLoading = uiState.isTestingConnection,
                            onClick = onTestConnection,
                            modifier = Modifier.weight(1f),
                        )
                        MaximSecondaryButton(
                            text = "Discover Models",
                            leadingIcon = MaximIcons.Search,
                            isLoading = uiState.isDiscoveringModels,
                            onClick = onDiscoverModels,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    uiState.lastTestResult?.let { result ->
                        ConnectionTestResultBanner(result = result)
                    }

                    if (!provider.errorMessage.isNullOrBlank() || provider.rateLimitRemaining != null) {
                        GlassmorphicCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = if (!provider.errorMessage.isNullOrBlank()) {
                                MaximTheme.colorScheme.error.copy(alpha = 0.5f)
                            } else {
                                extendedColors.glassBorder
                            },
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            provider.rateLimitRemaining?.let { remaining ->
                                Text(
                                    text = "Rate Limit Remaining: $remaining requests",
                                    style = MaximTheme.typography.bodySmall,
                                    color = extendedColors.cyan,
                                )
                            }
                            if (!provider.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = "Last Error: ${provider.errorMessage}",
                                    style = MaximTheme.typography.bodySmall,
                                    color = MaximTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "manual_model_entry") {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "Add Model Manually",
                        style = MaximTheme.typography.titleSmall,
                        color = extendedColors.cyan,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MaximTextField(
                        value = manualModelId,
                        onValueChange = { manualModelId = it },
                        label = "Model ID",
                        placeholder = "e.g. gpt-4o, claude-3-7-sonnet, llama-3.3-70b",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MaximTextField(
                        value = manualDisplayName,
                        onValueChange = { manualDisplayName = it },
                        label = "Display Name (Optional)",
                        placeholder = "Human-readable name",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MaximSecondaryButton(
                        text = "Add Model",
                        leadingIcon = MaximIcons.Add,
                        onClick = {
                            onAddManualModel(manualModelId, manualDisplayName, TaskType.General)
                            manualModelId = ""
                            manualDisplayName = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "models_list") {
                Text(
                    text = "Configured Models (${uiState.models.size})",
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.cyan,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (uiState.models.isEmpty()) {
                    EmptyState(
                        title = "No Models Yet",
                        description = "Tap 'Discover Models' after saving your API key, or add a model ID manually above.",
                        icon = MaximIcons.Robot,
                    )
                } else {
                    ModelSelector(
                        models = uiState.models,
                        selectedModelId = uiState.selectedModelId,
                        onSelectModel = onSelectModel,
                        onDeleteModel = onDeleteModel,
                    )
                }
            }

            if (selectedModel != null) {
                item(key = "model_param_editor_${selectedModel.id}") {
                    ModelParameterEditor(
                        model = selectedModel,
                        onSave = onUpdateModel,
                    )
                }
            }

            if (provider.type == ProviderType.Custom) {
                item(key = "delete_custom_provider") {
                    MaximSecondaryButton(
                        text = "Delete Custom Provider",
                        leadingIcon = MaximIcons.Delete,
                        borderColor = MaximTheme.colorScheme.error,
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${provider?.name ?: "Provider"}?") },
            text = { Text("This removes the custom provider, its API key, and its configured models.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteCustomProvider()
                    },
                ) {
                    Text("Delete", color = MaximTheme.colorScheme.error)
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
private fun ModelParameterEditor(
    model: ModelConfig,
    onSave: (ModelConfig) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    var temperature by remember(model.id, model.temperature) { mutableFloatStateOf(model.temperature) }
    var maxTokens by remember(model.id, model.maxTokens) { mutableStateOf(model.maxTokens.toString()) }
    var contextLength by remember(model.id, model.contextLength) { mutableStateOf(model.contextLength.toString()) }
    var streaming by remember(model.id, model.supportsStreaming) { mutableStateOf(model.supportsStreaming) }
    var toolCalls by remember(model.id, model.supportsToolCalls) { mutableStateOf(model.supportsToolCalls) }
    var vision by remember(model.id, model.supportsVision) { mutableStateOf(model.supportsVision) }

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = extendedColors.cyan.copy(alpha = 0.4f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = "Parameters: ${model.displayName}",
            style = MaximTheme.typography.titleSmall,
            color = extendedColors.cyan,
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Temperature", style = MaximTheme.typography.bodyMedium)
            Text("%.2f".format(temperature), style = MaximTheme.typography.labelLarge, color = extendedColors.cyan)
        }
        Slider(
            value = temperature.coerceIn(0f, 2f),
            onValueChange = { temperature = it },
            valueRange = 0f..2f,
        )

        MaximTextField(
            value = maxTokens,
            onValueChange = { maxTokens = it.filter(Char::isDigit) },
            label = "Max Output Tokens",
            keyboardType = KeyboardType.Number,
        )
        Spacer(modifier = Modifier.height(8.dp))
        MaximTextField(
            value = contextLength,
            onValueChange = { contextLength = it.filter(Char::isDigit) },
            label = "Context Window (tokens)",
            keyboardType = KeyboardType.Number,
        )
        Spacer(modifier = Modifier.height(8.dp))

        ParamSwitchRow("Streaming Support", streaming) { streaming = it }
        ParamSwitchRow("Tool / Function Calling", toolCalls) { toolCalls = it }
        ParamSwitchRow("Vision / Image Input", vision) { vision = it }

        Spacer(modifier = Modifier.height(10.dp))
        MaximPrimaryButton(
            text = "Save Model Parameters",
            leadingIcon = MaximIcons.Check,
            onClick = {
                onSave(
                    model.copy(
                        temperature = temperature,
                        maxTokens = (maxTokens.toIntOrNull() ?: model.maxTokens).coerceAtLeast(128),
                        contextLength = (contextLength.toIntOrNull() ?: model.contextLength).coerceAtLeast(1024),
                        supportsStreaming = streaming,
                        supportsToolCalls = toolCalls,
                        supportsVision = vision,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ParamSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaximTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
