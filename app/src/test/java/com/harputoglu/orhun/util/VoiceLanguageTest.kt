package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceLanguageTest {

    @Test
    fun commonLanguagesUseFullTags() {
        assertEquals("fr-FR", VoiceLanguage.bcp47("fr"))
        assertEquals("en-US", VoiceLanguage.bcp47("en"))
        assertEquals("tr-TR", VoiceLanguage.bcp47("tr"))
        assertEquals("de-DE", VoiceLanguage.bcp47("de"))
        assertEquals("vi-VN", VoiceLanguage.bcp47("vn"))
        assertEquals("zh-CN", VoiceLanguage.bcp47("zh"))
        assertEquals("fr-FR", VoiceLanguage.bcp47(""))
    }
}
