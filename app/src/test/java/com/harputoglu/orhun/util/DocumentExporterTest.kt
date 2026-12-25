package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class DocumentExporterTest {

    private val title = "Lettre à la mairie"
    private val content = "Bonjour,\n\nVoici \"ma\" demande & merci.\n\nCordialement."

    @Test
    fun fileName_sanitizesForbiddenCharacters() {
        assertEquals("Lettre à la mairie.txt", DocumentExporter.fileName(title, ExportFormat.TXT))
        assertEquals("a_b_c.pdf", DocumentExporter.fileName("a/b:c", ExportFormat.PDF))
        assertEquals("document.md", DocumentExporter.fileName("   ", ExportFormat.MD))
    }

    @Test
    fun textFormats_containTitleAndContent() {
        val txt = String(DocumentExporter.buildBytes(ExportFormat.TXT, title, content))
        assertTrue(txt.contains(title))
        assertTrue(txt.contains("Cordialement."))

        val md = String(DocumentExporter.buildBytes(ExportFormat.MD, title, content))
        assertTrue(md.startsWith("# $title"))

        val html = String(DocumentExporter.buildBytes(ExportFormat.HTML, title, content))
        assertTrue(html.contains("<h1>$title</h1>"))
        assertTrue(html.contains("&amp;"))
        assertTrue(html.contains("&quot;ma&quot;"))

        val csv = String(DocumentExporter.buildBytes(ExportFormat.CSV, title, content))
        assertTrue(csv.contains("champ,valeur"))
        assertTrue(csv.contains("\"\"ma\"\""))

        val json = String(DocumentExporter.buildBytes(ExportFormat.JSON, title, content))
        assertTrue(json.contains("\"title\": \"$title\""))
        assertTrue(json.contains("\\\"ma\\\""))
        assertTrue(json.contains("\\n"))

        val rtf = String(DocumentExporter.buildBytes(ExportFormat.RTF, title, content))
        assertTrue(rtf.startsWith("{\\rtf1"))
        assertTrue(rtf.contains("\\par"))
    }

    private fun zipEntries(bytes: ByteArray): Map<String, String> {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                entry = zip.nextEntry
            }
        }
        return entries
    }

    @Test
    fun docx_isAValidZipWithDocumentXml() {
        val entries = zipEntries(DocumentExporter.buildBytes(ExportFormat.DOCX, title, content))
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        val doc = entries["word/document.xml"] ?: ""
        assertTrue(doc.contains(title))
        assertTrue(doc.contains("Cordialement."))
        assertTrue(doc.contains("&amp;"))
    }

    @Test
    fun odt_isAValidZipWithContentXml() {
        val entries = zipEntries(DocumentExporter.buildBytes(ExportFormat.ODT, title, content))
        assertEquals("application/vnd.oasis.opendocument.text", entries["mimetype"])
        assertTrue(entries.containsKey("META-INF/manifest.xml"))
        val xml = entries["content.xml"] ?: ""
        assertTrue(xml.contains(title))
        assertTrue(xml.contains("Cordialement."))
    }

    @Test
    fun fileName_doesNotRepeatExtension() {
        assertEquals("mon-export.txt", DocumentExporter.fileName("mon-export.TXT", ExportFormat.TXT))
        assertEquals("mon-export.pdf", DocumentExporter.fileName("mon-export", ExportFormat.PDF))
    }

    @Test
    fun txt_isTitleThenPlainContent() {
        val txt = String(DocumentExporter.buildBytes(ExportFormat.TXT, title, content))
        assertEquals("$title\n\n$content\n", txt)
    }

    @Test
    fun newOfficeFormatsCreateTextCopy() {
        val expected = setOf(ExportFormat.XLSX, ExportFormat.PPTX, ExportFormat.ODS, ExportFormat.ODP)
        assertEquals(expected, ExportFormat.entries.filter { it.withTextCopy }.toSet())
    }

    @Test
    fun newOfficeFormats_keepStyledTextAndColors() {
        val styled = listOf("**Gras** {{r:rouge}} __souligne__")

        val pptx = zipEntries(DocumentExporter.buildBytes(ExportFormat.PPTX, title, content, styled))
        val slide = pptx["ppt/slides/slide1.xml"] ?: ""
        assertTrue(pptx.containsKey("ppt/presentation.xml"))
        assertTrue(slide.contains("Gras"))
        assertTrue(slide.contains("b=\"1\""))
        assertTrue(slide.contains("D32F2F"))
        assertTrue(slide.contains("u=\"sng\""))

        val xlsx = zipEntries(DocumentExporter.buildBytes(ExportFormat.XLSX, title, content, styled))
        val sheet = xlsx["xl/worksheets/sheet1.xml"] ?: ""
        assertTrue(xlsx.containsKey("xl/workbook.xml"))
        assertTrue(sheet.contains("Gras"))
        assertTrue(sheet.contains("<b/>"))
        assertTrue(sheet.contains("FFD32F2F"))
        assertTrue(sheet.contains("<u/>"))

        val odp = zipEntries(DocumentExporter.buildBytes(ExportFormat.ODP, title, content, styled))
        val odpXml = odp["content.xml"] ?: ""
        assertEquals("application/vnd.oasis.opendocument.presentation", odp["mimetype"])
        assertTrue(odpXml.contains("Gras"))
        assertTrue(odpXml.contains("fo:font-weight=\"bold\""))
        assertTrue(odpXml.contains("#D32F2F"))
        assertTrue(odpXml.contains("text-underline-style=\"solid\""))

        val ods = zipEntries(DocumentExporter.buildBytes(ExportFormat.ODS, title, content, styled))
        val odsXml = ods["content.xml"] ?: ""
        assertEquals("application/vnd.oasis.opendocument.spreadsheet", ods["mimetype"])
        assertTrue(odsXml.contains("Gras"))
        assertTrue(odsXml.contains("fo:font-weight=\"bold\""))
        assertTrue(odsXml.contains("#D32F2F"))
        assertTrue(odsXml.contains("text-underline-style=\"solid\""))
    }

    @Test
    fun addedColorsAreExportedEverywhere() {
        val styled = listOf("{{or:orange}} {{vi:violet}} {{ro:rose}} {{ma:marron}} {{gr:gris}}")
        val hexes = listOf("EF6C00", "7B1FA2", "C2185B", "6D4C41", "616161")
        val html = String(DocumentExporter.buildBytes(ExportFormat.HTML, title, content, styled))
        hexes.forEach { assertTrue("HTML $it", html.contains("#$it")) }
        val parts = mapOf(
            ExportFormat.DOCX to "word/document.xml",
            ExportFormat.XLSX to "xl/worksheets/sheet1.xml",
            ExportFormat.PPTX to "ppt/slides/slide1.xml",
            ExportFormat.ODT to "content.xml",
            ExportFormat.ODS to "content.xml",
            ExportFormat.ODP to "content.xml"
        )
        for ((format, part) in parts) {
            val xml = zipEntries(DocumentExporter.buildBytes(format, title, content, styled))[part] ?: ""
            hexes.forEach { assertTrue("$format $it", xml.contains(it)) }
        }
    }

    @Test
    fun pdf_returnsEmptyBufferInBuildBytes() {
        assertEquals(0, DocumentExporter.buildBytes(ExportFormat.PDF, title, content).size)
    }
}
