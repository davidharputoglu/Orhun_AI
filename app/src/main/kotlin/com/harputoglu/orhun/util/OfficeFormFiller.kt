package com.harputoglu.orhun.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Remplissage de modèles de documents réels :
 * - DOCX : remplace les champs {{nom}} / [nom] dans `word/document.xml` ;
 * - ODT : remplace les champs dans `content.xml` ;
 * - TXT, Markdown et HTML : remplacement direct dans le texte.
 * Les champs doivent être saisis dans un même bloc de texte (cas courant dans Word/Writer).
 * Les formulaires PDF et Cerfa ne sont pas modifiables par ce module.
 */
object OfficeFormFiller {

    private val braceRegex = Regex("\\{\\{\\s*([^{}]+?)\\s*\\}\\}")
    private val bracketRegex = Regex("\\[\\s*([^\\[\\]]+?)\\s*\\]")
    private val supported = setOf("docx", "odt", "txt", "html", "htm", "md", "markdown")

    fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").trim().lowercase()

    fun isSupported(fileName: String): Boolean = extensionOf(fileName) in supported

    fun isPdf(fileName: String): Boolean = extensionOf(fileName) == "pdf" ||
        fileName.lowercase().endsWith(".cerfa.pdf")

    fun isZipOffice(fileName: String): Boolean =
        extensionOf(fileName) == "docx" || extensionOf(fileName) == "odt"

    fun isHtml(fileName: String): Boolean = extensionOf(fileName) in setOf("html", "htm")

    fun mimeType(fileName: String): String = when (extensionOf(fileName)) {
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "html", "htm" -> "text/html"
        "md", "markdown" -> "text/markdown"
        else -> "text/plain"
    }

    /** Échappe une valeur pour du XML ou du HTML. */
    fun xmlEscape(value: String): String = buildString(value.length + 16) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    /** Décode les entités XML/HTML courantes. */
    fun xmlUnescape(text: String): String {
        var out = text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        out = Regex("&#([0-9]+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        return out
    }

    /** Remplace les champs d'un XML (DOCX/ODT) par les valeurs échappées. */
    fun replaceInXml(xml: String, answers: Map<String, String>): String {
        val escaped = HashMap<String, String>()
        answers.forEach { (key, value) -> escaped[key.trim().lowercase()] = xmlEscape(value) }
        var out = braceRegex.replace(xml) { m ->
            escaped[m.groupValues[1].trim().lowercase()] ?: m.value
        }
        out = bracketRegex.replace(out) { m ->
            escaped[m.groupValues[1].trim().lowercase()] ?: m.value
        }
        return out
    }

    /** Remplace les champs dans un texte brut, Markdown ou HTML. */
    fun replaceInText(text: String, answers: Map<String, String>, html: Boolean): String {
        val prepared = if (html) answers.mapValues { (_, value) -> xmlEscape(value) } else answers
        return FormFiller.fill(text, prepared)
    }

    /** Extrait le texte lisible d'un XML DOCX/ODT pour détecter les champs. */
    fun extractTextFromXml(xml: String): String {
        var text = xml
            .replace(Regex("</(?:w:p|text:p|text:h|w:tr)>"), "\n")
            .replace(Regex("<w:tab\\s*/>"), " ")
            .replace(Regex("<(?:w:br|text:line-break)\\s*/>"), "\n")
            .replace(Regex("<[^>]+>"), "")
        text = xmlUnescape(text)
        return text.lines().joinToString("\n") { it.trim() }.trim()
    }

    private fun readAll(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull()

    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) {
                            val name = cursor.getString(index)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        val ext = when {
            mime.contains("wordprocessingml") -> "docx"
            mime.contains("opendocument.text") -> "odt"
            mime.contains("html") -> "html"
            mime.contains("pdf") -> "pdf"
            mime.startsWith("text/") -> "txt"
            else -> "txt"
        }
        return "${uri.lastPathSegment ?: "modele"}.$ext"
    }

    /** Lit le modèle et renvoie son texte lisible (pour trouver les champs). */
    fun readTemplateText(context: Context, uri: Uri): String? {
        val name = displayName(context, uri)
        if (!isSupported(name)) return null
        val bytes = readAll(context, uri) ?: return null
        return runCatching {
            if (isZipOffice(name)) {
                val target = if (extensionOf(name) == "docx") "word/document.xml" else "content.xml"
                ZipInputStream(bytes.inputStream()).use { zip ->
                    var entry = zip.nextEntry
                    var found: String? = null
                    while (entry != null) {
                        if (entry.name == target) {
                            found = extractTextFromXml(zip.readBytes().toString(Charsets.UTF_8))
                            break
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                    found
                }
            } else {
                val text = bytes.toString(Charsets.UTF_8)
                if (isHtml(name)) {
                    text.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                        .replace(Regex("<[^>]+>"), "")
                        .let { xmlUnescape(it) }
                } else {
                    text
                }
            }
        }.getOrNull()
    }

    /**
     * Remplit un modèle et renvoie les octets du fichier résultat.
     * DOCX/ODT : réécrit l'archive en conservant toutes les autres entrées.
     * TXT/MD/HTML : remplacement direct.
     */
    fun fillDocument(
        context: Context,
        uri: Uri,
        displayName: String,
        answers: Map<String, String>
    ): ByteArray? {
        if (!isSupported(displayName)) return null
        val bytes = readAll(context, uri) ?: return null
        return runCatching {
            if (isZipOffice(displayName)) {
                val target = if (extensionOf(displayName) == "docx") "word/document.xml" else "content.xml"
                val out = ByteArrayOutputStream()
                ZipInputStream(bytes.inputStream()).use { zip ->
                    ZipOutputStream(out).use { zos ->
                        var entry: ZipEntry? = zip.nextEntry
                        while (entry != null) {
                            val name = entry.name
                            val data = zip.readBytes()
                            val result = if (name == target) {
                                replaceInXml(data.toString(Charsets.UTF_8), answers)
                                    .toByteArray(Charsets.UTF_8)
                            } else {
                                data
                            }
                            zos.putNextEntry(ZipEntry(name))
                            zos.write(result)
                            zos.closeEntry()
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                        zos.finish()
                    }
                }
                out.toByteArray()
            } else {
                val text = bytes.toString(Charsets.UTF_8)
                replaceInText(text, answers, isHtml(displayName)).toByteArray(Charsets.UTF_8)
            }
        }.getOrNull()
    }
}
