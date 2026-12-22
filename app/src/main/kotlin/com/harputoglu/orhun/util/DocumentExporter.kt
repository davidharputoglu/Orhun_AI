package com.harputoglu.orhun.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.res.ResourcesCompat
import com.harputoglu.orhun.R
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(
    val extension: String,
    val mimeType: String,
    val binary: Boolean = false
) {
    TXT("txt", "text/plain"),
    MD("md", "text/markdown"),
    HTML("html", "text/html"),
    CSV("csv", "text/csv"),
    JSON("json", "application/json"),
    RTF("rtf", "application/rtf"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", binary = true),
    ODT("odt", "application/vnd.oasis.opendocument.text", binary = true),
    PDF("pdf", "application/pdf", binary = true)
}

/**
 * Export universel d'un document (TXT, Markdown, HTML, CSV, JSON, RTF, DOCX, ODT, PDF).
 * Aucune bibliothèque propriétaire : Android natif et API Java standard.
 */
object DocumentExporter {

    fun fileName(title: String, format: ExportFormat): String {
        val base = title.trim().ifEmpty { "document" }
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .take(60)
        return "$base.${format.extension}"
    }

    /**
     * Construit le contenu binaire ou texte d'un export.
     * Le format PDF est construit par [writeToUri] car il utilise l'API Android.
     */
    fun buildBytes(format: ExportFormat, title: String, content: String): ByteArray {
        val safeTitle = title.trim().ifEmpty { "Document" }
        return when (format) {
            ExportFormat.TXT -> "$safeTitle\n\n$content\n".toByteArray(Charsets.UTF_8)
            ExportFormat.MD -> "# $safeTitle\n\n$content\n".toByteArray(Charsets.UTF_8)
            ExportFormat.HTML -> buildHtml(safeTitle, content).toByteArray(Charsets.UTF_8)
            ExportFormat.CSV -> buildCsv(safeTitle, content).toByteArray(Charsets.UTF_8)
            ExportFormat.JSON -> buildJson(safeTitle, content).toByteArray(Charsets.UTF_8)
            ExportFormat.RTF -> buildRtf(safeTitle, content).toByteArray(Charsets.UTF_8)
            ExportFormat.DOCX -> buildDocx(safeTitle, content)
            ExportFormat.ODT -> buildOdt(safeTitle, content)
            ExportFormat.PDF -> ByteArray(0)
        }
    }

    /**
     * Enregistre l'export dans le dossier Téléchargements/Orhun de l'appareil
     * (stockage interne ou carte SD selon le stockage par défaut).
     */
    fun exportToDownloads(
        context: Context,
        format: ExportFormat,
        title: String,
        content: String
    ): Uri? {
        if (IncognitoWriteGate.isIncognito(context)) {
            IncognitoWriteGate.notifyBlocked(context)
            return null
        }
        return try {
            val safeTitle = title.trim().ifEmpty { "Document" }
            val bytes = if (format == ExportFormat.PDF) {
                buildPdf(context, safeTitle, content)
            } else {
                buildBytes(format, title, content)
            }
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName(safeTitle, format))
                put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/Orhun")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Files.getContentUri("external")
            }
            val uri = resolver.insert(collection, values) ?: return null
            resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } ?: return null
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            null
        }
    }

    // --- Formats texte ---

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun buildHtml(title: String, content: String): String {
        val paragraphs = content.split("\n\n").joinToString("\n") {
            "<p>${escapeHtml(it).replace("\n", "<br>")}</p>"
        }
        return """
            <!DOCTYPE html>
            <html lang="fr">
            <head>
            <meta charset="utf-8">
            <title>${escapeHtml(title)}</title>
            </head>
            <body>
            <h1>${escapeHtml(title)}</h1>
            $paragraphs
            </body>
            </html>
        """.trimIndent()
    }

    private fun csvCell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

    private fun buildCsv(title: String, content: String): String =
        "champ,valeur\n" +
            "titre,${csvCell(title)}\n" +
            "contenu,${csvCell(content)}\n"

    private fun escapeJson(text: String): String {
        val sb = StringBuilder(text.length + 16)
        for (ch in text) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch < ' ') {
                    sb.append(String.format("\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private fun buildJson(title: String, content: String): String =
        "{\n" +
            "  \"format\": \"orhun-document\",\n" +
            "  \"version\": 1,\n" +
            "  \"title\": \"${escapeJson(title)}\",\n" +
            "  \"content\": \"${escapeJson(content)}\"\n" +
            "}\n"

    private fun escapeRtf(text: String): String {
        val sb = StringBuilder(text.length + 16)
        for (ch in text) {
            when {
                ch == '\\' -> sb.append("\\\\")
                ch == '{' -> sb.append("\\{")
                ch == '}' -> sb.append("\\}")
                ch == '\n' -> sb.append("\\par ")
                ch.code < 128 -> sb.append(ch)
                else -> {
                    val code = if (ch.code > 32767) ch.code - 65536 else ch.code
                    sb.append("\\u$code?")
                }
            }
        }
        return sb.toString()
    }

    private fun buildRtf(title: String, content: String): String = buildString {
        append("{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl{\\f0\\froman Times New Roman;}}\n")
        append("\\fs32\\b ").append(escapeRtf(title)).append("\\b0\\par\n")
        append("\\fs24 ").append(escapeRtf(content)).append("\n}")
    }

    // --- DOCX ---

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun buildDocx(title: String, content: String): ByteArray {
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>"""
        val body = StringBuilder()
        body.append("""<w:p><w:pPr><w:spacing w:after="240"/></w:pPr><w:r><w:rPr><w:b/><w:sz w:val="36"/></w:rPr><w:t xml:space="preserve">""")
            .append(escapeXml(title)).append("</w:t></w:r></w:p>")
        for (line in content.split("\n")) {
            body.append("""<w:p><w:r><w:t xml:space="preserve">""")
                .append(escapeXml(line)).append("</w:t></w:r></w:p>")
        }
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134"/></w:sectPr></w:body></w:document>"""

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(contentTypes.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(rels.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(document.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    // --- ODT ---

    private fun buildOdt(title: String, content: String): ByteArray {
        val mimetype = "application/vnd.oasis.opendocument.text".toByteArray(Charsets.UTF_8)
        val manifest = """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2"><manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/><manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/></manifest:manifest>"""
        val paragraphs = content.split("\n").joinToString("") { line ->
            "<text:p>${escapeXml(line)}</text:p>"
        }
        val contentXml = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.2"><office:body><office:text><text:h text:outline-level="1">${escapeXml(title)}</text:h>$paragraphs</office:text></office:body></office:document-content>"""

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val entry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimetype.size.toLong()
                compressedSize = mimetype.size.toLong()
                crc = CRC32().apply { update(mimetype) }.value
            }
            zip.putNextEntry(entry)
            zip.write(mimetype)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("META-INF/manifest.xml"))
            zip.write(manifest.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("content.xml"))
            zip.write(contentXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    // --- PDF (API Android native) ---

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        for (paragraph in text.split("\n")) {
            if (paragraph.isBlank()) {
                result.add("")
                continue
            }
            val words = paragraph.split(" ")
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) result.add(current.toString())
                    // Découpe un mot trop long
                    var rest = word
                    while (paint.measureText(rest) > maxWidth && rest.length > 1) {
                        var cut = rest.length - 1
                        while (cut > 1 && paint.measureText(rest.substring(0, cut)) > maxWidth) cut--
                        result.add(rest.substring(0, cut))
                        rest = rest.substring(cut)
                    }
                    current = StringBuilder(rest)
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return result
    }

    private fun buildPdf(context: Context, title: String, content: String): ByteArray {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val maxWidth = pageWidth - 2 * margin
        // Si le texte contient des runes Orkhon, le PDF utilise la police Noto Sans Old Turkic.
        val runeFont = runCatching {
            ResourcesCompat.getFont(context, R.font.noto_sans_old_turkic)
        }.getOrNull()
        val titleTypeface = if (OrkhonRunes.containsOrkhon(title) && runeFont != null) {
            Typeface.create(runeFont, Typeface.BOLD)
        } else {
            Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val bodyTypeface = if (OrkhonRunes.containsOrkhon(content) && runeFont != null) {
            runeFont
        } else {
            Typeface.SERIF
        }
        val titlePaint = Paint().apply {
            typeface = titleTypeface
            textSize = 18f
            isAntiAlias = true
            color = android.graphics.Color.BLACK
        }
        val bodyPaint = Paint().apply {
            typeface = bodyTypeface
            textSize = 12f
            isAntiAlias = true
            color = android.graphics.Color.BLACK
        }
        val titleLines = wrapText(title, titlePaint, maxWidth)
        val bodyLines = wrapText(content, bodyPaint, maxWidth)

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas: Canvas = page.canvas
        var y = margin + titlePaint.textSize
        for (line in titleLines) {
            canvas.drawText(line, margin, y, titlePaint)
            y += titlePaint.textSize + 8f
        }
        y += 12f

        val bodyLineHeight = bodyPaint.textSize + 6f
        for (line in bodyLines) {
            if (y + bodyLineHeight > pageHeight - margin) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = margin + bodyPaint.textSize
            }
            if (line.isNotEmpty()) canvas.drawText(line, margin, y, bodyPaint)
            y += bodyLineHeight
        }
        document.finishPage(page)

        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}
