package com.maxim.jarvis.feature.terminal.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import com.maxim.jarvis.feature.terminal.TerminalLine
import com.maxim.jarvis.feature.terminal.TerminalLineType

/**
 * Monospace streaming terminal output viewport with color-coded stdout, stderr,
 * command prompts, and exit status lines.
 */
@Composable
fun TerminalOutput(
    lines: List<TerminalLine>,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val errorColor = MaximTheme.colorScheme.error
    val listState = rememberLazyListState()
    val horizontalScroll = rememberScrollState()

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(MaximShapeTokens.GlassCard)
            .background(extendedColors.surfaceLevel0.copy(alpha = 0.92f))
            .border(
                width = 1.dp,
                color = extendedColors.glassBorder,
                shape = MaximShapeTokens.GlassCard,
            ),
    ) {
        SelectionContainer {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(horizontalScroll),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(
                    items = lines,
                    key = { it.id },
                ) { line ->
                    val lineColor: Color = when (line.type) {
                        TerminalLineType.COMMAND -> extendedColors.cyan
                        TerminalLineType.STDOUT -> extendedColors.textPrimary
                        TerminalLineType.STDERR -> errorColor
                        TerminalLineType.SYSTEM -> extendedColors.textTertiary
                        TerminalLineType.EXIT_CODE -> {
                            if (line.text.endsWith(" 0")) {
                                extendedColors.success
                            } else {
                                extendedColors.warning
                            }
                        }
                    }

                    Text(
                        text = line.text,
                        style = MaximTheme.typography.codeBlock.copy(
                            fontWeight = if (line.type == TerminalLineType.COMMAND) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Normal
                            },
                        ),
                        color = lineColor,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp),
                    )
                }
            }
        }
    }
}
