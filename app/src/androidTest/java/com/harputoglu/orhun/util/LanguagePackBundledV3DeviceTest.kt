package com.harputoglu.orhun.util

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Vérifie sur appareil/émulateur qu'un ancien pack russe v2 présent dans
 * files/language-packs ne masque pas les textes du pack russe v3 livré dans l'APK.
 */
@RunWith(AndroidJUnit4::class)
class LanguagePackBundledV3DeviceTest {

    private val oldV2NotesDesc = "Читайте, создавайте и ищите свои заметки"
    private val oldV2AiDesc = "Ведите диалог и управляйте локальными моделями"

    private fun oldRussianV2Json(): String = JSONObject()
        .put("code", "ru")
        .put("name", "Русский")
        .put("version", 2)
        .put(
            "strings",
            JSONObject()
                .put("tvx_card_notes_desc", oldV2NotesDesc)
                .put("tvx_card_ai_desc", oldV2AiDesc)
        )
        .toString()

    private fun bundledRussianPack(context: Context): LanguagePack {
        val json = context.applicationContext.assets
            .open("language-packs/ru.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val pack = LanguagePackFormat.parse(json, "ru")
        assertNotNull("Pack russe livré lisible", pack)
        return pack!!
    }

    /** Efface seulement le cache mémoire, pour lire le fichier présent sur disque. */
    private fun clearCache() {
        val cacheField = LanguagePacks::class.java.getDeclaredField("cache").apply {
            isAccessible = true
        }
        (cacheField.get(LanguagePacks) as MutableMap<*, *>).clear()
    }

    @Test
    fun oldDownloadedRussianV2DoesNotHideBundledV3Texts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = LanguagePacks.file(context, "ru")
        val previous = if (file.isFile) file.readBytes() else null
        val bundled = bundledRussianPack(context)
        assertEquals("Version du pack russe livré", 4, bundled.version)
        assertEquals(
            "Texte v3 de la carte Notes",
            "Читайте, создавайте и ищите заметки",
            bundled.strings["tvx_card_notes_desc"]
        )
        assertEquals(
            "Texte v3 de la carte Assistant",
            "Общайтесь с локальными моделями",
            bundled.strings["tvx_card_ai_desc"]
        )

        try {
            LanguagePacks.delete(context, "ru")
            file.parentFile?.mkdirs()
            file.writeText(oldRussianV2Json(), Charsets.UTF_8)
            assertTrue("Ancien pack russe v2 écrit dans files/language-packs", file.isFile)
            val onDisk = LanguagePackFormat.parse(file.readText(), "ru")
            assertEquals("Fichier écrit en version 2", 2, onDisk?.version)
            assertEquals(oldV2NotesDesc, onDisk?.strings?.get("tvx_card_notes_desc"))
            clearCache()

            val loaded = LanguagePacks.pack(context, "ru")
            assertNotNull("Pack russe chargé", loaded)
            assertEquals("Le pack livré v4 reste prioritaire", 4, loaded!!.version)
            assertEquals(
                "La carte Notes utilise le texte v3 livré",
                bundled.strings["tvx_card_notes_desc"],
                loaded.strings["tvx_card_notes_desc"]
            )
            assertEquals(
                "La carte Assistant utilise le texte v3 livré",
                bundled.strings["tvx_card_ai_desc"],
                loaded.strings["tvx_card_ai_desc"]
            )
            assertNotEquals(oldV2NotesDesc, loaded.strings["tvx_card_notes_desc"])
            assertNotEquals(oldV2AiDesc, loaded.strings["tvx_card_ai_desc"])
            for ((key, value) in bundled.strings) {
                assertEquals("Texte v3 livré pour $key", value, loaded.strings[key])
            }
        } finally {
            LanguagePacks.delete(context, "ru")
            if (previous != null) {
                file.parentFile?.mkdirs()
                file.writeBytes(previous)
            }
            clearCache()
        }
    }
}
