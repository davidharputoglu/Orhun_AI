package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreciseAppCommandTest {

    @Test
    fun frenchYoutubeCommandsAreParsed() {
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.YOUTUBE, "cette vidéo de Orhun"),
            PreciseAppCommand.parse("Ouvre YouTube et mets-moi cette vidéo de Orhun")
        )
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.YOUTUBE, "musique turque"),
            PreciseAppCommand.parse("Cherche musique turque sur YouTube")
        )
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.YOUTUBE, "lofi"),
            PreciseAppCommand.parse("Joue lofi sur YouTube.")
        )
    }

    @Test
    fun englishYoutubeCommandsAreParsed() {
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.YOUTUBE, "lofi beats"),
            PreciseAppCommand.parse("Open YouTube and play lofi beats")
        )
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.YOUTUBE, "jazz"),
            PreciseAppCommand.parse("search jazz on YouTube")
        )
    }

    @Test
    fun frenchSpotifyCommandsAreParsed() {
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.SPOTIFY, "jazz"),
            PreciseAppCommand.parse("Mets la playlist jazz sur Spotify")
        )
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.SPOTIFY, "playlist détente"),
            PreciseAppCommand.parse("Ouvre Spotify et mets ma playlist détente")
        )
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.SPOTIFY, "Daft Punk"),
            PreciseAppCommand.parse("Play Daft Punk on Spotify")
        )
        assertEquals(
            PreciseAppCommand.Result(PreciseAppCommand.Target.SPOTIFY, "rap turc"),
            PreciseAppCommand.parse("Spotify: cherche rap turc")
        )
    }

    @Test
    fun plainOpenCommandsAndEmptyQueriesAreNotPrecise() {
        assertNull(PreciseAppCommand.parse("ouvre youtube"))
        assertNull(PreciseAppCommand.parse("ouvre spotify"))
        assertNull(PreciseAppCommand.parse("ouvre YouTube et mets"))
        assertNull(PreciseAppCommand.parse("ouvre Spotify et mets"))
        assertNull(PreciseAppCommand.parse(""))
        assertNull(PreciseAppCommand.parse("bonjour"))
    }
}
