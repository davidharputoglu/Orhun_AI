package com.harputoglu.orhun.util

/**
 * Lecture précise des liens et identifiants YouTube / Spotify.
 * Fonctions pures : transforme un lien ou un identifiant en URI native et en lien web de repli.
 */
object FinishAppsMedia {

    data class MediaLink(
        val target: PreciseAppCommand.Target,
        val uri: String,
        val webFallback: String,
        val kind: String
    )

    private val spotifyUriRegex = Regex(
        "spotify:(?:user:[A-Za-z0-9_-]+:)?(playlist|track|album|artist|show|episode):([A-Za-z0-9]+)",
        RegexOption.IGNORE_CASE
    )
    private val spotifyUrlRegex = Regex(
        "(?:https?://)?open\\.spotify\\.com/(?:intl-[a-z]{2}/)?(playlist|track|album|artist|show|episode)/([A-Za-z0-9]+)",
        RegexOption.IGNORE_CASE
    )
    private val youtubeShortRegex = Regex(
        "(?:https?://)?youtu\\.be/([A-Za-z0-9_-]{11})",
        RegexOption.IGNORE_CASE
    )
    private val youtubePathRegex = Regex(
        "(?:https?://)?(?:www\\.|m\\.)?youtube\\.com/(?:watch\\?[^\\s]*v=|shorts/|embed/|live/|v/)([A-Za-z0-9_-]{11})",
        RegexOption.IGNORE_CASE
    )
    private val youtubeNativeRegex = Regex(
        "vnd\\.youtube:([A-Za-z0-9_-]{11})",
        RegexOption.IGNORE_CASE
    )
    private val youtubePlaylistRegex = Regex(
        "(?:https?://)?(?:www\\.|m\\.)?youtube\\.com/playlist\\?[^\\s]*list=([A-Za-z0-9_-]+)",
        RegexOption.IGNORE_CASE
    )
    private val genericPlaylistRegex = Regex(
        "youtube[^\\s]*[?&]list=([A-Za-z0-9_-]+)",
        RegexOption.IGNORE_CASE
    )
    private val bareTokenRegex = Regex("(?<![A-Za-z0-9_-])([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])")

    /** Analyse un texte contenant un lien, une URI native ou un identifiant YouTube/Spotify. */
    fun parse(rawText: String): MediaLink? {
        val text = rawText.trim().replace("&amp;", "&")
        if (text.isEmpty()) return null

        // ----- Spotify -----
        spotifyUriRegex.find(text)?.let { m ->
            val kind = m.groupValues[1].lowercase()
            val id = m.groupValues[2]
            return MediaLink(
                target = PreciseAppCommand.Target.SPOTIFY,
                uri = "spotify:$kind:$id",
                webFallback = "https://open.spotify.com/$kind/$id",
                kind = kind
            )
        }
        spotifyUrlRegex.find(text)?.let { m ->
            val kind = m.groupValues[1].lowercase()
            val id = m.groupValues[2]
            return MediaLink(
                target = PreciseAppCommand.Target.SPOTIFY,
                uri = "spotify:$kind:$id",
                webFallback = "https://open.spotify.com/$kind/$id",
                kind = kind
            )
        }

        // ----- YouTube -----
        youtubeShortRegex.find(text)?.let { return youtubeVideo(it.groupValues[1]) }
        youtubePathRegex.find(text)?.let { return youtubeVideo(it.groupValues[1]) }
        youtubeNativeRegex.find(text)?.let { return youtubeVideo(it.groupValues[1]) }
        youtubePlaylistRegex.find(text)?.let { return youtubePlaylist(it.groupValues[1]) }
        genericPlaylistRegex.find(text)?.let { return youtubePlaylist(it.groupValues[1]) }
        if (Regex("\\byoutube\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            val id = bareTokenRegex.findAll(text)
                .map { it.groupValues[1] }
                .firstOrNull { token -> token.any { it.isDigit() } && token.any { it.isLetter() } }
            if (id != null) return youtubeVideo(id)
        }
        return null
    }

    private fun youtubeVideo(id: String): MediaLink = MediaLink(
        target = PreciseAppCommand.Target.YOUTUBE,
        uri = "vnd.youtube:$id",
        webFallback = "https://www.youtube.com/watch?v=$id",
        kind = "video"
    )

    private fun youtubePlaylist(id: String): MediaLink = MediaLink(
        target = PreciseAppCommand.Target.YOUTUBE,
        uri = "https://www.youtube.com/playlist?list=$id",
        webFallback = "https://www.youtube.com/playlist?list=$id",
        kind = "playlist"
    )
}
