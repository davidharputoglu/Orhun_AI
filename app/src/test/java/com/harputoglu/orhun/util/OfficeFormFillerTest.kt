package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficeFormFillerTest {

    @Test
    fun recognizesSupportedFormats() {
        assertTrue(OfficeFormFiller.isSupported("modele.docx"))
        assertTrue(OfficeFormFiller.isSupported("MODELE.ODT"))
        assertTrue(OfficeFormFiller.isSupported("lettre.txt"))
        assertTrue(OfficeFormFiller.isSupported("page.html"))
        assertTrue(OfficeFormFiller.isSupported("note.md"))
        assertFalse(OfficeFormFiller.isSupported("cerfa.pdf"))
        assertTrue(OfficeFormFiller.isPdf("cerfa.pdf"))
        assertFalse(OfficeFormFiller.isPdf("modele.docx"))
    }

    @Test
    fun replaceInXml_escapesValuesAndKeepsUnknownFields() {
        val xml = "<w:t>Nom : {{nom}} / {{ inconnu }}</w:t>"
        val filled = OfficeFormFiller.replaceInXml(xml, mapOf("nom" to "A & B <C>"))
        assertEquals("<w:t>Nom : A &amp; B &lt;C&gt; / {{ inconnu }}</w:t>", filled)
    }

    @Test
    fun replaceInXml_handlesBracketFieldsAndCase() {
        val xml = "<text:p>Lien [Site] et {{EMAIL}}</text:p>"
        val filled = OfficeFormFiller.replaceInXml(xml, mapOf("site" to "exemple.fr", "email" to "a@b.c"))
        assertEquals("<text:p>Lien exemple.fr et a@b.c</text:p>", filled)
    }

    @Test
    fun replaceInText_escapesOnlyHtml() {
        val fields = mapOf("nom" to "A & B")
        assertEquals("Bonjour A & B", OfficeFormFiller.replaceInText("Bonjour {{nom}}", fields, html = false))
        assertEquals("Bonjour A &amp; B", OfficeFormFiller.replaceInText("Bonjour {{nom}}", fields, html = true))
    }

    @Test
    fun extractTextFromXml_readsTextAndDecodesEntities() {
        val xml = "<w:document><w:body><w:p><w:r><w:t>Nom : {{nom}}</w:t></w:r></w:p>" +
            "<w:p><w:r><w:t>A &amp; B</w:t></w:r></w:p></w:body></w:document>"
        val text = OfficeFormFiller.extractTextFromXml(xml)
        assertEquals("Nom : {{nom}}\nA & B", text)
    }

    @Test
    fun xmlUnescape_decodesNumericEntities() {
        assertEquals("Aé", OfficeFormFiller.xmlUnescape("A&#233;"))
        assertEquals("Aé", OfficeFormFiller.xmlUnescape("A&#xE9;"))
    }

    @Test
    fun mimeTypesForFormats() {
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", OfficeFormFiller.mimeType("a.docx"))
        assertEquals("text/html", OfficeFormFiller.mimeType("a.html"))
        assertEquals("text/plain", OfficeFormFiller.mimeType("a.txt"))
    }
}
