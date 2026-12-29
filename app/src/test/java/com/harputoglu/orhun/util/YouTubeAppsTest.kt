package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAppsTest {

    private val apps = listOf(
        InstalledApps.App("WhatsApp", "com.whatsapp"),
        InstalledApps.App("YouTube Music", "com.google.android.apps.youtube.music"),
        InstalledApps.App("YouTube Pro Sam Mod", "com.example.youtubeprosammod"),
        InstalledApps.App("YouTube", "com.google.android.youtube"),
        InstalledApps.App("YouTube ReVanced", "app.revanced.android.youtube"),
        InstalledApps.App("YouTube Vanced", "com.vanced.android.youtube"),
        InstalledApps.App("Spotify", "com.spotify.music"),
        InstalledApps.App("NewPipe", "org.schabi.newpipe"),
        InstalledApps.App("Paramètres", "com.android.settings")
    )

    @Test
    fun youtubeAlternativesAreFoundAndOfficialComesFirst() {
        val candidates = YouTubeApps.candidates(apps)
        assertEquals(
            listOf(
                "com.google.android.youtube",
                "com.example.youtubeprosammod",
                "app.revanced.android.youtube",
                "com.vanced.android.youtube",
                "org.schabi.newpipe"
            ),
            candidates.map { it.packageName }
        )
        assertFalse(candidates.any { it.packageName == "com.google.android.apps.youtube.music" })
        assertFalse(candidates.any { it.label == "WhatsApp" })
        assertFalse(candidates.any { it.label == "Spotify" })
        assertTrue(candidates.any { it.label == "NewPipe" })
    }

    @Test
    fun knownThirdPartyClientsAreFound() {
        val extra = listOf(
            InstalledApps.App("NewPipe", "org.schabi.newpipe"),
            InstalledApps.App("NewPipe Legacy", "com.example.newpipefork"),
            InstalledApps.App("LibreTube", "com.github.libretube"),
            InstalledApps.App("SkyTube", "free.rm.skytube.oss"),
            InstalledApps.App("SmartTube", "com.liskovsoft.smarttubetv"),
            InstalledApps.App("NewPipe Enhanced", "infinityloop1309.newpipeenhanced"),
            InstalledApps.App("YouTube Music", "com.google.android.apps.youtube.music"),
            InstalledApps.App("WhatsApp", "com.whatsapp")
        )
        val candidates = YouTubeApps.candidates(extra)
        assertEquals(
            setOf(
                "org.schabi.newpipe",
                "com.example.newpipefork",
                "com.github.libretube",
                "free.rm.skytube.oss",
                "com.liskovsoft.smarttubetv",
                "infinityloop1309.newpipeenhanced"
            ),
            candidates.map { it.packageName }.toSet()
        )
        assertTrue(YouTubeApps.isYoutubeLike(InstalledApps.App("NewPipe", "org.schabi.newpipe")))
        assertTrue(YouTubeApps.isYoutubeLike(InstalledApps.App("LibreTube", "com.github.libretube")))
        assertFalse(YouTubeApps.isYoutubeLike(InstalledApps.App("YouTube Music", "com.google.android.apps.youtube.music")))
        assertFalse(candidates.any { it.packageName == "com.google.android.apps.youtube.music" })
        assertFalse(candidates.any { it.packageName == "com.whatsapp" })
    }

    @Test
    fun whenOfficialYoutubeIsDisabledNewPipeIsChosenAutomatically() {
        // Une application désactivée n'est plus dans InstalledApps.launchable() : on retire YouTube officiel.
        val activeWithoutOfficial = listOf(
            InstalledApps.App("WhatsApp", "com.whatsapp"),
            InstalledApps.App("YouTube Music", "com.google.android.apps.youtube.music"),
            InstalledApps.App("NewPipe", "org.schabi.newpipe"),
            InstalledApps.App("Paramètres", "com.android.settings")
        )
        val candidates = YouTubeApps.candidates(activeWithoutOfficial)
        assertEquals(listOf("org.schabi.newpipe"), candidates.map { it.packageName })
        assertEquals("NewPipe", candidates.single().label)
        assertEquals(candidates.single(), YouTubeApps.selectChoice("1", candidates))
        assertTrue(YouTubeApps.question("fr", candidates).contains("1. NewPipe"))
    }

    @Test
    fun whenOfficialYoutubeIsDisabledRemainingAlternativesAreOfferedInOrder() {
        val activeWithoutOfficial = apps.filterNot { it.packageName == YouTubeApps.OFFICIAL_PACKAGE }
        val candidates = YouTubeApps.candidates(activeWithoutOfficial)
        assertEquals(
            listOf(
                "com.example.youtubeprosammod",
                "app.revanced.android.youtube",
                "com.vanced.android.youtube",
                "org.schabi.newpipe"
            ),
            candidates.map { it.packageName }
        )
        assertEquals("org.schabi.newpipe", YouTubeApps.selectChoice("4", candidates)?.packageName)
        assertEquals("org.schabi.newpipe", YouTubeApps.selectChoice("NewPipe", candidates)?.packageName)
    }

    @Test
    fun modifiedYoutubeCanBeUsedAloneWhenOfficialIsDisabled() {
        val active = listOf(
            InstalledApps.App("YouTube ReVanced", "app.revanced.android.youtube"),
            InstalledApps.App("Spotify", "com.spotify.music")
        )
        val candidates = YouTubeApps.candidates(active)
        assertEquals(listOf("app.revanced.android.youtube"), candidates.map { it.packageName })
    }

    @Test
    fun similarNamesWithTyposAreFound() {
        val extra = listOf(
            InstalledApps.App("Youtub Pro", "com.example.ytpro"),
            InstalledApps.App("YouTub", "com.example.youtub"),
            InstalledApps.App("Youtubeur", "com.example.youtuber"),
            InstalledApps.App("Banque", "com.example.bank")
        )
        val candidates = YouTubeApps.candidates(extra)
        assertEquals(
            listOf("com.example.youtub", "com.example.ytpro", "com.example.youtuber"),
            candidates.map { it.packageName }
        )
        assertTrue(YouTubeApps.isYoutubeLikeName("YouTube Pro Sam Mod"))
        assertTrue(YouTubeApps.isYoutubeLikeName("YouTube ReVanced"))
        assertFalse(YouTubeApps.isYoutubeLikeName("WhatsApp"))
        assertFalse(YouTubeApps.isYoutubeLikeName("Spotify"))
    }

    @Test
    fun genericYoutubeQueriesAreRecognized() {
        assertTrue(YouTubeApps.isGenericYoutubeQuery("youtube"))
        assertTrue(YouTubeApps.isGenericYoutubeQuery("YouTube ?"))
        assertTrue(YouTubeApps.isGenericYoutubeQuery("you tube"))
        assertTrue(YouTubeApps.isGenericYoutubeQuery("Ouvre YouTube"))
        assertTrue(YouTubeApps.isGenericYoutubeQuery("yt"))
        assertFalse(YouTubeApps.isGenericYoutubeQuery("youtube pro sam mod"))
        assertFalse(YouTubeApps.isGenericYoutubeQuery("youtube music"))
        assertFalse(YouTubeApps.isGenericYoutubeQuery("spotify"))
        assertTrue(YouTubeApps.isYoutubeRelatedQuery("youtube pro sam mod"))
        assertTrue(YouTubeApps.isYoutubeRelatedQuery("youtub pro"))
        assertFalse(YouTubeApps.isYoutubeRelatedQuery("youtube music"))
        assertFalse(YouTubeApps.isYoutubeRelatedQuery("whatsapp"))
    }

    @Test
    fun choiceByNumberOrdinalAndName() {
        val candidates = YouTubeApps.candidates(apps)
        val official = candidates[0]
        val pro = candidates[1]
        val revanced = candidates[2]
        val newPipe = candidates[4]

        assertEquals(pro, YouTubeApps.selectChoice("2", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("le 2", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("2.", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("2e", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("deuxième", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("the second", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("ikinci", candidates))
        assertEquals(revanced, YouTubeApps.selectChoice("3", candidates))
        assertEquals(official, YouTubeApps.selectChoice("1", candidates))
        assertEquals(newPipe, YouTubeApps.selectChoice("5", candidates))
        assertEquals(newPipe, YouTubeApps.selectChoice("NewPipe", candidates))
        assertEquals(newPipe, YouTubeApps.selectChoice("newpipe", candidates))

        assertEquals(pro, YouTubeApps.selectChoice("YouTube Pro Sam Mod", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("youtube pro sam mod", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("pro sam", candidates))
        assertEquals(pro, YouTubeApps.selectChoice("YouTube Pro", candidates))
        assertEquals(revanced, YouTubeApps.selectChoice("revanced", candidates))
        assertEquals(official, YouTubeApps.selectChoice("youtube", candidates))
    }

    @Test
    fun invalidOrAmbiguousChoicesAreRejected() {
        val candidates = YouTubeApps.candidates(apps)
        assertNull(YouTubeApps.selectChoice("", candidates))
        assertNull(YouTubeApps.selectChoice("9", candidates))
        assertNull(YouTubeApps.selectChoice("0", candidates))
        assertNull(YouTubeApps.selectChoice("zzzz", candidates))
        assertNull(YouTubeApps.selectChoice("2", emptyList()))
    }

    @Test
    fun cancelRepliesAreRecognized() {
        assertTrue(YouTubeApps.isCancelReply("annule"))
        assertTrue(YouTubeApps.isCancelReply("Annuler !"))
        assertTrue(YouTubeApps.isCancelReply("non"))
        assertTrue(YouTubeApps.isCancelReply("cancel"))
        assertTrue(YouTubeApps.isCancelReply("iptal"))
        assertFalse(YouTubeApps.isCancelReply("youtube"))
        assertFalse(YouTubeApps.isCancelReply("2"))
    }

    @Test
    fun questionListsEveryCandidateInOrder() {
        val candidates = YouTubeApps.candidates(apps)
        val fr = YouTubeApps.question("fr", candidates)
        assertTrue(fr.contains("1. YouTube"))
        assertTrue(fr.contains("2. YouTube Pro Sam Mod"))
        assertTrue(fr.contains("Répondez"))
        val en = YouTubeApps.question("en", candidates)
        assertTrue(en.contains("Reply"))
        val tr = YouTubeApps.question("tr", candidates)
        assertTrue(tr.contains("Numarayı"))
    }

    @Test
    fun pendingChoiceIsProfileScopedAndExpires() {
        YouTubeApps.clearPending()
        val candidates = YouTubeApps.candidates(apps)
        val action = YouTubeApps.PendingAction(
            kind = YouTubeApps.PendingKind.SEARCH,
            query = "lofi"
        )
        YouTubeApps.storePending(profileId = 1L, candidates = candidates, action = action, now = 1_000L)
        val pending = YouTubeApps.peekPending(1L, now = 5_000L)
        assertNotNull(pending)
        assertEquals(candidates, pending?.candidates)
        assertEquals(action, pending?.action)
        assertNull(YouTubeApps.peekPending(2L, now = 5_000L))
        assertNull(YouTubeApps.peekPending(1L, now = 1_000L + 121_000L))
        // Le choix expiré est effacé.
        assertNull(YouTubeApps.peekPending(1L, now = 1_000L + 121_000L))
    }

    @Test
    fun clearedPendingChoiceIsForgotten() {
        YouTubeApps.storePending(
            profileId = 1L,
            candidates = YouTubeApps.candidates(apps),
            action = YouTubeApps.PendingAction(kind = YouTubeApps.PendingKind.OPEN)
        )
        YouTubeApps.clearPending()
        assertNull(YouTubeApps.peekPending(1L))
    }
}
