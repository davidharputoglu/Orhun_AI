package com.harputoglu.orhun.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoskCatalogTest {

    @Test
    fun allModelsUseOfficialSmallArchiveAndConsistentFolder() {
        assertTrue("Catalogue trop petit: ${VoskCatalog.models.size}", VoskCatalog.models.size >= 29)
        VoskCatalog.models.forEach { model ->
            val prefix = "https://alphacephei.com/vosk/models/"
            assertTrue("URL non officielle: ${model.url}", model.url.startsWith(prefix) && model.url.endsWith(".zip"))
            assertEquals(
                "Dossier incohérent avec l'archive pour ${model.lang}",
                model.url.removePrefix(prefix).removeSuffix(".zip"),
                model.folderName
            )
            assertTrue("Taille invalide pour ${model.lang}", model.sizeBytes > 0L)
            assertTrue("Nom vide pour ${model.lang}", model.displayName.isNotBlank())
        }
        assertEquals(
            "Langues en double",
            VoskCatalog.models.size,
            VoskCatalog.models.map { it.lang }.distinct().size
        )
    }

    @Test
    fun officialTurkicSmallModelsArePresent() {
        listOf("tr", "kk", "ky", "uz").forEach { lang ->
            assertNotNull("Modèle turcique manquant: $lang", VoskCatalog.forLanguage(lang))
        }
    }

    @Test
    fun newOfficialModelsAreAvailable() {
        listOf("ar", "ca", "cs", "eo", "fa", "gu", "ka", "nl", "pl", "sv", "te", "tg", "uk", "vn")
            .forEach { lang ->
                assertNotNull("Modèle manquant: $lang", VoskCatalog.forLanguage(lang))
            }
        assertEquals("vosk-model-small-cn-0.22", VoskCatalog.forLanguage("zh")?.folderName)
        assertEquals("vosk-model-small-uk-v3-small", VoskCatalog.forLanguage("uk")?.folderName)
    }
}
