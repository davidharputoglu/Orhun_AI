package com.harputoglu.orhun.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Informations lisibles sur un formulaire PDF (Cerfa inclus). */
data class PdfFormInfo(
    val fields: List<String> = emptyList(),
    val hasAcroForm: Boolean = false,
    val protectedPdf: Boolean = false,
    val readError: Boolean = false
)

/**
 * Remplissage de modèles de documents réels :
 * - DOCX : remplace les champs {{nom}} / [nom] dans `word/document.xml` ;
 * - ODT : remplace les champs dans `content.xml` ;
 * - TXT, Markdown, HTML, RTF, CSV, JSON et XML : remplacement direct dans le texte
 *   avec l'échappement adapté au format ;
 * - PDF et Cerfa : remplit les champs AcroForm (PDFBox-Android, 100 % local).
 * Les champs doivent être saisis dans un même bloc de texte (cas courant dans Word/Writer).
 */
object OfficeFormFiller {

    private val braceRegex = Regex("\\{\\{\\s*([^{}]+?)\\s*\\}\\}")
    private val bracketRegex = Regex("\\[\\s*([^\\[\\]]+?)\\s*\\]")
    private val supported = setOf(
        "docx", "odt", "txt", "html", "htm", "md", "markdown",
        "rtf", "csv", "json", "xml", "pdf"
    )
    fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)

    fun isSupported(fileName: String): Boolean = extensionOf(fileName) in supported

    fun isPdf(fileName: String): Boolean = extensionOf(fileName) == "pdf" ||
        fileName.lowercase(Locale.ROOT).endsWith(".cerfa.pdf")

    fun isZipOffice(fileName: String): Boolean =
        extensionOf(fileName) == "docx" || extensionOf(fileName) == "odt"

    fun isHtml(fileName: String): Boolean = extensionOf(fileName) in setOf("html", "htm")

    /** Formats texte pouvant être affichés et modifiés dans la zone de modèle. */
    fun isTextTemplate(fileName: String): Boolean =
        extensionOf(fileName) in supported && !isPdf(fileName)

    fun mimeType(fileName: String): String = when (extensionOf(fileName)) {
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "html", "htm" -> "text/html"
        "md", "markdown" -> "text/markdown"
        "rtf" -> "application/rtf"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "pdf" -> "application/pdf"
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

    /** Échappe une valeur pour une chaîne JSON (guillemets, antislashs et contrôles). */
    fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }

    /** Échappe une cellule CSV (RFC 4180) : guillemets doublés et cellule citée si besoin. */
    fun escapeCsv(value: String): String =
        if (value.any { it == ',' || it == ';' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    /** Échappe une valeur pour RTF (antislash, accolades, sauts de ligne et caractères non ASCII). */
    fun escapeRtf(value: String): String = buildString(value.length + 16) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '{' -> append("\\{")
                '}' -> append("\\}")
                '\n' -> append("\\par ")
                '\r' -> Unit
                '\t' -> append("\\tab ")
                else -> if (ch.code < 128) append(ch) else append("\\u${ch.code}?")
            }
        }
    }

    /** Remplace les champs d'un XML (DOCX/ODT) par les valeurs échappées. */
    fun replaceInXml(xml: String, answers: Map<String, String>): String {
        val escaped = HashMap<String, String>()
        answers.forEach { (key, value) -> escaped[key.trim().lowercase(Locale.ROOT)] = xmlEscape(value) }
        return replaceFields(xml) { key -> escaped[key.trim().lowercase(Locale.ROOT)] }
    }

    /** Remplace les champs d'un JSON en échappant les valeurs pour JSON. */
    fun replaceInJson(json: String, answers: Map<String, String>): String {
        val escaped = HashMap<String, String>()
        answers.forEach { (key, value) -> escaped[key.trim().lowercase(Locale.ROOT)] = escapeJson(value) }
        return replaceFields(json) { key -> escaped[key.trim().lowercase(Locale.ROOT)] }
    }

    /** Remplace les champs d'un CSV en échappant les cellules selon RFC 4180. */
    fun replaceInCsv(csv: String, answers: Map<String, String>): String {
        val escaped = HashMap<String, String>()
        answers.forEach { (key, value) -> escaped[key.trim().lowercase(Locale.ROOT)] = escapeCsv(value) }
        return replaceFields(csv) { key -> escaped[key.trim().lowercase(Locale.ROOT)] }
    }

    /** Remplace les champs d'un RTF en échappant les valeurs pour RTF. */
    fun replaceInRtf(rtf: String, answers: Map<String, String>): String {
        val escaped = HashMap<String, String>()
        answers.forEach { (key, value) -> escaped[key.trim().lowercase(Locale.ROOT)] = escapeRtf(value) }
        return replaceFields(rtf) { key -> escaped[key.trim().lowercase(Locale.ROOT)] }
    }

    /** Remplace les champs dans un texte brut, Markdown ou HTML. */
    fun replaceInText(text: String, answers: Map<String, String>, html: Boolean): String {
        val prepared = if (html) answers.mapValues { (_, value) -> xmlEscape(value) } else answers
        return FormFiller.fill(text, prepared)
    }

    /** Remplacement générique des champs {{...}} et [...], avec valeurs déjà échappées. */
    private fun replaceFields(text: String, lookup: (String) -> String?): String {
        var out = braceRegex.replace(text) { m -> lookup(m.groupValues[1]) ?: m.value }
        out = bracketRegex.replace(out) { m -> lookup(m.groupValues[1]) ?: m.value }
        return out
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

    /** Normalise un nom de champ pour rapprocher un libellé PDF d'une réponse. */
    fun normalizeFieldName(raw: String): String {
        val plain = java.text.Normalizer.normalize(raw.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ı', 'i')
            .replace('ß', 's')
        return plain.replace(Regex("[^a-z0-9]+"), "")
    }

    /**
     * Cherche la réponse correspondant à un champ PDF : d'abord le nom exact, puis une
     * correspondance normalisée (accents, espaces, tirets et soulignés ignorés).
     */
    fun answerForField(aliases: List<String>, answers: Map<String, String>): String? {
        for (alias in aliases) {
            val clean = alias.trim()
            if (clean.isEmpty()) continue
            answers[clean]?.let { return it }
            val exact = answers.entries.firstOrNull { it.key.trim().equals(clean, ignoreCase = true) }
            if (exact != null) return exact.value
        }
        val normalized = answers.entries.associate { (key, value) ->
            normalizeFieldName(key) to value
        }
        for (alias in aliases) {
            val n = normalizeFieldName(alias)
            if (n.isNotEmpty() && normalized.containsKey(n)) return normalized[n]
        }
        // Dernier recours : ignorer les petits mots de liaison (« Date de naissance » = « date_naissance »).
        val loose = answers.entries.associate { (key, value) -> looseFieldName(key) to value }
        for (alias in aliases) {
            val n = looseFieldName(alias)
            if (n.isNotEmpty() && loose.containsKey(n)) return loose[n]
        }
        return null
    }

    private fun looseFieldName(raw: String): String {
        val plain = java.text.Normalizer.normalize(raw.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ı', 'i')
            .replace('ß', 's')
        val stop = setOf("de", "du", "des", "d", "la", "le", "les", "l", "the", "of", "for", "ve")
        return plain.split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() && it !in stop }
            .joinToString("")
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
            mime.contains("rtf") -> "rtf"
            mime == "text/csv" -> "csv"
            mime.contains("json") -> "json"
            mime.contains("xml") -> "xml"
            mime.contains("pdf") -> "pdf"
            mime.startsWith("text/") -> "txt"
            else -> "txt"
        }
        return "${uri.lastPathSegment ?: "modele"}.$ext"
    }

    private fun initPdfBox(context: Context) {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
    }

    private fun allFields(acroForm: PDAcroForm): List<PDField> =
        runCatching { acroForm.fields }.getOrDefault(emptyList())

    private fun aliasesOf(field: PDField, key: String): List<String> = buildList {
        add(key)
        runCatching { field.fullyQualifiedName }.getOrNull()?.takeIf { it.isNotBlank() }?.let { add(it) }
        runCatching { field.partialName }.getOrNull()?.takeIf { it.isNotBlank() }?.let { add(it) }
        runCatching { field.alternateFieldName }.getOrNull()?.takeIf { it.isNotBlank() }?.let { add(it) }
        runCatching { field.mappingName }.getOrNull()?.takeIf { it.isNotBlank() }?.let { add(it) }
    }.distinct()

    private fun fieldKey(field: PDField, index: Int): String {
        val full = runCatching { field.fullyQualifiedName }.getOrNull()?.trim().orEmpty()
        if (full.isNotEmpty()) return full
        val partial = runCatching { field.partialName }.getOrNull()?.trim().orEmpty()
        if (partial.isNotEmpty()) return partial
        val alt = runCatching { field.alternateFieldName }.getOrNull()?.trim().orEmpty()
        if (alt.isNotEmpty()) return alt
        return "champ_${index + 1}"
    }

    /** Lit les informations du formulaire PDF sans le modifier. */
    fun readPdfFormInfo(context: Context, uri: Uri): PdfFormInfo {
        val bytes = readAll(context, uri) ?: return PdfFormInfo(readError = true)
        initPdfBox(context)
        return try {
            PDDocument.load(bytes).use { doc ->
                if (doc.isEncrypted) {
                    return PdfFormInfo(protectedPdf = true)
                }
                val acro = doc.documentCatalog.acroForm
                if (acro == null) {
                    PdfFormInfo(hasAcroForm = false)
                } else {
                    val names = allFields(acro).mapIndexed { index, field -> fieldKey(field, index) }.distinct()
                    PdfFormInfo(fields = names, hasAcroForm = true)
                }
            }
        } catch (e: InvalidPasswordException) {
            PdfFormInfo(protectedPdf = true)
        } catch (e: Exception) {
            PdfFormInfo(readError = true)
        }
    }

    /** Noms des champs remplissables d'un PDF / Cerfa (liste vide si aucun ou si protégé). */
    fun extractPdfFields(context: Context, uri: Uri): List<String> = readPdfFormInfo(context, uri).fields

    /** Lit le modèle et renvoie son texte lisible (ou la liste des champs pour un PDF). */
    fun readTemplateText(context: Context, uri: Uri): String? {
        val name = displayName(context, uri)
        if (!isSupported(name)) return null
        if (isPdf(name)) {
            val info = readPdfFormInfo(context, uri)
            if (info.protectedPdf || info.readError) return null
            return info.fields.joinToString("\n")
        }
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

    /** Remplit un PDF / Cerfa en mémoire. Retourne null si protégé, sans champs ou en cas d'échec. */
    fun fillPdfBytes(context: Context, bytes: ByteArray, answers: Map<String, String>): ByteArray? {
        initPdfBox(context)
        return try {
            PDDocument.load(bytes).use { doc ->
                if (doc.isEncrypted) return null
                val acro = doc.documentCatalog.acroForm ?: return null
                val fields = allFields(acro)
                if (fields.isEmpty()) return null
                var changed = false
                fields.forEachIndexed { index, field ->
                    val key = fieldKey(field, index)
                    val value = answerForField(aliasesOf(field, key), answers) ?: return@forEachIndexed
                    if (value.isEmpty()) return@forEachIndexed
                    if (runCatching { field.isReadOnly }.getOrDefault(false)) return@forEachIndexed
                    val ok = runCatching { field.setValue(value) }.isSuccess
                    if (ok) changed = true
                }
                if (!changed) return null
                runCatching { acro.setNeedAppearances(true) }
                val out = ByteArrayOutputStream()
                doc.save(out)
                out.toByteArray()
            }
        } catch (e: InvalidPasswordException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    /** Remplit un PDF / Cerfa choisi via [uri]. */
    fun fillPdfDocument(context: Context, uri: Uri, answers: Map<String, String>): ByteArray? {
        val bytes = readAll(context, uri) ?: return null
        return fillPdfBytes(context, bytes, answers)
    }

    /**
     * Remplit un modèle et renvoie les octets du fichier résultat.
     * DOCX/ODT : réécrit l'archive en conservant toutes les autres entrées.
     * PDF/Cerfa : champs AcroForm. TXT/MD/HTML/RTF/CSV/JSON/XML : remplacement direct.
     */
    fun fillDocument(
        context: Context,
        uri: Uri,
        displayName: String,
        answers: Map<String, String>
    ): ByteArray? {
        if (!isSupported(displayName)) return null
        if (isPdf(displayName)) return fillPdfDocument(context, uri, answers)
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
                when (extensionOf(displayName)) {
                    "html", "htm" -> replaceInText(text, answers, html = true)
                    "json" -> replaceInJson(text, answers)
                    "csv" -> replaceInCsv(text, answers)
                    "rtf" -> replaceInRtf(text, answers)
                    "xml" -> replaceInXml(text, answers)
                    else -> replaceInText(text, answers, html = false)
                }.toByteArray(Charsets.UTF_8)
            }
        }.getOrNull()
    }
}
