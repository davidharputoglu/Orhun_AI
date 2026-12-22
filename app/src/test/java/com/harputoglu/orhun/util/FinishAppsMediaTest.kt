package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinishAppsMediaTest {

    @Test
    fun parsesYoutubeVideoLinksAndIds() {
        val watch = FinishAppsMedia.parse("ouvre https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertEquals(PreciseAppCommand.Target.YOUTUBE, watch?.target)
        assertEquals("vnd.youtube:dQw4w9WgXcQ", watch?.uri)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", watch?.webFallback)

        val short = FinishAppsMedia.parse("joue https://youtu.be/dQw4w9WgXcQ")
        assertEquals("vnd.youtube:dQw4w9WgXcQ", short?.uri)

        val native = FinishAppsMedia.parse("lance vnd.youtube:dQw4w9WgXcQ")
        assertEquals("vnd.youtube:dQw4w9WgXcQ", native?.uri)

        val bare = FinishAppsMedia.parse("joue la vidéo YouTube dQw4w9WgXcQ")
        assertEquals("vnd.youtube:dQw4w9WgXcQ", bare?.uri)

        val shorts = FinishAppsMedia.parse("https://youtube.com/shorts/dQw4w9WgXcQ?si=abc")
        assertEquals("vnd.youtube:dQw4w9WgXcQ", shorts?.uri)
    }

    @Test
    fun parsesYoutubePlaylistLinks() {
        val playlist = FinishAppsMedia.parse("ouvre https://www.youtube.com/playlist?list=PL123abc_-")
        assertEquals(PreciseAppCommand.Target.YOUTUBE, playlist?.target)
        assertEquals("playlist", playlist?.kind)
        assertEquals("https://www.youtube.com/playlist?list=PL123abc_-", playlist?.uri)
        assertEquals("https://www.youtube.com/playlist?list=PL123abc_-", playlist?.webFallback)
    }

    @Test
    fun parsesSpotifyLinksAndUris() {
        val url = FinishAppsMedia.parse("joue https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=xyz")
        assertEquals(PreciseAppCommand.Target.SPOTIFY, url?.target)
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", url?.uri)
        assertEquals("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", url?.webFallback)

        val localized = FinishAppsMedia.parse("https://open.spotify.com/intl-fr/track/4cOdK2wGLETKBW3PvgPWqT")
        assertEquals("spotify:track:4cOdK2wGLETKBW3PvgPWqT", localized?.uri)

        val uri = FinishAppsMedia.parse("spotify:album:1DFixLWuPkv3KT3TnV35m3")
        assertEquals("spotify:album:1DFixLWuPkv3KT3TnV35m3", uri?.uri)
        assertEquals("album", uri?.kind)
    }

    @Test
    fun ignoresPlainSearchCommandsAndText() {
        assertNull(FinishAppsMedia.parse("joue la playlist jazz sur Spotify"))
        assertNull(FinishAppsMedia.parse("cherche musique turque sur YouTube"))
        assertNull(FinishAppsMedia.parse("bonjour"))
        assertNull(FinishAppsMedia.parse(""))
    }
}
