package com.harputoglu.orhun.util

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.res.ResourcesCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ui.NOTE_INK_LEGACY_ASPECT
import com.harputoglu.orhun.ui.NoteInkStroke
import com.harputoglu.orhun.ui.youTubeThumbnailUrl
import com.harputoglu.orhun.ui.youTubeVideoId
import com.harputoglu.orhun.ui.youTubeWatchUrl
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(
    val extension: String,
    val mimeType: String,
    val binary: Boolean = false,
    val withTextCopy: Boolean = false
) {
    TXT("txt", "text/plain"),
    MD("md", "text/markdown"),
    HTML("html", "text/html"),
    CSV("csv", "text/csv"),
    JSON("json", "application/json"),
    RTF("rtf", "application/rtf"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", binary = true),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", binary = true, withTextCopy = true),
    PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", binary = true, withTextCopy = true),
    ODT("odt", "application/vnd.oasis.opendocument.text", binary = true),
    ODS("ods", "application/vnd.oasis.opendocument.spreadsheet", binary = true, withTextCopy = true),
    ODP("odp", "application/vnd.oasis.opendocument.presentation", binary = true, withTextCopy = true),
    PDF("pdf", "application/pdf", binary = true)
}

private data class PdfCharStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val color: Int = android.graphics.Color.BLACK
)

private data class PdfStyledChar(val ch: Char, val style: PdfCharStyle)

private data class StyledTextRun(val text: String, val style: PdfCharStyle)

/** Regroupe des caractères consécutifs qui ont le même style. */
private fun styledRuns(chars: List<PdfStyledChar>): List<StyledTextRun> {
    val runs = mutableListOf<StyledTextRun>()
    val sb = StringBuilder()
    var current: PdfCharStyle? = null
    for (c in chars) {
        if (current != null && c.style != current) {
            runs.add(StyledTextRun(sb.toString(), current))
            sb.setLength(0)
        }
        current = c.style
        sb.append(c.ch)
    }
    if (current != null) runs.add(StyledTextRun(sb.toString(), current))
    return runs
}

/** Associe à chaque caractère du texte rendu les styles des plages de [RichDocument]. */
private fun richStyledChars(doc: RichDocument): List<PdfStyledChar> {
    val text = doc.text
    val spans = doc.spans
    return List(text.length) { i ->
        var bold = false
        var italic = false
        var underline = false
        var color = android.graphics.Color.BLACK
        for (span in spans) {
            if (i >= span.start && i < span.end) {
                when (span.style) {
                    RichStyle.BOLD -> bold = true
                    RichStyle.ITALIC -> italic = true
                    RichStyle.UNDERLINE -> underline = true
                    else -> if (span.style.rgb != null) color = span.style.argb
                }
            }
        }
        PdfStyledChar(text[i], PdfCharStyle(bold, italic, underline, color))
    }
}

private fun splitPdfParagraphs(chars: List<PdfStyledChar>): List<List<PdfStyledChar>> {
    val result = mutableListOf<MutableList<PdfStyledChar>>()
    var current = mutableListOf<PdfStyledChar>()
    for (c in chars) {
        if (c.ch == '\n') {
            result.add(current)
            current = mutableListOf()
        } else {
            current.add(c)
        }
    }
    result.add(current)
    return result
}

private fun splitPdfWords(paragraph: List<PdfStyledChar>): List<List<PdfStyledChar>> {
    val words = mutableListOf<List<PdfStyledChar>>()
    var current = mutableListOf<PdfStyledChar>()
    for (c in paragraph) {
        if (c.ch == ' ') {
            words.add(current)
            current = mutableListOf()
        } else {
            current.add(c)
        }
    }
    words.add(current)
    return words
}

/** Lignes d'une page stylée, chacune découpée en morceaux de même style. */
private fun styledPageLines(source: String): List<List<StyledTextRun>> =
    splitPdfParagraphs(richStyledChars(RichText.parse(source))).map { styledRuns(it) }

/** Lignes de toutes les pages stylées, avec une ligne vide entre deux pages. */
private fun styledLines(pages: List<String>): List<List<StyledTextRun>> {
    val lines = mutableListOf<List<StyledTextRun>>()
    pages.forEachIndexed { index, page ->
        if (index > 0) lines.add(emptyList())
        lines.addAll(styledPageLines(page))
    }
    return lines
}

private fun isPlainCharStyle(style: PdfCharStyle): Boolean =
    !style.bold && !style.italic && !style.underline && style.color == android.graphics.Color.BLACK

private fun hexColor(color: Int): String = String.format(Locale.ROOT, "%06X", color and 0xFFFFFF)

private const val PPTX_GROUP_SHAPE = """<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>"""

private const val PPTX_THEME = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="Orhun"><a:themeElements><a:clrScheme name="Orhun"><a:dk1><a:sysClr val="windowText" lastClr="000000"/></a:dk1><a:lt1><a:sysClr val="window" lastClr="FFFFFF"/></a:lt1><a:dk2><a:srgbClr val="1F497D"/></a:dk2><a:lt2><a:srgbClr val="EEECE1"/></a:lt2><a:accent1><a:srgbClr val="4F81BD"/></a:accent1><a:accent2><a:srgbClr val="C0504D"/></a:accent2><a:accent3><a:srgbClr val="9BBB59"/></a:accent3><a:accent4><a:srgbClr val="8064A2"/></a:accent4><a:accent5><a:srgbClr val="4BACC6"/></a:accent5><a:accent6><a:srgbClr val="F79646"/></a:accent6><a:hlink><a:srgbClr val="0000FF"/></a:hlink><a:folHlink><a:srgbClr val="800080"/></a:folHlink></a:clrScheme><a:fontScheme name="Orhun"><a:majorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:majorFont><a:minorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:minorFont></a:fontScheme><a:fmtScheme name="Orhun"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln><a:ln w="25400"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln><a:ln w="38100"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme></a:themeElements></a:theme>"""

/**
 * Export universel d'un document (TXT, Markdown, HTML, CSV, JSON, RTF, DOCX, XLSX, PPTX, ODT, ODS, ODP, PDF).
 * Aucune bibliothèque propriétaire : Android natif et API Java standard.
 */
object DocumentExporter {

    fun fileName(title: String, format: ExportFormat): String {
        val extension = ".${format.extension}"
        var base = title.trim().ifEmpty { "document" }
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .take(60)
        if (base.endsWith(extension, ignoreCase = true)) base = base.dropLast(extension.length)
        return "$base${extension}"
    }

    /**
     * Construit le contenu binaire ou texte d'un export.
     * Le format PDF est construit par [writeToUri] car il utilise l'API Android.
     */
    fun buildBytes(
        format: ExportFormat,
        title: String,
        content: String,
        styledPages: List<String>? = null
    ): ByteArray {
        val safeTitle = title.trim().ifEmpty { "Document" }
        val styled = styledPages?.takeIf { it.isNotEmpty() }
        return when (format) {
            ExportFormat.TXT -> buildTxt(safeTitle, content).toByteArray(Charsets.UTF_8)
            ExportFormat.MD -> "# $safeTitle\n\n$content\n".toByteArray(Charsets.UTF_8)
            ExportFormat.HTML -> buildHtml(safeTitle, content, styled).toByteArray(Charsets.UTF_8)
            ExportFormat.CSV -> buildCsv(safeTitle, content).toByteArray(Charsets.UTF_8)
            ExportFormat.JSON -> buildJson(safeTitle, content).toByteArray(Charsets.UTF_8)
            ExportFormat.RTF -> buildRtf(safeTitle, content).toByteArray(Charsets.UTF_8)
            ExportFormat.DOCX -> buildDocx(safeTitle, content, styled)
            ExportFormat.XLSX -> buildXlsx(safeTitle, content, styled)
            ExportFormat.PPTX -> buildPptx(safeTitle, content, styled)
            ExportFormat.ODT -> buildOdt(safeTitle, content, styled)
            ExportFormat.ODS -> buildOds(safeTitle, content, styled)
            ExportFormat.ODP -> buildOdp(safeTitle, content, styled)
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
        content: String,
        pdfPages: List<String>? = null,
        styledPages: List<String>? = null,
        inkPages: List<List<NoteInkStroke>> = emptyList(),
        inkAspects: Map<Int, Float> = emptyMap(),
        imagePaths: List<String> = emptyList(),
        youTubeUrls: List<String> = emptyList(),
        audioNames: List<String> = emptyList(),
        fileName: String? = null
    ): Uri? {
        if (IncognitoWriteGate.isIncognito(context)) {
            IncognitoWriteGate.notifyBlocked(context)
            return null
        }
        return try {
            val safeTitle = title.trim().ifEmpty { "Document" }
            val fileBase = fileName?.trim()?.takeIf { it.isNotEmpty() } ?: safeTitle
            val uri = when (format) {
                ExportFormat.TXT -> writeTextFile(context, fileBase, safeTitle, content)
                ExportFormat.PDF -> writeDownload(
                    context,
                    fileBase,
                    format,
                    buildPdf(
                        context,
                        safeTitle,
                        content,
                        pdfPages = pdfPages,
                        styledPages = styledPages,
                        inkPages = inkPages,
                        inkAspects = inkAspects,
                        imagePaths = imagePaths,
                        youTubeUrls = youTubeUrls,
                        audioNames = audioNames
                    )
                )
                else -> writeDownload(context, fileBase, format, buildBytes(format, title, content, styledPages))
            } ?: return null
            if (format.withTextCopy) {
                runCatching { writeTextFile(context, fileBase, safeTitle, content) }
            }
            uri
        } catch (e: Exception) {
            null
        }
    }

    private fun writeDownload(
        context: Context,
        fileBase: String,
        format: ExportFormat,
        bytes: ByteArray
    ): Uri? {
        val resolver = context.contentResolver
        val name = fileName(fileBase, format)
        val existing = findDownload(resolver, name)
        val uri = if (existing != null) {
            resolver.openOutputStream(existing, "wt")?.use { out -> out.write(bytes) } ?: return null
            existing
        } else {
            insertDownload(resolver, name, format.mimeType, bytes) ?: return null
        }
        runCatching { deleteDuplicates(resolver, name, format.extension) }
        return uri
    }

    private fun insertDownload(
        resolver: ContentResolver,
        name: String,
        mimeType: String,
        bytes: ByteArray
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, DOWNLOAD_RELATIVE_PATH)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } ?: return null
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    private fun writeTextFile(
        context: Context,
        fileBase: String,
        documentTitle: String,
        content: String
    ): Uri? = writeDownload(
        context,
        fileBase,
        ExportFormat.TXT,
        buildTxt(documentTitle, content).toByteArray(Charsets.UTF_8)
    )

    private fun findDownload(resolver: ContentResolver, name: String): Uri? {
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} = ?"
        val args = arrayOf(name, "$DOWNLOAD_RELATIVE_PATH/")
        resolver.query(collection, arrayOf(MediaStore.Downloads._ID), selection, args, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                return ContentUris.withAppendedId(collection, cursor.getLong(0))
            }
        }
        return null
    }

    /** Supprime les anciennes copies « Titre (1).ext », « Titre (2).ext » du dossier de l'application. */
    private fun deleteDuplicates(resolver: ContentResolver, name: String, extension: String) {
        val baseName = name.removeSuffix(".$extension")
        val duplicate = Regex("^${Regex.escape(baseName)} \\(\\d+\\)\\.${Regex.escape(extension)}$")
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val selection = "${MediaStore.Downloads.RELATIVE_PATH} = ?"
        val args = arrayOf("$DOWNLOAD_RELATIVE_PATH/")
        val columns = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME)
        resolver.query(collection, columns, selection, args, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (duplicate.matches(cursor.getString(nameColumn).orEmpty())) {
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(idColumn))
                    runCatching { resolver.delete(uri, null, null) }
                }
            }
        }
    }

    private const val DOWNLOAD_RELATIVE_PATH = "Download/Orhun"

    // --- Formats texte ---

    private fun buildTxt(title: String, content: String): String = "$title\n\n$content\n"

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun htmlCss(style: PdfCharStyle): String {
        val parts = mutableListOf<String>()
        if (style.bold) parts.add("font-weight:bold")
        if (style.italic) parts.add("font-style:italic")
        if (style.underline) parts.add("text-decoration:underline")
        if (style.color != android.graphics.Color.BLACK) parts.add("color:#${hexColor(style.color)}")
        return parts.joinToString(";")
    }

    private fun buildHtml(title: String, content: String, styledPages: List<String>? = null): String {
        val paragraphs = if (styledPages != null) {
            styledPages.joinToString("\n") { page ->
                val html = styledPageLines(page).joinToString("<br>") { line ->
                    line.joinToString("") { run ->
                        val text = escapeHtml(run.text)
                        val css = htmlCss(run.style)
                        if (css.isEmpty()) text else "<span style=\"$css\">$text</span>"
                    }
                }
                "<p>$html</p>"
            }
        } else {
            content.split("\n\n").joinToString("\n") {
                "<p>${escapeHtml(it).replace("\n", "<br>")}</p>"
            }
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

    private fun docxRunProps(style: PdfCharStyle): String = buildString {
        if (style.bold) append("<w:b/>")
        if (style.italic) append("<w:i/>")
        if (style.color != android.graphics.Color.BLACK) append("<w:color w:val=\"${hexColor(style.color)}\"/>")
        if (style.underline) append("<w:u w:val=\"single\"/>")
    }

    private fun buildDocx(title: String, content: String, styledPages: List<String>? = null): ByteArray {
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>"""
        val body = StringBuilder()
        body.append("""<w:p><w:pPr><w:spacing w:after="240"/></w:pPr><w:r><w:rPr><w:b/><w:sz w:val="36"/></w:rPr><w:t xml:space="preserve">""")
            .append(escapeXml(title)).append("</w:t></w:r></w:p>")
        if (styledPages != null) {
            for (line in styledLines(styledPages)) {
                if (line.isEmpty()) {
                    body.append("<w:p/>")
                    continue
                }
                body.append("<w:p>")
                for (run in line) {
                    body.append("<w:r>")
                    val props = docxRunProps(run.style)
                    if (props.isNotEmpty()) body.append("<w:rPr>").append(props).append("</w:rPr>")
                    body.append("<w:t xml:space=\"preserve\">")
                        .append(escapeXml(run.text)).append("</w:t></w:r>")
                }
                body.append("</w:p>")
            }
        } else {
            for (line in content.split("\n")) {
                body.append("""<w:p><w:r><w:t xml:space="preserve">""")
                    .append(escapeXml(line)).append("</w:t></w:r></w:p>")
            }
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

    private fun buildOdt(title: String, content: String, styledPages: List<String>? = null): ByteArray {
        val paragraphs = StringBuilder()
        val textStyles = mutableMapOf<PdfCharStyle, String>()
        val styleName = odfStyleName(textStyles)
        for (line in exportLines(content, styledPages)) {
            paragraphs.append(odfParagraph(line, styleName))
        }
        val automaticStyles = odfAutomaticStyles(textStyles)
        val contentXml = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0" xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0" office:version="1.2">$automaticStyles<office:body><office:text><text:h text:outline-level="1">${escapeXml(title)}</text:h>$paragraphs</office:text></office:body></office:document-content>"""

        return writeOdfPackage("application/vnd.oasis.opendocument.text", contentXml)
    }

    // --- PowerPoint, Excel et LibreOffice Calc/Impress ---

    private fun exportLines(content: String, styledPages: List<String>?): List<List<StyledTextRun>> =
        if (styledPages != null) styledLines(styledPages) else plainStyledLines(content)

    private fun plainStyledLines(text: String): List<List<StyledTextRun>> =
        text.split("\n").map { line ->
            if (line.isEmpty()) emptyList() else listOf(StyledTextRun(line, PdfCharStyle()))
        }

    private fun slideSources(content: String, styledPages: List<String>?): List<String> =
        if (styledPages != null) styledPages else content.split("\n\n")

    private fun slideLines(source: String, styled: Boolean): List<List<StyledTextRun>> =
        if (styled) styledPageLines(source) else plainStyledLines(source)

    private fun slideTitle(title: String, index: Int, count: Int): String =
        if (count > 1) "$title — ${index + 1}" else title

    private fun writeZip(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun writeOdfPackage(mimetypeText: String, contentXml: String): ByteArray {
        val mimetype = mimetypeText.toByteArray(Charsets.UTF_8)
        val manifest = """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2"><manifest:file-entry manifest:full-path="/" manifest:media-type="$mimetypeText"/><manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/></manifest:manifest>"""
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

    private fun odfTextProps(style: PdfCharStyle): String = buildString {
        if (style.bold) append(" fo:font-weight=\"bold\"")
        if (style.italic) append(" fo:font-style=\"italic\"")
        if (style.underline) {
            append(" style:text-underline-style=\"solid\"")
                .append(" style:text-underline-width=\"auto\"")
                .append(" style:text-underline-color=\"font-color\"")
        }
        if (style.color != android.graphics.Color.BLACK) {
            append(" fo:color=\"#${hexColor(style.color)}\"")
        }
    }

    private fun odfTextStyle(name: String, props: String): String =
        "<style:style style:name=\"$name\" style:family=\"text\"><style:text-properties$props/></style:style>"

    private fun odfStyleName(styles: MutableMap<PdfCharStyle, String>): (PdfCharStyle) -> String =
        { styles.getOrPut(it) { "T${styles.size + 1}" } }

    private fun odfAutomaticStyles(
        textStyles: Map<PdfCharStyle, String>,
        titleProps: String? = null,
        extra: StringBuilder.() -> Unit = {}
    ): String {
        val body = buildString {
            if (titleProps != null) append(odfTextStyle("Title", titleProps))
            textStyles.forEach { (style, name) -> append(odfTextStyle(name, odfTextProps(style))) }
            extra()
        }
        return if (body.isEmpty()) "" else "<office:automatic-styles>$body</office:automatic-styles>"
    }

    private fun odfParagraph(
        line: List<StyledTextRun>,
        styleName: (PdfCharStyle) -> String
    ): String {
        if (line.isEmpty()) return "<text:p/>"
        val sb = StringBuilder("<text:p>")
        for (run in line) {
            if (isPlainCharStyle(run.style)) {
                sb.append(escapeXml(run.text))
            } else {
                sb.append("<text:span text:style-name=\"").append(styleName(run.style)).append("\">")
                    .append(escapeXml(run.text)).append("</text:span>")
            }
        }
        return sb.append("</text:p>").toString()
    }

    private fun buildXlsx(title: String, content: String, styledPages: List<String>? = null): ByteArray {
        val lines = exportLines(content, styledPages)
        val rows = StringBuilder()
        rows.append("<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><r><rPr><rFont val=\"Calibri\"/><b/><sz val=\"14\"/></rPr><t xml:space=\"preserve\">")
            .append(escapeXml(title)).append("</t></r></is></c></row>")
        lines.forEachIndexed { index, line ->
            val row = index + 2
            rows.append("<row r=\"$row\"><c r=\"A$row\" t=\"inlineStr\"><is>")
            if (line.isEmpty()) {
                rows.append("<t xml:space=\"preserve\"></t>")
            } else {
                for (run in line) {
                    val style = run.style
                    if (isPlainCharStyle(style)) {
                        rows.append("<r><t xml:space=\"preserve\">")
                            .append(escapeXml(run.text)).append("</t></r>")
                    } else {
                        rows.append("<r><rPr><rFont val=\"Calibri\"/>")
                        if (style.bold) rows.append("<b/>")
                        if (style.italic) rows.append("<i/>")
                        if (style.color != android.graphics.Color.BLACK) {
                            rows.append("<color rgb=\"FF${hexColor(style.color)}\"/>")
                        }
                        rows.append("<sz val=\"11\"/>")
                        if (style.underline) rows.append("<u/>")
                        rows.append("</rPr><t xml:space=\"preserve\">")
                            .append(escapeXml(run.text)).append("</t></r>")
                    }
                }
            }
            rows.append("</is></c></row>")
        }
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Feuille1" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>"""
        val styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
        val sheet = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cols><col min="1" max="1" width="90" customWidth="1"/></cols><sheetData>$rows</sheetData></worksheet>"""
        return writeZip(
            linkedMapOf(
                "[Content_Types].xml" to contentTypes,
                "_rels/.rels" to rels,
                "xl/workbook.xml" to workbook,
                "xl/_rels/workbook.xml.rels" to workbookRels,
                "xl/styles.xml" to styles,
                "xl/worksheets/sheet1.xml" to sheet
            )
        )
    }

    private fun buildPptx(title: String, content: String, styledPages: List<String>? = null): ByteArray {
        val slides = slideSources(content, styledPages)
        val slideXml = slides.mapIndexed { index, source ->
            val lines = slideLines(source, styledPages != null)
            pptxSlideXml(slideTitle(title, index, slides.size), lines)
        }
        val contentTypes = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
            append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
            append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
            append("<Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>")
            append("<Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/>")
            append("<Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/>")
            append("<Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>")
            slides.indices.forEach { i ->
                append("<Override PartName=\"/ppt/slides/slide${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>")
            }
            append("</Types>")
        }
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/></Relationships>"""
        val sldIds = slides.indices.joinToString("") { i ->
            "<p:sldId id=\"${256 + i}\" r:id=\"rId${i + 2}\"/>"
        }
        val presentation = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"><p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst><p:sldIdLst>$sldIds</p:sldIdLst><p:sldSz cx="12192000" cy="6858000" type="screen16x9"/><p:notesSz cx="6858000" cy="9144000"/></p:presentation>"""
        val presentationRels = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
            append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/>")
            slides.indices.forEach { i ->
                append("<Relationship Id=\"rId${i + 2}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide${i + 1}.xml\"/>")
            }
            append("</Relationships>")
        }
        val slideMaster = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"><p:cSld><p:spTree>$PPTX_GROUP_SHAPE</p:spTree></p:cSld><p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/><p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst></p:sldMaster>"""
        val slideMasterRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/></Relationships>"""
        val slideLayout = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1"><p:cSld name="Blank"><p:spTree>$PPTX_GROUP_SHAPE</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>"""
        val slideLayoutRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/></Relationships>"""
        val slideRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/></Relationships>"""
        val entries = linkedMapOf(
            "[Content_Types].xml" to contentTypes,
            "_rels/.rels" to rels,
            "ppt/presentation.xml" to presentation,
            "ppt/_rels/presentation.xml.rels" to presentationRels,
            "ppt/slideMasters/slideMaster1.xml" to slideMaster,
            "ppt/slideMasters/_rels/slideMaster1.xml.rels" to slideMasterRels,
            "ppt/slideLayouts/slideLayout1.xml" to slideLayout,
            "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to slideLayoutRels,
            "ppt/theme/theme1.xml" to PPTX_THEME
        )
        slideXml.forEachIndexed { index, xml ->
            entries["ppt/slides/slide${index + 1}.xml"] = xml
            entries["ppt/slides/_rels/slide${index + 1}.xml.rels"] = slideRels
        }
        return writeZip(entries)
    }

    private fun pptxSlideXml(title: String, lines: List<List<StyledTextRun>>): String {
        val body = StringBuilder()
        for (line in lines) {
            if (line.isEmpty()) {
                body.append("<a:p><a:endParaRPr lang=\"fr-FR\" sz=\"2000\"/></a:p>")
                continue
            }
            body.append("<a:p>")
            for (run in line) {
                body.append("<a:r><a:rPr lang=\"fr-FR\" sz=\"2000\"")
                if (run.style.bold) body.append(" b=\"1\"")
                if (run.style.italic) body.append(" i=\"1\"")
                if (run.style.underline) body.append(" u=\"sng\"")
                body.append(">")
                if (run.style.color != android.graphics.Color.BLACK) {
                    body.append("<a:solidFill><a:srgbClr val=\"").append(hexColor(run.style.color)).append("\"/></a:solidFill>")
                }
                body.append("</a:rPr><a:t>").append(escapeXml(run.text)).append("</a:t></a:r>")
            }
            body.append("</a:p>")
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"><p:cSld><p:spTree>$PPTX_GROUP_SHAPE<p:sp><p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="609600" y="457200"/><a:ext cx="10972800" cy="914400"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:noFill/><a:ln><a:noFill/></a:ln></p:spPr><p:txBody><a:bodyPr wrap="square"/><a:lstStyle/><a:p><a:r><a:rPr lang="fr-FR" sz="3200" b="1"/><a:t>${escapeXml(title)}</a:t></a:r></a:p></p:txBody></p:sp><p:sp><p:nvSpPr><p:cNvPr id="3" name="Content"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="609600" y="1600200"/><a:ext cx="10972800" cy="4800600"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:noFill/><a:ln><a:noFill/></a:ln></p:spPr><p:txBody><a:bodyPr wrap="square"/><a:lstStyle/>$body</p:txBody></p:sp></p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>"""
    }

    private fun buildOds(title: String, content: String, styledPages: List<String>? = null): ByteArray {
        val lines = exportLines(content, styledPages)
        val textStyles = mutableMapOf<PdfCharStyle, String>()
        val styleName = odfStyleName(textStyles)
        val rows = StringBuilder()
        rows.append("<table:table-row><table:table-cell office:value-type=\"string\"><text:p><text:span text:style-name=\"Title\">")
            .append(escapeXml(title)).append("</text:span></text:p></table:table-cell></table:table-row>")
        for (line in lines) {
            rows.append("<table:table-row><table:table-cell office:value-type=\"string\">")
                .append(odfParagraph(line, styleName))
                .append("</table:table-cell></table:table-row>")
        }
        val automaticStyles = odfAutomaticStyles(
            textStyles,
            titleProps = " fo:font-weight=\"bold\" fo:font-size=\"14pt\""
        )
        val contentXml = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0" xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0" office:version="1.2">$automaticStyles<office:body><office:spreadsheet><table:table table:name="Feuille1"><table:table-column table:number-columns-repeated="1"/>$rows</table:table></office:spreadsheet></office:body></office:document-content>"""
        return writeOdfPackage("application/vnd.oasis.opendocument.spreadsheet", contentXml)
    }

    private fun buildOdp(title: String, content: String, styledPages: List<String>? = null): ByteArray {
        val slides = slideSources(content, styledPages)
        val textStyles = mutableMapOf<PdfCharStyle, String>()
        val styleName = odfStyleName(textStyles)
        val pages = StringBuilder()
        slides.forEachIndexed { index, source ->
            val lines = slideLines(source, styledPages != null)
            val pageTitle = slideTitle(title, index, slides.size)
            pages.append("<draw:page draw:name=\"page${index + 1}\" draw:style-name=\"dp1\" draw:master-page-name=\"Default\">")
            pages.append("<draw:frame draw:style-name=\"gr1\" draw:layer=\"layout\" svg:x=\"1cm\" svg:y=\"1cm\" svg:width=\"26cm\" svg:height=\"2.5cm\"><draw:text-box><text:p><text:span text:style-name=\"Title\">")
                .append(escapeXml(pageTitle)).append("</text:span></text:p></draw:text-box></draw:frame>")
            pages.append("<draw:frame draw:style-name=\"gr1\" draw:layer=\"layout\" svg:x=\"1cm\" svg:y=\"4cm\" svg:width=\"26cm\" svg:height=\"10.5cm\"><draw:text-box>")
            for (line in lines) pages.append(odfParagraph(line, styleName))
            pages.append("</draw:text-box></draw:frame></draw:page>")
        }
        val automaticStyles = odfAutomaticStyles(
            textStyles,
            titleProps = " fo:font-weight=\"bold\" fo:font-size=\"24pt\""
        ) {
            append("<style:page-layout style:name=\"PM1\"><style:page-layout-properties fo:page-width=\"28cm\" fo:page-height=\"15.75cm\" style:print-orientation=\"landscape\"/></style:page-layout>")
            append("<style:style style:name=\"dp1\" style:family=\"drawing-page\"><style:drawing-page-properties draw:fill=\"solid\" draw:fill-color=\"#FFFFFF\"/></style:style>")
            append("<style:style style:name=\"gr1\" style:family=\"graphic\"><style:graphic-properties draw:stroke=\"none\" draw:fill=\"none\"/></style:style>")
        }
        val contentXml = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0" xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0" xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0" office:version="1.2">$automaticStyles<office:master-styles><style:master-page style:name="Default" style:page-layout-name="PM1"/></office:master-styles><office:body><office:presentation>$pages</office:presentation></office:body></office:document-content>"""
        return writeOdfPackage("application/vnd.oasis.opendocument.presentation", contentXml)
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

    /** Construit le PDF d'une note (titre, texte par page, dessins, images, vidéos YouTube et audios). */
    fun buildNotePdf(
        context: Context,
        title: String,
        pages: List<String>,
        inkPages: List<List<NoteInkStroke>>,
        imagePaths: List<String> = emptyList(),
        youTubeUrls: List<String> = emptyList(),
        inkAspects: Map<Int, Float> = emptyMap(),
        audioNames: List<String> = emptyList(),
        styledPages: List<String>? = null
    ): ByteArray = buildPdf(
        context,
        title.trim().ifEmpty { "Note" },
        pages.joinToString("\n\n"),
        pdfPages = pages,
        styledPages = styledPages,
        inkPages = inkPages,
        inkAspects = inkAspects,
        imagePaths = imagePaths,
        youTubeUrls = youTubeUrls,
        audioNames = audioNames
    )

    /** Nom lisible d'un audio joint, comme dans l'éditeur de note. */
    private fun audioLabel(context: Context, name: String, index: Int): String =
        if (name.startsWith("vocal_") && name.endsWith(".m4a")) {
            runCatching { context.getString(R.string.notes2_audio_item, index + 1) }
                .getOrDefault("Vocal ${index + 1}")
        } else {
            name.substringBeforeLast('.').ifBlank {
                runCatching { context.getString(R.string.notes2_audio_music_item, index + 1) }
                    .getOrDefault("Musique ${index + 1}")
            }
        }

    /** Durée d'un audio joint en millisecondes (0 si inconnue). */
    private fun audioDurationMs(context: Context, name: String): Long = runCatching {
        val file = java.io.File(StorageManager.noteAudioDir(context), name)
        if (!file.exists()) return@runCatching 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(0L)

    /** Durée lisible au format m:ss (par exemple 0:07 ou 2:05). */
    private fun formatAudioDuration(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
    }

    private data class PdfLink(val pageIndex: Int, val rect: RectF, val url: String)

    /** Télécharge la miniature publique YouTube (hqdefault.jpg). Retourne null hors ligne. */
    private fun downloadYouTubeThumbnail(videoId: String): Bitmap? = runCatching {
        val connection = (URL(youTubeThumbnailUrl(videoId)).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            connection.inputStream.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    total += read
                    if (total > 3_000_000) return@runCatching null
                    buffer.write(chunk, 0, read)
                }
                val bytes = buffer.toByteArray()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    /** Fin (index du ">>") du dictionnaire PDF qui commence à [start]. */
    private fun findPdfDictEnd(text: String, start: Int): Int? {
        if (!text.startsWith("<<", start)) return null
        var depth = 0
        var i = start
        while (i < text.length - 1) {
            if (text.startsWith("<<", i)) {
                depth++
                i += 2
                continue
            }
            if (text.startsWith(">>", i)) {
                depth--
                i += 2
                if (depth == 0) return i - 2
                continue
            }
            i++
        }
        return null
    }

    /**
     * Ajoute des liens cliquables (annotations /Link avec action /URI) aux pages du PDF.
     * PdfDocument ne crée pas de liens : on complète les objets Page et la table xref.
     */
    private fun addPdfLinks(pdf: ByteArray, links: List<PdfLink>, pageHeight: Float): ByteArray {
        if (links.isEmpty()) return pdf
        val text = String(pdf, Charsets.ISO_8859_1)
        val startxrefIndex = text.lastIndexOf("startxref")
        if (startxrefIndex < 0) return pdf
        val xrefPos = Regex("startxref\\s+(\\d+)").find(text, startxrefIndex)
            ?.groupValues?.get(1)?.toIntOrNull() ?: return pdf
        if (!text.startsWith("xref", xrefPos)) return pdf

        // Lit la table xref d'origine : numéro d'objet -> position dans le fichier.
        val offsets = mutableMapOf<Int, Int>()
        val ws = Regex("\\s+")
        var p = xrefPos + 4
        while (p < text.length) {
            while (p < text.length && text[p].isWhitespace()) p++
            if (text.startsWith("trailer", p)) break
            val lineEnd = text.indexOf('\n', p)
            if (lineEnd < 0) return pdf
            val header = text.substring(p, lineEnd).trim().split(ws)
            if (header.size < 2) return pdf
            val start = header[0].toIntOrNull() ?: return pdf
            val count = header[1].toIntOrNull() ?: return pdf
            p = lineEnd + 1
            for (i in 0 until count) {
                if (p + 20 > text.length) return pdf
                val parts = text.substring(p, p + 20).trim().split(ws)
                p += 20
                if (parts.size >= 3 && parts[2] == "n") {
                    val off = parts[0].toIntOrNull()
                    if (off != null) offsets[start + i] = off
                }
            }
        }

        val trailerIndex = text.indexOf("trailer", p)
        if (trailerIndex < 0) return pdf
        val dictStart = text.indexOf("<<", trailerIndex)
        if (dictStart < 0) return pdf
        val dictEnd = findPdfDictEnd(text, dictStart) ?: return pdf
        val trailer = text.substring(dictStart, dictEnd + 2)
        val size = Regex("/Size\\s+(\\d+)").find(trailer)?.groupValues?.get(1)?.toIntOrNull() ?: return pdf

        val sortedOffsets = offsets.values.distinct().sorted()
        fun originalObject(num: Int): String? {
            val off = offsets[num] ?: return null
            val index = sortedOffsets.binarySearch(off)
            val end = if (index >= 0 && index + 1 < sortedOffsets.size) sortedOffsets[index + 1] else xrefPos
            if (off < 0 || end > xrefPos || end <= off) return null
            return text.substring(off, end)
        }

        // Ordre des pages : liste /Kids de l'objet /Pages.
        var kids: List<Int>? = null
        for (num in offsets.keys.sorted()) {
            val obj = originalObject(num) ?: continue
            if (!Regex("/Type\\s*/Pages\\b").containsMatchIn(obj)) continue
            val match = Regex("/Kids\\s*\\[([^\\]]*)\\]").find(obj) ?: continue
            val list = Regex("(\\d+)\\s+\\d+\\s+R").findAll(match.groupValues[1])
                .mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
            if (list.isNotEmpty()) {
                kids = list
                break
            }
        }
        val pageObjects = kids ?: return pdf

        var nextObject = size
        val newObjects = mutableListOf<String>()
        val pageAnnots = mutableMapOf<Int, String>()
        links.groupBy { it.pageIndex }.forEach { (pageIndex, pageLinks) ->
            val pageObjNum = pageObjects.getOrNull(pageIndex) ?: return@forEach
            val refs = mutableListOf<String>()
            for (link in pageLinks) {
                val num = nextObject++
                val uri = link.url
                    .replace("\\", "\\\\")
                    .replace("(", "\\(")
                    .replace(")", "\\)")
                val rect = String.format(
                    Locale.US,
                    "%.2f %.2f %.2f %.2f",
                    link.rect.left,
                    pageHeight - link.rect.bottom,
                    link.rect.right,
                    pageHeight - link.rect.top
                )
                newObjects.add(
                    "$num 0 obj\n<</Type /Annot /Subtype /Link /Rect [$rect] /Border [0 0 0] /F 4 /A <</S /URI /URI ($uri)>>>>\nendobj\n"
                )
                refs.add("$num 0 R")
            }
            pageAnnots[pageObjNum] = refs.joinToString(" ")
        }
        if (newObjects.isEmpty()) return pdf

        val modified = mutableMapOf<Int, String>()
        pageAnnots.forEach { (num, refs) ->
            val original = originalObject(num) ?: return@forEach
            val match = Regex("/Type\\s*/Page\\b").find(original) ?: return@forEach
            val end = match.range.last + 1
            modified[num] = original.substring(0, end) + " /Annots [$refs]" + original.substring(end)
        }
        if (modified.isEmpty()) return pdf

        // Réécrit le fichier : objets d'origine (pages modifiées) + annotations, puis nouvelle xref.
        val out = StringBuilder(text.length + 2048)
        val firstOffset = sortedOffsets.firstOrNull() ?: return pdf
        out.append(text, 0, firstOffset)
        val newOffsets = IntArray(nextObject) { -1 }
        for (num in 1 until size) {
            val content = modified[num] ?: originalObject(num) ?: continue
            newOffsets[num] = out.length
            out.append(content)
            if (!content.endsWith("\n")) out.append('\n')
        }
        // Les annotations ont été numérotées à partir de size dans l'ordre de newObjects.
        var annotNum = size
        for (annot in newObjects) {
            newOffsets[annotNum++] = out.length
            out.append(annot)
        }
        val newXrefPos = out.length
        out.append("xref\n0 ").append(nextObject).append('\n')
        out.append("0000000000 65535 f \n")
        for (num in 1 until nextObject) {
            if (newOffsets[num] >= 0) {
                out.append(String.format(Locale.US, "%010d 00000 n \n", newOffsets[num]))
            } else {
                out.append("0000000000 65535 f \n")
            }
        }
        val newTrailer = Regex("/Size\\s+\\d+").replaceFirst(trailer, "/Size $nextObject")
        out.append("trailer\n").append(newTrailer)
            .append("\nstartxref\n").append(newXrefPos).append("\n%%EOF\n")
        return out.toString().toByteArray(Charsets.ISO_8859_1)
    }

    /** Décode une image jointe en la réduisant pour ne pas dépasser 1600 px de côté. */
    private fun decodePdfImage(path: String): Bitmap? = runCatching {
        val file = java.io.File(path)
        if (!file.exists()) return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(path, options)
    }.getOrNull()

    private const val PDF_INK_BITMAP_WIDTH = 1024

    /** Dessine les traits d'une page dans un bitmap (la gomme efface vraiment, comme dans l'éditeur). */
    private fun buildInkBitmap(strokes: List<NoteInkStroke>, width: Int, height: Int): Bitmap? {
        if (strokes.isEmpty() || width <= 0 || height <= 0) return null
        return runCatching {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val w = width.toFloat()
            val h = height.toFloat()
            for (s in strokes) {
                if (s.points.isEmpty()) continue
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (s.erase) android.graphics.Color.BLACK else s.color
                    strokeWidth = (s.width * w).coerceAtLeast(1f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    if (s.erase) {
                        style = Paint.Style.STROKE
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    } else if (s.points.size == 1) {
                        style = Paint.Style.FILL
                    } else {
                        style = Paint.Style.STROKE
                    }
                }
                if (s.points.size == 1) {
                    canvas.drawCircle(s.points[0].first * w, s.points[0].second * h, s.width * w / 2f, paint)
                    continue
                }
                val path = android.graphics.Path().apply {
                    moveTo(s.points[0].first * w, s.points[0].second * h)
                    for (i in 1 until s.points.size) {
                        lineTo(s.points[i].first * w, s.points[i].second * h)
                    }
                }
                canvas.drawPath(path, paint)
            }
            bitmap
        }.getOrNull()
    }

    private fun drawInk(
        canvas: Canvas,
        strokes: List<NoteInkStroke>,
        left: Float,
        top: Float,
        width: Float,
        height: Float
    ) {
        val bitmapWidth = PDF_INK_BITMAP_WIDTH
        val bitmapHeight = (bitmapWidth * height / width).toInt().coerceAtLeast(1)
        val bitmap = buildInkBitmap(strokes, bitmapWidth, bitmapHeight) ?: return
        val dest = android.graphics.RectF(left, top, left + width, top + height)
        canvas.drawBitmap(bitmap, null, dest, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        bitmap.recycle()
    }

    private fun buildPdf(
        context: Context,
        title: String,
        content: String,
        pdfPages: List<String>? = null,
        styledPages: List<String>? = null,
        inkPages: List<List<NoteInkStroke>> = emptyList(),
        inkAspects: Map<Int, Float> = emptyMap(),
        imagePaths: List<String> = emptyList(),
        youTubeUrls: List<String> = emptyList(),
        audioNames: List<String> = emptyList()
    ): ByteArray {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val maxWidth = pageWidth - 2 * margin
        val notePages = pdfPages?.takeIf { it.isNotEmpty() } ?: listOf(content)
        val hasInk = inkPages.any { it.isNotEmpty() }
        val allText = notePages.joinToString("\n")
        // Si le texte contient des runes Orkhon, le PDF utilise la police Noto Sans Old Turkic.
        val runeFont = runCatching {
            ResourcesCompat.getFont(context, R.font.noto_sans_old_turkic)
        }.getOrNull()
        val titleTypeface = if (OrkhonRunes.containsOrkhon(title) && runeFont != null) {
            Typeface.create(runeFont, Typeface.BOLD)
        } else {
            Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val bodyTypeface = if (OrkhonRunes.containsOrkhon(allText) && runeFont != null) {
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
        val richDocs = styledPages?.takeIf { it.isNotEmpty() }?.map { RichText.parse(it) }
        val richPaintCache = mutableMapOf<PdfCharStyle, Paint>()
        fun richPaint(style: PdfCharStyle): Paint = richPaintCache.getOrPut(style) {
            val typeStyle = when {
                style.bold && style.italic -> Typeface.BOLD_ITALIC
                style.bold -> Typeface.BOLD
                style.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            val typeface = if (typeStyle == Typeface.NORMAL) bodyTypeface else Typeface.create(bodyTypeface, typeStyle)
            Paint(bodyPaint).apply {
                this.typeface = typeface
                color = style.color
                isUnderlineText = style.underline
            }
        }
        fun richWidth(chars: List<PdfStyledChar>): Float {
            var width = 0f
            for (run in styledRuns(chars)) width += richPaint(run.style).measureText(run.text)
            return width
        }
        fun layoutRich(doc: RichDocument): List<List<PdfStyledChar>> {
            val result = mutableListOf<List<PdfStyledChar>>()
            for (paragraph in splitPdfParagraphs(richStyledChars(doc))) {
                if (paragraph.all { it.ch.isWhitespace() }) {
                    result.add(emptyList())
                    continue
                }
                var line = mutableListOf<PdfStyledChar>()
                for (word in splitPdfWords(paragraph)) {
                    val spaceStyle = word.firstOrNull()?.style ?: PdfCharStyle()
                    val candidate = if (line.isEmpty()) word else line + PdfStyledChar(' ', spaceStyle) + word
                    if (richWidth(candidate) <= maxWidth) {
                        line = candidate.toMutableList()
                    } else {
                        if (line.isNotEmpty()) {
                            result.add(line)
                            line = mutableListOf()
                        }
                        if (richWidth(word) <= maxWidth) {
                            line = word.toMutableList()
                        } else {
                            var remaining = word
                            while (remaining.isNotEmpty() && richWidth(remaining) > maxWidth) {
                                var cut = remaining.size - 1
                                while (cut > 1 && richWidth(remaining.subList(0, cut)) > maxWidth) cut--
                                if (cut < 1) cut = 1
                                result.add(remaining.subList(0, cut).toList())
                                remaining = remaining.subList(cut, remaining.size)
                            }
                            line = remaining.toMutableList()
                        }
                    }
                }
                if (line.isNotEmpty()) result.add(line)
            }
            return result
        }
        val titleLines = wrapText(title, titlePaint, maxWidth)

        val pageLinks = mutableListOf<PdfLink>()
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
        fun newPdfPage() {
            document.finishPage(page)
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            y = margin + bodyPaint.textSize
        }
        fun drawBodyLines(lines: List<String>) {
            for (line in lines) {
                if (y + bodyLineHeight > pageHeight - margin) newPdfPage()
                if (line.isNotEmpty()) canvas.drawText(line, margin, y, bodyPaint)
                y += bodyLineHeight
            }
        }
        fun drawRichLine(line: List<PdfStyledChar>, baseline: Float) {
            var x = margin
            for (run in styledRuns(line)) {
                val paint = richPaint(run.style)
                canvas.drawText(run.text, x, baseline, paint)
                x += paint.measureText(run.text)
            }
        }
        fun drawRichLines(lines: List<List<PdfStyledChar>>) {
            for (line in lines) {
                if (y + bodyLineHeight > pageHeight - margin) newPdfPage()
                if (line.isNotEmpty()) drawRichLine(line, y)
                y += bodyLineHeight
            }
        }

        if (!hasInk) {
            // Sans dessin : le texte reste identique à l'export PDF classique.
            if (richDocs != null) {
                val richLines = mutableListOf<List<PdfStyledChar>>()
                richDocs.forEachIndexed { index, doc ->
                    if (index > 0) richLines.add(emptyList())
                    richLines.addAll(layoutRich(doc))
                }
                drawRichLines(richLines)
            } else {
                drawBodyLines(wrapText(notePages.joinToString("\n\n"), bodyPaint, maxWidth))
            }
        } else {
            val maxInkHeight = pageHeight - 2 * margin
            notePages.forEachIndexed { index, pageText ->
                val strokes = inkPages.getOrNull(index).orEmpty()
                val richLines = richDocs?.getOrNull(index)?.let { layoutRich(it) }
                val plainLines = if (richLines == null) wrapText(pageText, bodyPaint, maxWidth) else emptyList()
                val textHeight = (richLines?.size ?: plainLines.size) * bodyLineHeight
                // Le dessin garde la proportion largeur/hauteur de la zone de dessin de l'écran.
                val rawAspect = inkAspects[index] ?: NOTE_INK_LEGACY_ASPECT
                val aspect = if (rawAspect.isFinite() && rawAspect > 0f) rawAspect else NOTE_INK_LEGACY_ASPECT
                var inkWidth = maxWidth
                var inkHeight = maxWidth / aspect
                if (inkHeight > maxInkHeight) {
                    inkWidth *= maxInkHeight / inkHeight
                    inkHeight = maxInkHeight
                }
                val inkLeft = margin + (maxWidth - inkWidth) / 2f
                val inkBlockHeight = if (strokes.isNotEmpty()) inkHeight + 8f else 0f
                // Chaque page de la note commence sur une nouvelle page PDF : son dessin
                // reste ainsi avec son texte et ne passe jamais sous le texte de la page suivante.
                if (index > 0) {
                    newPdfPage()
                } else if (
                    y + textHeight + inkBlockHeight > pageHeight - margin &&
                    margin + bodyPaint.textSize + textHeight + inkBlockHeight <= pageHeight - margin
                ) {
                    newPdfPage()
                }
                if (richLines != null) drawRichLines(richLines) else drawBodyLines(plainLines)
                if (strokes.isNotEmpty()) {
                    if (y + inkHeight > pageHeight - margin) newPdfPage()
                    drawInk(canvas, strokes, inkLeft, y, inkWidth, inkHeight)
                    y += inkHeight + 8f
                }
            }
        }

        // Images jointes à la note : ajoutées à la suite du texte et des dessins.
        if (imagePaths.isNotEmpty()) {
            val maxImageHeight = 360f
            var firstImage = true
            for (path in imagePaths) {
                val bitmap = decodePdfImage(path) ?: continue
                val scale = minOf(maxWidth / bitmap.width, maxImageHeight / bitmap.height)
                val drawWidth = bitmap.width * scale
                val drawHeight = bitmap.height * scale
                if (y + drawHeight + 10f > pageHeight - margin) {
                    newPdfPage()
                } else if (firstImage) {
                    y += 10f
                }
                firstImage = false
                val left = margin + (maxWidth - drawWidth) / 2f
                canvas.drawBitmap(
                    bitmap,
                    null,
                    android.graphics.RectF(left, y, left + drawWidth, y + drawHeight),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )
                bitmap.recycle()
                y += drawHeight + 10f
            }
        }

        // Vidéos YouTube : miniature (affiche) et lien, tous les deux cliquables dans le PDF.
        val videos = youTubeUrls.mapNotNull { raw ->
            val id = youTubeVideoId(raw) ?: return@mapNotNull null
            youTubeWatchUrl(id) to id
        }.distinctBy { it.first }
        if (videos.isNotEmpty()) {
            val videoLabelPaint = Paint().apply {
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textSize = 13f
                isAntiAlias = true
                color = android.graphics.Color.BLACK
            }
            val videoLinkPaint = Paint().apply {
                typeface = Typeface.SERIF
                textSize = 10f
                isAntiAlias = true
                color = 0xFF1A4FA8.toInt()
                isUnderlineText = true
            }
            val videoLabel = runCatching { context.getString(R.string.notes2_youtube_label) }
                .getOrDefault("Vidéos YouTube")
            val thumbWidth = 240f
            val thumbHeight = thumbWidth * 9f / 16f
            if (y + 14f + videoLabelPaint.textSize + 8f + thumbHeight + 18f > pageHeight - margin) {
                newPdfPage()
            } else {
                y += 14f
            }
            canvas.drawText(videoLabel, margin, y + videoLabelPaint.textSize, videoLabelPaint)
            y += videoLabelPaint.textSize + 10f
            for ((watchUrl, videoId) in videos) {
                if (y + thumbHeight + videoLinkPaint.textSize + 16f > pageHeight - margin) newPdfPage()
                val top = y
                val dest = RectF(margin, top, margin + thumbWidth, top + thumbHeight)
                val thumb = downloadYouTubeThumbnail(videoId)
                if (thumb != null) {
                    // Cadrage centré au format 16:9 (la miniature hqdefault est en 4:3).
                    val srcRatio = thumb.width.toFloat() / thumb.height.coerceAtLeast(1)
                    val targetRatio = 16f / 9f
                    val src = if (srcRatio < targetRatio) {
                        val cropHeight = (thumb.width / targetRatio).toInt().coerceAtLeast(1)
                        val cropTop = ((thumb.height - cropHeight) / 2).coerceAtLeast(0)
                        android.graphics.Rect(0, cropTop, thumb.width, cropTop + cropHeight)
                    } else {
                        val cropWidth = (thumb.height * targetRatio).toInt().coerceAtLeast(1)
                        val cropLeft = ((thumb.width - cropWidth) / 2).coerceAtLeast(0)
                        android.graphics.Rect(cropLeft, 0, cropLeft + cropWidth, thumb.height)
                    }
                    canvas.drawBitmap(thumb, src, dest, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    thumb.recycle()
                } else {
                    // Hors ligne : fond sombre à la place de la miniature.
                    val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF232323.toInt() }
                    canvas.drawRoundRect(dest, 6f, 6f, boxPaint)
                }
                // Bouton lecture au centre de la miniature.
                val cx = dest.centerX()
                val cy = dest.centerY()
                val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8C000000.toInt() }
                canvas.drawCircle(cx, cy, 17f, circlePaint)
                val playPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
                val triangle = android.graphics.Path().apply {
                    moveTo(cx - 6f, cy - 10f)
                    lineTo(cx + 11f, cy)
                    lineTo(cx - 6f, cy + 10f)
                    close()
                }
                canvas.drawPath(triangle, playPaint)
                pageLinks.add(PdfLink(pageNumber - 1, RectF(dest), watchUrl))
                y += thumbHeight + 6f
                canvas.drawText(watchUrl, margin, y + videoLinkPaint.textSize, videoLinkPaint)
                val linkWidth = videoLinkPaint.measureText(watchUrl)
                pageLinks.add(
                    PdfLink(
                        pageNumber - 1,
                        RectF(margin, y, margin + linkWidth, y + videoLinkPaint.textSize + 2f),
                        watchUrl
                    )
                )
                y += videoLinkPaint.textSize + 12f
            }
        }

        // Vocaux et musiques : liste des fichiers audio joints à la note.
        if (audioNames.isNotEmpty()) {
            val audioLabelPaint = Paint().apply {
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textSize = 13f
                isAntiAlias = true
                color = android.graphics.Color.BLACK
            }
            val audioItemPaint = Paint().apply {
                typeface = Typeface.SERIF
                textSize = 11f
                isAntiAlias = true
                color = android.graphics.Color.BLACK
            }
            val audioLabel = runCatching { context.getString(R.string.notes2_audio_label) }
                .getOrDefault("Vocaux et musique")
            val headingHeight = audioLabelPaint.textSize + 8f
            if (y + 14f + headingHeight + audioItemPaint.textSize + 6f > pageHeight - margin) {
                newPdfPage()
            } else {
                y += 14f
            }
            canvas.drawText(audioLabel, margin, y + audioLabelPaint.textSize, audioLabelPaint)
            y += headingHeight
            audioNames.forEachIndexed { index, name ->
                val label = audioLabel(context, name, index)
                val duration = audioDurationMs(context, name)
                val item = if (duration > 0L) {
                    "$label — ${formatAudioDuration(duration)}"
                } else {
                    label
                }
                for (line in wrapText(item, audioItemPaint, maxWidth)) {
                    if (y + audioItemPaint.textSize + 6f > pageHeight - margin) newPdfPage()
                    if (line.isNotEmpty()) {
                        canvas.drawText(line, margin, y + audioItemPaint.textSize, audioItemPaint)
                    }
                    y += audioItemPaint.textSize + 6f
                }
                y += 3f
            }
        }
        document.finishPage(page)

        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return addPdfLinks(out.toByteArray(), pageLinks, pageHeight.toFloat())
    }
}
