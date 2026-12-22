package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        assertTrue(OfficeFormFiller.isSupported("modele.rtf"))
        assertTrue(OfficeFormFiller.isSupported("donnees.csv"))
        assertTrue(OfficeFormFiller.isSupported("fiche.json"))
        assertTrue(OfficeFormFiller.isSupported("formulaire.xml"))
        assertTrue(OfficeFormFiller.isSupported("cerfa.pdf"))
        assertTrue(OfficeFormFiller.isPdf("cerfa.pdf"))
        assertTrue(OfficeFormFiller.isPdf("CERFA_123.cerfa.PDF"))
        assertFalse(OfficeFormFiller.isPdf("modele.docx"))
        assertFalse(OfficeFormFiller.isTextTemplate("cerfa.pdf"))
        assertTrue(OfficeFormFiller.isTextTemplate("modele.rtf"))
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
    fun replaceInRtf_escapesRtfSpecialChars() {
        val fields = mapOf("nom" to "A {B} \\ C\nÉ")
        val filled = OfficeFormFiller.replaceInRtf("Bonjour {\\b {{nom}}}!", fields)
        assertEquals("Bonjour {\\b A \\{B\\} \\\\ C\\par \\u201?}!", filled)
    }

    @Test
    fun replaceInJson_escapesStrings() {
        val fields = mapOf("nom" to "A \"B\" \\ C\nD")
        val filled = OfficeFormFiller.replaceInJson("{\"nom\":\"{{nom}}\"}", fields)
        assertEquals("{\"nom\":\"A \\\"B\\\" \\\\ C\\nD\"}", filled)
    }

    @Test
    fun replaceInCsv_quotesCellsWhenNeeded() {
        val fields = mapOf("nom" to "A, B", "ville" to "Paris", "note" to "il a dit \"oui\"")
        val filled = OfficeFormFiller.replaceInCsv("{{nom}},{{ville}},{{note}}", fields)
        assertEquals("\"A, B\",Paris,\"il a dit \"\"oui\"\"\"", filled)
    }

    @Test
    fun replaceInXml_newXmlFormatUsesXmlEscaping() {
        val fields = mapOf("nom" to "A & B")
        assertEquals("<nom>A &amp; B</nom>", OfficeFormFiller.replaceInXml("<nom>{{nom}}</nom>", fields))
    }

    @Test
    fun extractsTextFromXml_readsTextAndDecodesEntities() {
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
        assertEquals("application/rtf", OfficeFormFiller.mimeType("a.rtf"))
        assertEquals("text/csv", OfficeFormFiller.mimeType("a.csv"))
        assertEquals("application/json", OfficeFormFiller.mimeType("a.json"))
        assertEquals("application/xml", OfficeFormFiller.mimeType("a.xml"))
        assertEquals("application/pdf", OfficeFormFiller.mimeType("a.pdf"))
    }

    @Test
    fun normalizeFieldName_handlesAccentsSpacesAndSeparators() {
        assertEquals("datedenaissance", OfficeFormFiller.normalizeFieldName("Date de naissance"))
        assertEquals("datedenaissance", OfficeFormFiller.normalizeFieldName("date_de_naissance"))
        assertEquals("prenom", OfficeFormFiller.normalizeFieldName("Prénom"))
        assertEquals("sehir", OfficeFormFiller.normalizeFieldName("Şehir"))
    }

    @Test
    fun answerForField_matchesExactAliasAndNormalizedKey() {
        val answers = mapOf(
            "Nom" to "Harputoglu",
            "date_naissance" to "01/01/1990",
            "Ville" to "Paris"
        )
        assertEquals(
            "Harputoglu",
            OfficeFormFiller.answerForField(listOf("Nom", "nom_complet"), answers)
        )
        assertEquals(
            "01/01/1990",
            OfficeFormFiller.answerForField(listOf("Date de naissance"), answers)
        )
        assertEquals(
            "Paris",
            OfficeFormFiller.answerForField(listOf("ville"), answers)
        )
        assertNull(OfficeFormFiller.answerForField(listOf("inconnu"), answers))
        assertNull(OfficeFormFiller.answerForField(emptyList(), answers))
    }
}
