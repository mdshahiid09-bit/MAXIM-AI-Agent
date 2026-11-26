package com.maxim.jarvis.feature.personas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.maxim.jarvis.core.agent.persona.DefaultPersonas
import com.maxim.jarvis.core.designsystem.component.AiOrbState
import com.maxim.jarvis.core.designsystem.component.AnimatedAiOrb
import com.maxim.jarvis.core.designsystem.component.CircularLoading
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.ErrorState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximPrimaryButton
import com.maxim.jarvis.core.designsystem.component.MaximSecondaryButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximColors
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.Persona
import kotlinx.coroutines.flow.collectLatest

@Composable
fun PersonasRoute(
    onNavigateBack: () -> Unit,
    onNavigateToPersonaDetail: (personaId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PersonasViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is PersonasEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is PersonasEvent.NavigateToDetail -> onNavigateToPersonaDetail(event.personaId)
            }
        }
    }

    PersonasScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onCreatePersona = { onNavigateToPersonaDetail(PersonasViewModel.NEW_PERSONA_ID) },
        onEditPersona = { persona -> onNavigateToPersonaDetail(persona.id) },
        onSwitchPersona = viewModel::switchPersona,
        onDuplicatePersona = viewModel::duplicatePersona,
        onRequestDeletePersona = viewModel::requestDeletePersona,
        onConfirmDeletePersona = viewModel::confirmDeletePersona,
        onDismissDeleteDialog = viewModel::dismissDeleteDialog,
        onRequestResetPersona = viewModel::requestResetPersona,
        onConfirmResetPersona = viewModel::confirmResetPersona,
        onDismissResetDialog = viewModel::dismissResetDialog,
        onGirlfriendModeChanged = viewModel::setGirlfriendMode,
        onSearchQueryChanged = viewModel::updateSearchQuery,
        onRetry = viewModel::clearError,
        modifier = modifier,
    )
}

@Composable
fun PersonasScreen(
    uiState: PersonasUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onCreatePersona: () -> Unit,
    onEditPersona: (Persona) -> Unit,
    onSwitchPersona: (String) -> Unit,
    onDuplicatePersona: (Persona) -> Unit,
    onRequestDeletePersona: (Persona) -> Unit,
    onConfirmDeletePersona: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onRequestResetPersona: (Persona) -> Unit,
    onConfirmResetPersona: () -> Unit,
    onDismissResetDialog: () -> Unit,
    onGirlfriendModeChanged: (Boolean) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onRetry: () -> Unit,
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
                title = "AI Personas",
                subtitle = uiState.activePersona?.let { "ACTIVE: ${it.displayName}" },
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = uiState.activePersona != null,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreatePersona,
                modifier = Modifier.navigationBarsPadding(),
                containerColor = extendedColors.cyan,
                contentColor = MaximColors.TextOnCyan,
                shape = MaximShapeTokens.Button,
            ) {
                Icon(
                    imageVector = MaximIcons.Add,
                    contentDescription = "Create custom persona",
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdrop)
                .padding(innerPadding),
        ) {
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularLoading(label = "Loading personas")
                    }
                }

                uiState.errorMessage != null && uiState.personas.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ErrorState(
                            message = uiState.errorMessage,
                            onRetry = onRetry,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        uiState.activePersona?.let { active ->
                            item(key = "active_persona_hero") {
                                ActivePersonaHeroCard(
                                    persona = active,
                                    onEdit = { onEditPersona(active) },
                                )
                            }
                        }

                        item(key = "kelly_girlfriend_mode") {
                            KellyCompanionModeCard(
                                enabled = uiState.girlfriendModeEnabled,
                                onToggle = onGirlfriendModeChanged,
                            )
                        }

                        item(key = "persona_search") {
                            MaximTextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchQueryChanged,
                                placeholder = "Search personas by name or trait...",
                                leadingIcon = MaximIcons.Search,
                                trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                                    {
                                        MaximIconButton(
                                            icon = MaximIcons.Close,
                                            contentDescription = "Clear search",
                                            onClick = { onSearchQueryChanged("") },
                                            size = 48.dp,
                                            iconSize = 18.dp,
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }

                        if (uiState.filteredPersonas.isEmpty()) {
                            item(key = "empty_personas") {
                                EmptyState(
                                    title = "No matching personas",
                                    description = "Try a different search term or create a new custom AI persona.",
                                    icon = MaximIcons.Outlined.Robot,
                                    actionLabel = "Create Persona",
                                    onAction = onCreatePersona,
                                    actionIcon = MaximIcons.Add,
                                )
                            }
                        } else {
                            items(
                                items = uiState.filteredPersonas,
                                key = { it.id },
                            ) { persona ->
                                val isActive = persona.id == uiState.activePersona?.id
                                val isBuiltIn = PersonasViewModel.isProtectedBuiltIn(persona)
                                PersonaListCard(
                                    persona = persona,
                                    isActive = isActive,
                                    isBuiltIn = isBuiltIn,
                                    onActivate = { onSwitchPersona(persona.id) },
                                    onEdit = { onEditPersona(persona) },
                                    onDuplicate = { onDuplicatePersona(persona) },
                                    onDeleteOrReset = {
                                        if (isBuiltIn) {
                                            onRequestResetPersona(persona)
                                        } else {
                                            onRequestDeletePersona(persona)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.pendingDeletePersona?.let { target ->
        AlertDialog(
            onDismissRequest = onDismissDeleteDialog,
            title = { Text("Delete Persona") },
            text = {
                Text(
                    "Delete \"${target.displayName}\"? This removes its custom prompt and modular instructions. Existing chat history will remain intact.",
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmDeletePersona) {
                    Text("Delete", color = MaximTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteDialog) {
                    Text("Cancel")
                }
            },
        )
    }

    uiState.pendingResetPersona?.let { target ->
        AlertDialog(
            onDismissRequest = onDismissResetDialog,
            title = { Text("Reset Built-in Persona") },
            text = {
                Text(
                    "\"${target.displayName}\" is a built-in MAXIM persona and cannot be deleted. Would you like to reset its prompt, voice, and instructions back to factory defaults?",
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmResetPersona) {
                    Text("Reset Defaults", color = MaximTheme.extendedColors.cyan)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissResetDialog) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ActivePersonaHeroCard(
    persona: Persona,
    onEdit: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = extendedColors.cyan.copy(alpha = 0.7f),
        glowColor = extendedColors.cyanGlow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AnimatedAiOrb(
                state = AiOrbState.Idle,
                size = 84.dp,
                contentDescription = "Active persona ${persona.displayName} orb",
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "ACTIVE PERSONA",
                    style = MaximTheme.typography.hudLabel,
                    color = extendedColors.cyan,
                )
                Text(
                    text = persona.displayName,
                    style = MaximTheme.typography.headlineSmall,
                    color = extendedColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = persona.description.ifBlank { persona.personality },
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PersonaTagChip(
                        label = persona.responseStyle.displayName,
                        accent = extendedColors.electricBlue,
                    )
                    PersonaTagChip(
                        label = persona.energyLevel.displayName,
                        accent = extendedColors.violet,
                    )
                }
            }

            MaximIconButton(
                icon = MaximIcons.Edit,
                contentDescription = "Edit active persona",
                onClick = onEdit,
            )
        }
    }
}

@Composable
private fun KellyCompanionModeCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (enabled) extendedColors.violet.copy(alpha = 0.75f) else extendedColors.glassBorder,
        glowColor = if (enabled) extendedColors.violetGlow else extendedColors.cyanGlowSoft,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(extendedColors.violet.copy(alpha = 0.18f))
                    .border(1.dp, extendedColors.violet.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MaximIcons.Brain,
                    contentDescription = null,
                    tint = extendedColors.violetLight,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "KELLY Girlfriend Mode",
                    style = MaximTheme.typography.titleMedium,
                    color = extendedColors.textPrimary,
                )
                Text(
                    text = "Adds extra warmth and affectionate tone when KELLY is active.",
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = extendedColors.violet,
                ),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaximShapeTokens.Chip)
                .background(extendedColors.surfaceLevel2.copy(alpha = 0.7f))
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = MaximIcons.Outlined.Security,
                contentDescription = null,
                tint = extendedColors.cyan,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Safety & Consent Note: Expressive warmth is a simulated AI conversational style. KELLY always respects boundaries and consent, never manipulates emotions or encourages unhealthy dependency, and keeps your preferences stored locally.",
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textTertiary,
            )
        }
    }
}

@Composable
private fun PersonaListCard(
    persona: Persona,
    isActive: Boolean,
    isBuiltIn: Boolean,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteOrReset: () -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val accent = when (persona.id) {
        DefaultPersonas.MAXIM_ID -> extendedColors.cyan
        DefaultPersonas.KELLY_ID -> extendedColors.violet
        else -> extendedColors.electricBlue
    }

    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (isActive) accent.copy(alpha = 0.85f) else extendedColors.glassBorder,
        glowColor = if (isActive) accent.copy(alpha = 0.45f) else extendedColors.cyanGlowSoft,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PersonaAvatarBadge(
                avatarPath = persona.avatarPath,
                accentColor = accent,
                size = 52.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = persona.displayName,
                        style = MaximTheme.typography.titleMedium,
                        color = extendedColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isBuiltIn) {
                        PersonaTagChip(label = "Built-in", accent = extendedColors.cyan)
                    }
                    if (isActive) {
                        PersonaTagChip(label = "Active", accent = extendedColors.success)
                    }
                }

                Text(
                    text = persona.description.ifBlank { persona.personality.ifBlank { "Custom AI persona" } },
                    style = MaximTheme.typography.bodySmall,
                    color = extendedColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = "${persona.language} • ${persona.responseStyle.displayName} • ${persona.instructions.size} instructions",
                    style = MaximTheme.typography.labelSmall,
                    color = extendedColors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isActive) {
                MaximSecondaryButton(
                    text = "Active",
                    onClick = {},
                    enabled = false,
                    leadingIcon = MaximIcons.Check,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                )
            } else {
                MaximPrimaryButton(
                    text = "Activate",
                    onClick = onActivate,
                    leadingIcon = MaximIcons.Play,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            MaximIconButton(
                icon = MaximIcons.Edit,
                contentDescription = "Edit ${persona.displayName}",
                onClick = onEdit,
            )

            MaximIconButton(
                icon = MaximIcons.Copy,
                contentDescription = "Duplicate ${persona.displayName}",
                onClick = onDuplicate,
            )

            MaximIconButton(
                icon = if (isBuiltIn) MaximIcons.Refresh else MaximIcons.Delete,
                contentDescription = if (isBuiltIn) {
                    "Reset ${persona.displayName} to defaults"
                } else {
                    "Delete ${persona.displayName}"
                },
                onClick = onDeleteOrReset,
                contentColor = if (isBuiltIn) extendedColors.textSecondary else MaximTheme.colorScheme.error,
            )
        }
    }
}

@Composable
internal fun PersonaTagChip(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(MaximShapeTokens.Badge)
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.45f), MaximShapeTokens.Badge)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaximTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PersonaAvatarBadge(
    avatarPath: String?,
    accentColor: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val preset = PersonaAvatarPreset.fromAvatarPath(avatarPath)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.28f),
                        extendedColors.surfaceLevel2,
                    ),
                ),
            )
            .border(1.5.dp, accentColor.copy(alpha = 0.65f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarPath.isNullOrBlank() && preset == null) {
            AsyncImage(
                model = avatarPath,
                contentDescription = "Persona avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = preset?.icon ?: MaximIcons.Robot,
                contentDescription = "Persona avatar",
                tint = accentColor,
                modifier = Modifier.size(size * 0.52f),
            )
        }
    }
}

internal enum class PersonaAvatarPreset(
    val key: String,
    val label: String,
    val icon: ImageVector,
) {
    Robot("preset:robot", "Android", MaximIcons.Robot),
    Brain("preset:brain", "Neural", MaximIcons.Brain),
    Mic("preset:mic", "Voice", MaximIcons.Mic),
    Code("preset:code", "Code", MaximIcons.Code),
    Security("preset:security", "Shield", MaximIcons.Security),
    Star("preset:star", "Star", MaximIcons.Star);

    companion object {
        fun fromAvatarPath(path: String?): PersonaAvatarPreset? =
            entries.firstOrNull { it.key == path }
    }
}
