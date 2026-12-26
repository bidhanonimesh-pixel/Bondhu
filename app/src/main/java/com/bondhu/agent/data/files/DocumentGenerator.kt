package com.bondhu.agent.data.files

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes real files. PDF uses Android PdfDocument. DOCX is a real
 * Office Open XML package built as a zip.
 */
class DocumentGenerator(private val store: FileStore) {

    suspend fun create(
        type: String,
        name: String,
        content: String,
        title: String
    ): FsResult {
        val cleanType = type.lowercase(Locale.US)
        val fileName = ensureExtension(name.ifBlank { "bondhu-note" }, cleanType)
        return when (cleanType) {
            "html", "page" -> store.saveBytes(
                "pages",
                fileName,
                htmlDocument(title.ifBlank { name }, content).toByteArray(Charsets.UTF_8)
            )

            "pdf" -> store.saveBytes("documents", fileName, buildPdf(title.ifBlank { name }, content))
            "docx" -> store.saveBytes("documents", fileName, buildDocx(title.ifBlank { name }, content))
            "json" -> store.saveBytes("documents", fileName, content.toByteArray(Charsets.UTF_8))
            "csv" -> store.saveBytes("documents", fileName, content.toByteArray(Charsets.UTF_8))
            "markdown", "md" -> store.saveBytes("notes", fileName, content.toByteArray(Charsets.UTF_8))
            "note" -> store.saveBytes(
                "notes",
                fileName,
                "# ${title.ifBlank { name }}\n\n$content\n".toByteArray(Charsets.UTF_8)
            )

            else -> store.saveBytes("notes", fileName, content.toByteArray(Charsets.UTF_8))
        }
    }

    private fun ensureExtension(name: String, type: String): String {
        val wanted = when (type) {
            "html", "page" -> "html"
            "pdf" -> "pdf"
            "docx" -> "docx"
            "json" -> "json"
            "csv" -> "csv"
            "markdown", "md", "note" -> "md"
            else -> "txt"
        }
        val base = name.substringBeforeLast('.', name).ifBlank { "bondhu-note" }
        return "$base.$wanted"
    }

    fun htmlDocument(title: String, body: String): String {
        val safeTitle = escapeHtml(title)
        val content = if (body.trimStart().startsWith("<")) body else {
            "<p>" + body.trim().split("\n\n").joinToString("</p>\n<p>") { escapeHtml(it).replace("\n", "<br>") } + "</p>"
        }
        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>$safeTitle</title>
<style>
  body { margin: 0; padding: 28px 20px 48px; font-family: -apple-system, "Noto Sans", system-ui, sans-serif; background: #fff8fc; color: #241820; line-height: 1.65; }
  h1 { font-size: 26px; margin: 0 0 6px; color: #b32a63; }
  h2 { font-size: 20px; margin: 22px 0 8px; color: #6c4bff; }
  p { margin: 0 0 12px; font-size: 16px; }
  code { background: #f0e6ee; padding: 2px 5px; border-radius: 5px; }
  .card { max-width: 760px; margin: 0 auto; background: #ffffff; border-radius: 18px; padding: 24px; box-shadow: 0 8px 24px rgba(108,75,255,.12); }
  .rule { height: 5px; border-radius: 3px; background: linear-gradient(90deg, #ff7a59, #ff3cac, #7b5bff); margin-bottom: 18px; }
  footer { margin-top: 26px; font-size: 12px; color: #8a7784; }
</style>
</head>
<body>
<div class="card">
  <div class="rule"></div>
  <h1>$safeTitle</h1>
$content
  <footer>Made by Bondhu</footer>
</div>
</body>
</html>
""".trimIndent()
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun buildPdf(title: String, content: String): ByteArray {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 48
        val textPaint = TextPaint().apply {
            textSize = 12f
            color = android.graphics.Color.rgb(36, 24, 32)
            isAntiAlias = true
        }
        val titlePaint = TextPaint(textPaint).apply {
            textSize = 20f
            isFakeBoldText = true
            color = android.graphics.Color.rgb(179, 42, 99)
        }
        val width = pageWidth - margin * 2
        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        canvas.drawText(title, margin.toFloat(), (margin + 10).toFloat(), titlePaint)
        var cursorY = (margin + 36).toFloat()

        val bodyText = content.ifBlank { " " }
        val layout = StaticLayout.Builder
            .obtain(bodyText, 0, bodyText.length, textPaint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.1f)
            .build()

        val bottomMargin = pageHeight - margin
        var lineIndex = 0
        while (lineIndex < layout.lineCount) {
            val lineHeight = layout.getLineBottom(lineIndex) - layout.getLineTop(lineIndex)
            if (cursorY + lineHeight > bottomMargin) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(
                    PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                )
                canvas = page.canvas
                cursorY = margin.toFloat()
            }
            val start = layout.getLineStart(lineIndex)
            val end = layout.getLineEnd(lineIndex)
            val lineText = bodyText.substring(start, end).trimEnd('\n')
            canvas.drawText(lineText, margin.toFloat(), cursorY, textPaint)
            cursorY += lineHeight.toFloat()
            lineIndex++
        }
        document.finishPage(page)
        val output = ByteArrayOutputStream()
        document.writeTo(output)
        document.close()
        return output.toByteArray()
    }

    private fun buildDocx(title: String, content: String): ByteArray {
        fun paragraphXml(text: String, heading: Boolean): String {
            val style = if (heading) "<w:pPr><w:pStyle w:val=\"Title\"/></w:pPr>" else ""
            return "<w:p>$style<w:r><w:rPr><w:rFonts w:ascii=\"Calibri\"/></w:rPr>" +
                "<w:t xml:space=\"preserve\">${escapeXml(text)}</w:t></w:r></w:p>"
        }

        val bodyXml = buildString {
            append(paragraphXml(title, heading = true))
            content.split("\n").forEach { line ->
                append(paragraphXml(line.ifEmpty { " " }, heading = false))
            }
        }

        val documentXml = """
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
$bodyXml
    <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134"/></w:sectPr>
  </w:body>
</w:document>
""".trimIndent()

        val contentTypes = """
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>
""".trimIndent()

        val rels = """
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>
""".trimIndent()

        val documentRels = """
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>
""".trimIndent()

        val styles = """
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:styleId="Title">
    <w:name w:val="Title"/><w:basedOn w:val="Normal"/>
    <w:rPr><w:b/><w:sz w:val="40"/></w:rPr>
  </w:style>
</w:styles>
""".trimIndent()

        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rels)
            put("word/document.xml", documentXml)
            put("word/_rels/document.xml.rels", documentRels)
            put("word/styles.xml", styles)
        }
        return output.toByteArray()
    }
}
