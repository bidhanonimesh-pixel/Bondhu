package com.bondhu.agent.data.changelog

import android.content.Context

data class ChangelogEntry(
    val version: String,
    val code: Int,
    val lines: List<String>
)

/**
 * Reads assets/changelog.md. The app shows the real file, not a copy in code.
 * Format:
 *   ## 0.7.0 (7)
 *   - one change per line
 */
object Changelog {

    fun parse(raw: String): List<ChangelogEntry> {
        val entries = mutableListOf<ChangelogEntry>()
        var version = ""
        var code = 0
        val lines = mutableListOf<String>()
        fun flush() {
            if (version.isNotBlank()) {
                entries += ChangelogEntry(version, code, lines.toList())
            }
        }
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("## ")) {
                flush()
                lines.clear()
                val header = trimmed.removePrefix("## ").trim()
                version = header.substringBefore(" (").trim()
                code = header.substringAfter("(", "").substringBefore(")").trim().toIntOrNull() ?: 0
            } else if (trimmed.startsWith("- ")) {
                lines += trimmed.removePrefix("- ").trim()
            }
        }
        flush()
        return entries
    }

    fun read(context: Context): List<ChangelogEntry> = runCatching {
        context.assets.open("changelog.md").bufferedReader().use { it.readText() }
    }.map { parse(it) }.getOrElse { emptyList() }

    fun forCode(context: Context, code: Int): ChangelogEntry? =
        read(context).firstOrNull { it.code == code }
}
