package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormFillerTest {

    @Test
    fun extractsPlaceholdersInOrderWithoutDuplicates() {
        val template = "Bonjour {{Nom}}, le [date] pour {{nom}} et {{ Société }}."
        assertEquals(listOf("Nom", "date", "Société"), FormFiller.extractPlaceholders(template))
    }

    @Test
    fun extractsNothingFromPlainText() {
        assertTrue(FormFiller.extractPlaceholders("Aucun champ ici.").isEmpty())
        assertTrue(FormFiller.extractPlaceholders("").isEmpty())
    }

    @Test
    fun fillsKnownPlaceholdersCaseInsensitively() {
        val template = "Bonjour {{Nom}}, le [date] pour {{nom}} et {{ Société }}."
        val filled = FormFiller.fill(template, mapOf("nom" to "David", "DATE" to "20/12/2026"))
        assertEquals("Bonjour David, le 20/12/2026 pour David et {{ Société }}.", filled)
    }

    @Test
    fun leavesUnknownPlaceholdersUntouched() {
        val template = "Ville : {{ville}}"
        assertEquals("Ville : {{ville}}", FormFiller.fill(template, emptyMap()))
        assertEquals("Ville : Paris", FormFiller.fill(template, mapOf("ville" to "Paris")))
    }

    @Test
    fun keepsColonsInValues() {
        val template = "Site : {{site}}"
        assertEquals("Site : https://example.org", FormFiller.fill(template, mapOf("site" to "https://example.org")))
    }

    @Test
    fun autoAnswersFromKeyValueLines() {
        val template = "Nom : {{nom}}\nPrénom : {{prenom}}\nVille : {{ville}}\nInconnu : {{inconnu}}"
        val sources = listOf("nom : Harputoglu\nprenom = David", "ville: Paris")
        val answers = FormFiller.autoAnswers(template, sources)
        assertEquals("Harputoglu", answers["nom"])
        assertEquals("David", answers["prenom"])
        assertEquals("Paris", answers["ville"])
        assertEquals(null, answers["inconnu"])
    }

    @Test
    fun autoAnswersUsesPartialMatch() {
        val template = "{{nom_complet}}"
        val answers = FormFiller.autoAnswers(template, listOf("nom: Harputoglu"))
        assertEquals("Harputoglu", answers["nom_complet"])
    }

    @Test
    fun autoAnswersIgnoresSingleLetterPartialAndUrls() {
        val answers = FormFiller.autoAnswers("[x]", listOf("exemple: chose"))
        assertTrue(answers.isEmpty())
        val site = FormFiller.autoAnswers("{{site}}", listOf("site: https://a.b/c"))
        assertEquals("https://a.b/c", site["site"])
    }

    @Test
    fun autoAnswersNeedsTemplate() {
        assertTrue(FormFiller.autoAnswers("Texte simple", listOf("nom: David")).isEmpty())
    }
}
