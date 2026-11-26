package com.maxim.jarvis.feature.chat.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.maxim.jarvis.core.designsystem.theme.MaximShapeTokens
import com.maxim.jarvis.core.designsystem.theme.MaximTheme

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeFence(val language: String?, val code: String) : MarkdownBlock
    data class MathBlock(val expression: String) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data class ListItem(val bullet: String, val text: String) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
}

/**
 * Custom Compose Markdown renderer supporting headings, inline formatting (`**bold**`, `*italic*`,
 * `` `code` ``, `[links](url)`), fenced code blocks via [CodeBlock], markdown tables, blockquotes,
 * lists, and LaTeX-style math blocks (`$$...$$`).
 */
@Composable
fun MarkdownRenderer(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaximTheme.extendedColors.textPrimary,
) {
    val extendedColors = MaximTheme.extendedColors
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    SelectionContainer {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaximTheme.typography.headlineSmall
                            2 -> MaximTheme.typography.titleLarge
                            else -> MaximTheme.typography.titleMedium
                        }
                        Text(
                            text = parseInlineMarkdown(
                                text = block.text,
                                textColor = textColor,
                                codeColor = extendedColors.cyan,
                                codeBg = extendedColors.surfaceLevel2,
                                linkColor = extendedColors.electricBlueLight,
                            ),
                            style = style,
                        )
                    }

                    is MarkdownBlock.Paragraph -> {
                        Text(
                            text = parseInlineMarkdown(
                                text = block.text,
                                textColor = textColor,
                                codeColor = extendedColors.cyan,
                                codeBg = extendedColors.surfaceLevel2,
                                linkColor = extendedColors.electricBlueLight,
                            ),
                            style = MaximTheme.typography.bodyMedium,
                        )
                    }

                    is MarkdownBlock.CodeFence -> {
                        CodeBlock(
                            code = block.code,
                            language = block.language,
                        )
                    }

                    is MarkdownBlock.MathBlock -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaximShapeTokens.CodeBlock)
                                .background(extendedColors.surfaceLevel1.copy(alpha = 0.85f))
                                .border(
                                    width = 1.dp,
                                    color = extendedColors.violet.copy(alpha = 0.35f),
                                    shape = MaximShapeTokens.CodeBlock,
                                )
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                text = block.expression,
                                style = MaximTheme.typography.codeBlock.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = extendedColors.cyanLight,
                                ),
                            )
                        }
                    }

                    is MarkdownBlock.BlockQuote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .background(extendedColors.cyan.copy(alpha = 0.7f)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = parseInlineMarkdown(
                                    text = block.text,
                                    textColor = extendedColors.textSecondary,
                                    codeColor = extendedColors.cyan,
                                    codeBg = extendedColors.surfaceLevel2,
                                    linkColor = extendedColors.electricBlueLight,
                                ),
                                style = MaximTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.ListItem -> {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = block.bullet,
                                style = MaximTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = extendedColors.cyan,
                                ),
                                modifier = Modifier.width(22.dp),
                            )
                            Text(
                                text = parseInlineMarkdown(
                                    text = block.text,
                                    textColor = textColor,
                                    codeColor = extendedColors.cyan,
                                    codeBg = extendedColors.surfaceLevel2,
                                    linkColor = extendedColors.electricBlueLight,
                                ),
                                style = MaximTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.Table -> {
                        MarkdownTable(
                            headers = block.headers,
                            rows = block.rows,
                            textColor = textColor,
                        )
                    }

                    is MarkdownBlock.Divider -> {
                        HorizontalDivider(
                            color = extendedColors.glassBorder.copy(alpha = 0.5f),
                            thickness = 1.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color,
) {
    val extendedColors = MaximTheme.extendedColors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaximShapeTokens.CodeBlock)
            .border(
                width = 1.dp,
                color = extendedColors.glassBorder,
                shape = MaximShapeTokens.CodeBlock,
            )
            .horizontalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .background(extendedColors.surfaceLevel2.copy(alpha = 0.85f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            headers.forEach { header ->
                Text(
                    text = header,
                    style = MaximTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = extendedColors.cyan,
                    modifier = Modifier.width(120.dp),
                )
            }
        }

        rows.forEachIndexed { rowIndex, row ->
            HorizontalDivider(color = extendedColors.glassBorder.copy(alpha = 0.35f))
            Row(
                modifier = Modifier
                    .background(
                        if (rowIndex % 2 == 0) {
                            Color.Transparent
                        } else {
                            extendedColors.surfaceLevel1.copy(alpha = 0.4f)
                        },
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                headers.indices.forEach { colIndex ->
                    Text(
                        text = row.getOrElse(colIndex) { "" },
                        style = MaximTheme.typography.bodySmall,
                        color = textColor,
                        modifier = Modifier.width(120.dp),
                    )
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
    val lines = input.lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks += MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n"))
            paragraphBuffer.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim().ifBlank { null }
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            blocks += MarkdownBlock.CodeFence(
                language = lang,
                code = codeLines.joinToString("\n"),
            )
            i++
            continue
        }

        if (trimmed.startsWith("$$")) {
            flushParagraph()
            if (trimmed.endsWith("$$") && trimmed.length > 4) {
                blocks += MarkdownBlock.MathBlock(trimmed.removeSurrounding("$$").trim())
                i++
                continue
            }
            val mathLines = mutableListOf<String>()
            val firstRest = trimmed.removePrefix("$$").trim()
            if (firstRest.isNotEmpty()) mathLines += firstRest
            i++
            while (i < lines.size && !lines[i].trim().endsWith("$$")) {
                mathLines += lines[i]
                i++
            }
            if (i < lines.size) {
                val endRest = lines[i].trim().removeSuffix("$$").trim()
                if (endRest.isNotEmpty()) mathLines += endRest
            }
            blocks += MarkdownBlock.MathBlock(mathLines.joinToString("\n"))
            i++
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            flushParagraph()
            blocks += MarkdownBlock.Divider
            i++
            continue
        }

        val headingMatch = HEADING_REGEX.find(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks += MarkdownBlock.Heading(
                level = headingMatch.groupValues[1].length,
                text = headingMatch.groupValues[2],
            )
            i++
            continue
        }

        if (trimmed.startsWith("|") && i + 1 < lines.size && TABLE_SEPARATOR_REGEX.matches(lines[i + 1].trim())) {
            flushParagraph()
            val headers = parseTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows += parseTableRow(lines[i].trim())
                i++
            }
            blocks += MarkdownBlock.Table(headers = headers, rows = rows)
            continue
        }

        if (trimmed.startsWith(">")) {
            flushParagraph()
            blocks += MarkdownBlock.BlockQuote(trimmed.removePrefix(">").trim())
            i++
            continue
        }

        val bulletMatch = BULLET_REGEX.find(trimmed)
        if (bulletMatch != null) {
            flushParagraph()
            blocks += MarkdownBlock.ListItem(
                bullet = "•",
                text = bulletMatch.groupValues[1],
            )
            i++
            continue
        }

        val numberedMatch = NUMBERED_REGEX.find(trimmed)
        if (numberedMatch != null) {
            flushParagraph()
            blocks += MarkdownBlock.ListItem(
                bullet = "${numberedMatch.groupValues[1]}.",
                text = numberedMatch.groupValues[2],
            )
            i++
            continue
        }

        paragraphBuffer += line
        i++
    }

    flushParagraph()
    return blocks
}

private fun parseTableRow(line: String): List<String> =
    line.trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split("|")
        .map { it.trim() }

private fun parseInlineMarkdown(
    text: String,
    textColor: Color,
    codeColor: Color,
    codeBg: Color,
    linkColor: Color,
): AnnotatedString = buildAnnotatedString {
    val regex = Regex("""(`[^`]+`|\*\*[^*]+\*\*|\*[^*]+\*|\[([^\]]+)\]\(([^)]+)\))""")
    var lastIndex = 0
    for (match in regex.findAll(text)) {
        if (match.range.first > lastIndex) {
            withStyle(SpanStyle(color = textColor)) {
                append(text.substring(lastIndex, match.range.first))
            }
        }
        val token = match.value
        when {
            token.startsWith("`") && token.endsWith("`") -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        color = codeColor,
                        background = codeBg.copy(alpha = 0.7f),
                    ),
                ) {
                    append(token.substring(1, token.length - 1))
                }
            }
            token.startsWith("**") && token.endsWith("**") -> {
                withStyle(SpanStyle(color = textColor, fontWeight = FontWeight.Bold)) {
                    append(token.substring(2, token.length - 2))
                }
            }
            token.startsWith("*") && token.endsWith("*") -> {
                withStyle(SpanStyle(color = textColor, fontStyle = FontStyle.Italic)) {
                    append(token.substring(1, token.length - 1))
                }
            }
            token.startsWith("[") -> {
                val label = match.groupValues[2]
                withStyle(
                    SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                    ),
                ) {
                    append(label)
                }
            }
        }
        lastIndex = match.range.last + 1
    }
    if (lastIndex < text.length) {
        withStyle(SpanStyle(color = textColor)) {
            append(text.substring(lastIndex))
        }
    }
}

private val HEADING_REGEX = Regex("^(#{1,4})\\s+(.+)$")
private val BULLET_REGEX = Regex("^[-*]\\s+(.+)$")
private val NUMBERED_REGEX = Regex("^(\\d+)[.)]\\s+(.+)$")
private val TABLE_SEPARATOR_REGEX = Regex("^\\|?(\\s*:?-+:?\\s*\\|)+(\\s*:?-+:?\\s*)?\\|?$")
