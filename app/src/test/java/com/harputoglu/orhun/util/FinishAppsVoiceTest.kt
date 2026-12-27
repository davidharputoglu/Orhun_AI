package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinishAppsVoiceTest {

    @Test
    fun parsesAlarmCommandsInThreeLanguages() {
        assertEquals(FinishAppsVoice.AlarmRequest(7, 30), FinishAppsVoice.parseAlarmCommand("mets une alarme à 7h30"))
        assertEquals(FinishAppsVoice.AlarmRequest(7, 0), FinishAppsVoice.parseAlarmCommand("mets une alarme à 7h"))
        assertEquals(FinishAppsVoice.AlarmRequest(19, 45), FinishAppsVoice.parseAlarmCommand("set an alarm for 7:45 pm"))
        assertEquals(FinishAppsVoice.AlarmRequest(6, 15), FinishAppsVoice.parseAlarmCommand("set alarm at 6:15"))
        assertEquals(FinishAppsVoice.AlarmRequest(8, 0), FinishAppsVoice.parseAlarmCommand("saat 8'e alarm kur"))
        assertEquals(FinishAppsVoice.AlarmRequest(7, 0), FinishAppsVoice.parseAlarmCommand("mets une alarme à 7"))
    }

    @Test
    fun alarmParserRejectsInvalidOrUnrelatedText() {
        assertNull(FinishAppsVoice.parseAlarmCommand("bonjour"))
        assertNull(FinishAppsVoice.parseAlarmCommand("mets une alarme"))
        assertNull(FinishAppsVoice.parseAlarmCommand("alarme à 25h"))
        assertNull(FinishAppsVoice.parseAlarmCommand("alarme à 7h99"))
    }

    @Test
    fun alarmLabelIsFormatted() {
        assertEquals("07:05", FinishAppsVoice.AlarmRequest(7, 5).label())
    }

    @Test
    fun detectsFontCommandsAndMatchesFontIds() {
        assertTrue(FinishAppsVoice.isFontCommand("change la police en Orkhon"))
        assertTrue(FinishAppsVoice.isFontCommand("change font to Lato"))
        assertTrue(FinishAppsVoice.isFontCommand("yazı tipini değiştir"))
        assertFalse(FinishAppsVoice.isFontCommand("quelle police utilises-tu ?"))
        assertEquals("orkhon", FinishAppsVoice.matchFontId("change la police en Orkhon"))
        assertEquals("orkhon", FinishAppsVoice.matchFontId("passe en runes"))
        assertEquals("lato", FinishAppsVoice.matchFontId("mets la police Lato"))
        assertEquals("monospace", FinishAppsVoice.matchFontId("police monospace"))
        assertEquals("noto_kk", FinishAppsVoice.matchFontId("change la police Noto Sans Kazakh"))
        assertEquals("noto_tr", FinishAppsVoice.matchFontId("police Noto Sans Turkish"))
        assertEquals("noto_sans", FinishAppsVoice.matchFontId("police Noto Sans"))
        assertEquals("system", FinishAppsVoice.matchFontId("police Roboto"))
        assertNull(FinishAppsVoice.matchFontId("police inconnue"))
    }

    @Test
    fun detectsKeyboardPermissionStorageAndMiscCommands() {
        assertTrue(FinishAppsVoice.isKeyboardCommand("active le clavier AI"))
        assertTrue(FinishAppsVoice.isKeyboardCommand("open keyboard settings"))
        assertTrue(FinishAppsVoice.isKeyboardCommand("klavye ayarlarını aç"))
        assertFalse(FinishAppsVoice.isKeyboardCommand("capture d'écran du clavier"))

        assertTrue(FinishAppsVoice.isPermissionListCommand("montre les permissions accordées"))
        assertTrue(FinishAppsVoice.isPermissionListCommand("quelles permissions ?"))
        assertTrue(FinishAppsVoice.isPermissionListCommand("show permissions"))
        assertTrue(FinishAppsVoice.isPermissionListCommand("izinleri göster"))
        assertFalse(FinishAppsVoice.isPermissionListCommand("autorise WhatsApp"))

        assertTrue(FinishAppsVoice.isStorageCommand("montre l'espace de stockage utilisé"))
        assertTrue(FinishAppsVoice.isStorageCommand("show storage space"))
        assertFalse(FinishAppsVoice.isStorageCommand("déplace l'application sur la carte SD"))

        assertTrue(FinishAppsVoice.isMoveToSdCommand("déplace l'application sur la carte SD"))
        assertTrue(FinishAppsVoice.isMoveToSdCommand("move app to SD card"))
        assertFalse(FinishAppsVoice.isMoveToSdCommand("montre l'espace de stockage"))

        assertTrue(FinishAppsVoice.isLicenseCommand("montre la licence de l'application"))
        assertTrue(FinishAppsVoice.isLicenseCommand("lisans nedir"))
        assertTrue(FinishAppsVoice.isGithubCommand("ouvre le dépôt GitHub"))
        assertTrue(FinishAppsVoice.isGithubCommand("open repository"))
        assertTrue(FinishAppsVoice.isContributeCommand("comment contribuer au projet ?"))
        assertTrue(FinishAppsVoice.isContributeCommand("how to contribute"))
    }

    @Test
    fun detectsSelfCloseCommandsOnly() {
        assertTrue(FinishAppsVoice.isSelfCloseCommand("Ferme-toi"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("ferme Orhun"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("Tu peux te fermer maintenant ?"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("cache-toi"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("désactive-toi"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("désactive"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("désactive le robot"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("désactive l'écoute"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("désactive le mot d'activation"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("close yourself"))
        assertTrue(FinishAppsVoice.isSelfCloseCommand("kendini kapat"))
        assertFalse(FinishAppsVoice.isSelfCloseCommand("ferme WhatsApp"))
        assertFalse(FinishAppsVoice.isSelfCloseCommand("ferme la porte"))
        assertFalse(FinishAppsVoice.isSelfCloseCommand("bonjour"))
    }
}
