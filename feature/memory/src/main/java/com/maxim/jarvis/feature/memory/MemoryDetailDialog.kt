package com.maxim.jarvis.feature.memory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.component.MaximTextField
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.model.Persona
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryDetailDialog(
    initialMemory: Memory?,
    personas: List<Persona>,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        content: String,
        category: MemoryCategory,
        importance: Int,
        personaId: String?,
        tags: List<String>,
        isActive: Boolean,
    ) -> Unit,
) {
    val extendedColors = MaximTheme.extendedColors

    var content by remember(initialMemory) { mutableStateOf(initialMemory?.content.orEmpty()) }
    var category by remember(initialMemory) { mutableStateOf(initialMemory?.category ?: MemoryCategory.Fact) }
    var importance by remember(initialMemory) { mutableFloatStateOf((initialMemory?.importance ?: 6).toFloat()) }
    var selectedPersonaId by remember(initialMemory) { mutableStateOf(initialMemory?.personaId) }
    var tagsText by remember(initialMemory) { mutableStateOf(initialMemory?.tags?.joinToString(", ").orEmpty()) }
    var isActive by remember(initialMemory) { mutableStateOf(initialMemory?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialMemory == null) "Add Memory" else "Edit Memory",
                style = MaximTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MaximTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = "Memory Content",
                    placeholder = "e.g., User prefers concise Kotlin code with Hilt",
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                )

                Text(
                    text = "Category",
                    style = MaximTheme.typography.labelMedium,
                    color = extendedColors.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MemoryCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            label = { Text(item.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extendedColors.cyan.copy(alpha = 0.2f),
                                selectedLabelColor = extendedColors.cyan,
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Importance",
                        style = MaximTheme.typography.labelMedium,
                        color = extendedColors.textSecondary,
                    )
                    Text(
                        text = "${importance.roundToInt()} / 10",
                        style = MaximTheme.typography.hudLabel,
                        color = extendedColors.cyan,
                    )
                }
                Slider(
                    value = importance,
                    onValueChange = { importance = it },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = extendedColors.cyan,
                        activeTrackColor = extendedColors.cyan,
                    ),
                )

                Text(
                    text = "Persona Scope",
                    style = MaximTheme.typography.labelMedium,
                    color = extendedColors.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedPersonaId == null,
                        onClick = { selectedPersonaId = null },
                        label = { Text("Global (All)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extendedColors.electricBlue.copy(alpha = 0.2f),
                            selectedLabelColor = extendedColors.electricBlueLight,
                        ),
                    )
                    personas.forEach { persona ->
                        FilterChip(
                            selected = selectedPersonaId == persona.id,
                            onClick = { selectedPersonaId = persona.id },
                            label = { Text(persona.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extendedColors.violet.copy(alpha = 0.2f),
                                selectedLabelColor = extendedColors.violetLight,
                            ),
                        )
                    }
                }

                MaximTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = "Tags (comma-separated)",
                    placeholder = "kotlin, preferences, workflow",
                )

                if (initialMemory != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaximShapeTokens.Chip)
                            .background(extendedColors.surfaceLevel2.copy(alpha = 0.6f))
                            .border(1.dp, extendedColors.glassBorder, MaximShapeTokens.Chip)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active in Recall",
                                style = MaximTheme.typography.titleSmall,
                                color = extendedColors.textPrimary,
                            )
                            Text(
                                text = "Include this memory in future AI prompts.",
                                style = MaximTheme.typography.bodySmall,
                                color = extendedColors.textSecondary,
                            )
                        }
                        Switch(
                            checked = isActive,
                            onCheckedChange = { isActive = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = extendedColors.cyan,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsedTags = tagsText
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                    onSave(
                        initialMemory?.id,
                        content,
                        category,
                        importance.roundToInt().coerceIn(1, 10),
                        selectedPersonaId,
                        parsedTags,
                        isActive,
                    )
                },
                enabled = content.isNotBlank(),
            ) {
                Text("Save", color = extendedColors.cyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
