package com.harputoglu.orhun.ui

import android.net.Uri

/**
 * Outils pour les vidéos YouTube jointes à une note.
 * Aucun service Google n'est utilisé : on lit simplement le lien et on affiche
 * la miniature publique de la vidéo (affiche), qui ouvre le lien au clic.
 */
private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
private val YOUTUBE_URL_REGEX = Regex(
    """(?:youtu\.be/|youtube(?:-nocookie)?\.com/(?:watch\?(?:.*&)?v=|shorts/|live/|embed/|v/))([A-Za-z0-9_-]{11})"""
)

/** Extrait l'identifiant d'une vidéo YouTube (watch, youtu.be, shorts, live, embed, musique). */
fun youTubeVideoId(raw: String): String? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    if (YOUTUBE_ID_REGEX.matches(text)) return text
    val withScheme = if (text.startsWith("http://", true) || text.startsWith("https://", true)) {
        text
    } else {
        "https://$text"
    }
    val uri = runCatching { Uri.parse(withScheme) }.getOrNull()
    if (uri != null) {
        val host = uri.host?.lowercase().orEmpty()
            .removePrefix("www.")
            .removePrefix("m.")
        val isYouTube = host == "youtu.be" ||
            host == "youtube.com" ||
            host == "music.youtube.com" ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube.com")
        if (isYouTube) {
            val segments = uri.pathSegments.orEmpty()
            val id = when {
                host == "youtu.be" -> segments.firstOrNull()
                segments.firstOrNull() == "watch" -> uri.getQueryParameter("v")
                segments.firstOrNull() in listOf("shorts", "live", "embed", "v") -> segments.getOrNull(1)
                else -> null
            }
            if (!id.isNullOrBlank() && YOUTUBE_ID_REGEX.matches(id)) return id
        }
    }
    return YOUTUBE_URL_REGEX.find(text)?.groupValues?.getOrNull(1)
}

/** Lien canonique d'une vidéo YouTube à partir de son identifiant. */
fun youTubeWatchUrl(id: String): String = "https://www.youtube.com/watch?v=$id"

/** Adresse de la miniature (affiche) d'une vidéo YouTube. */
fun youTubeThumbnailUrl(id: String): String = "https://img.youtube.com/vi/$id/hqdefault.jpg"

/** Normalise un lien YouTube collé ; retourne null si ce n'est pas un lien YouTube valide. */
fun normalizeYouTubeUrl(raw: String): String? {
    val id = youTubeVideoId(raw) ?: return null
    return youTubeWatchUrl(id)
}
