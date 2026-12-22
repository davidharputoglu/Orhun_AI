package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalCommandParserTest {

    @Test
    fun opensAppsInThreeLanguages() {
        assertEquals(LocalCommand.OpenApp("youtube"), LocalCommandParser.parse("Ouvre YouTube"))
        assertEquals(LocalCommand.OpenApp("whatsapp"), LocalCommandParser.parse("open WhatsApp?"))
        assertEquals(LocalCommand.OpenApp("spotify"), LocalCommandParser.parse("Spotify uygulamasını aç"))
    }

    @Test
    fun parsesVolumeAndMediaCommands() {
        assertEquals(LocalCommand.VolumeUp, LocalCommandParser.parse("Monte le son"))
        assertEquals(LocalCommand.VolumeDown, LocalCommandParser.parse("volume down"))
        assertEquals(LocalCommand.VolumeUp, LocalCommandParser.parse("sesi aç"))
        assertEquals(LocalCommand.MediaPause, LocalCommandParser.parse("pause"))
        assertEquals(LocalCommand.MediaPause, LocalCommandParser.parse("mets en pause"))
        assertEquals(LocalCommand.MediaPlay, LocalCommandParser.parse("oynat"))
        assertEquals(LocalCommand.MediaNext, LocalCommandParser.parse("morceau suivant"))
        assertEquals(LocalCommand.MediaPrevious, LocalCommandParser.parse("previous track"))
    }

    @Test
    fun parsesNavigationCommands() {
        assertEquals(LocalCommand.Back, LocalCommandParser.parse("retour"))
        assertEquals(LocalCommand.Home, LocalCommandParser.parse("accueil"))
        assertEquals(LocalCommand.Recents, LocalCommandParser.parse("applications récentes"))
        assertEquals(LocalCommand.Home, LocalCommandParser.parse("ana ekran"))
    }

    @Test
    fun normalQuestionIsNotACommand() {
        assertNull(LocalCommandParser.parse("Quelle heure est-il ?"))
        assertNull(LocalCommandParser.parse("Écris une lettre pour mon propriétaire"))
        assertNull(LocalCommandParser.parse(""))
        assertNull(LocalCommandParser.parse("ouvre"))
    }
}
