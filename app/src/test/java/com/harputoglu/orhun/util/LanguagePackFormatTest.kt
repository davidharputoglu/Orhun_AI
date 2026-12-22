package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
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
    fun missingCommandsGiveEmptyLists() {
        val pack = LanguagePackFormat.parse("""{"code":"la","strings":{"a":"b"}}""", "la")
        assertNotNull(pack)
        assertTrue(pack!!.commands.sendVerbs.isEmpty())
        assertTrue(pack.commands.sayingWords.isEmpty())
        assertNull(pack.voiceUrl)
    }
}
