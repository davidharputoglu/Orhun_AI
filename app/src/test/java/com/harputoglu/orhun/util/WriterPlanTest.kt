package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WriterPlanTest {
    @Test
    fun parsesPageRangeAndSingularPage() {
        assertEquals(9, WriterPlan.requestedPages("Rédige un rapport de 5 à 9 pages"))
        assertEquals(7, WriterPlan.requestedPages("Write 7 pages"))
        assertEquals(3, WriterPlan.requestedPages("3 sayfa yaz"))
        assertNull(WriterPlan.requestedPages("Écris une lettre"))
    }

    @Test
    fun parsesWordRange() {
        assertEquals(1500, WriterPlan.requestedWords("Fais 1000 à 1500 mots sur ce sujet"))
        assertEquals(800, WriterPlan.requestedWords("Write 800 words"))
    }

    @Test
    fun ninePagesRaisesTokenLimit() {
        val prompt = "Rédige un document de 5 à 9 pages"
        assertTrue(WriterPlan.wantsLongText(prompt))
        assertEquals(4050, WriterPlan.targetWords(prompt))
        val tokens = WriterPlan.targetTokens(prompt)
        assertEquals(9 * WriterPlan.TOKENS_PER_PAGE, tokens)
        assertTrue(tokens > 4096)
        assertTrue(tokens <= WriterPlan.MAX_TOKENS)
    }

    @Test
    fun localDocumentIsSplitIntoSeveralPasses() {
        val prompt = "Rédige un document de 9 pages"
        val target = WriterPlan.targetTokens(prompt)
        val perPass = WriterPlan.localMaxTokens(4096)
        assertEquals(2816, perPass)
        assertTrue(target > perPass)
        assertTrue(WriterPlan.maxPasses(target, perPass) >= 3)
        assertTrue(WriterPlan.localPassTimeoutMs(perPass) > 180_000L)
        assertTrue(WriterPlan.onlineReadTimeoutMs(target) > 120_000)
    }

    @Test
    fun onlineRetryLowersRejectedTokenLimit() {
        assertEquals(4096, WriterPlan.retryTokens(8192))
        assertEquals(4096, WriterPlan.retryTokens(7200))
        assertEquals(2048, WriterPlan.retryTokens(4096))
        assertEquals(1024, WriterPlan.retryTokens(2048))
        assertNull(WriterPlan.retryTokens(1024))
        assertNull(WriterPlan.retryTokens(512))
    }

    @Test
    fun onlineLongDocumentChainsPartsAfterRetry() {
        val prompt = "Rédige un document de 5 à 9 pages"
        val target = WriterPlan.targetTokens(prompt)
        val accepted = WriterPlan.retryTokens(target)!!
        assertEquals(4096, accepted)
        assertTrue(target > accepted)
        assertTrue(WriterPlan.onlineMaxPasses(target, accepted) >= 3)
        assertTrue(WriterPlan.onlineMaxPasses(target, WriterPlan.MIN_RETRY_TOKENS) <= WriterPlan.MAX_ONLINE_PASSES)
        assertEquals(25200, WriterPlan.targetChars(target))
    }

    @Test
    fun shortRequestKeepsDefaultLimit() {
        val prompt = "Écris une lettre de motivation"
        assertFalse(WriterPlan.wantsLongText(prompt))
        assertEquals(WriterPlan.DEFAULT_TOKENS, WriterPlan.targetTokens(prompt))
        assertTrue(WriterPlan.maxPasses(WriterPlan.targetTokens(prompt), WriterPlan.MAX_TOKENS) <= WriterPlan.MAX_PASSES)
    }

    @Test
    fun onlineFailureAfterStartMarksDraftIncomplete() {
        val status = WriterPlan.completeness(
            content = "Un début de texte.",
            prompt = "Rédige un document de 9 pages",
            onlineStoppedEarly = true
        )
        assertEquals(4, status.words)
        assertEquals(4050, status.requestedWords)
        assertTrue(status.stoppedEarly)
        assertTrue(status.shorterThanRequested)
        assertTrue(status.incomplete)
    }

    @Test
    fun shortOnlineDraftIsFlaggedEvenWithoutFailure() {
        val status = WriterPlan.completeness(
            content = "Texte court",
            prompt = "Fais 1000 à 1500 mots sur ce sujet",
            onlineStoppedEarly = false
        )
        assertFalse(status.stoppedEarly)
        assertEquals(1500, status.requestedWords)
        assertTrue(status.shorterThanRequested)
        assertTrue(status.incomplete)
    }

    @Test
    fun longEnoughDraftWithoutFailureIsComplete() {
        val content = (1..1500).joinToString(" ") { "mot" }
        val status = WriterPlan.completeness(
            content = content,
            prompt = "Fais 1000 à 1500 mots sur ce sujet",
            onlineStoppedEarly = false
        )
        assertEquals(1500, status.words)
        assertFalse(status.shorterThanRequested)
        assertFalse(status.incomplete)
    }

    @Test
    fun continuationPromptKeepsTailAndGoal() {
        val written = "Début du rapport. " + "Suite du texte. ".repeat(200)
        val prompt = WriterPlan.continuationPrompt("Style formel.", "Rapport de 5 pages", written, 2250)
        assertTrue(prompt.contains("environ 2250 mots"))
        assertTrue(prompt.contains("Ne répète pas le début"))
        assertTrue(prompt.contains("Ne recopie jamais ces consignes"))
        assertTrue(prompt.contains("N'invente aucun chiffre"))
        assertTrue(prompt.contains(written.takeLast(1200)))
    }

    @Test
    fun onlineIncompleteDraftNeedsConfirmationBeforeSave() {
        val shortOnline = WriterPlan.completeness("Un début court.", "Rédige 9 pages", onlineStoppedEarly = true)
        assertTrue(WriterPlan.requiresSaveConfirmation(onlineUsed = true, completeness = shortOnline))
        val complete = WriterPlan.completeness(
            (1..4050).joinToString(" ") { "mot" },
            "Rédige 9 pages",
            onlineStoppedEarly = false
        )
        assertFalse(WriterPlan.requiresSaveConfirmation(onlineUsed = true, completeness = complete))
        assertFalse(WriterPlan.requiresSaveConfirmation(onlineUsed = false, completeness = shortOnline))
    }

    @Test
    fun failedOnlinePartAfterSomeTextCanBeRetried() {
        assertTrue(WriterPlan.canRetryOnlinePart(true, true, "Un début de texte", 1))
        assertFalse(WriterPlan.canRetryOnlinePart(false, true, "Un début de texte", 1))
        assertFalse(WriterPlan.canRetryOnlinePart(true, true, "", 0))
        assertFalse(WriterPlan.canRetryOnlinePart(true, true, "Un début", null))
        assertFalse(WriterPlan.canRetryOnlinePart(true, false, "Un début", 1))
    }

    @Test
    fun requestBeyondTenPagesUsesMorePartsOnlineAndLocal() {
        val prompt = "Rédige un rapport de 15 à 20 pages"
        assertEquals(20, WriterPlan.requestedPages(prompt))
        assertEquals(20 * WriterPlan.WORDS_PER_PAGE, WriterPlan.targetWords(prompt))
        val tokens = WriterPlan.targetTokens(prompt)
        assertEquals(20 * WriterPlan.TOKENS_PER_PAGE, tokens)
        assertTrue(tokens > WriterPlan.MAX_TOKENS)
        val onlinePassTokens = WriterPlan.onlinePassTokens(tokens)
        assertEquals(WriterPlan.MAX_TOKENS, onlinePassTokens)
        val onlineParts = WriterPlan.onlineMaxPasses(tokens, onlinePassTokens)
        assertTrue(onlineParts >= 6)
        assertTrue(onlineParts <= WriterPlan.MAX_ONLINE_PASSES)
        val localParts = WriterPlan.maxPasses(tokens, WriterPlan.localMaxTokens(4096))
        assertTrue(localParts >= 8)
        assertTrue(localParts <= WriterPlan.MAX_PASSES)
    }

    @Test
    fun pagesAboveCapAreLimitedAndFlagged() {
        val prompt = "Rédige un rapport de 50 pages"
        assertEquals(50, WriterPlan.requestedPages(prompt))
        assertTrue(WriterPlan.exceedsPageLimit(prompt))
        assertEquals(WriterPlan.MAX_REQUEST_PAGES * WriterPlan.WORDS_PER_PAGE, WriterPlan.targetWords(prompt))
        assertEquals(WriterPlan.MAX_TARGET_TOKENS, WriterPlan.targetTokens(prompt))
        assertFalse(WriterPlan.exceedsPageLimit("Rédige un rapport de 20 pages"))
        assertTrue(WriterPlan.atMaxPageLimit(prompt))
        assertTrue(WriterPlan.atMaxPageLimit("Rédige un rapport de 30 pages"))
        assertTrue(WriterPlan.atMaxPageLimit("Écris 13500 mots"))
        assertFalse(WriterPlan.atMaxPageLimit("Rédige un rapport de 20 pages"))
    }

    @Test
    fun smallModelDetectedBySizeOrName() {
        assertTrue(WriterPlan.isSmallLocalModel("qwen2.5-0.5b", "Qwen2.5 0.5B Instruct", 397_808_192L))
        assertFalse(WriterPlan.isSmallLocalModel("qwen2.5-1.5b", "Qwen2.5 1.5B Instruct", 986_048_768L))
        assertFalse(WriterPlan.isSmallLocalModel("mistral-7b", "Mistral 7B", 4_372_812_000L))
        assertTrue(WriterPlan.isSmallLocalModel("custom", "Petit", 500_000_000L))
        assertFalse(WriterPlan.isSmallLocalModel(null, null, 0L))
    }

    @Test
    fun smallModelDetectedWithoutSizeByIdentifierAndParameters() {
        // Identifiant seul, sans nom ni taille dans le registre.
        assertTrue(
            WriterPlan.isSmallLocalModel(
                "hf:Qwen/Qwen2.5-0.5B-Instruct-GGUF#Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
                "",
                0L
            )
        )
        assertFalse(
            WriterPlan.isSmallLocalModel(
                "hf:Qwen/Qwen2.5-1.5B-Instruct-GGUF#Qwen2.5-1.5B-Instruct-Q4_K_M.gguf",
                "",
                0L
            )
        )
        // Nombre de paramètres prioritaire, même avec un identifiant opaque et aucune taille.
        assertTrue(WriterPlan.isSmallLocalModel("opaque", "", 0L, parameterCount = 494_000_000L))
        assertFalse(WriterPlan.isSmallLocalModel("opaque", "", 0L, parameterCount = 1_540_000_000L))
        assertFalse(
            WriterPlan.isSmallLocalModel("opaque", "Petit", 500_000_000L, parameterCount = 1_540_000_000L)
        )
        assertEquals(500_000_000L, WriterPlan.parameterCountFromText("qwen2.5-0.5b"))
        assertEquals(360_000_000L, WriterPlan.parameterCountFromText("SmolLM2-360M-Instruct"))
        assertEquals(7_000_000_000L, WriterPlan.parameterCountFromText("Qwen2.5-7B-Instruct-Q4_K_M.gguf"))
        assertEquals(0L, WriterPlan.parameterCountFromText("Q4_K_M"))
    }

    @Test
    fun fivePageReportExceedsSmallModelLimitAndIsCapped() {
        val prompt = "Rédige un rapport de 5 à 9 pages"
        assertTrue(WriterPlan.exceedsSmallModelLimit(prompt))
        assertEquals(9, WriterPlan.requestedPageCount(prompt))
        assertTrue(WriterPlan.smallModelTargetTokens(prompt) <= WriterPlan.SMALL_MODEL_MAX_TOKENS)
        assertFalse(WriterPlan.exceedsSmallModelLimit("Écris un rapport de 3 pages"))
        assertFalse(WriterPlan.exceedsSmallModelLimit("Fais 1500 mots"))
        assertTrue(WriterPlan.exceedsSmallModelLimit("Fais 3000 mots"))
        assertEquals(7, WriterPlan.requestedPageCount("Fais 3000 mots"))
    }

    @Test
    fun cleanLocalPieceRemovesCopiedContinuationInstructions() {
        val piece = "Style formel.\n\nContinue exactement le document demandé : Rapport de 5 pages.\n" +
            "Ne répète pas le début, ne mets pas de titre, de numérotation ni de commentaire. " +
            "N'invente aucun chiffre, date, nom ni statistique précise. Écris uniquement la suite.\n\n" +
            "Fin du texte déjà écrit :\nDébut du rapport.\n\nSuite :\nLe vrai paragraphe suivant."
        val cleaned = WriterPlan.cleanLocalPiece(
            piece = piece,
            written = "Début du rapport.",
            styleInstruction = "Style formel.",
            userPrompt = "Rapport de 5 pages"
        )
        assertEquals("Le vrai paragraphe suivant.", cleaned)
    }

    @Test
    fun extractsSectionTitlesFromMarkdownBoldAndNumbering() {
        val written = """
            # Rapport sur les énergies

            ## Énergie éolienne
            Texte sur l'éolien.

            **Énergie hydraulique**
            Texte sur l'hydraulique.

            3. Biomasse
            Texte sur la biomasse.
            Une phrase normale qui continue le paragraphe.
        """.trimIndent()
        assertEquals(
            listOf("Rapport sur les énergies", "Énergie éolienne", "Énergie hydraulique", "Biomasse"),
            WriterPlan.extractSectionTitles(written)
        )
    }

    @Test
    fun continuationPromptListsWrittenTitlesAndForbidsRepeats() {
        val written = "## Éolien\nTexte éolien.\n\n## Hydraulique\nTexte hydraulique."
        val prompt = WriterPlan.continuationPrompt(
            styleInstruction = "Style formel.",
            userPrompt = "Rapport de 9 pages",
            written = written,
            targetWords = 4050,
            part = 2,
            totalParts = 5
        )
        assertTrue(prompt.contains("Partie 2 sur 5"))
        assertTrue(prompt.contains("Sections déjà écrites"))
        assertTrue(prompt.contains("Éolien"))
        assertTrue(prompt.contains("Hydraulique"))
        assertTrue(prompt.contains("ne recrée pas un titre déjà écrit"))
        assertTrue(prompt.contains("ne rouvre pas un thème déjà traité"))
        assertTrue(prompt.contains("Enchaîne directement après la dernière phrase"))
    }

    @Test
    fun cleanOnlinePieceRemovesDuplicateHeadingsAndParagraphs() {
        val written = "## Énergie éolienne\n\nLes éoliennes transforment le vent en électricité."
        val repeatedParagraph = "Les éoliennes transforment le vent en électricité."
        val piece = "## Énergie éolienne\n\n$repeatedParagraph\n\n## Énergie hydraulique\n\nLes barrages stockent l'eau."
        val cleaned = WriterPlan.cleanOnlinePiece(piece, written)
        assertEquals("## Énergie hydraulique\n\nLes barrages stockent l'eau.", cleaned)
        val similarTitle = "## L'énergie éolienne en France\n\nNouveau contenu utile."
        assertEquals("Nouveau contenu utile.", WriterPlan.cleanOnlinePiece(similarTitle, written))
    }

    @Test
    fun cleanOnlinePieceRemovesDuplicateChapterSectionsAnywhere() {
        val written = "## Chapitre 1 : L'Éolien\n\nLes éoliennes transforment le vent.\n\n" +
            "## Chapitre 2 : L'Hydraulique\n\nLes barrages stockent l'eau."
        val piece = "Chapitre 2 : L'Hydraulique\n\nTexte répété sur l'eau.\n\n" +
            "## Chapitre 3 : La Biomasse\n\nLa biomasse vient des résidus agricoles."
        assertEquals(
            "## Chapitre 3 : La Biomasse\n\nLa biomasse vient des résidus agricoles.",
            WriterPlan.cleanOnlinePiece(piece, written)
        )
        val withProse = "Paragraphe éolien inédit.\n\n## L'Hydraulique\n\nTexte répété.\n\n" +
            "## Géothermie\n\nLa chaleur du sol est exploitée."
        assertEquals(
            "Paragraphe éolien inédit.\n\n## Géothermie\n\nLa chaleur du sol est exploitée.",
            WriterPlan.cleanOnlinePiece(withProse, written)
        )
        assertEquals(
            listOf("L'Éolien", "L'Hydraulique"),
            WriterPlan.extractSectionTitles(written)
        )
        val report = "# Rapport sur les énergies : Éolien, Hydraulique et Biomasse\n\n" +
            "## Chapitre 1 : L'Éolien\n\nLes éoliennes transforment le vent."
        assertEquals(
            "# Rapport sur les énergies : Éolien, Hydraulique et Biomasse\n\n" +
                "## Chapitre 1 : L'Éolien\n\nLes éoliennes transforment le vent.",
            WriterPlan.cleanOnlinePiece(report, written = "")
        )
    }

    @Test
    fun cleanOnlinePieceRemovesNeighboringThemeHeadings() {
        val writtenWind = "## Éolien\n\nLes éoliennes transforment le vent."
        val pieceWind = "## Énergie éolienne\n\nLes éoliennes offshore sont puissantes.\n\n" +
            "## Énergie hydraulique\n\nLes barrages stockent l'eau."
        assertEquals(
            "Les éoliennes offshore sont puissantes.\n\n" +
                "## Énergie hydraulique\n\nLes barrages stockent l'eau.",
            WriterPlan.cleanOnlinePiece(pieceWind, writtenWind)
        )
        val writtenEnergy = "## Énergie éolienne\n\nLes éoliennes transforment le vent."
        val pieceShort = "## Éolien\n\nLes éoliennes offshore sont puissantes."
        assertEquals(
            "Les éoliennes offshore sont puissantes.",
            WriterPlan.cleanOnlinePiece(pieceShort, writtenEnergy)
        )
    }

    @Test
    fun cleanOnlinePieceRemovesNeighboringAquamarineHeadings() {
        val written = "## Aigue-marine\n\nL'aigue-marine est une pierre bleue."
        val piece = "## Bienfaits de l'aigue-marine\n\nElle apaise les tensions.\n\n" +
            "## Énergie hydraulique\n\nLes barrages stockent l'eau."
        assertEquals(
            "Elle apaise les tensions.\n\n## Énergie hydraulique\n\nLes barrages stockent l'eau.",
            WriterPlan.cleanOnlinePiece(piece, written)
        )
        val stonePiece = "## La pierre aigue-marine\n\nElle est extraite au Brésil."
        assertEquals(
            "Elle est extraite au Brésil.",
            WriterPlan.cleanOnlinePiece(stonePiece, written)
        )
    }

    @Test
    fun cleanLocalPieceRemovesRepeatedTailAndParasitePhrases() {
        val written = "Le début du rapport est déjà écrit."
        val piece = "Bien sûr ! Voici la suite :\nLe début du rapport est déjà écrit. La suite utile.\n" +
            "J'espère que cela vous aidera."
        val cleaned = WriterPlan.cleanLocalPiece(piece, written = written)
        assertEquals("La suite utile.", cleaned)
        assertEquals("", WriterPlan.cleanLocalPiece("   "))
    }

    @Test
    fun cleanLocalPieceRemovesShortAndLongRepeatedStarts() {
        // Répétition courte : moins de 30 caractères, seuil abaissé.
        val writtenShort = "Le vent souffle fort."
        val pieceShort = "Le vent souffle fort. La suite utile."
        assertEquals("La suite utile.", WriterPlan.cleanLocalPiece(pieceShort, written = writtenShort))

        // Répétition longue : plus de 1200 caractères, fenêtre augmentée.
        val longBlock = "Le vent souffle fort sur les collines. ".repeat(35).trim()
        assertTrue(longBlock.length > 1200)
        val writtenLong = "Début du rapport.\n\n$longBlock"
        val pieceLong = "$longBlock\n\nNouveau paragraphe."
        assertEquals(
            "Nouveau paragraphe.",
            WriterPlan.cleanLocalPiece(pieceLong, written = writtenLong)
        )
    }
}
