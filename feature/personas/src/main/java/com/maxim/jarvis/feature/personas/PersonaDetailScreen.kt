package com.maxim.jarvis.feature.personas

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.CircularLoading
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.EnergyLevel
import com.maxim.jarvis.domain.model.InstructionCategory
import com.maxim.jarvis.domain.model.PersonaInstruction
import com.maxim.jarvis.domain.model.ResponseStyle
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

@Composable
fun PersonaDetailRoute(
    personaId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PersonaDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(personaId) {
        viewModel.loadPersona(personaId)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is PersonaDetailEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                PersonaDetailEvent.SavedAndNavigateBack -> onNavigateBack()
            }
        }
    }

    PersonaDetailScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onNameChange = viewModel::updateName,
        onDisplayNameChange = viewModel::updateDisplayName,
        onDescriptionChange = viewModel::updateDescription,
        onPersonalityChange = viewModel::updatePersonality,
        onSystemPromptChange = viewModel::updateSystemPrompt,
        onCustomInstructionsChange = viewModel::updateCustomInstructions,
        onVoiceIdChange = viewModel::updateVoiceId,
        onLanguageChange = viewModel::updateLanguage,
        onAvatarPathChange = viewModel::updateAvatarPath,
        onResponseStyleChange = viewModel::updateResponseStyle,
        onEmotionIntensityChange = viewModel::updateEmotionIntensity,
        onEnergyLevelChange = viewModel::updateEnergyLevel,
        onPerPersonaMemoryChange = viewModel::updatePerPersonaMemoryEnabled,
        onUpsertInstruction = viewModel::upsertInstruction,
        onToggleInstruction = viewModel::toggleInstructionEnabled,
        onDeleteInstruction = viewModel::deleteInstruction,
        onGeneratePreview = viewModel::generateSamplePreview,
        onSave = viewModel::savePersona,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonaDetailScreen(
    uiState: PersonaDetailUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onPersonalityChange: (String) -> Unit,
    onSystemPromptChange: (String) -> Unit,
    onCustomInstructionsChange: (String) -> Unit,
    onVoiceIdChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onAvatarPathChange: (String?) -> Unit,
    onResponseStyleChange: (ResponseStyle) -> Unit,
    onEmotionIntensityChange: (Float) -> Unit,
    onEnergyLevelChange: (EnergyLevel) -> Unit,
    onPerPersonaMemoryChange: (Boolean) -> Unit,
    onUpsertInstruction: (String?, String, String, InstructionCategory, Int) -> Unit,
    onToggleInstruction: (String) -> Unit,
    onDeleteInstruction: (String) -> Unit,
    onGeneratePreview: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val backdrop = if (extendedColors.isDark) MaximGradients.DarkBackdrop else MaximGradients.LightBackdrop

    var editingInstruction by remember { mutableStateOf<PersonaInstruction?>(null) }
    var showInstructionDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onAvatarPathChange(uri.toString())
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MaximTopBar(
                title = if (uiState.isNew) "Create Persona" else "Edit ${uiState.displayName.ifBlank { "Persona" }}",
                subtitle = if (uiState.isBuiltIn) "BUILT-IN PERSONA" else "CUSTOM PERSONA",
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                actions = {
                    MaximIconButton(
                        icon = MaximIcons.Check,
                        contentDescription = "Save persona",
                        onClick = onSave,
                        enabled = !uiState.isSaving && !uiState.isLoading,
                        selected = true,
                    )
                },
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
                CircularLoading(label = "Loading persona")
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(backdrop)
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Avatar Picker Section
            item(key = "avatar_section") {
                GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Avatar & Identity",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        PersonaAvatarBadge(
                            avatarPath = uiState.avatarPath,
                            accentColor = extendedColors.cyan,
                            size = 72.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MaximSecondaryButton(
                                text = "Choose Photo",
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                leadingIcon = MaximIcons.Image,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            )
                            Text(
                                text = "Or pick a vector avatar preset below",
                                style = MaximTheme.typography.bodySmall,
                                color = extendedColors.textTertiary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PersonaAvatarPreset.entries.forEach { preset ->
                            val selected = uiState.avatarPath == preset.key
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(MaximShapeTokens.Chip)
                                    .clickable { onAvatarPathChange(preset.key) }
                                    .background(
                                        if (selected) extendedColors.cyan.copy(alpha = 0.18f) else Color.Transparent,
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) extendedColors.cyan else extendedColors.glassBorder,
                                        shape = MaximShapeTokens.Chip,
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    imageVector = preset.icon,
                                    contentDescription = preset.label,
                                    tint = if (selected) extendedColors.cyan else extendedColors.textSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = preset.label,
                                    style = MaximTheme.typography.labelSmall,
                                    color = if (selected) extendedColors.cyan else extendedColors.textSecondary,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    MaximTextField(
                        value = uiState.name,
                        onValueChange = onNameChange,
                        label = "Internal Name",
                        placeholder = "e.g., ATLAS",
                        errorText = uiState.validationError,
                        imeAction = ImeAction.Next,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MaximTextField(
                        value = uiState.displayName,
                        onValueChange = onDisplayNameChange,
                        label = "Display Name",
                        placeholder = "e.g., Atlas Strategist",
                        imeAction = ImeAction.Next,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MaximTextField(
                        value = uiState.description,
                        onValueChange = onDescriptionChange,
                        label = "Description",
                        placeholder = "Short summary of this persona's role",
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MaximTextField(
                        value = uiState.personality,
                        onValueChange = onPersonalityChange,
                        label = "Personality Traits",
                        placeholder = "e.g., Analytical, encouraging, concise",
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4,
                    )
                }
            }

            // Prompts & Instructions
            item(key = "prompts_section") {
                GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "System Prompt & Behavior",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MaximTextField(
                        value = uiState.systemPrompt,
                        onValueChange = onSystemPromptChange,
                        label = "System Prompt",
                        placeholder = "Define core identity, boundaries, and reasoning style...",
                        singleLine = false,
                        minLines = 4,
                        maxLines = 8,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MaximTextField(
                        value = uiState.customInstructions,
                        onValueChange = onCustomInstructionsChange,
                        label = "Custom Instructions",
                        placeholder = "Additional formatting or workflow preferences",
                        singleLine = false,
                        minLines = 2,
                        maxLines = 5,
                    )
                }
            }

            // Voice, Language, Style & Affect
            item(key = "voice_style_section") {
                GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Voice, Style & Affect",
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Voice Profile",
                        style = MaximTheme.typography.labelMedium,
                        color = extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PersonaDetailViewModel.VOICE_OPTIONS.forEach { (id, label) ->
                            FilterChip(
                                selected = uiState.voiceId == id,
                                onClick = { onVoiceIdChange(id) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                                    selectedLabelColor = extendedColors.cyan,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Primary Language",
                        style = MaximTheme.typography.labelMedium,
                        color = extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PersonaDetailViewModel.LANGUAGE_OPTIONS.forEach { lang ->
                            FilterChip(
                                selected = uiState.language == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extendedColors.electricBlue.copy(alpha = 0.2f),
                                    selectedLabelColor = extendedColors.electricBlueLight,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Response Style",
                        style = MaximTheme.typography.labelMedium,
                        color = extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ResponseStyle.entries.forEach { style ->
                            FilterChip(
                                selected = uiState.responseStyle == style,
                                onClick = { onResponseStyleChange(style) },
                                label = { Text(style.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                                    selectedLabelColor = extendedColors.cyan,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Energy Level",
                        style = MaximTheme.typography.labelMedium,
                        color = extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EnergyLevel.entries.forEach { level ->
                            FilterChip(
                                selected = uiState.energyLevel == level,
                                onClick = { onEnergyLevelChange(level) },
                                label = { Text(level.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extendedColors.violet.copy(alpha = 0.22f),
                                    selectedLabelColor = extendedColors.violetLight,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Emotion Intensity",
                            style = MaximTheme.typography.labelMedium,
                            color = extendedColors.textSecondary,
                        )
                        Text(
                            text = "${(uiState.emotionIntensity * 100).roundToInt()}%",
                            style = MaximTheme.typography.hudLabel,
                            color = extendedColors.cyan,
                        )
                    }
                    Slider(
                        value = uiState.emotionIntensity,
                        onValueChange = onEmotionIntensityChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = extendedColors.cyan,
                            activeTrackColor = extendedColors.cyan,
                        ),
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Per-Persona Long-Term Memory",
                                style = MaximTheme.typography.titleSmall,
                                color = extendedColors.textPrimary,
                            )
                            Text(
                                text = "Allow this persona to recall and save personalized context.",
                                style = MaximTheme.typography.bodySmall,
                                color = extendedColors.textSecondary,
                            )
                        }
                        Switch(
                            checked = uiState.perPersonaMemoryEnabled,
                            onCheckedChange = onPerPersonaMemoryChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = extendedColors.cyan,
                            ),
                        )
                    }
                }
            }

            // Modular PersonaInstructions Editor
            item(key = "modular_instructions") {
                GlassmorphicCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modular Instructions",
                                style = MaximTheme.typography.titleMedium,
                                color = extendedColors.textPrimary,
                            )
                            Text(
                                text = "Prioritized rules injected into the system prompt.",
                                style = MaximTheme.typography.bodySmall,
                                color = extendedColors.textSecondary,
                            )
                        }
                        MaximIconButton(
                            icon = MaximIcons.Add,
                            contentDescription = "Add instruction",
                            onClick = {
                                editingInstruction = null
                                showInstructionDialog = true
                            },
                            selected = true,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (uiState.instructions.isEmpty()) {
                        Text(
                            text = "No modular instructions added yet. Tap + to add one.",
                            style = MaximTheme.typography.bodySmall,
                            color = extendedColors.textTertiary,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            uiState.instructions.forEach { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaximShapeTokens.Chip)
                                        .background(extendedColors.surfaceLevel2.copy(alpha = 0.72f))
                                        .border(
                                            1.dp,
                                            extendedColors.glassBorder,
                                            MaximShapeTokens.Chip,
                                        )
                                        .padding(12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                style = MaximTheme.typography.titleSmall,
                                                color = extendedColors.textPrimary,
                                            )
                                            Text(
                                                text = "${item.category.storageKey.uppercase()} • PRIORITY ${item.priority}",
                                                style = MaximTheme.typography.hudLabel,
                                                color = extendedColors.cyan,
                                            )
                                        }
                                        Switch(
                                            checked = item.isEnabled,
                                            onCheckedChange = { onToggleInstruction(item.id) },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = extendedColors.cyan,
                                            ),
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = item.instruction,
                                        style = MaximTheme.typography.bodySmall,
                                        color = extendedColors.textSecondary,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(
                                            onClick = {
                                                editingInstruction = item
                                                showInstructionDialog = true
                                            },
                                        ) {
                                            Text("Edit")
                                        }
                                        TextButton(onClick = { onDeleteInstruction(item.id) }) {
                                            Text("Delete", color = MaximTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sample Response Preview
            item(key = "sample_preview") {
                GlassmorphicCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = extendedColors.violet.copy(alpha = 0.6f),
                    glowColor = extendedColors.violetGlow,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Sample Response Preview",
                            style = MaximTheme.typography.titleMedium,
                            color = extendedColors.textPrimary,
                        )
                        MaximIconButton(
                            icon = MaximIcons.Refresh,
                            contentDescription = "Refresh preview",
                            onClick = onGeneratePreview,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uiState.previewResponse.ifBlank {
                            "Tap refresh to preview this persona's tone and style."
                        },
                        style = MaximTheme.typography.bodyMedium,
                        color = extendedColors.textSecondary,
                    )
                }
            }

            item(key = "save_button") {
                MaximPrimaryButton(
                    text = if (uiState.isNew) "Create Persona" else "Save Changes",
                    onClick = onSave,
                    isLoading = uiState.isSaving,
                    leadingIcon = MaximIcons.Check,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showInstructionDialog) {
        PersonaInstructionDialog(
            initial = editingInstruction,
            onDismiss = { showInstructionDialog = false },
            onConfirm = { title, body, category, priority ->
                onUpsertInstruction(
                    editingInstruction?.id,
                    title,
                    body,
                    category,
                    priority,
                )
                showInstructionDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonaInstructionDialog(
    initial: PersonaInstruction?,
    onDismiss: () -> Unit,
    onConfirm: (title: String, body: String, category: InstructionCategory, priority: Int) -> Unit,
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var body by remember(initial) { mutableStateOf(initial?.instruction.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: InstructionCategory.Behavior) }
    var priority by remember(initial) { mutableIntStateOf(initial?.priority ?: 5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Instruction" else "Edit Instruction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MaximTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Title",
                    placeholder = "e.g., Code Clarity",
                )
                MaximTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = "Instruction",
                    placeholder = "Describe the rule for the AI...",
                    singleLine = false,
                    minLines = 3,
                    maxLines = 5,
                )
                Text(
                    text = "Category",
                    style = MaximTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    InstructionCategory.entries.forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option },
                            label = { Text(option.name) },
                        )
                    }
                }
                MaximTextField(
                    value = priority.toString(),
                    onValueChange = { input ->
                        priority = input.filter { it.isDigit() }.toIntOrNull()?.coerceIn(0, 100) ?: 0
                    },
                    label = "Priority (0-100)",
                    keyboardType = KeyboardType.Number,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title, body, category, priority) },
                enabled = title.isNotBlank() && body.isNotBlank(),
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
