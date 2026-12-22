package com.harputoglu.orhun.util

/** Commandes locales comprises par l'assistant sans IA (FR, EN, TR). */
sealed interface LocalCommand {
    data class OpenApp(val query: String) : LocalCommand
    data object VolumeUp : LocalCommand
    data object VolumeDown : LocalCommand
    data object MediaPlay : LocalCommand
    data object MediaPause : LocalCommand
    data object MediaNext : LocalCommand
    data object MediaPrevious : LocalCommand
    data object Back : LocalCommand
    data object Home : LocalCommand
    data object Recents : LocalCommand
}

object LocalCommandParser {

    private val openPrefixes = listOf(
        "ouvre ", "ouvrir ", "lance ", "lancer ",
        "open ", "launch ", "start ",
        "aç ", "açar mısın ", "başlat "
    )

    private val openSuffixes = listOf(
        " uygulamasını aç", " uygulamayı aç", " uygulamayı başlat", " uygulamasını başlat",
        " aç", " açar mısın", " başlat"
    )

    private val openCleanups = listOf(
        "l'application ", "l’application ", "l'appli ", "l’appli ", "application ", "appli ", "app ",
        "uygulamayı ", "uygulamasını ", "uygulama "
    )

    private val volumeUp = setOf(
        "volume plus", "monte le son", "augmente le volume", "plus fort", "volume +",
        "volume up", "turn volume up", "louder",
        "ses aç", "sesi aç", "sesi yükselt", "sesi artır"
    )

    private val volumeDown = setOf(
        "volume moins", "baisse le son", "diminue le volume", "moins fort", "volume -",
        "volume down", "turn volume down", "quieter",
        "ses kıs", "sesi kıs", "sesi azalt"
    )

    private val mediaPlay = setOf(
        "joue", "lecture", "reprends", "reprendre la lecture", "play", "resume", "oynat", "devam et"
    )

    private val mediaPause = setOf(
        "pause", "mets en pause", "mettre en pause", "pause la musique", "pause la vidéo",
        "pause playback", "duraklat", "duraklatır mısın"
    )

    private val mediaNext = setOf(
        "suivant", "morceau suivant", "chanson suivante", "piste suivante",
        "next", "next track", "next song", "sonraki", "sonraki şarkı"
    )

    private val mediaPrevious = setOf(
        "précédent", "morceau précédent", "chanson précédente", "piste précédente",
        "previous", "previous track", "önceki", "önceki şarkı"
    )

    private val back = setOf("retour", "back", "go back", "geri", "geri dön")
    private val home = setOf("accueil", "écran d'accueil", "écran d’accueil", "home", "ana ekran")
    private val recents = setOf(
        "applications récentes", "apps récentes", "recent apps", "recents", "son uygulamalar"
    )

    fun parse(raw: String): LocalCommand? {
        val text = raw.trim().lowercase().trimEnd('?', '!', '.', ',', ';').trim()
        if (text.isEmpty()) return null

        for (prefix in openPrefixes) {
            if (text.startsWith(prefix)) {
                var query = text.removePrefix(prefix).trim()
                for (cleanup in openCleanups) {
                    if (query.startsWith(cleanup)) query = query.removePrefix(cleanup).trim()
                }
                if (query.startsWith("de ")) query = query.removePrefix("de ").trim()
                if (query.isNotEmpty()) return LocalCommand.OpenApp(query)
            }
        }
        return when (text) {
            in volumeUp -> LocalCommand.VolumeUp
            in volumeDown -> LocalCommand.VolumeDown
            in mediaPlay -> LocalCommand.MediaPlay
            in mediaPause -> LocalCommand.MediaPause
            in mediaNext -> LocalCommand.MediaNext
            in mediaPrevious -> LocalCommand.MediaPrevious
            in back -> LocalCommand.Back
            in home -> LocalCommand.Home
            in recents -> LocalCommand.Recents
            else -> {
                for (suffix in openSuffixes) {
                    if (text.endsWith(suffix)) {
                        val query = text.removeSuffix(suffix).trim()
                        if (query.isNotEmpty()) return LocalCommand.OpenApp(query)
                    }
                }
                null
            }
        }
    }
}
