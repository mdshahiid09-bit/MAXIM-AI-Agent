package com.maxim.jarvis.feature.settings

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.component.OrbPulseLoading
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.settings.component.SettingsCategoryCard
import com.maxim.jarvis.feature.settings.component.SettingsSectionHeader
import com.maxim.jarvis.feature.settings.component.SettingsToggle

/**
 * Descriptor for a single category item in [SettingsScreen].
 */
data class SettingsCategoryItem(
    val id: String,
    val group: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val keywords: List<String>,
)

/**
 * Main Settings Hub screen displaying search, pinned quick toggles, recently changed indicators,
 * and all 20 categorized MAXIM settings sections.
 */
@Composable
fun SettingsScreen(
    onNavigateToSection: (String) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    onNavigateToProviders: (() -> Unit)? = null,
    onNavigateToPersonas: (() -> Unit)? = null,
    onNavigateToMemory: (() -> Unit)? = null,
    onNavigateToTerminal: (() -> Unit)? = null,
    onNavigateToActivity: (() -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    SettingsScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onTogglePin = viewModel::togglePinCategory,
        onToggleVoice = { enabled ->
            viewModel.updateSettings(SettingsCategoryId.VOICE) { it.copy(voiceEnabled = enabled) }
        },
        onToggleMemory = { enabled ->
            viewModel.updateSettings(SettingsCategoryId.MEMORY) { it.copy(memoryEnabled = enabled) }
        },
        onToggleStreaming = { enabled ->
            viewModel.updateSettings(SettingsCategoryId.AI_BEHAVIOUR) { it.copy(streamingEnabled = enabled) }
        },
        onCategoryClick = { id ->
            when (id) {
                SettingsCategoryId.PROVIDERS -> onNavigateToProviders?.invoke() ?: onNavigateToSection(id)
                SettingsCategoryId.PERSONAS -> onNavigateToPersonas?.invoke() ?: onNavigateToSection(id)
                SettingsCategoryId.MEMORY -> onNavigateToMemory?.invoke() ?: onNavigateToSection(id)
                SettingsCategoryId.TERMINAL -> onNavigateToTerminal?.invoke() ?: onNavigateToSection(id)
                SettingsCategoryId.ACTIVITY -> onNavigateToActivity?.invoke() ?: onNavigateToSection(id)
                else -> onNavigateToSection(id)
            }
        },
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreenContent(
    uiState: SettingsUiState,
    onSearchQueryChange: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleVoice: (Boolean) -> Unit,
    onToggleMemory: (Boolean) -> Unit,
    onToggleStreaming: (Boolean) -> Unit,
    onCategoryClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNavigateBack: (() -> Unit)? = null,
) {
    val extendedColors = MaximTheme.extendedColors
    val allCategories = remember { buildSettingsCategories() }

    val query = uiState.searchQuery.trim()
    val filteredCategories = remember(allCategories, query) {
        if (query.isEmpty()) {
            allCategories
        } else {
            allCategories.filter { cat ->
                cat.title.contains(query, ignoreCase = true) ||
                    cat.subtitle.contains(query, ignoreCase = true) ||
                    cat.group.contains(query, ignoreCase = true) ||
                    cat.keywords.any { it.contains(query, ignoreCase = true) }
            }
        }
    }

    val pinnedItems = remember(filteredCategories, uiState.pinnedCategories) {
        filteredCategories.filter { it.id in uiState.pinnedCategories }
    }
    val groupedCategories = remember(filteredCategories) {
        filteredCategories.groupBy { it.group }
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
                title = "Settings",
                subtitle = "${allCategories.size} CATEGORIES • v${uiState.currentAppVersion}",
                navigationIcon = if (onNavigateBack != null) MaximIcons.ArrowBack else null,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = true,
                statusColor = extendedColors.cyan,
            )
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
                OrbPulseLoading(label = "Loading settings...")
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
            item(key = "search_bar") {
                MaximTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = "Search settings, voice, security, routines...",
                    leadingIcon = MaximIcons.Search,
                    trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = MaximIcons.Close,
                                    contentDescription = "Clear search",
                                    tint = extendedColors.textSecondary,
                                )
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (query.isEmpty()) {
                item(key = "quick_toggles") {
                    QuickTogglesStrip(
                        uiState = uiState,
                        onToggleVoice = onToggleVoice,
                        onToggleMemory = onToggleMemory,
                        onToggleStreaming = onToggleStreaming,
                    )
                }

                if (pinnedItems.isNotEmpty()) {
                    item(key = "pinned_header") {
                        SettingsSectionHeader(
                            title = "Pinned Shortcuts",
                            subtitle = "Your favourite configuration sections",
                        )
                    }
                    item(key = "pinned_chips") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(pinnedItems, key = { "pin_${it.id}" }) { item ->
                                FilterChip(
                                    selected = true,
                                    onClick = { onCategoryClick(item.id) },
                                    label = { Text(item.title) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = extendedColors.cyan,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = extendedColors.cyan.copy(alpha = 0.16f),
                                        selectedLabelColor = extendedColors.textPrimary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (filteredCategories.isEmpty()) {
                item(key = "empty_search") {
                    EmptyState(
                        title = "No matching settings",
                        description = "Try searching for voice, PIN lock, theme, routines, or backup.",
                        icon = MaximIcons.Search,
                        actionLabel = "Clear Search",
                        onAction = { onSearchQueryChange("") },
                    )
                }
            } else {
                groupedCategories.forEach { (groupTitle, items) ->
                    item(key = "group_$groupTitle") {
                        SettingsSectionHeader(
                            title = groupTitle,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(items, key = { it.id }) { item ->
                        SettingsCategoryCard(
                            title = item.title,
                            subtitle = item.subtitle,
                            icon = item.icon,
                            accentColor = resolveCategoryAccent(item.group),
                            statusBadge = resolveStatusBadge(item.id, uiState),
                            isPinned = item.id in uiState.pinnedCategories,
                            onTogglePin = { onTogglePin(item.id) },
                            isRecentlyChanged = item.id in uiState.recentCategories,
                            onClick = { onCategoryClick(item.id) },
                        )
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun QuickTogglesStrip(
    uiState: SettingsUiState,
    onToggleVoice: (Boolean) -> Unit,
    onToggleMemory: (Boolean) -> Unit,
    onToggleStreaming: (Boolean) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = extendedColors.cyan.copy(alpha = 0.35f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Text(
            text = "Quick Controls",
            style = MaximTheme.typography.labelLarge,
            color = extendedColors.cyan,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsToggle(
                title = "Voice Assistant",
                subtitle = if (uiState.settings.wakeWordEnabled) {
                    "Wake word: \"${uiState.settings.wakeWord}\""
                } else {
                    "Speech synthesis & voice pipeline"
                },
                checked = uiState.settings.voiceEnabled,
                onCheckedChange = onToggleVoice,
                icon = MaximIcons.Mic,
            )
            SettingsToggle(
                title = "Long-Term Memory",
                subtitle = "Remember preferences & facts across sessions",
                checked = uiState.settings.memoryEnabled,
                onCheckedChange = onToggleMemory,
                icon = MaximIcons.Memory,
            )
            SettingsToggle(
                title = "Streaming Responses",
                subtitle = "Real-time token-by-token generation",
                checked = uiState.settings.streamingEnabled,
                onCheckedChange = onToggleStreaming,
                icon = MaximIcons.Speed,
            )
        }
    }
}

@Composable
private fun resolveCategoryAccent(group: String): Color {
    val extendedColors = MaximTheme.extendedColors
    return when (group) {
        "Identity & Personalization" -> extendedColors.cyan
        "Intelligence & Capabilities" -> extendedColors.electricBlue
        "Interface & Accessibility" -> extendedColors.violet
        "Automation & Integrations" -> extendedColors.success
        "Security & System" -> extendedColors.warning
        else -> extendedColors.cyan
    }
}

private fun resolveStatusBadge(categoryId: String, uiState: SettingsUiState): String? {
    return when (categoryId) {
        SettingsCategoryId.PERSONAL_INFO -> uiState.userProfile.preferredName.ifBlank { null }
        SettingsCategoryId.APPEARANCE -> uiState.settings.themeMode.displayName
        SettingsCategoryId.LANGUAGE -> uiState.settings.extraPreferences[SettingsViewModel.EXTRA_APP_LANGUAGE] ?: "English"
        SettingsCategoryId.SECURITY -> if (uiState.appLockState.isEnabled) {
            "Protected (${uiState.appLockState.activeMethod.name})"
        } else {
            "Unlocked"
        }
        SettingsCategoryId.AUTOMATION -> "${uiState.routines.count { it.isEnabled }} active routines"
        SettingsCategoryId.DATA_STORAGE -> formatByteSize(uiState.storageStats.totalBytes)
        SettingsCategoryId.ABOUT -> "v${uiState.currentAppVersion}"
        else -> null
    }
}

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f MB".format(mb)
    val gb = mb / 1024.0
    return "%.2f GB".format(gb)
}

fun buildSettingsCategories(): List<SettingsCategoryItem> = listOf(
    SettingsCategoryItem(
        id = SettingsCategoryId.PERSONAL_INFO,
        group = "Identity & Personalization",
        title = "Personal Info",
        subtitle = "Name, preferred nickname, bio, occupation & goals",
        icon = MaximIcons.Person,
        keywords = listOf("profile", "name", "email", "bio", "user"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.CUSTOM_INSTRUCTIONS,
        group = "Identity & Personalization",
        title = "Custom Instructions",
        subtitle = "Persistent system context & response style rules",
        icon = MaximIcons.Edit,
        keywords = listOf("prompt", "system", "style", "instructions"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.PERSONAS,
        group = "Identity & Personalization",
        title = "Personas",
        subtitle = "Switch assistant personality, tone & energy",
        icon = MaximIcons.Robot,
        keywords = listOf("kelly", "maxim", "persona", "character"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.AI_BEHAVIOUR,
        group = "Intelligence & Capabilities",
        title = "AI Behaviour",
        subtitle = "Creativity, detail, reasoning effort, humour & autonomy",
        icon = MaximIcons.Brain,
        keywords = listOf("creativity", "reasoning", "proactive", "autonomy", "humour"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.AI_PROVIDERS_ALIAS,
        group = "Intelligence & Capabilities",
        title = "AI & Providers",
        subtitle = "API keys, OpenRouter, Groq, Gemini, OpenAI & task routing",
        icon = MaximIcons.Globe,
        keywords = listOf("api", "llm", "model", "openrouter", "groq", "gemini", "routing"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.VOICE,
        group = "Intelligence & Capabilities",
        title = "Voice Settings",
        subtitle = "MAXIM/KELLY voice, pitch, speed, emotion & wake-word",
        icon = MaximIcons.Mic,
        keywords = listOf("tts", "speech", "wake word", "pitch", "kelly"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.MEMORY,
        group = "Intelligence & Capabilities",
        title = "Memory Management",
        subtitle = "Inspect, search, pin or prune long-term facts",
        icon = MaximIcons.Memory,
        keywords = listOf("memory", "facts", "recall", "context"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.LANGUAGE,
        group = "Interface & Accessibility",
        title = "Language",
        subtitle = "English, Hindi, Hinglish, STT & TTS locales",
        icon = MaximIcons.Language,
        keywords = listOf("hinglish", "hindi", "english", "locale", "stt", "tts"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.APPEARANCE,
        group = "Interface & Accessibility",
        title = "Appearance & Themes",
        subtitle = "Dark/Light/System, accent hue, glassmorphism & font scale",
        icon = MaximIcons.Palette,
        keywords = listOf("theme", "dark", "light", "blur", "glass", "accent"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.ACCESSIBILITY,
        group = "Interface & Accessibility",
        title = "Accessibility",
        subtitle = "Text scaling, high contrast, reduced motion & haptics",
        icon = MaximIcons.Info,
        keywords = listOf("contrast", "haptics", "touch target", "font", "motion"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.NOTIFICATIONS,
        group = "Automation & Integrations",
        title = "Notifications & Automation",
        subtitle = "Notification listener, app allow-list, quiet hours & triggers",
        icon = MaximIcons.Notifications,
        keywords = listOf("notifications", "quiet hours", "otp", "filter"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.AUTOMATION,
        group = "Automation & Integrations",
        title = "Automation & Routines",
        subtitle = "Create, edit, toggle & schedule multi-step routines",
        icon = MaximIcons.Play,
        keywords = listOf("routines", "schedule", "trigger", "macro"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.INTEGRATIONS,
        group = "Automation & Integrations",
        title = "Integrations",
        subtitle = "Shizuku bridge, Google, Calendar & Browser connectors",
        icon = MaximIcons.Share,
        keywords = listOf("shizuku", "google", "calendar", "browser", "connector"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.TERMINAL,
        group = "Automation & Integrations",
        title = "Terminal & Dev Tools",
        subtitle = "Local shell workspace, diagnostics & command execution",
        icon = MaximIcons.Terminal,
        keywords = listOf("terminal", "shell", "cli", "dev"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.PERMISSIONS,
        group = "Security & System",
        title = "Permissions",
        subtitle = "Microphone, notifications, accessibility & system access",
        icon = MaximIcons.Check,
        keywords = listOf("permissions", "microphone", "camera", "accessibility"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.SECURITY,
        group = "Security & System",
        title = "Security & App Lock",
        subtitle = "PIN, password, biometric unlock & auto-lock timeout",
        icon = MaximIcons.Security,
        keywords = listOf("pin", "password", "biometric", "fingerprint", "lock"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.ACTIVITY,
        group = "Security & System",
        title = "Activity & Agent History",
        subtitle = "Audit autonomous tool calls and past agent tasks",
        icon = MaximIcons.History,
        keywords = listOf("history", "logs", "tasks", "agent"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.PERFORMANCE,
        group = "Security & System",
        title = "Performance & Battery",
        subtitle = "Animation quality, battery guidance & RAM diagnostics",
        icon = MaximIcons.Battery,
        keywords = listOf("battery", "ram", "performance", "motion"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.DATA_STORAGE,
        group = "Security & System",
        title = "Data & Storage",
        subtitle = "Disk usage breakdown, cache clear & JSON backup",
        icon = MaximIcons.Folder,
        keywords = listOf("storage", "cache", "backup", "export", "import", "reset"),
    ),
    SettingsCategoryItem(
        id = SettingsCategoryId.ABOUT,
        group = "Security & System",
        title = "About MAXIM",
        subtitle = "Version, updates, changelog, licenses & GitHub repository",
        icon = MaximIcons.Update,
        keywords = listOf("about", "version", "update", "github", "license"),
    ),
)

private val SettingsCategoryId.AI_PROVIDERS_ALIAS: String
    get() = SettingsCategoryId.PROVIDERS
