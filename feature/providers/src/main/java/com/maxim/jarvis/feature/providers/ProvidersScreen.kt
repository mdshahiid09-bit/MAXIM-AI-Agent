package com.maxim.jarvis.feature.providers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.feature.providers.component.ModelSelector
import com.maxim.jarvis.feature.providers.component.ProviderCard
import com.maxim.jarvis.feature.providers.component.TaskRoutingCard

/**
 * Main AI Providers & Task Routing screen listing all 10 provider backends,
 * custom OpenAI-compatible provider creation FAB, and capability-validated task routing.
 */
@Composable
fun ProvidersScreen(
    onNavigateToProviderDetail: (String) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: ProvidersViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    ProvidersScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onProviderClick = onNavigateToProviderDetail,
        onAddCustomProvider = viewModel::addCustomProvider,
        onAssignModelToTask = viewModel::assignModelToTask,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

@Composable
fun ProvidersScreenContent(
    uiState: ProvidersUiState,
    onProviderClick: (String) -> Unit,
    onAddCustomProvider: (
        name: String,
        baseUrl: String,
        apiKey: String,
        supportsStreaming: Boolean,
        supportsToolCalls: Boolean,
        supportsVision: Boolean,
    ) -> Unit,
    onAssignModelToTask: (TaskType, ModelConfig) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNavigateBack: (() -> Unit)? = null,
) {
    val extendedColors = MaximTheme.extendedColors
    var showAddCustomDialog by remember { mutableStateOf(false) }
    var routingTaskTarget by remember { mutableStateOf<TaskType?>(null) }

    val providersById = remember(uiState.providers) {
        uiState.providers.associateBy { it.id }
    }
    val modelCountsByProvider = remember(uiState.models) {
        uiState.models.groupingBy { it.providerId }.eachCount()
    }
    val connectedCount = remember(uiState.providers) {
        uiState.providers.count { it.isConnected }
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
                title = "AI & Providers",
                subtitle = "$connectedCount OF ${uiState.providers.size} CONNECTED",
                navigationIcon = if (onNavigateBack != null) MaximIcons.ArrowBack else null,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = true,
                statusColor = if (connectedCount > 0) extendedColors.success else extendedColors.warning,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddCustomDialog = true },
                containerColor = extendedColors.cyan,
                contentColor = MaximTheme.colorScheme.onPrimary,
                modifier = Modifier.navigationBarsPadding(),
            ) {
                Icon(
                    imageVector = MaximIcons.Add,
                    contentDescription = "Add Custom Provider",
                )
            }
        },
    ) { innerPadding ->
        if (uiState.isLoading) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OrbPulseLoading(label = "Loading providers...")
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
            item(key = "providers_header") {
                Text(
                    text = "LLM Backends (${uiState.providers.size})",
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.cyan,
                )
            }

            items(uiState.providers, key = { it.id }) { provider ->
                ProviderCard(
                    provider = provider,
                    modelCount = modelCountsByProvider[provider.id] ?: provider.models.size,
                    onClick = { onProviderClick(provider.id) },
                )
            }

            item(key = "routing_header") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Task-Specific AI Routing",
                    style = MaximTheme.typography.titleSmall,
                    color = extendedColors.cyan,
                )
                Text(
                    text = "Assign specialized models per task with capability verification",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textTertiary,
                )
            }

            items(TaskType.entries, key = { "task_${it.storageKey}" }) { taskType ->
                val assignedModel = uiState.taskAssignments[taskType]
                val assignedProvider = assignedModel?.let { providersById[it.providerId] }
                TaskRoutingCard(
                    taskType = taskType,
                    assignedModel = assignedModel,
                    assignedProvider = assignedProvider,
                    onAssignClick = { routingTaskTarget = taskType },
                )
            }

            item(key = "bottom_fab_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }
    }

    if (showAddCustomDialog) {
        AddCustomProviderDialog(
            onDismiss = { showAddCustomDialog = false },
            onConfirm = { name, url, key, stream, tools, vision ->
                onAddCustomProvider(name, url, key, stream, tools, vision)
                showAddCustomDialog = false
            },
        )
    }

    routingTaskTarget?.let { targetTask ->
        val eligibleModels = remember(targetTask, uiState.models, providersById) {
            ProviderRoutingPolicy.eligibleModelsForTask(targetTask, uiState.models, providersById)
        }
        AlertDialog(
            onDismissRequest = { routingTaskTarget = null },
            title = { Text("Assign Model for ${targetTask.displayName}") },
            text = {
                if (eligibleModels.isEmpty()) {
                    EmptyState(
                        title = "No Eligible Models",
                        description = "Discover or add a model in a provider's detail screen that supports ${targetTask.displayName} capabilities.",
                        icon = MaximIcons.Globe,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            ModelSelector(
                                models = eligibleModels,
                                selectedModelId = uiState.taskAssignments[targetTask]?.id,
                                onSelectModel = { model ->
                                    onAssignModelToTask(targetTask, model)
                                    routingTaskTarget = null
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { routingTaskTarget = null }) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun AddCustomProviderDialog(
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        baseUrl: String,
        apiKey: String,
        supportsStreaming: Boolean,
        supportsToolCalls: Boolean,
        supportsVision: Boolean,
    ) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("https://") }
    var apiKey by remember { mutableStateOf("") }
    var supportsStreaming by remember { mutableStateOf(true) }
    var supportsToolCalls by remember { mutableStateOf(true) }
    var supportsVision by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom OpenAI-Compatible Provider") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MaximTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Provider Name",
                    placeholder = "Local Ollama / vLLM / LM Studio",
                )
                MaximTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = "Base URL",
                    placeholder = "http://192.168.1.10:11434/v1",
                    keyboardType = KeyboardType.Uri,
                )
                MaximTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = "API Key (Optional)",
                    placeholder = "sk-...",
                    visualTransformation = PasswordVisualTransformation(),
                )
                CapabilityToggleRow("Streaming", supportsStreaming) { supportsStreaming = it }
                CapabilityToggleRow("Tool Calling", supportsToolCalls) { supportsToolCalls = it }
                CapabilityToggleRow("Vision", supportsVision) { supportsVision = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = baseUrl.isNotBlank(),
                onClick = {
                    onConfirm(name, baseUrl, apiKey, supportsStreaming, supportsToolCalls, supportsVision)
                },
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun CapabilityToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaximTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
