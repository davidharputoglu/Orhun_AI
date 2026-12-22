package com.harputoglu.orhun.util

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import com.harputoglu.orhun.service.OrhunAccessibilityService
import com.harputoglu.orhun.service.OrhunNotificationListener

/**
 * Actions système réelles : volume, applications, navigation, médias.
 * Aucune simulation : chaque fonction retourne true seulement si l'action a été lancée.
 */
object SystemController {

    private val packageAliases = mapOf(
        "youtube" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp",
        "spotify" to "com.spotify.music",
        "gmail" to "com.google.android.gm",
        "mail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "chrome" to "com.android.chrome",
        "youtube music" to "com.google.android.apps.youtube.music",
        "play store" to "com.android.vending"
    )

    fun volumeUp(context: Context): Boolean = adjustVolume(context, AudioManager.ADJUST_RAISE)

    fun volumeDown(context: Context): Boolean = adjustVolume(context, AudioManager.ADJUST_LOWER)

    private fun adjustVolume(context: Context, direction: Int): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun mediaPlay(): Boolean = OrhunNotificationListener.sendMediaAction("PLAY")
    fun mediaPause(): Boolean = OrhunNotificationListener.sendMediaAction("PAUSE")
    fun mediaNext(): Boolean = OrhunNotificationListener.sendMediaAction("NEXT")
    fun mediaPrevious(): Boolean = OrhunNotificationListener.sendMediaAction("PREVIOUS")

    fun back(): Boolean =
        OrhunAccessibilityService.instance?.performGlobalAction(
            android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
        ) == true

    fun home(): Boolean =
        OrhunAccessibilityService.instance?.performGlobalAction(
            android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
        ) == true

    fun recents(): Boolean =
        OrhunAccessibilityService.instance?.performGlobalAction(
            android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS
        ) == true

    /** Ouvre une application par son nom courant, son libellé ou son identifiant de paquet. */
    fun openApp(context: Context, query: String): Boolean {
        val pm = context.packageManager
        val q = query.lowercase().trim()
        val candidates = ArrayList<String>()
        packageAliases[q]?.let { candidates.add(it) }
        if (Regex("[a-z0-9_]+(\\.[a-z0-9_]+)+").matches(q)) candidates.add(q)
        for (pkg in candidates) {
            val intent = pm.getLaunchIntentForPackage(pkg) ?: continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        val apps = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
        val match = apps.firstOrNull { info ->
            pm.getApplicationLabel(info).toString().lowercase().contains(q) &&
                pm.getLaunchIntentForPackage(info.packageName) != null
        } ?: return false
        val intent = pm.getLaunchIntentForPackage(match.packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** Vrai si le paquet [pkg] est installé sur l'appareil. */
    fun isPackageInstalled(context: Context, pkg: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    /**
     * Ouvre une recherche YouTube précise : dans l'application YouTube si elle est installée
     * (lien géré par l'application), sinon dans le navigateur.
     */
    fun searchYouTube(context: Context, query: String): Boolean {
        val url = android.net.Uri.parse(AppIntents.youtubeSearchUrl(query))
        if (isPackageInstalled(context, "com.google.android.youtube")) {
            val app = Intent(Intent.ACTION_VIEW, url).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(app) }.isSuccess) return true
        }
        val web = Intent(Intent.ACTION_VIEW, url).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return runCatching { context.startActivity(web) }.isSuccess
    }

    /**
     * Ouvre une recherche Spotify précise : lien « spotify:search: » dans l'application
     * si elle est installée, sinon page web open.spotify.com.
     */
    fun searchSpotify(context: Context, query: String): Boolean {
        val pkg = "com.spotify.music"
        if (isPackageInstalled(context, pkg)) {
            val deep = Intent(
                Intent.ACTION_VIEW,
                android.net.Uri.parse(AppIntents.spotifySearchUri(query))
            ).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(deep) }.isSuccess) return true
        }
        val web = Intent(
            Intent.ACTION_VIEW,
            android.net.Uri.parse(AppIntents.spotifyWebUrl(query))
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return runCatching { context.startActivity(web) }.isSuccess
    }

    /** Recherche une playlist Spotify (mot « playlist » ajouté à la requête). */
    fun searchSpotifyPlaylist(context: Context, name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        return searchSpotify(context, "$clean playlist")
    }

    /**
     * Ouvre un lien ou une URI YouTube précise (vidéo ou playlist) dans l'application
     * si elle est installée, sinon dans le navigateur.
     */
    fun openYouTubeMedia(context: Context, uri: String, webFallback: String): Boolean {
        val clean = uri.trim()
        val fallback = webFallback.trim().ifEmpty { clean }
        if (clean.isEmpty()) return false
        val pkg = "com.google.android.youtube"
        if (isPackageInstalled(context, pkg)) {
            val inApp = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(clean)).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(inApp) }.isSuccess) return true
        }
        if (fallback.isEmpty()) return false
        val web = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(fallback)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(web) }.isSuccess
    }

    /**
     * Ouvre un lien ou une URI Spotify précise (playlist, morceau, album…) dans
     * l'application si elle est installée, sinon sur open.spotify.com.
     */
    fun openSpotifyMedia(context: Context, uri: String, webFallback: String): Boolean {
        val clean = uri.trim()
        val fallback = webFallback.trim()
        if (clean.isEmpty()) return false
        val pkg = "com.spotify.music"
        if (isPackageInstalled(context, pkg)) {
            val inApp = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(clean)).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(inApp) }.isSuccess) return true
        }
        if (fallback.isEmpty()) return false
        val web = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(fallback)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(web) }.isSuccess
    }

    /** Exécute une commande locale et retourne le message de réponse à afficher. */
    fun execute(context: Context, command: LocalCommand, opened: String, openFailed: String,
                volumeUpMsg: String, volumeDownMsg: String, mediaOk: String, mediaFailed: String,
                navOk: String, navFailed: String): String {
        return when (command) {
            is LocalCommand.OpenApp -> if (openApp(context, command.query)) opened else openFailed
            LocalCommand.VolumeUp -> if (volumeUp(context)) volumeUpMsg else mediaFailed
            LocalCommand.VolumeDown -> if (volumeDown(context)) volumeDownMsg else mediaFailed
            LocalCommand.MediaPlay -> if (mediaPlay()) mediaOk else mediaFailed
            LocalCommand.MediaPause -> if (mediaPause()) mediaOk else mediaFailed
            LocalCommand.MediaNext -> if (mediaNext()) mediaOk else mediaFailed
            LocalCommand.MediaPrevious -> if (mediaPrevious()) mediaOk else mediaFailed
            LocalCommand.Back -> if (back()) navOk else navFailed
            LocalCommand.Home -> if (home()) navOk else navFailed
            LocalCommand.Recents -> if (recents()) navOk else navFailed
        }
    }
}
