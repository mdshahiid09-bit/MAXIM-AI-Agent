package com.maxim.jarvis.feature.research

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxim.jarvis.core.designsystem.component.CircularLoading
import com.maxim.jarvis.core.designsystem.component.DotsLoading
import com.maxim.jarvis.core.designsystem.component.EmptyState
import com.maxim.jarvis.core.designsystem.component.ErrorState
import com.maxim.jarvis.core.designsystem.component.GlassmorphicCard
import com.maxim.jarvis.core.designsystem.component.MaximIconButton
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.component.MaximTopBar
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximGradients
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.core.integrations.SourceVerificationStatus
import kotlinx.coroutines.launch

@Composable
fun ResearchScreen(
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ResearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = MaximTheme.extendedColors
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingSaveReport by remember { mutableStateOf<String?>(null) }

    val saveReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val content = pendingSaveReport
        pendingSaveReport = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(content.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Research report saved") }
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("Failed to save report") }
            }
        }
    }

    val hasReport = uiState.synthesizedReport.isNotBlank() ||
        uiState.verifiedSources.isNotEmpty() ||
        uiState.fetchedSources.isNotEmpty()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = if (extendedColors.isDark) MaximGradients.DarkBackdrop else MaximGradients.LightBackdrop,
            ),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MaximTopBar(
                title = "Web Research",
                subtitle = uiState.selectedMode.label,
                navigationIcon = MaximIcons.ArrowBack,
                onNavigationClick = onNavigateBack,
                navigationContentDescription = "Back",
                showStatusIndicator = uiState.isSearching || uiState.isSynthesizing,
                statusColor = extendedColors.cyan,
                actions = {
                    if (hasReport) {
                        MaximIconButton(
                            icon = MaximIcons.Copy,
                            contentDescription = "Copy report",
                            onClick = {
                                val report = viewModel.buildShareableReport()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("MAXIM Research Report", report))
                                scope.launch { snackbarHostState.showSnackbar("Report copied to clipboard") }
                            },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        MaximIconButton(
                            icon = MaximIcons.Download,
                            contentDescription = "Save report",
                            onClick = {
                                pendingSaveReport = viewModel.buildShareableReport()
                                saveReportLauncher.launch("maxim-research-report.md")
                            },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        MaximIconButton(
                            icon = MaximIcons.Share,
                            contentDescription = "Share report",
                            onClick = {
                                val report = viewModel.buildShareableReport()
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Research: ${uiState.activeQuery ?: uiState.query}")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Research Report"))
                            },
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Search query bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MaximTextField(
                    value = uiState.query,
                    onValueChange = viewModel::onQueryChanged,
                    placeholder = "Research any topic or question...",
                    leadingIcon = MaximIcons.Search,
                    singleLine = true,
                    imeAction = ImeAction.Search,
                    onImeAction = viewModel::startResearch,
                    modifier = Modifier.weight(1f),
                )

                if (uiState.isSearching || uiState.isSynthesizing) {
                    MaximIconButton(
                        icon = MaximIcons.Stop,
                        contentDescription = "Cancel research",
                        onClick = viewModel::cancelResearch,
                        selected = true,
                    )
                } else {
                    MaximIconButton(
                        icon = MaximIcons.Send,
                        contentDescription = "Start research",
                        onClick = viewModel::startResearch,
                        enabled = uiState.query.isNotBlank(),
                        selected = uiState.query.isNotBlank(),
                    )
                }
            }

            // Mode selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ResearchMode.entries.forEach { mode ->
                    FilterChip(
                        selected = uiState.selectedMode == mode,
                        onClick = { viewModel.onModeSelected(mode) },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                            selectedLabelColor = extendedColors.cyan,
                        ),
                    )
                }
            }

            // Search history chips
            if (uiState.searchHistory.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MaximIcons.History,
                        contentDescription = null,
                        tint = extendedColors.textTertiary,
                        modifier = Modifier.size(16.dp),
                    )
                    uiState.searchHistory.forEach { entry ->
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.runHistoryQuery(entry) },
                            label = {
                                Text(
                                    text = entry.query,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }

            // Main content
            when {
                uiState.isSearching -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularLoading(label = "Fetching live web sources...")
                    }
                }

                uiState.errorMessage != null && !hasReport -> {
                    ErrorState(
                        title = "Research Unavailable",
                        message = uiState.errorMessage.orEmpty(),
                        onRetry = viewModel::startResearch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }

                !hasReport -> {
                    EmptyState(
                        title = "Live Web Research",
                        description = "Search Wikipedia and DuckDuckGo, fetch full web pages, and synthesize a cited report.",
                        icon = MaximIcons.Outlined.Globe,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // 1. Synthesized Summary
                        item(key = "synthesized_summary") {
                            GlassmorphicCard(borderColor = extendedColors.violet) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "SYNTHESIZED SUMMARY",
                                        style = MaximTheme.typography.hudLabel,
                                        color = extendedColors.violetLight,
                                    )
                                    if (uiState.isSynthesizing) {
                                        DotsLoading(dotSize = 6.dp, spacing = 4.dp)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                if (uiState.synthesizedReport.isNotBlank()) {
                                    SelectionContainer {
                                        Text(
                                            text = uiState.synthesizedReport,
                                            style = MaximTheme.typography.bodyMedium,
                                            color = extendedColors.textPrimary,
                                        )
                                    }
                                } else if (uiState.isSynthesizing) {
                                    Text(
                                        text = "Synthesizing findings from retrieved sources...",
                                        style = MaximTheme.typography.bodySmall,
                                        color = extendedColors.textSecondary,
                                    )
                                }
                                if (uiState.errorMessage != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = uiState.errorMessage.orEmpty(),
                                        style = MaximTheme.typography.bodySmall,
                                        color = MaximTheme.colorScheme.error,
                                    )
                                }
                            }
                        }

                        // 2. Verified Sources
                        if (uiState.verifiedSources.isNotEmpty()) {
                            item(key = "verified_header") {
                                SectionHeader(
                                    title = "VERIFIED SOURCES (${uiState.verifiedSources.size})",
                                    color = extendedColors.success,
                                )
                            }
                            items(uiState.verifiedSources, key = { it.id }) { source ->
                                ResearchSourceCardItem(
                                    source = source,
                                    onOpenUrl = { url -> openUrlInBrowser(context, url) },
                                )
                            }
                        }

                        // 3. Live Fetched Sources
                        if (uiState.fetchedSources.isNotEmpty()) {
                            item(key = "fetched_header") {
                                SectionHeader(
                                    title = "LIVE FETCHED SOURCES (${uiState.fetchedSources.size})",
                                    color = extendedColors.cyan,
                                )
                            }
                            items(uiState.fetchedSources, key = { it.id }) { source ->
                                ResearchSourceCardItem(
                                    source = source,
                                    onOpenUrl = { url -> openUrlInBrowser(context, url) },
                                )
                            }
                        }

                        // 4. Unavailable Sources
                        if (uiState.unavailableSources.isNotEmpty()) {
                            item(key = "unavailable_header") {
                                SectionHeader(
                                    title = "UNAVAILABLE SOURCES (${uiState.unavailableSources.size})",
                                    color = extendedColors.warning,
                                )
                            }
                            items(uiState.unavailableSources, key = { it.id }) { source ->
                                ResearchSourceCardItem(
                                    source = source,
                                    onOpenUrl = { url -> openUrlInBrowser(context, url) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, color: Color) {
    Text(
        text = title,
        style = MaximTheme.typography.hudLabel,
        color = color,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
    )
}

@Composable
private fun ResearchSourceCardItem(
    source: ResearchSourceCard,
    onOpenUrl: (String) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors
    val badgeColor = when (source.status) {
        SourceVerificationStatus.VERIFIED -> extendedColors.success
        SourceVerificationStatus.FETCHED -> extendedColors.cyan
        SourceVerificationStatus.UNAVAILABLE -> extendedColors.warning
    }

    GlassmorphicCard(
        borderColor = badgeColor.copy(alpha = 0.55f),
        onClick = if (source.status != SourceVerificationStatus.UNAVAILABLE) {
            { onOpenUrl(source.url) }
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = source.providerName.uppercase(),
                style = MaximTheme.typography.hudLabel,
                color = extendedColors.textTertiary,
            )
            Text(
                text = source.status.name,
                style = MaximTheme.typography.hudLabel,
                color = badgeColor,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = source.title,
            style = MaximTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = extendedColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = source.url,
            style = MaximTheme.typography.bodySmall,
            color = extendedColors.cyan,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { onOpenUrl(source.url) },
        )
        if (source.snippet.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = source.snippet,
                style = MaximTheme.typography.bodySmall,
                color = extendedColors.textSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!source.error.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = source.error,
                style = MaximTheme.typography.bodySmall,
                color = MaximTheme.colorScheme.error,
            )
        }
    }
}

private fun openUrlInBrowser(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}
