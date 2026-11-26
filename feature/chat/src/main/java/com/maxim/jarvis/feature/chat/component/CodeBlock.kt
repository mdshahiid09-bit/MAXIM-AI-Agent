package com.maxim.jarvis.feature.chat.component

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.icon.MaximIcons
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme
import kotlinx.coroutines.delay

/**
 * Syntax-highlighted code block with language badge, copy-to-clipboard button,
 * and expand/collapse toggle for long snippets.
 */
@Composable
fun CodeBlock(
    code: String,
    language: String?,
    modifier: Modifier = Modifier,
) {
    val extendedColors = MaximTheme.extendedColors
    val clipboardManager = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    val lines = remember(code) { code.lines() }
    val isCollapsible = lines.size > COLLAPSE_LINE_THRESHOLD
    var isExpanded by remember(code) { mutableStateOf(!isCollapsible) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val displayedCode = remember(code, isExpanded) {
        if (isExpanded || !isCollapsible) {
            code
        } else {
            lines.take(COLLAPSE_LINE_THRESHOLD).joinToString("\n")
        }
    }

    val highlighted = remember(displayedCode, extendedColors.isDark) {
        highlightCodeSyntax(
            code = displayedCode,
            keywordColor = extendedColors.violetLight,
            stringColor = extendedColors.success,
            commentColor = extendedColors.textTertiary,
            numberColor = extendedColors.warning,
            defaultColor = extendedColors.textPrimary,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .clip(MaximShapeTokens.CodeBlock)
            .background(extendedColors.surfaceLevel0.copy(alpha = 0.92f))
            .border(
                width = 1.dp,
                color = extendedColors.glassBorder,
                shape = MaximShapeTokens.CodeBlock,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(extendedColors.surfaceLevel2.copy(alpha = 0.85f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = MaximIcons.Filled.Code,
                    contentDescription = null,
                    tint = extendedColors.cyan,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = language?.takeIf { it.isNotBlank() }?.uppercase() ?: "CODE",
                    style = MaximTheme.typography.hudLabel,
                    color = extendedColors.cyan,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isCollapsible) {
                    Text(
                        text = if (isExpanded) "Collapse" else "Expand (${lines.size} lines)",
                        style = MaximTheme.typography.labelSmall,
                        color = extendedColors.electricBlueLight,
                        modifier = Modifier
                            .clip(MaximShapeTokens.Badge)
                            .clickable { isExpanded = !isExpanded }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(MaximShapeTokens.Badge)
                        .clickable {
                            clipboardManager.setText(AnnotatedString(code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (copied) MaximIcons.Filled.Check else MaximIcons.Outlined.Copy,
                        contentDescription = "Copy code",
                        tint = if (copied) extendedColors.success else extendedColors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        style = MaximTheme.typography.labelSmall,
                        color = if (copied) extendedColors.success else extendedColors.textSecondary,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            Text(
                text = highlighted,
                style = MaximTheme.typography.codeBlock,
            )
        }
    }
}

private fun highlightCodeSyntax(
    code: String,
    keywordColor: Color,
    stringColor: Color,
    commentColor: Color,
    numberColor: Color,
    defaultColor: Color,
): AnnotatedString = buildAnnotatedString {
    val tokenRegex = Regex(
        """(//[^\n]*|/\*[\s\S]*?\*/|#[^\n]*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|\b\d+(?:\.\d+)?\b|\b(?:fun|val|var|class|interface|object|data|sealed|enum|return|if|else|when|for|while|import|package|suspend|private|public|internal|override|true|false|null|def|async|await|const|let|function|export|from|try|catch|throw|new|in|is|as)\b)""",
    )
    var lastIndex = 0
    for (match in tokenRegex.findAll(code)) {
        if (match.range.first > lastIndex) {
            withStyle(SpanStyle(color = defaultColor)) {
                append(code.substring(lastIndex, match.range.first))
            }
        }
        val token = match.value
        val style = when {
            token.startsWith("//") || token.startsWith("/*") || token.startsWith("#") ->
                SpanStyle(color = commentColor)
            token.startsWith("\"") || token.startsWith("'") ->
                SpanStyle(color = stringColor)
            token.firstOrNull()?.isDigit() == true ->
                SpanStyle(color = numberColor)
            else ->
                SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold)
        }
        withStyle(style) {
            append(token)
        }
        lastIndex = match.range.last + 1
    }
    if (lastIndex < code.length) {
        withStyle(SpanStyle(color = defaultColor)) {
            append(code.substring(lastIndex))
        }
    }
}

private const val COLLAPSE_LINE_THRESHOLD = 14
