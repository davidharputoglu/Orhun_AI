package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagePackFormatTest {

    private val sample = """
        {
          "code": "es",
          "name": "Español",
          "version": 2,
          "strings": {"action_back": "Volver", "onboarding_step": "Paso %1${'$'}d de %2${'$'}d"},
          "commands": {
            "sendVerbs": ["envía", "Manda"],
            "messageWords": ["mensaje"],
            "whatsappWords": ["whatsapp"],
            "smsWords": ["sms"],
            "toWords": ["a"],
            "sayingWords": ["diciendo"],
            "todayWords": ["hoy"],
            "tomorrowWords": ["mañana"],
            "dativeSuffixes": []
          },
          "voice": {
            "voskUrl": "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip",
            "voskFolder": "vosk-model-small-es-0.42",
            "voskSizeBytes": 39817833
          }
        }
    """.trimIndent()

    @Test
    fun parsesValidPack() {
        val pack = LanguagePackFormat.parse(sample, "es")
        assertNotNull(pack)
        pack!!
        assertEquals("es", pack.code)
        assertEquals("Español", pack.name)
        assertEquals(2, pack.version)
        assertEquals("Volver", pack.strings["action_back"])
        assertEquals("Paso %1\$d de %2\$d", pack.strings["onboarding_step"])
        assertEquals(listOf("envía", "manda"), pack.commands.sendVerbs)
        assertEquals(listOf("mañana"), pack.commands.tomorrowWords)
        assertEquals(39817833L, pack.voiceSizeBytes)
        assertEquals("vosk-model-small-es-0.42", pack.voiceFolder)
        assertTrue(pack.voiceUrl!!.startsWith("https://"))
    }

    @Test
    fun rejectsWrongCode() {
        assertNull(LanguagePackFormat.parse(sample, "de"))
    }

    @Test
    fun rejectsEmptyStrings() {
        assertNull(LanguagePackFormat.parse("""{"code":"es","strings":{}}"""))
        assertNull(LanguagePackFormat.parse("""{"code":"es"}"""))
        assertNull(LanguagePackFormat.parse("pas du json"))
    }

    @Test
    fun rejectsUnsafeVoiceUrlAndFolder() {
        val bad = """
            {"code":"es","strings":{"a":"b"},
             "voice":{"voskUrl":"http://exemple.org/x.zip","voskFolder":"../evasion","voskSizeBytes":12}}
        """.trimIndent()
        val pack = LanguagePackFormat.parse(bad, "es")
        assertNotNull(pack)
        assertNull(pack!!.voiceUrl)
        assertNull(pack.voiceFolder)
    }

    @Test
    fun catalogParsesLegacyCodeList() {
        val entries = LanguagePackCatalog.parse("""{"version":1,"languages":["es","de"]}""")
        assertEquals(listOf("es", "de"), entries.map { it.code })
        assertEquals("es.json", entries.first().file)
        assertEquals("es", entries.first().nativeName)
    }

    @Test
    fun catalogParsesRichEntryForPackAddedLater() {
        val json = """
            {"version":2,"languages":[
              {"code":"es","name":"Español","version":2,"file":"es.json","sizeBytes":1234},
              {"code":"new1","name":"Nouvelle langue","version":3,"file":"new1-pack.json","sizeBytes":99},
              "de"
            ]}
        """.trimIndent()
        val entries = LanguagePackCatalog.parse(json)
        assertEquals(listOf("es", "new1", "de"), entries.map { it.code })
        val added = entries.first { it.code == "new1" }
        assertEquals("Nouvelle langue", added.nativeName)
        assertEquals("new1-pack.json", added.file)
        assertEquals(3, added.version)
        assertEquals(99L, added.sizeBytes)
        assertEquals("https://exemple.test/packs/new1-pack.json", added.url("https://exemple.test/packs/"))
    }

    @Test
    fun catalogRejectsUnsafeOrInvalidEntries() {
        val json = """
            {"languages":[
              {"code":"../evil","name":"X","file":"evil.json"},
              {"code":"ok","name":"OK","file":"../evil.json"},
              {"code":"index","name":"Index"},
              {"code":"evil/code","name":"X"},
              {"code":"good","name":"Good","file":"good.json"}
            ]}
        """.trimIndent()
        val entries = LanguagePackCatalog.parse(json)
        assertEquals(listOf("good"), entries.map { it.code })
        assertFalse(LanguagePackCatalog.isValidCode("../evil"))
        assertTrue(LanguagePackCatalog.isValidCode("pt-br"))
        assertTrue(LanguagePackCatalog.isSafeFile("pt-br.json"))
        assertFalse(LanguagePackCatalog.isSafeFile("../pt-br.json"))
    }

    @Test
    fun catalogMergeAddsRemoteLanguagesAndKeepsKnownNames() {
        val base = listOf(
            PackLanguage("es", "Español"),
            PackLanguage("de", "Deutsch")
        )
        val remote = listOf(
            PackLanguage("es", "es", "es.json", 2),
            PackLanguage("de", "Deutschland", "de.json", 2),
            PackLanguage("new1", "Nouvelle", "new1.json", 1)
        )
        val merged = LanguagePackCatalog.merge(base, remote)
        assertEquals(listOf("es", "de", "new1"), merged.map { it.code })
        assertEquals("Español", merged.first { it.code == "es" }.nativeName)
        assertEquals("Deutschland", merged.first { it.code == "de" }.nativeName)
        assertEquals("new1.json", merged.first { it.code == "new1" }.file)
    }

    @Test
    fun missingCommandsGiveEmptyLists() {
        val pack = LanguagePackFormat.parse("""{"code":"la","strings":{"a":"b"}}""", "la")
        assertNotNull(pack)
        assertTrue(pack!!.commands.sendVerbs.isEmpty())
        assertTrue(pack.commands.sayingWords.isEmpty())
        assertNull(pack.voiceUrl)
    }

    @Test
    fun newerBundledPackOverridesStaleDownloadedStrings() {
        val bundled = LanguagePack(
            code = "ru",
            name = "Русский",
            version = 3,
            strings = mapOf(
                "tvx_card_notes_desc" to "Читайте, создавайте и ищите заметки",
                "action_back" to "Назад"
            ),
            commands = PackCommands()
        )
        val downloaded = LanguagePack(
            code = "ru",
            name = "Русский",
            version = 2,
            strings = mapOf(
                "tvx_card_notes_desc" to "Читайте, создавайте и ищите свои заметки",
                "action_back" to "Старый назад",
                "welcome_message" to "Старое приветствие"
            ),
            commands = PackCommands(sendVerbs = listOf("отправить"))
        )
        val merged = LanguagePackFormat.mergePack(bundled, downloaded)
        assertNotNull(merged)
        merged!!
        assertEquals(3, merged.version)
        assertEquals("Читайте, создавайте и ищите заметки", merged.strings["tvx_card_notes_desc"])
        assertEquals("Назад", merged.strings["action_back"])
        assertEquals("Старое приветствие", merged.strings["welcome_message"])
        assertEquals(listOf("отправить"), merged.commands.sendVerbs)
    }

    @Test
    fun newerDownloadedPackKeepsItsPriorityAndBundledWinsOnEqualVersion() {
        val bundled = LanguagePack(
            code = "ru", name = "Русский", version = 3,
            strings = mapOf("a" to "bundled3", "only_bundled" to "B"),
            commands = PackCommands()
        )
        val downloadedNewer = LanguagePack(
            code = "ru", name = "Русский", version = 4,
            strings = mapOf("a" to "downloaded4", "only_downloaded" to "D"),
            commands = PackCommands()
        )
        val mergedNewer = LanguagePackFormat.mergePack(bundled, downloadedNewer)!!
        assertEquals(4, mergedNewer.version)
        assertEquals("downloaded4", mergedNewer.strings["a"])
        assertEquals("B", mergedNewer.strings["only_bundled"])
        assertEquals("D", mergedNewer.strings["only_downloaded"])

        val downloadedSame = downloadedNewer.copy(
            version = 3,
            strings = mapOf("a" to "downloaded3", "only_downloaded" to "D")
        )
        val mergedSame = LanguagePackFormat.mergePack(bundled, downloadedSame)!!
        assertEquals(3, mergedSame.version)
        assertEquals("bundled3", mergedSame.strings["a"])
        assertEquals("B", mergedSame.strings["only_bundled"])
        assertEquals("D", mergedSame.strings["only_downloaded"])
    }

    @Test
    fun mergePackKeepsTheOnlyPackPresent() {
        val pack = LanguagePack("ru", "Русский", 3, mapOf("a" to "b"), PackCommands())
        assertEquals(pack, LanguagePackFormat.mergePack(pack, null))
        assertEquals(pack, LanguagePackFormat.mergePack(null, pack))
        assertNull(LanguagePackFormat.mergePack(null, null))
    }
}
