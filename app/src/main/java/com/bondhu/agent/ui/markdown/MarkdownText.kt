package com.bondhu.agent.ui.markdown

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle

/**
 * Small markdown renderer: headings, bullets, bold, italic, inline code,
 * code blocks and links. Enough for chat replies without a new dependency.
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val scheme = MaterialTheme.colorScheme
    val annotated = remember(text, scheme) {
        buildMarkdown(
            text = text,
            accent = scheme.primary,
            codeBackground = scheme.surfaceVariant
        )
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge,
        color = color,
        modifier = modifier
    )
}

private fun buildMarkdown(text: String, accent: Color, codeBackground: Color): AnnotatedString =
    buildAnnotatedString {
        val lines = text.split("\n")
        var inCodeBlock = false
        lines.forEachIndexed { index, rawLine ->
            val trimmedStart = rawLine.trimStart()
            if (trimmedStart.startsWith("```")) {
                inCodeBlock = !inCodeBlock
                if (index != lines.lastIndex) append("\n")
                return@forEachIndexed
            }
            if (inCodeBlock) {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) {
                    append(rawLine)
                }
                if (index != lines.lastIndex) append("\n")
                return@forEachIndexed
            }
            when {
                trimmedStart.startsWith("### ") -> {
                    withStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, color = accent)
                    ) { append(trimmedStart.removePrefix("### ")) }
                }

                trimmedStart.startsWith("## ") -> {
                    withStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, color = accent)
                    ) { append(trimmedStart.removePrefix("## ")) }
                }

                trimmedStart.startsWith("# ") -> {
                    withStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, color = accent)
                    ) { append(trimmedStart.removePrefix("# ")) }
                }

                trimmedStart.startsWith("- ") || trimmedStart.startsWith("* ") &&
                    !trimmedStart.startsWith("**") -> {
                    append("• ")
                    appendInline(trimmedStart.drop(2), accent, codeBackground)
                }

                else -> appendInline(rawLine, accent, codeBackground)
            }
            if (index != lines.lastIndex) append("\n")
        }
    }

private fun AnnotatedString.Builder.appendInline(text: String, accent: Color, codeBackground: Color) {
    val buffer = StringBuilder()
    fun flush() {
        if (buffer.isNotEmpty()) {
            append(buffer.toString())
            buffer.clear()
        }
    }
    var index = 0
    while (index < text.length) {
        when {
            text.startsWith("**", index) -> {
                val end = text.indexOf("**", index + 2)
                if (end > index) {
                    flush()
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(index + 2, end))
                    }
                    index = end + 2
                } else {
                    buffer.append(text[index])
                    index++
                }
            }

            text[index] == '`' -> {
                val end = text.indexOf('`', index + 1)
                if (end > index) {
                    flush()
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) {
                        append(text.substring(index + 1, end))
                    }
                    index = end + 1
                } else {
                    buffer.append(text[index])
                    index++
                }
            }

            (text[index] == '*' || text[index] == '_') && index + 1 < text.length &&
                !text[index + 1].isWhitespace() -> {
                val end = text.indexOf(text[index], index + 1)
                if (end > index + 1) {
                    flush()
                    withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) {
                        append(text.substring(index + 1, end))
                    }
                    index = end + 1
                } else {
                    buffer.append(text[index])
                    index++
                }
            }

            text[index] == '[' -> {
                val closeBracket = text.indexOf(']', index)
                val openParen = if (closeBracket > index) text.indexOf('(', closeBracket) else -1
                val closeParen = if (openParen > 0) text.indexOf(')', openParen) else -1
                if (closeBracket > index && openParen == closeBracket + 1 && closeParen > openParen) {
                    flush()
                    withStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)) {
                        append(text.substring(index + 1, closeBracket))
                    }
                    index = closeParen + 1
                } else {
                    buffer.append(text[index])
                    index++
                }
            }

            else -> {
                buffer.append(text[index])
                index++
            }
        }
    }
    flush()
}
