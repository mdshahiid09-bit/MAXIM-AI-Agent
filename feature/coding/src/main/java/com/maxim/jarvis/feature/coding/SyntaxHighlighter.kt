package com.maxim.jarvis.feature.coding

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.maxim.jarvis.core.designsystem.theme.MaximExtendedColors

enum class CodingLanguage(
    val displayName: String,
    val defaultExtension: String,
    val extensions: Set<String>,
) {
    KOTLIN("Kotlin", "kt", setOf("kt", "kts")),
    JAVA("Java", "java", setOf("java")),
    PYTHON("Python", "py", setOf("py")),
    JAVASCRIPT("JavaScript", "js", setOf("js", "jsx", "mjs")),
    TYPESCRIPT("TypeScript", "ts", setOf("ts", "tsx")),
    JSON("JSON", "json", setOf("json")),
    XML("XML", "xml", setOf("xml", "html", "svg")),
    BASH("Bash", "sh", setOf("sh", "bash", "zsh"));

    companion object {
        fun fromFileName(fileName: String): CodingLanguage {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions } ?: KOTLIN
        }
    }
}

/**
 * Lightweight token-based syntax highlighter producing an [AnnotatedString] for Compose text views.
 */
object SyntaxHighlighter {

    private val kotlinKeywords = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var",
        "if", "else", "when", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "suspend", "inline", "data", "sealed",
        "enum", "private", "public", "internal", "protected", "override", "open",
        "abstract", "companion", "true", "false", "null", "is", "in", "as", "by",
        "lateinit", "const", "this", "super", "typealias",
    )

    private val javaKeywords = setOf(
        "package", "import", "class", "interface", "enum", "extends", "implements",
        "public", "private", "protected", "static", "final", "void", "return",
        "if", "else", "switch", "case", "default", "for", "while", "do", "break",
        "continue", "try", "catch", "finally", "throw", "throws", "new", "true",
        "false", "null", "this", "super", "instanceof", "synchronized", "abstract",
    )

    private val pythonKeywords = setOf(
        "def", "class", "import", "from", "as", "if", "elif", "else", "for",
        "while", "break", "continue", "return", "yield", "try", "except",
        "finally", "raise", "with", "pass", "lambda", "async", "await",
        "True", "False", "None", "and", "or", "not", "in", "is", "global",
    )

    private val jsTsKeywords = setOf(
        "import", "export", "from", "default", "const", "let", "var", "function",
        "class", "extends", "implements", "interface", "type", "enum", "return",
        "if", "else", "switch", "case", "for", "while", "do", "break", "continue",
        "try", "catch", "finally", "throw", "new", "async", "await", "true",
        "false", "null", "undefined", "this", "super", "typeof", "instanceof",
    )

    private val bashKeywords = setOf(
        "if", "then", "else", "elif", "fi", "for", "while", "do", "done",
        "case", "esac", "function", "return", "exit", "export", "local",
        "readonly", "echo", "printf", "cd", "pwd", "set", "unset", "true", "false",
    )

    fun highlight(
        code: String,
        language: CodingLanguage,
        colors: MaximExtendedColors,
    ): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")

        val keywordStyle = SpanStyle(color = colors.violetLight, fontWeight = FontWeight.SemiBold)
        val stringStyle = SpanStyle(color = colors.success)
        val commentStyle = SpanStyle(color = colors.textTertiary, fontStyle = FontStyle.Italic)
        val numberStyle = SpanStyle(color = colors.warning)
        val annotationStyle = SpanStyle(color = colors.cyan)

        val keywords = when (language) {
            CodingLanguage.KOTLIN -> kotlinKeywords
            CodingLanguage.JAVA -> javaKeywords
            CodingLanguage.PYTHON -> pythonKeywords
            CodingLanguage.JAVASCRIPT, CodingLanguage.TYPESCRIPT -> jsTsKeywords
            CodingLanguage.BASH -> bashKeywords
            CodingLanguage.JSON -> setOf("true", "false", "null")
            CodingLanguage.XML -> emptySet()
        }

        return buildAnnotatedString {
            append(code)

            // Numbers
            Regex("""\b\d+(\.\d+)?\b""").findAll(code).forEach { match ->
                addStyle(numberStyle, match.range.first, match.range.last + 1)
            }

            // Keywords
            if (keywords.isNotEmpty()) {
                Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""").findAll(code).forEach { match ->
                    if (match.value in keywords) {
                        addStyle(keywordStyle, match.range.first, match.range.last + 1)
                    }
                }
            }

            // Annotations / XML tags
            val tagOrAnnotationRegex = if (language == CodingLanguage.XML) {
                Regex("""</?[A-Za-z0-9_:\-]+|/?\s*>""")
            } else {
                Regex("""@[A-Za-z_][A-Za-z0-9_]*""")
            }
            tagOrAnnotationRegex.findAll(code).forEach { match ->
                addStyle(annotationStyle, match.range.first, match.range.last + 1)
            }

            // Strings (double and single quoted)
            Regex(""""([^"\\]|\\.)*"|'([^'\\]|\\.)*'""").findAll(code).forEach { match ->
                addStyle(stringStyle, match.range.first, match.range.last + 1)
            }

            // Comments
            val commentRegex = when (language) {
                CodingLanguage.PYTHON, CodingLanguage.BASH -> Regex("""#[^\n]*""")
                CodingLanguage.XML -> Regex("""<!--[\s\S]*?-->""")
                CodingLanguage.JSON -> null
                else -> Regex("""//[^\n]*|/\*[\s\S]*?\*/""")
            }
            commentRegex?.findAll(code)?.forEach { match ->
                addStyle(commentStyle, match.range.first, match.range.last + 1)
            }
        }
    }
}
