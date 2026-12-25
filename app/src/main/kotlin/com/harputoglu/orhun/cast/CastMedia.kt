package com.harputoglu.orhun.cast

/** Type de média envoyé au récepteur Cast. */
enum class CastMediaKind(val metadataType: Int) {
    VIDEO(0),
    AUDIO(3),
    IMAGE(4);

    companion object {
        fun fromMime(mime: String?): CastMediaKind? {
            val value = mime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            return when {
                value.startsWith("video/") -> VIDEO
                value.startsWith("audio/") -> AUDIO
                value.startsWith("image/") -> IMAGE
                else -> null
            }
        }
    }
}

object CastMediaTypes {
    private val mimeByExtension = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mov" to "video/quicktime",
        "webm" to "video/webm",
        "mkv" to "video/x-matroska",
        "ts" to "video/mp2t",
        "m3u8" to "application/x-mpegURL",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "ogg" to "audio/ogg",
        "oga" to "audio/ogg",
        "opus" to "audio/ogg",
        "wav" to "audio/wav",
        "flac" to "audio/flac",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "bmp" to "image/bmp",
        "heic" to "image/heic",
        "heif" to "image/heif"
    )

    /** Devine le type MIME à partir d'un nom de fichier ou d'une URL. */
    fun inferMime(nameOrUrl: String?): String? {
        val clean = nameOrUrl?.substringBefore('?')?.substringBefore('#')?.trim().orEmpty()
        val ext = clean.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty() || ext.length > 5 || '/' in ext) return null
        return mimeByExtension[ext]
    }

    fun displayName(uriName: String?, mime: String?): String =
        uriName?.takeIf { it.isNotBlank() }
            ?: when (CastMediaKind.fromMime(mime)) {
                CastMediaKind.VIDEO -> "Vidéo"
                CastMediaKind.AUDIO -> "Musique"
                CastMediaKind.IMAGE -> "Image"
                null -> "Média"
            }
}
