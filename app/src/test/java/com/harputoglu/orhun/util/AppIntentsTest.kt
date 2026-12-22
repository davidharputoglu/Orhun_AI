package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIntentsTest {

    @Test
    fun mailtoUriEncodesSubjectAndBody() {
        val uri = AppIntents.mailtoUri("a@b.com", "Hello world", "Body & more")
        assertEquals("mailto:a@b.com?subject=Hello%20world&body=Body%20%26%20more", uri)
        assertEquals("mailto:a@b.com", AppIntents.mailtoUri("a@b.com"))
    }

    @Test
    fun mapsUrisEncodeDestination() {
        assertEquals("google.navigation:q=Paris%20Lyon", AppIntents.mapsNavigationUri("Paris Lyon"))
        assertEquals("geo:0,0?q=Tour%20Eiffel", AppIntents.mapsGeoUri("Tour Eiffel"))
    }

    @Test
    fun searchUrisAreCorrect() {
        assertEquals("https://www.google.com/search?q=orhun%20ai", AppIntents.browserSearchUrl("orhun ai"))
        assertEquals("https://www.youtube.com/results?search_query=test%20video", AppIntents.youtubeSearchUrl("test video"))
        assertEquals("spotify:search:jazz%20playlist", AppIntents.spotifySearchUri("jazz playlist"))
        assertEquals("https://open.spotify.com/search/jazz%20playlist", AppIntents.spotifyWebUrl("jazz playlist"))
    }

    @Test
    fun emailValidation() {
        assertTrue(AppIntents.isValidEmail("kasparof57@gmail.com"))
        assertTrue(AppIntents.isValidEmail(" a.b+c@example.co.uk "))
        assertFalse(AppIntents.isValidEmail("pas-un-email"))
        assertFalse(AppIntents.isValidEmail("a@b"))
        assertFalse(AppIntents.isValidEmail(""))
    }

    @Test
    fun parseEmailFrenchWithNameAndBody() {
        val req = AppIntents.parseEmailCommand("Envoie un email à Emre pour dire bonjour")
        assertNotNull(req)
        assertEquals("Emre", req!!.recipient)
        assertEquals("bonjour", req.body)
    }

    @Test
    fun parseEmailEnglishWithAddress() {
        val req = AppIntents.parseEmailCommand("send an email to a@b.com about hello")
        assertNotNull(req)
        assertEquals("a@b.com", req!!.recipient)
        assertEquals("hello", req.body)
    }

    @Test
    fun parseEmailTurkish() {
        val req = AppIntents.parseEmailCommand("Emre adresine e-posta gönder")
        assertNotNull(req)
        assertEquals("Emre", req!!.recipient)
    }

    @Test
    fun parseEmailRejectsMessages() {
        assertNull(AppIntents.parseEmailCommand("envoie un message whatsapp à Emre"))
        assertNull(AppIntents.parseEmailCommand("ouvre Gmail"))
    }

    @Test
    fun parseEmailSubject() {
        val req = AppIntents.parseEmailCommand("envoie un email à a@b.com objet: Rapport pour dire voici le rapport")
        assertNotNull(req)
        assertEquals("a@b.com", req!!.recipient)
        assertEquals("Rapport", req.subject)
        assertEquals("voici le rapport", req.body)
    }

    @Test
    fun navigationRequestsInThreeLanguages() {
        assertEquals("Lyon", AppIntents.parseNavigationRequest("itinéraire vers Lyon"))
        assertEquals("Tour Eiffel", AppIntents.parseNavigationRequest("navigue vers Tour Eiffel en voiture"))
        assertEquals("Paris", AppIntents.parseNavigationRequest("navigate to Paris"))
        assertEquals("Ankara", AppIntents.parseNavigationRequest("Ankara için yol tarifi"))
        assertNull(AppIntents.parseNavigationRequest("quelle heure est-il"))
    }

    @Test
    fun browserSearchRequests() {
        assertEquals("météo Lyon", AppIntents.parseBrowserSearch("recherche sur google météo Lyon"))
        assertEquals("orhun ai", AppIntents.parseBrowserSearch("search google for orhun ai"))
        assertNull(AppIntents.parseBrowserSearch("cherche un fichier rapport"))
        assertTrue(AppIntents.isBrowserOpenCommand("Ouvre le navigateur"))
        assertTrue(AppIntents.isBrowserOpenCommand("open browser"))
        assertFalse(AppIntents.isBrowserOpenCommand("ouvre Chrome"))
    }

    @Test
    fun youtubeVideoRequest() {
        assertEquals("chat GPT", AppIntents.parseYoutubeVideoRequest("joue la vidéo chat GPT sur YouTube"))
        assertEquals("music", AppIntents.parseYoutubeVideoRequest("play video music on YouTube"))
        assertNull(AppIntents.parseYoutubeVideoRequest("joue du jazz sur Spotify"))
    }

    @Test
    fun fileCommandWithAppAndNoPath() {
        val req = AppIntents.parseFileCommand("envoie un fichier à Emre via WhatsApp")
        assertNotNull(req)
        assertEquals(PreferredApps.WHATSAPP, req!!.app)
        assertEquals("Emre", req.target)
        assertNull(req.filePath)
        val tr = AppIntents.parseFileCommand("Emre'ye dosya gönder")
        assertNotNull(tr)
        assertEquals(PreferredApps.SYSTEM, tr!!.app)
        assertEquals("Emre", tr.target)
    }

    @Test
    fun fileCommandWithPathInFrenchAndEnglish() {
        val fr = AppIntents.parseFileCommand("envoie le fichier /sdcard/Download/rapport.pdf à Emre")
        assertNotNull(fr)
        assertEquals(PreferredApps.SYSTEM, fr!!.app)
        assertEquals("Emre", fr.target)
        assertEquals("/sdcard/Download/rapport.pdf", fr.filePath)
        val en = AppIntents.parseFileCommand("send file /sdcard/a.pdf to Emre on Telegram")
        assertNotNull(en)
        assertEquals(PreferredApps.TELEGRAM, en!!.app)
        assertEquals("Emre", en.target)
        assertEquals("/sdcard/a.pdf", en.filePath)
        val colon = AppIntents.parseFileCommand("envoie un fichier à Emre : /sdcard/a.pdf via Signal")
        assertNotNull(colon)
        assertEquals(PreferredApps.SIGNAL, colon!!.app)
        assertEquals("Emre", colon.target)
        assertEquals("/sdcard/a.pdf", colon.filePath)
    }

    @Test
    fun fileCommandRejectsNonFileSentences() {
        assertNull(AppIntents.parseFileCommand("envoie un message à Emre"))
        assertNull(AppIntents.parseFileCommand("ouvre le fichier"))
        assertNull(AppIntents.parseFileCommand("envoie un fichier à Emre via Messenger"))
    }

    @Test
    fun callCommandWithPreferredApp() {
        assertEquals(CallRequest(PreferredApps.PHONE, "Emre"), AppIntents.parseCallCommand("appelle Emre"))
        assertEquals(
            CallRequest(PreferredApps.WHATSAPP, "Emre"),
            AppIntents.parseCallCommand("appelle Emre via WhatsApp")
        )
        assertEquals(
            CallRequest(PreferredApps.TELEGRAM, "Emre"),
            AppIntents.parseCallCommand("call Emre on Telegram")
        )
        assertEquals(
            CallRequest(PreferredApps.SIGNAL, "Emre"),
            AppIntents.parseCallCommand("Emre'yi Signal ile ara")
        )
        assertEquals(
            CallRequest(PreferredApps.PHONE, "Emre"),
            AppIntents.parseCallCommand("appelle Emre en vidéo")
        )
        assertNull(AppIntents.parseCallCommand("appelle Emre via Messenger"))
        assertNull(AppIntents.parseCallCommand("quelle heure est-il"))
    }

    @Test
    fun spotifyPlaylistRequest() {
        assertEquals("détente", AppIntents.parseSpotifyPlaylistRequest("joue la playlist détente sur Spotify"))
        assertEquals("focus", AppIntents.parseSpotifyPlaylistRequest("play playlist focus on Spotify"))
        assertEquals("yaz", AppIntents.parseSpotifyPlaylistRequest("spotify'da yaz playlist çal"))
        assertNull(AppIntents.parseSpotifyPlaylistRequest("ouvre Spotify"))
    }
}
